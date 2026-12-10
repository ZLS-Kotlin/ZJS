package com.zephy.zjs.internal.engine

import com.zephy.zjs.ZJS
import org.mozilla.javascript.EvaluatorException
import org.mozilla.javascript.RhinoException
import org.mozilla.javascript.WrappedException
import java.net.URI

/**
 * Turns Java/Rhino throwables into a readable JS stack (file:line), so errors that escape
 * from module code can be traced back to the script that caused them.
 */
object JSStackTraces {
    private val COMPILED_FUNCTION = Regex("^_c_(.*)_\\d+$")
    private const val MAX_FRAMES = 40
    private const val JVM_TRACE_LIMIT = 1024

    data class Frame(val file: String, val function: String?, val line: Int) {
        override fun toString() = if (function.isNullOrEmpty()) "at $file:$line" else "at $function ($file:$line)"
    }

    /**
     * The JS frames running on this thread right now, innermost first. Empty when no JS is running.
     */
    fun currentStack(): List<Frame> = try {
        scriptFrames(EvaluatorException(""))
    } catch (_: Throwable) {
        emptyList()
    }

    /**
     * "file:line" of the innermost JS frame running on this thread, or null.
     */
    fun currentLocation(): String? = currentStack().firstOrNull()?.let { "${it.file}:${it.line}" }

    /**
     * Builds a summary of where in JS [error] came from, or null if there is nothing useful to say.
     *
     * @param context what ZJS was running when the error escaped, e.g. "command /scan (registered at ZLS/index.js:10)"
     */
    fun describe(error: Throwable, context: String? = null): String? {
        val chain = causeChain(error)
        val root = chain.last()
        val frames = chain.asSequence().map(::scriptFrames).firstOrNull { it.isNotEmpty() }.orEmpty()
        val isStackOverflow = chain.any { it is StackOverflowError }

        if (frames.isEmpty() && context == null && !isStackOverflow) return null

        return buildString {
            append("[ZJS] ").append(root::class.java.name)
            root.message?.takeIf { it.isNotBlank() }?.let { append(": ").append(it) }
            append('\n')
            if (context != null) append("  while running ").append(context).append('\n')

            if (frames.isNotEmpty()) {
                append("  JS stack (innermost first):\n")
                appendCollapsed(frames.take(MAX_FRAMES * 4), MAX_FRAMES) { it.toString() }
            } else {
                append("  No JS frames were found in the Java stack trace.\n")
            }

            if (isStackOverflow) {
                val soe = chain.first { it is StackOverflowError }
                if (frames.isEmpty() && soe.stackTrace.size >= JVM_TRACE_LIMIT) {
                    append("  The JVM only keeps the newest $JVM_TRACE_LIMIT frames of a StackOverflowError, ")
                    append("so the JS code that started the recursion was cut off.\n")
                }
                javaRecursion(soe)?.let { append("  Recursion is in: ").append(it).append('\n') }
                if (soe.stackTrace.any { it.className.endsWith(".NativeJSON") }) {
                    append("  This is JSON.stringify on a value that contains itself or is extremely deep. ")
                    append("Cycles through Java objects (e.g. Minecraft objects) are not detected by JSON.stringify.\n")
                }
            }
        }.trimEnd()
    }

    private fun causeChain(error: Throwable): List<Throwable> {
        val chain = mutableListOf<Throwable>()
        var current: Throwable? = error
        while (current != null && chain.none { it === current } && chain.size < 16) {
            chain += current
            current = if (current is WrappedException) current.wrappedException ?: current.cause else current.cause
        }
        return chain
    }

    private fun scriptFrames(error: Throwable): List<Frame> {
        if (error is RhinoException) {
            val stack = try {
                error.scriptStack
            } catch (_: Throwable) {
                null
            }
            if (!stack.isNullOrEmpty()) {
                return stack.map { Frame(shortenFile(it.fileName), it.functionName, it.lineNumber) }
            }
        }

        // Same rules Rhino uses for compiled scripts: generated classes keep the script's file
        // name and line numbers, and each JS function becomes a method named _c_<name>_<n>
        return error.stackTrace.mapNotNull { element ->
            val file = element.fileName ?: return@mapNotNull null
            if (element.lineNumber < 0 || isJvmSourceFile(file)) return@mapNotNull null
            val method = element.methodName
            val function = when {
                method.startsWith("_c_script_") -> null
                else -> COMPILED_FUNCTION.matchEntire(method)?.groupValues?.get(1) ?: return@mapNotNull null
            }
            Frame(shortenFile(file), function, element.lineNumber)
        }
    }

    private fun isJvmSourceFile(file: String) =
        file.endsWith(".java") || file.endsWith(".kt") || file.endsWith(".kts") ||
            file.endsWith(".scala") || file.endsWith(".groovy")

    private fun javaRecursion(error: Throwable): String? {
        val top = error.stackTrace.take(400)
        val (block, reps) = collapseRepeats(top, maxPeriod = 24).maxByOrNull { it.first.size * it.second } ?: return null
        if (reps < 3) return null
        return block.joinToString(" -> ") { "${it.className.substringAfterLast('.')}.${it.methodName}" }
            .let { "$it (repeats at least $reps times)" }
    }

    private fun <T> StringBuilder.appendCollapsed(items: List<T>, maxLines: Int, render: (T) -> String) {
        var lines = 0
        for ((block, reps) in collapseRepeats(items)) {
            if (lines >= maxLines) {
                append("    ...\n")
                return
            }
            if (reps > 1) append("    [the next ${block.size} frame(s) repeat $reps times]\n")
            for (item in block) {
                append("    ").append(render(item)).append('\n')
                lines++
            }
        }
    }

    /** Splits [items] into blocks, folding consecutive repetitions of the same block into a count. */
    private fun <T> collapseRepeats(items: List<T>, maxPeriod: Int = 12): List<Pair<List<T>, Int>> {
        val out = mutableListOf<Pair<List<T>, Int>>()
        var i = 0
        while (i < items.size) {
            var bestPeriod = 1
            var bestReps = 1
            for (period in 1..maxPeriod) {
                if (i + 2 * period > items.size) break
                var reps = 1
                while (i + (reps + 1) * period <= items.size &&
                    (0 until period).all { items[i + reps * period + it] == items[i + it] }
                ) {
                    reps++
                }
                if (reps > 1 && reps * period > bestReps * bestPeriod) {
                    bestPeriod = period
                    bestReps = reps
                }
            }
            out += items.subList(i, i + bestPeriod) to bestReps
            i += bestPeriod * bestReps
        }
        return out
    }

    private val modulesPath: String? by lazy {
        try {
            normalizePath(ZJS.MODULES_FOLDER.canonicalPath).trimEnd('/') + "/"
        } catch (_: Throwable) {
            null
        }
    }

    private fun normalizePath(path: String) = path.replace('\\', '/').trimStart('/')

    /** Shows module files relative to the modules folder, e.g. "ZLS/index.js". */
    fun shortenFile(file: String?): String {
        if (file == null) return "<unknown>"
        val path = if (file.startsWith("file:")) {
            try {
                URI(file).path ?: file.removePrefix("file:")
            } catch (_: Throwable) {
                file.removePrefix("file:")
            }
        } else {
            file
        }
        val normalized = normalizePath(path)
        val base = modulesPath ?: return file
        return if (normalized.startsWith(base, ignoreCase = true)) normalized.substring(base.length) else file
    }
}
