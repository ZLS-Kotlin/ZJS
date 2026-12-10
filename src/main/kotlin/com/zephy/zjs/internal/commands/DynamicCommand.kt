package com.zephy.zjs.internal.commands

import com.zephy.zjs.api.commands.DynamicCommands
import com.zephy.zjs.api.commands.RootCommand
import com.zephy.zjs.api.message.ChatLib
import com.zephy.zjs.engine.printTraceToConsole
import com.zephy.zjs.internal.ClientCommandSource
import com.zephy.zjs.internal.engine.JSLoader
import com.zephy.zjs.internal.engine.JSStackTraces
import com.zephy.zjs.internal.mixins.commands.CommandContextAccessor
import com.zephy.zjs.internal.utils.asMixin
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.builder.ArgumentBuilder
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.mojang.brigadier.suggestion.Suggestions
import com.mojang.brigadier.tree.CommandNode
import com.mojang.brigadier.tree.LiteralCommandNode
import org.mozilla.javascript.Function
import org.mozilla.javascript.NativeObject
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.WrappedException
import java.util.concurrent.CompletableFuture

//#if MC<26.4
//$$import net.minecraft.commands.SharedSuggestionProvider as SuggestionContext
//#else
import net.minecraft.commands.suggestions.SuggestionContext
//#endif

object DynamicCommand {
    sealed class Node(val parent: Node?) {
        var method: Function? = null
        var suggestionProvider: Function? = null
        var hasRedirect = false
        val children = mutableListOf<Node>()
        var builder: ArgumentBuilder<SuggestionContext, *>? = null

        open class Literal(parent: Node?, val name: String) : Node(parent)

        class Root(name: String) : Literal(null, name), RootCommand {
            var commandNode: LiteralCommandNode<SuggestionContext>? = null

            val registeredAt: String? = JSStackTraces.currentLocation()

            override fun register() {
                DynamicCommands.register(CommandImpl(this))
            }
        }

        class Argument(parent: Node?, val name: String, val type: ArgumentType<*>) : Node(parent)

        class Redirect(parent: Node?, val target: Root) : Node(parent)

        class RedirectToCommandNode(parent: Node?, val target: CommandNode<SuggestionContext>) : Node(parent)

        private fun errorContext(): String {
            val root = generateSequence(this) { it.parent }.last()
            val name = (root as? Literal)?.name ?: "?"
            val where = (root as? Root)?.registeredAt?.let { " (registered at $it)" } ?: ""
            return "command /$name$where"
        }

        fun initialize(dispatcher: CommandDispatcher<SuggestionContext>) {
            if (this is Redirect) {
                check(method == null)
                check(children.isEmpty())
                target.initialize(dispatcher)

                parent!!.builder!!.redirect(target.commandNode) {
                    for ((name, arg) in it.asMixin<CommandContextAccessor>().arguments)
                        it.source.asMixin<ClientCommandSource>().setContextValue(name, arg.result)
                    it.source
                }

                return
            }

            if (this is RedirectToCommandNode) {
                check(method == null)
                check(children.isEmpty())

                parent!!.builder!!.redirect(target) {
                    for ((name, arg) in it.asMixin<CommandContextAccessor>().arguments)
                        it.source.asMixin<ClientCommandSource>().setContextValue(name, arg.result)
                    it.source
                }

                return
            }

            builder = when (this) {
                is Literal -> literal(name)
                is Argument -> argument(name, type)
            }

            if (this is Argument && suggestionProvider != null) {
                @Suppress("UNCHECKED_CAST")
                (builder as RequiredArgumentBuilder<SuggestionContext, *>).suggests { ctx, suggestionsBuilder ->
                    try {
                        JSLoader.invoke(suggestionProvider!!, arrayOf(ctx, suggestionsBuilder)) as CompletableFuture<Suggestions>
                    } catch (e: Throwable) {
                        e.printTraceToConsole("suggestions for " + errorContext())
                        suggestionsBuilder.buildFuture()
                    }
                }
            }

            // The call to .then() below builds a node which check the command, so we
            // need to call .execute() and child..initialize() before then if necessary
            if (method != null) {
                builder!!.executes { ctx ->
                    val obj = NativeObject()

                    for ((key, value) in ctx.source.asMixin<ClientCommandSource>().contextValues) {
                        ScriptableObject.putProperty(obj, key, value)
                    }
                    for ((key, arg) in ctx.asMixin<CommandContextAccessor>().arguments) {
                        ScriptableObject.putProperty(obj, key, arg.result)
                    }

                    ctx.source.asMixin<ClientCommandSource>().contextValues.clear()

                    try {
                        JSLoader.invoke(method!!, arrayOf(obj))
                        1
                    } catch (e: Throwable) {
                        val unwrapped = (e as? WrappedException)?.wrappedException ?: e
                        if (unwrapped is CommandSyntaxException) throw unwrapped

                        e.printTraceToConsole(errorContext())
                        ChatLib.chat("&cAn error occurred while running this command. See the ZJS console for details.")
                        0
                    }
                }
            }

            for (child in children) {
                child.initialize(dispatcher)
            }

            parent?.builder?.then(builder)
        }
    }

    class CommandImpl(private val node: Node.Root) : Command {
        override val overrideExisting = true
        override val name = node.name

        override fun registerImpl(dispatcher: CommandDispatcher<SuggestionContext>) {
            node.initialize(dispatcher)
            val builder = node.builder!! as LiteralArgumentBuilder<SuggestionContext>
            node.commandNode = dispatcher.register(builder)
        }
    }
}
