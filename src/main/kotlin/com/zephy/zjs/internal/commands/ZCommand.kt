package com.zephy.zjs.internal.commands

import com.zephy.zjs.ZJS
import com.zephy.zjs.api.client.Client
import com.zephy.zjs.api.client.FileLib
import com.zephy.zjs.api.message.ChatLib
import com.zephy.zjs.engine.Console
import com.zephy.zjs.engine.printTraceToConsole
import com.zephy.zjs.internal.commands.StaticCommand.Companion.onExecute
import com.zephy.zjs.internal.engine.module.ModuleManager
import com.zephy.zjs.internal.engine.module.ModulesGui
import com.zephy.zjs.internal.utils.Initializer
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.StringArgumentType
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import java.io.IOException
import net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument
import net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal

internal object ZCommand : Initializer {
    override fun init() {
        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
            register(dispatcher)
        }
    }

    fun register(dispatcher: CommandDispatcher<FabricClientCommandSource>) {
        val command = literal(ZJS.COMMAND_PREFIX)
            .then(literal("load").onExecute { ZJS.reloadModules(asCommand = true) })
            .then(
                literal("reload")
                    .then(literal("all").onExecute { ZJS.reloadModules(asCommand = true) })
                    .then(
                        argument("module", StringArgumentType.greedyString())
                            .suggests { _, builder ->
                                ModuleManager.getInstalledModuleNames()
                                    .filter { it.startsWith(builder.remaining, ignoreCase = true) }
                                    .forEach(builder::suggest)
                                builder.buildFuture()
                            }
                            .onExecute {
                                ZJS.reloadModule(StringArgumentType.getString(it, "module").trim(), asCommand = true)
                            }
                    )
                    .onExecute { ZJS.reloadModules(asCommand = true) }
            )
            .then(literal("unload").onExecute { ZJS.unloadModules(asCommand = true) })
            .then(literal("files").onExecute { openFileLocation() })
            .then(literal("modules").onExecute { Client.currentGui.set(ModulesGui) })
            .then(literal("console").onExecute { Console.show() })
            .onExecute { ChatLib.chat(getUsage()) }

        dispatcher.register(command)
    }

    private fun getUsage() =
        """
        &b&m${ChatLib.getChatBreak()}
        &c/${ZJS.COMMAND_PREFIX} reload [all] &7- &oReloads all modules.
        &c/${ZJS.COMMAND_PREFIX} reload <module> &7- &oReloads one module while the others keep running.
        &c/${ZJS.COMMAND_PREFIX} load &7- &oLoads all modules.
        &c/${ZJS.COMMAND_PREFIX} unload &7- &oUnloads all modules.
        &c/${ZJS.COMMAND_PREFIX} files &7- &oOpens the modules folder.
        &c/${ZJS.COMMAND_PREFIX} modules &7- &oOpens the modules GUI.
        &c/${ZJS.COMMAND_PREFIX} console &7- &oOpens the console.
        &c/${ZJS.COMMAND_PREFIX} &7- &oDisplays this help dialog.
        &b&m${ChatLib.getChatBreak()}
        """.trimIndent()

    private fun openFileLocation() {
        try {
            FileLib.open(ZJS.MODULES_FOLDER)
        } catch (exception: IOException) {
            exception.printTraceToConsole()
            ChatLib.chat("&cCould not open file location")
        }
    }
}
