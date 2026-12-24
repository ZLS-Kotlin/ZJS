package com.zephy.zjs.internal.engine.module

import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject

internal object ModuleOwnership {
    private val SCOPE_KEY = Any()

    private class Running(val instance: ModuleInstance, val isLoadingFile: Boolean)

    private val running = ThreadLocal<Running?>()

    fun current(): ModuleInstance? = running.get()?.instance?.latest

    fun tagScope(scope: Scriptable, instance: ModuleInstance) {
        (scope as? ScriptableObject)?.associateValue(SCOPE_KEY, instance, true)
    }

    fun ofFunction(function: Any?): ModuleInstance? {
        var scope: Scriptable? = function as? Scriptable
        while (scope != null) {
            ((scope as? ScriptableObject)?.getAssociatedValue(SCOPE_KEY) as? ModuleInstance)?.let { return it.latest }
            scope = scope.parentScope
        }
        return null
    }

    fun ownerFor(function: Any?): ModuleInstance? {
        val context = running.get()
        if (context?.isLoadingFile == true) return context.instance.latest

        val current = context?.instance?.latest
        val author = ofFunction(function)
        if (current == null) return author
        if (author == null || author === current) return current
        return if (current.name in ModuleRegistry.importsOf(author)) author else current
    }

    fun <T> runAs(instance: ModuleInstance?, isLoadingFile: Boolean = false, block: () -> T): T {
        if (instance == null) return block()

        val previous = running.get()
        running.set(Running(instance, isLoadingFile))
        try {
            return block()
        } finally {
            if (previous == null) running.remove() else running.set(previous)
        }
    }
}
