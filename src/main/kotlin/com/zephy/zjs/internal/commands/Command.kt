package com.zephy.zjs.internal.commands

import com.zephy.zjs.internal.mixins.commands.CommandNodeAccessor
import com.zephy.zjs.internal.utils.asMixin
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder

//#if MC<26.4
//$$import net.minecraft.commands.SharedSuggestionProvider as SuggestionContext
//#else
import net.minecraft.commands.suggestions.SuggestionContext
//#endif

interface Command {
    val overrideExisting: Boolean
    val name: String

    fun registerImpl(dispatcher: CommandDispatcher<SuggestionContext>)

    fun unregisterImpl(dispatcher: CommandDispatcher<SuggestionContext>) {
        dispatcher.root.asMixin<CommandNodeAccessor>().apply {
            childNodes.remove(name)
            literals.remove(name)
        }
    }
}

fun literal(name: String) = LiteralArgumentBuilder.literal<SuggestionContext>(name)

fun <T> argument(name: String, argument: ArgumentType<T>) = RequiredArgumentBuilder.argument<SuggestionContext, T>(name, argument)
