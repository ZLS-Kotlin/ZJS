package com.zephy.zjs.internal.engine.module

import com.zephy.zjs.ZJS
import com.zephy.zjs.engine.LogType
import com.zephy.zjs.engine.printToConsole
import com.zephy.zjs.internal.engine.JSLoader
import org.apache.commons.io.FileUtils
import java.io.File
import java.net.URL
import java.util.LinkedList

object ModuleManager {
    val cachedModules = mutableListOf<Module>()
    private val pendingOldModules = mutableListOf<Module>()

    fun setup() {
        ZJS.MODULES_FOLDER.mkdirs()

        // Get existing modules
        cachedModules.clear()
        cachedModules.addAll(getInstalledModules())

        linkRequirements()
        sortModules()
        loadAssetsAndJars(cachedModules)
    }

    internal fun getInstalledModules(): List<Module> =
        getFoldersInDir(ZJS.MODULES_FOLDER).map(::parseModule).distinctBy { it.name.lowercase() }

    internal fun getInstalledModuleNames(): List<String> =
        getFoldersInDir(ZJS.MODULES_FOLDER).map { it.name }.sortedBy { it.lowercase() }

    private fun loadAssetsAndJars(modules: List<Module>) {
        JSLoader.setup(modules, prepare(modules))
    }

    internal fun prepare(modules: List<Module>): List<URL> {
        // Load assets
        loadAssets(modules)

        // Normalize all metadata
        modules.forEach {
            it.metadata.entry = it.metadata.entry?.replace('/', File.separatorChar)?.replace('\\', File.separatorChar)
            it.metadata.mixinEntry =
                it.metadata.mixinEntry?.replace('/', File.separatorChar)?.replace('\\', File.separatorChar)
        }

        // Get all jars
        return modules.map { module ->
            module.folder.walk().filter {
                it.isFile && it.extension == "jar"
            }.map {
                it.toURI().toURL()
            }.toList()
        }.flatten()
    }

    @JvmOverloads
    fun entryPass(modules: List<Module> = cachedModules, completionListener: (percentComplete: Float) -> Unit = {}) {
        JSLoader.entrySetup()

        val total = modules.count { it.metadata.entry != null }
        var completed = 0

        // Load the modules
        modules.filter {
            it.metadata.entry != null
        }.forEach {
            JSLoader.entryPass(it, File(it.folder, it.metadata.entry!!).toURI())
            completed++
            completionListener(completed.toFloat() / total)
        }
    }

    private fun getFoldersInDir(dir: File): List<File> {
        if (!dir.isDirectory) return emptyList()

        return dir.listFiles()?.filter {
            it.isDirectory
        } ?: listOf()
    }

    fun parseModule(directory: File): Module {
        val metadataFile = File(directory, "metadata.json")
        var metadata = ModuleMetadata()

        if (metadataFile.exists()) {
            try {
                metadata = ZJS.json.decodeFromString(metadataFile.readText())
            } catch (e: Exception) {
                "Module $directory has invalid metadata.json".printToConsole(LogType.ERROR)
            }
        }

        return Module(directory.name, metadata, directory)
    }

    private fun loadAssets(modules: List<Module>) {
        modules.map {
            File(it.folder, "assets")
        }.filter {
            it.exists() && !it.isFile
        }.map {
            it.listFiles()?.toList() ?: emptyList()
        }.flatten().forEach {
            FileUtils.copyToDirectory(it, ZJS.ASSETS_FOLDER)
        }
    }

    internal fun replaceCachedModules(modules: List<Module>) {
        modules.forEach { module ->
            val index = cachedModules.indexOfFirst { it.name == module.name }
            if (index == -1) cachedModules.add(module) else cachedModules[index] = module
        }
        linkRequirements()
    }

    private fun linkRequirements() {
        cachedModules.forEach { it.requiredBy.clear() }
        cachedModules.forEach { module ->
            module.metadata.requires?.forEach { required ->
                cachedModules.find { it.name.equals(required, ignoreCase = true) }?.requiredBy?.add(module.name)
            }
        }
    }

    fun teardown() {
        cachedModules.clear()
        ModuleRegistry.reset(emptyList(), emptyMap())
        JSLoader.clearTriggers()
    }

    private fun sortModules() {
        // Topological sort, Depth-first search
        // https://en.wikipedia.org/wiki/Topological_sorting#Depth-first_search

        val sortedModules = LinkedList<Module>()
        val permanentMarks = mutableSetOf<Module>()
        val temporaryMarks = LinkedHashSet<Module>()
        val unmarkedModules = cachedModules.toMutableSet()

        fun visit(module: Module) {
            if (module in permanentMarks) return

            if (module in temporaryMarks) {
                "Detected a module dependency cycle: ${temporaryMarks.joinToString(" -> ") { it.name }}"
                    .printToConsole(LogType.WARN)
                return
            }

            temporaryMarks.add(module)

            cachedModules.filter { module.name in it.requiredBy }.forEach(::visit)

            temporaryMarks.remove(module)
            permanentMarks.add(module)
            unmarkedModules.remove(module)

            // The Wikipedia algorithm sorts them with the dependants first, but we want them
            // last, so append to the end instead of the front
            sortedModules.add(module)
        }

        while (cachedModules.size != permanentMarks.size) {
            val module = unmarkedModules.take(1).single()
            unmarkedModules.remove(module)
            visit(module)
        }

        check(sortedModules.size == cachedModules.size)
        cachedModules.clear()
        cachedModules.addAll(sortedModules)
    }
}
