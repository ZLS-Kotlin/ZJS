package com.zephy.zjs.api.triggers

import com.zephy.zjs.api.client.Client

class StepTrigger(method: Any) : Trigger(method, TriggerType.STEP) {
    private var fps: Long = 60L
    private var delay: Long = -1
    private var systemTime: Long = Client.getSystemTime()
    private var elapsed: Long = 0L

    /**
     * Sets the frames per second that the trigger activates.
     * This has a maximum one step per second.
     * @param fps the frames per second to set
     * @return the trigger for method chaining
     */
    fun setFps(fps: Long) = apply {
        this.fps = fps.coerceIn(1L, 1000L)
        systemTime = Client.getSystemTime()
    }

    /**
     * Sets the delay in seconds between the trigger activation.
     * This has a minimum of one step every second. This will override [setFps].
     * @param delay The delay in seconds
     * @return the trigger for method chaining
     */
    fun setDelay(delay: Long) = apply {
        this.delay = if (delay < 1) 1L else delay
        systemTime = Client.getSystemTime()
    }

    override fun register(): Trigger {
        systemTime = Client.getSystemTime()
        return super.register()
    }

    override fun trigger(args: Array<out Any?>) {
        val interval = if (delay < 0) 1000 / fps else delay * 1000
        val now = Client.getSystemTime()

        if (now - systemTime > interval * 10) {
            systemTime = now - interval
        }

        while (now >= systemTime + interval) {
            systemTime += interval
            callMethod(arrayOf(++elapsed))
        }

        val finished = Client.getSystemTime()
        if (finished - now >= interval) {
            systemTime = finished
        }
    }
}
