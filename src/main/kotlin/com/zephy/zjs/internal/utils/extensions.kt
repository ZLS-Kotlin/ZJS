package com.zephy.zjs.internal.utils

import com.zephy.zjs.internal.launch.Descriptor
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.TextColor
import net.minecraft.resources.Identifier
import net.minecraft.util.Mth
import org.mozilla.javascript.NativeObject
import org.mozilla.javascript.Scriptable
import java.net.URLEncoder
import java.nio.charset.Charset
import kotlin.reflect.KClass

import net.minecraft.world.scores.TeamColor

fun String.toIdentifier(): Identifier {
    return Identifier.parse(this)
}

fun String.urlEncode() = URLEncoder.encode(this, Charset.defaultCharset())

// A helper function that makes the intent explicit and reduces parens
inline fun <reified T> Any.asMixin() = this as T

inline fun <reified T> NativeObject?.get(key: String): T? {
    return this?.get(key) as? T
}

fun <T> NativeObject?.getOption(key: String, default: Any): T {
    return (this?.get(key) ?: default) as T
}

// Note: getOrDefault<Number>(...).toInt/Double/Float() should be preferred
//       over getOrDefault<Int/Double/Float>(...), as the exact numeric type
//       of numeric properties depends on Rhino internals
inline fun <reified T> NativeObject?.getOrDefault(key: String, default: T): T {
    return this?.get(key) as? T ?: default
}

fun NativeObject?.getOrNull(key: String): Any? {
    return this?.get(key).takeIf { it != Scriptable.NOT_FOUND }
}

fun Double.toRadians() = this * Mth.DEG_TO_RAD

fun Float.toRadians() = this * Mth.DEG_TO_RAD

fun Double.toDegrees() = this * Mth.RAD_TO_DEG

fun Float.toDegrees() = this * Mth.RAD_TO_DEG

fun KClass<*>.descriptorString(): String = java.descriptorString()

fun KClass<*>.descriptor() = Descriptor.Object(descriptorString())

fun TextColor.toLegacyFormatting(): String =
    this.toChatFormatting().toString()
fun TextColor.toChatFormatting(): ChatFormatting =
    TextColorUtils.toChatFormatting(this) ?: ChatFormatting.WHITE

fun TeamColor.toLegacyFormatting(): String =
    this.toChatFormatting().toString()
fun TeamColor.toChatFormatting(): ChatFormatting =
    TextColorUtils.toChatFormatting(this.textColor()) ?: ChatFormatting.WHITE
