package com.zephy.zjs.internal.engine.module

import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.commonjs.module.ModuleScope
import org.mozilla.javascript.commonjs.module.Require
import java.lang.ref.WeakReference
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

internal class ModuleInstance(val name: String, @Volatile var state: State) {
    enum class State {
        LOADING,
        LIVE,
        RETIRED,
    }

    lateinit var require: Require

    val imports: MutableSet<String> = ConcurrentHashMap.newKeySet()

    @Volatile
    var failure: Throwable? = null
        private set

    val kept = ConcurrentHashMap<String, Any>()

    @Volatile
    var replacement: ModuleInstance? = null

    val latest: ModuleInstance
        get() {
            var instance = this
            while (true) {
                instance = instance.replacement ?: return instance
            }
        }

    private val files = LinkedHashMap<URI, LoadedFile>()
    private val whenLive = mutableListOf<() -> Unit>()

    val isLive get() = state == State.LIVE
    val isLoading get() = state == State.LOADING

    fun recordFailure(error: Throwable) {
        if (failure == null) failure = error
    }

    fun files(): Map<URI, LoadedFile> = synchronized(files) { LinkedHashMap(files) }

    fun addFile(uri: URI, file: LoadedFile) {
        synchronized(files) { files[uri] = file }
    }

    fun removeFile(uri: URI) {
        synchronized(files) { files.remove(uri) }
    }

    fun runWhenLive(action: () -> Unit) {
        synchronized(whenLive) {
            when (state) {
                State.LOADING -> {
                    whenLive.add(action)
                    return
                }
                State.RETIRED -> return
                State.LIVE -> {}
            }
        }
        action()
    }

    fun activate(onError: (Throwable) -> Unit) {
        val actions = synchronized(whenLive) {
            state = State.LIVE
            whenLive.toList().also { whenLive.clear() }
        }
        actions.forEach {
            try {
                it()
            } catch (e: Throwable) {
                onError(e)
            }
        }
    }

    fun retire() {
        synchronized(whenLive) {
            state = State.RETIRED
            whenLive.clear()
        }
    }

    class LoadedFile(val scope: ModuleScope) {
        var olderExports: List<WeakReference<ScriptableObject>> = emptyList()

        val exports: ScriptableObject?
            get() {
                val module = scope.get("module", scope) as? Scriptable ?: return null
                return ScriptableObject.getProperty(module, "exports") as? ScriptableObject
            }
    }

    override fun toString() = "ModuleInstance{name=$name,state=$state}"
}
