package com.zephy.zjs.engine

import com.zephy.zjs.internal.console.ConsoleHostProcess
import com.zephy.zjs.internal.engine.JSStackTraces
import kotlinx.serialization.Serializable
import org.mozilla.javascript.WrappedException
import java.awt.Color

// A wrapper object so that we can hide away the implementation in the
// internal package
object Console {
    fun clear() = ConsoleHostProcess.clear()

    fun println(obj: Any, logType: LogType, end: String, customColor: Color?) = ConsoleHostProcess.println(obj, logType, end, customColor)

    fun println(obj: Any, logType: LogType, end: String) = ConsoleHostProcess.println(obj, logType, end, null)

    fun println(obj: Any, logType: LogType) = println(obj, logType, "\n")

    fun println(obj: Any) = println(obj, LogType.INFO)

    fun printStackTrace(error: Throwable) = ConsoleHostProcess.printStackTrace(error)

    fun show() = ConsoleHostProcess.show()

    fun close() = ConsoleHostProcess.close()
}

@Serializable
enum class LogType {
    INFO,
    WARN,
    ERROR,
	;
}

fun Any.printToConsole(logType: LogType = LogType.INFO) {
    Console.println(this, logType)
}

@JvmOverloads
fun Throwable.printTraceToConsole(context: String? = null) {
    val jsSummary = try {
        JSStackTraces.describe(this, context)
    } catch (e: Throwable) {
        null
    }

    var error: Throwable = this
    while (error is WrappedException && error.wrappedException != null) {
        error = error.wrappedException
    }

    error.printStackTrace()
    Console.printStackTrace(error)

    if (jsSummary != null) {
        System.err.println(jsSummary)
        Console.println(jsSummary, LogType.ERROR)
    }
}
