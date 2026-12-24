package com.zephy.zjs.internal.engine.module

import com.zephy.zjs.ZJS
import com.zephy.zjs.api.client.Client
import com.zephy.zjs.api.client.KeyBind
import com.zephy.zjs.api.commands.DynamicCommands
import com.zephy.zjs.api.message.ChatLib
import com.zephy.zjs.api.triggers.TriggerType
import com.zephy.zjs.api.world.World
import com.zephy.zjs.engine.LogType
import com.zephy.zjs.engine.printToConsole
import com.zephy.zjs.engine.printTraceToConsole
import com.zephy.zjs.internal.commands.StaticCommand
import com.zephy.zjs.internal.engine.JSLoader

internal object ModuleReloader {
    fun reload(requestedName: String, asCommand: Boolean) {
        if (!ZJS.isLoaded) {
            if (asCommand) ChatLib.chat("&cNo modules are loaded.")
            return
        }

        val name = ModuleManager.getInstalledModuleNames().find { it.equals(requestedName, ignoreCase = true) }
        if (name == null) {
            if (asCommand) ChatLib.chat("&cNo module named $requestedName.")
            return
        }

        val oldCopy = ModuleRegistry.live(name)

        ZJS.runReload(asCommand, unload = {
            if (asCommand) ChatLib.chat("&cReloading $name...")
            JSLoader.execOwned(TriggerType.BEFORE_RELOAD, listOfNotNull(oldCopy))
        }, load = {
            val module = ModuleManager.getInstalledModules().first { it.name == name }
            ModuleRegistry.addFolders(listOf(module))

            val newCopy = load(module, oldCopy)
            val failure = newCopy.failure

            Client.synchronizedTask {
                if (failure == null) swap(module, oldCopy, newCopy) else remove(newCopy)
            }

            if (failure != null) {
                "Error loading module $name".printToConsole(LogType.ERROR)
                failure.printTraceToConsole()
            }
            if (asCommand) {
                if (failure == null) {
                    ChatLib.chat("&aDone reloading $name!")
                } else {
                    ChatLib.chat("&c$name failed to load.")
                }
            }
        })
    }

    private fun load(module: Module, oldCopy: ModuleInstance?): ModuleInstance {
        val usedFiles = if (oldCopy != null && isUsed(module.name)) oldCopy.files().keys else emptySet()
        return JSLoader.loadCopy(module, ModuleManager.prepare(listOf(module)), usedFiles)
    }

    private fun swap(module: Module, oldCopy: ModuleInstance?, newCopy: ModuleInstance) {
        if (oldCopy != null) {
            JSLoader.execOwned(TriggerType.WORLD_UNLOAD, listOf(oldCopy))
            JSLoader.execOwned(TriggerType.GAME_UNLOAD, listOf(oldCopy))
            remove(oldCopy)
        }

        replace(oldCopy, newCopy)
        ModuleManager.replaceCachedModules(listOf(module))
        newCopy.activate { it.printTraceToConsole() }

        JSLoader.execOwned(TriggerType.GAME_LOAD, listOf(newCopy))
        if (World.isLoaded()) {
            JSLoader.execOwned(TriggerType.WORLD_LOAD, listOf(newCopy))
        }
    }

    private fun replace(oldCopy: ModuleInstance?, newCopy: ModuleInstance) {
        ModuleRegistry.replace(newCopy)
        if (oldCopy != null && isUsed(newCopy.name)) {
            JSLoader.wrapInContext { ModuleLinker.link(oldCopy, newCopy) }
        }
    }

    private fun isUsed(name: String) = ModuleRegistry.dependentsOf(name).isNotEmpty()

    private fun remove(copy: ModuleInstance) {
        val copies = listOf(copy)
        copy.retire()
        JSLoader.removeOwnedTriggers(copies)
        KeyBind.clearOwnedKeyBinds(copies)
        StaticCommand.unregisterOwned(copies)
        DynamicCommands.unregisterOwned(copies)
    }
}
