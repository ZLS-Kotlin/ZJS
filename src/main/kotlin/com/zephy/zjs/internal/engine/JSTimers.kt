package com.zephy.zjs.internal.engine

import com.zephy.zjs.api.client.Client
import com.zephy.zjs.internal.engine.module.ModuleOwnership
import org.mozilla.javascript.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object JSTimers {
    private val scheduler = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "ZJS Timers").apply { isDaemon = true }
    }

    @JvmStatic
    fun setTimeout(function: Callable, delay: Double) {
        val owner = ModuleOwnership.ownerFor(function)
        scheduler.schedule({
            Client.scheduleTask {
                if (owner?.isLive != false) {
                    ModuleOwnership.runAs(owner) { JSLoader.invoke(function, emptyArray()) }
                }
            }
        }, delay.toLong().coerceAtLeast(0), TimeUnit.MILLISECONDS)
    }
}
