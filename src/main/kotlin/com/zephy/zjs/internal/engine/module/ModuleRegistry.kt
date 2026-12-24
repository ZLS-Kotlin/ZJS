package com.zephy.zjs.internal.engine.module

import java.io.File

internal object ModuleRegistry {
    @Volatile
    private var folders = emptyMap<File, String>()

    @Volatile
    private var live = emptyMap<String, ModuleInstance>()

    fun live(name: String): ModuleInstance? = live[name]

    fun allLive(): Collection<ModuleInstance> = live.values

    fun reset(modules: List<Module>, instances: Map<String, ModuleInstance>) {
        live.values.forEach(ModuleInstance::retire)
        folders = canonicalFolders(modules)
        live = instances
    }

    fun addFolders(modules: List<Module>) {
        folders = folders + canonicalFolders(modules)
    }

    fun replace(instance: ModuleInstance) {
        live = live + (instance.name to instance)
    }

    fun moduleOf(file: File): String? {
        var folder = file.parentFile
        while (folder != null) {
            folders[folder]?.let { return it }
            folder = folder.parentFile
        }
        return null
    }

    fun importsOf(instance: ModuleInstance): Set<String> {
        val found = mutableSetOf<String>()
        val pending = ArrayDeque(instance.imports)
        while (pending.isNotEmpty()) {
            val name = pending.removeFirst()
            if (!found.add(name)) continue
            live[name]?.let { pending.addAll(it.imports) }
        }
        return found
    }

    fun dependentsOf(name: String): Set<String> =
        live.values.filter { it.name != name && name in importsOf(it) }.map { it.name }.toSet()

    private fun canonicalFolders(modules: List<Module>) = modules.associate { it.folder.canonicalFile to it.name }
}
