package com.zephy.zjs.api.triggers

import com.zephy.zjs.ZJS
import com.zephy.zjs.internal.engine.JSLoader
import com.zephy.zjs.internal.engine.JSStackTraces
import com.zephy.zjs.internal.engine.module.ModuleOwnership
import java.util.concurrent.atomic.AtomicLong

abstract class Trigger protected constructor(
    var method: Any,
    var type: ITriggerType,
) : Comparable<Trigger> {
    private var priority: Priority = Priority.NORMAL
    private val creationIndex = nextCreationIndex.getAndIncrement()

    internal val registeredAt: String? = JSStackTraces.currentLocation()

    private val firstOwner = ModuleOwnership.ownerFor(method)
    internal val owner get() = firstOwner?.latest

    var isRegistered = false
        private set

    init {
        // See note for register method
        @Suppress("LeakingThis")
        register()
    }

    /**
     * Sets a trigger's priority using [Priority].
     * Highest runs first.
     * @param priority the priority of the trigger
     * @return the trigger for method chaining
     */
    fun setPriority(priority: Priority) = apply {
        // Re-register so the position in the ConcurrentSkipListSet gets updated
        unregister()
        this.priority = priority
        register()
    }

    /**
     * Registers a trigger based on its type.
     * This is done automatically with TriggerRegister.
     * @return the trigger for method chaining
     */
    // NOTE: Class initialization cannot be done in this method. It is called in
    //       the init block above, and thus the child class version will not be
    //       run initially
    open fun register() = apply {
        if (!isRegistered) {
            isRegistered = true
            JSLoader.addTrigger(this)
        }
    }

    /**
     * Unregisters a trigger.
     * @return the trigger for method chaining
     */
    open fun unregister() = apply {
        if (isRegistered) {
            isRegistered = false
            JSLoader.removeTrigger(this)
        }
    }

    protected fun callMethod(args: Array<out Any?>) {
        if (ZJS.isLoaded && owner?.isLive != false) {
            JSLoader.trigger(this, method, args)
        }
    }

    internal abstract fun trigger(args: Array<out Any?>)

    internal open fun describeForError(): String = "${type.name.lowercase()} trigger"

    internal fun errorContext(): String =
        describeForError() + (registeredAt?.let { " (registered at $it)" } ?: "")

    override fun compareTo(other: Trigger): Int {
        val ordCmp = priority.compareTo(other.priority)
        return if (ordCmp == 0) {
            creationIndex.compareTo(other.creationIndex)
        } else {
            ordCmp
        }
    }

    enum class Priority {
        // LOWEST IS RAN LAST
        HIGHEST,
        HIGH,
        NORMAL,
        LOW,
        LOWEST,
		;
    }

    private companion object {
        private val nextCreationIndex = AtomicLong()
    }
}
