package com.zephy.zjs.internal.engine.module

import com.zephy.zjs.engine.printTraceToConsole
import org.mozilla.javascript.BaseFunction
import org.mozilla.javascript.Delegator
import org.mozilla.javascript.Function
import org.mozilla.javascript.NativeJavaObject
import org.mozilla.javascript.NativeJavaPackage
import org.mozilla.javascript.RhinoException
import org.mozilla.javascript.ScriptRuntime
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Symbol
import org.mozilla.javascript.commonjs.module.ModuleScope
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.IdentityHashMap

internal object ModuleLinker {
    private val IMPORTS_KEY = Any()
    private val MODULE_VARIABLES = setOf("exports", "module", "require")

    private class FileLink(old: ModuleInstance.LoadedFile, val newFile: ModuleInstance.LoadedFile) {
        val oldScope = old.scope
        val newScope = newFile.scope
        val oldExports = listOfNotNull(old.exports) + old.olderExports.mapNotNull { it.get() }
        val newExports = newFile.exports

        val named = mutableMapOf<String, Pair<Any?, Any?>>()

        fun isImportedBy(scope: ModuleScope): Boolean {
            val imports = importsOf(scope) ?: return false
            return synchronized(imports) { oldExports.any { it in imports } }
        }
    }

    fun recordImport(importer: Any?, exports: Any?) {
        if (importer !is ModuleScope || exports !is ScriptableObject) return
        importer.associateValue(IMPORTS_KEY, Collections.newSetFromMap(IdentityHashMap<Any, Boolean>()))
        importsOf(importer)?.let { synchronized(it) { it.add(exports) } }
    }

    @Suppress("UNCHECKED_CAST")
    private fun importsOf(scope: ModuleScope) = scope.getAssociatedValue(IMPORTS_KEY) as MutableSet<Any>?

    fun link(old: ModuleInstance, new: ModuleInstance) {
        val oldFiles = old.files()
        val newFiles = new.files()
        val links = oldFiles.mapNotNull { (uri, file) -> newFiles[uri]?.let { FileLink(file, it) } }
        val leftoverFiles = oldFiles.filterKeys { it !in newFiles }

        val functions = IdentityHashMap<Any, BaseFunction>()
        val replacements = IdentityHashMap<Any, Any>()
        links.forEach { findReplacements(it, links, functions, replacements) }

        old.replacement = new
        oldFiles.values.forEach { ModuleOwnership.tagScope(it.scope, new) }
        leftoverFiles.forEach(new::addFile)

        functions.forEach { (oldFunction, newFunction) -> attempt { linkClass(oldFunction as BaseFunction, newFunction) } }
        links.forEach { link ->
            attempt { linkExports(link) }
            attempt { forwardVariables(link.oldScope, link.newScope) }
        }

        val usingFiles = ModuleRegistry.allLive().filter { it !== new }.flatMap { it.files().values } + leftoverFiles.values
        usingFiles.forEach { file ->
            val imported = links.filter { it.isImportedBy(file.scope) }
            listOfNotNull(file.scope, file.exports).forEach { holder ->
                attempt { replaceValues(holder, imported, functions, replacements) }
            }
        }
    }

    private fun findReplacements(
        link: FileLink,
        links: List<FileLink>,
        functions: MutableMap<Any, BaseFunction>,
        replacements: MutableMap<Any, Any>,
    ) {
        val currentExports = link.oldExports.firstOrNull()
        val newExports = link.newExports
        if (currentExports != null && newExports != null) {
            names(currentExports).forEach { name ->
                val old = read(currentExports, name)
                val new = read(newExports, name)
                if (new === Scriptable.NOT_FOUND || old === new) return@forEach
                if (new != null && isMadeBy(old, links)) {
                    replacements.putIfAbsent(old!!, new)
                } else {
                    link.named[name] = old to new
                }
            }

            link.oldExports.filter { exports -> names(exports).all { newExports.has(it, newExports) } }
                .forEach { replacements[it] = newExports }
            findFunctions(currentExports, newExports, links, functions)
        }
        findFunctions(link.oldScope, link.newScope, links, functions)
        functions.forEach { (old, new) -> replacements.putIfAbsent(old, new) }
    }

    private fun findFunctions(
        old: ScriptableObject,
        new: ScriptableObject,
        links: List<FileLink>,
        functions: MutableMap<Any, BaseFunction>,
    ) {
        names(old).forEach { name ->
            val oldFunction = read(old, name) as? BaseFunction ?: return@forEach
            val newFunction = read(new, name) as? BaseFunction ?: return@forEach
            val oldScope = ScriptableObject.getTopLevelScope(oldFunction)
            val newScope = ScriptableObject.getTopLevelScope(newFunction)
            if (links.any { it.oldScope === oldScope } && links.any { it.newScope === newScope }) {
                functions.putIfAbsent(oldFunction, newFunction)
            }
        }
    }

    private fun isMadeBy(value: Any?, links: List<FileLink>): Boolean {
        if (value !is Scriptable || value is NativeJavaObject || value is NativeJavaPackage) return false
        val scope = ScriptableObject.getTopLevelScope(value)
        return links.any { it.oldScope === scope } || (value !is Function && scope !is ModuleScope)
    }

    private fun linkClass(old: BaseFunction, new: BaseFunction) {
        val oldPrototype = ScriptableObject.getProperty(old, "prototype") as? ScriptableObject ?: return
        val newPrototype = ScriptableObject.getProperty(new, "prototype") as? ScriptableObject ?: return
        if (oldPrototype === newPrototype) return

        oldPrototype.prototype = newPrototype
        oldPrototype.getIds(true, true).forEach { id ->
            when (id) {
                is String -> {
                    oldPrototype.setAttributes(id, ScriptableObject.EMPTY)
                    oldPrototype.delete(id)
                }
                is Int -> {
                    oldPrototype.setAttributes(id, ScriptableObject.EMPTY)
                    oldPrototype.delete(id)
                }
                is Symbol -> {
                    oldPrototype.setAttributes(id, ScriptableObject.EMPTY)
                    oldPrototype.delete(id)
                }
            }
        }
        ScriptableObject.putProperty(old, "prototype", newPrototype)
    }

    private fun linkExports(link: FileLink) {
        val newExports = link.newExports ?: return
        link.newFile.olderExports = link.oldExports.filter { it !== newExports }.map(::WeakReference)
        link.oldExports.filter { it !== newExports }.forEach { exports ->
            names(newExports).forEach { write(exports, it, read(newExports, it)) }
        }
    }

    private fun forwardVariables(old: ModuleScope, new: ModuleScope) {
        old.prototype = ForwardingScope(new)
        names(old).filter { new.has(it, new) }.forEach {
            old.setAttributes(it, ScriptableObject.EMPTY)
            old.delete(it)
        }
    }

    private fun replaceValues(
        holder: ScriptableObject,
        imported: List<FileLink>,
        functions: Map<Any, BaseFunction>,
        replacements: Map<Any, Any>,
    ) {
        names(holder).filter { it !in MODULE_VARIABLES }.forEach { name ->
            val value = read(holder, name)
            if (value is BaseFunction) {
                functions[value.prototype ?: return@forEach]?.let { value.prototype = it }
            }

            val replacement = replacements[value ?: return@forEach]
                ?: imported.firstNotNullOfOrNull { it.named[name]?.takeIf { (old, _) -> isSame(old, value) } }?.second
                ?: return@forEach
            write(holder, name, replacement)
        }
    }

    private fun isSame(first: Any?, second: Any?) = first === second || ScriptRuntime.shallowEq(first, second)

    private fun names(holder: ScriptableObject) = holder.getIds(true, false).filterIsInstance<String>()

    private fun read(holder: ScriptableObject, name: String): Any? = try {
        holder.get(name, holder)
    } catch (_: RhinoException) {
        Scriptable.NOT_FOUND
    }

    private fun write(holder: ScriptableObject, name: String, value: Any?) {
        if (value === Scriptable.NOT_FOUND) return
        if (!holder.has(name, holder)) {
            holder.put(name, holder, value)
            return
        }

        val attributes = holder.getAttributes(name)
        holder.setAttributes(name, ScriptableObject.EMPTY)
        holder.put(name, holder, value)
        holder.setAttributes(name, attributes)
    }

    private inline fun attempt(action: () -> Unit) {
        try {
            action()
        } catch (e: Throwable) {
            e.printTraceToConsole()
        }
    }

    private class ForwardingScope(scope: ModuleScope) : Delegator(scope) {
        override fun get(name: String, start: Scriptable, isPrivate: Boolean): Any? = obj.get(name, obj, isPrivate)

        override fun get(index: Int, start: Scriptable): Any? = obj.get(index, obj)

        override fun get(key: Symbol, start: Scriptable): Any? = super.get(key, obj)

        override fun put(name: String, start: Scriptable, value: Any?, isPrivate: Boolean) =
            obj.put(name, obj, value, isPrivate)

        override fun put(index: Int, start: Scriptable, value: Any?) = obj.put(index, obj, value)

        override fun put(symbol: Symbol, start: Scriptable, value: Any?) = super.put(symbol, obj, value)
    }
}
