package com.zephy.zjs.internal.engine

import org.mozilla.javascript.Context
import org.mozilla.javascript.ScriptRuntime
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject

object JSValues {
    @JvmStatic
    fun toJS(value: Any?): Any? = JSLoader.wrapInContext { cx -> convert(cx, scope(cx), value) }

    private var fallbackScope: Scriptable? = null

    private fun scope(cx: Context): Scriptable =
        if (ScriptRuntime.hasTopCall(cx)) {
            ScriptRuntime.getTopCallScope(cx)
        } else {
            fallbackScope ?: cx.initSafeStandardObjects().also { fallbackScope = it }
        }

    private fun convert(cx: Context, scope: Scriptable, value: Any?): Any? = when (value) {
        is Map<*, *> -> cx.newObject(scope).also { obj ->
            for ((k, v) in value) {
                if (k != null) ScriptableObject.putProperty(obj, k.toString(), convert(cx, scope, v))
            }
        }
        is List<*> -> cx.newArray(scope, Array(value.size) { convert(cx, scope, value[it]) })
        is IntArray -> cx.newArray(scope, Array<Any?>(value.size) { value[it].toDouble() })
        is LongArray -> cx.newArray(scope, Array<Any?>(value.size) { value[it].toDouble() })
        is Number -> value.toDouble()
        else -> value
    }
}
