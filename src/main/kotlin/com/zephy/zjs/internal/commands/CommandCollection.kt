package com.zephy.zjs.internal.commands

import com.zephy.zjs.engine.LogType
import com.zephy.zjs.engine.printToConsole
import com.zephy.zjs.internal.engine.module.ModuleInstance
import com.zephy.zjs.internal.engine.module.ModuleOwnership
import com.zephy.zjs.internal.utils.Initializer
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.builder.ArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.zephy.zjs.internal.engine.ZEvents
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import java.util.concurrent.ConcurrentHashMap

//#if MC<26.4
//$$import net.minecraft.commands.SharedSuggestionProvider as SuggestionContext
//#else
import net.minecraft.commands.suggestions.SuggestionContext
//#endif

abstract class CommandCollection : Initializer {
    private val allCommands = mutableSetOf<Command>()
    private val owners = mutableMapOf<Command, ModuleInstance>()
    private val waitingCommands = ConcurrentHashMap.newKeySet<Command>()

    private var clientDispatcher: CommandDispatcher<SuggestionContext>? = null
    private var networkDispatcher: CommandDispatcher<SuggestionContext>? = null

    @Suppress("UNCHECKED_CAST")
    override fun init() {
        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
            clientDispatcher = dispatcher as CommandDispatcher<SuggestionContext>
            allCommands.forEach { it.registerImpl(dispatcher) }
        }

        ZEvents.NETWORK_COMMAND_DISPATCHER_REGISTER.register { dispatcher ->
            networkDispatcher = dispatcher as CommandDispatcher<SuggestionContext>
            allCommands.forEach { it.registerImpl(dispatcher) }
        }

        ClientPlayConnectionEvents.DISCONNECT.register { _, _ ->
            clientDispatcher = null
            networkDispatcher = null
        }
    }

    fun register(command: Command) {
        val owner = ModuleOwnership.current()
        if (owner == null) {
            registerNow(command)
            return
        }

        waitingCommands.add(command)
        owner.runWhenLive {
            if (waitingCommands.remove(command)) {
                owners[command] = owner
                registerNow(command)
            }
        }
    }

    private fun registerNow(command: Command) {
        allCommands.add(command)
        if (clientDispatcher.hasConflict(command) || networkDispatcher.hasConflict(command)) {
            existingCommandWarning(command.name).printToConsole(LogType.WARN)
        } else {
            clientDispatcher?.let { command.registerImpl(it) }
            networkDispatcher?.let { command.registerImpl(it) }
        }
    }

    fun unregister(command: Command) {
        waitingCommands.remove(command)
        for (dispatcher in listOfNotNull(clientDispatcher, networkDispatcher)) {
            command.unregisterImpl(dispatcher)
        }
    }

    fun unregisterAll() {
        allCommands.forEach(::unregister)
        allCommands.clear()
        owners.clear()
        waitingCommands.clear()
    }

    internal fun unregisterOwned(instances: Collection<ModuleInstance>) {
        val owned = owners.filterValues { it in instances }.keys.toList()
        owned.forEach {
            unregister(it)
            allCommands.remove(it)
            owners.remove(it)
        }
    }

    fun <S, T : ArgumentBuilder<S, T>> ArgumentBuilder<S, T>.onExecute(block: (CommandContext<S>) -> Unit): T =
        executes {
            block(it)
            1
        }

    private fun CommandDispatcher<*>?.hasConflict(command: Command) =
        !command.overrideExisting && (this?.root?.getChild(command.name) != null)

    private fun existingCommandWarning(name: String) =
        """
        Command with name $name already exists! This will not override the 
        other command with the same name. To override the other command, set the 
        overrideExisting flag in setName() (the second argument) to true.
        """.trimIndent().replace("\n", "")
}
