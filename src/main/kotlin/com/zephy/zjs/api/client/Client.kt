package com.zephy.zjs.api.client

import com.zephy.zjs.api.inventory.ZSlot
import org.zephy.zcore.TextComponent
import org.zephy.zcore.ZCore
import com.zephy.zjs.engine.printTraceToConsole
import com.zephy.zjs.internal.engine.JSStackTraces
import com.zephy.zjs.api.world.World
import com.zephy.zjs.internal.mixins.ChatScreenAccessor
import com.zephy.zjs.internal.mixins.AbstractContainerScreenAccessor
import com.zephy.zjs.internal.mixins.KeyMappingAccessor
import com.zephy.zjs.internal.utils.asMixin
import com.mojang.realmsclient.RealmsMainScreen
import com.zephy.zjs.ZJS
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.ChatComponent
import net.minecraft.client.gui.components.PlayerTabOverlay
import net.minecraft.client.gui.screens.ChatScreen
import net.minecraft.client.gui.screens.ConnectScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen
import net.minecraft.client.multiplayer.ClientPacketListener
import net.minecraft.client.multiplayer.ServerData
import net.minecraft.client.multiplayer.resolver.ServerAddress
import kotlin.math.max
import kotlin.math.roundToInt
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.Packet
import org.zephy.zkeys.ZKeys

//#if MC>=26.4
import net.minecraft.network.QueryProperties
//#endif

object Client {
    internal var referenceSystemTime: Long = 0

    @JvmField
    val currentGui = CurrentGuiWrapper()

    @JvmField
    val camera = CameraWrapper()

    @JvmField
    val settings = Settings

    /**
     * Gets Minecraft's Minecraft object
     *
     * @return The Minecraft object
     */
    @JvmStatic
    fun getMinecraft(): Minecraft = ZCore.getMinecraft()

    /**
     * Gets Minecraft's NetHandlerPlayClient object
     *
     * @return The NetHandlerPlayClient object
     */
    @JvmStatic
    fun getConnection(): ClientPacketListener? = getMinecraft().connection

    @JvmStatic
    fun isSingleplayer(): Boolean = getMinecraft().singleplayerServer != null

    /**
     * Schedule's a task to run on Minecraft's main thread in [delay] ticks.
     * Defaults to the next tick.
     * @param delay The delay in ticks
     * @param callback The task to run on the main thread
     */
    @JvmStatic
    @JvmOverloads
    fun scheduleTask(delay: Int = 0, callback: () -> Unit) {
        val scheduledAt = JSStackTraces.currentLocation()
        ZCore.scheduleTask(delay) {
            try {
                callback()
            } catch (e: Throwable) {
                e.printTraceToConsole("Client.scheduleTask callback" + (scheduledAt?.let { " (scheduled at $it)" } ?: ""))
            }
        }
    }

    fun <T> synchronizedTask(task: () -> T): T = ZCore.synchronizedTask(task)

    /**
     * Quits the client back to the main menu.
     * This acts just like clicking the "Disconnect" or "Save and quit to title" button.
     */
    @JvmStatic
    fun disconnect() {
        scheduleTask {
            World.toMC()?.disconnect(Component.empty())
            currentGui.set(
                when {
                    getMinecraft().isLocalServer -> TitleScreen()
                    getMinecraft().currentServer?.isRealm == true -> RealmsMainScreen(TitleScreen())
                    else -> JoinMultiplayerScreen(TitleScreen())
                },
            )
        }
    }

    /**
     * Connects to the server with the given ip.
     * @param ip The ip to connect to
     */
    @JvmStatic
    @JvmOverloads
    fun connect(ip: String, port: Int = 25565) {
        scheduleTask {
            ConnectScreen.startConnecting(
                JoinMultiplayerScreen(TitleScreen()),
                getMinecraft(),
                //#if MC<26.4
                //$$ServerAddress(ip, port),
                //#else
                ServerAddress(ip, port, QueryProperties.EMPTY),
                //#endif
                ServerData("Server", ip, ServerData.Type.OTHER),
                false,
                null,
            )
        }
    }

    /**
     * Gets the Minecraft ChatHud object for the chat gui
     *
     * @return The GuiNewChat object for the chat gui
     */
    @JvmStatic
    //#if MC<26.2
    //$$fun getChatGui(): ChatComponent = getMinecraft().gui.chat
    //#else
    fun getChatGui(): ChatComponent = getMinecraft().gui.hud.chat
    //#endif

    @JvmStatic
    fun isInChat(): Boolean = currentGui.get() is ChatScreen

    @JvmStatic
    //#if MC<26.2
    //$$fun getTabGui(): PlayerTabOverlay = getMinecraft().gui.tabList
    //#else
    fun getTabGui(): PlayerTabOverlay = getMinecraft().gui.hud.tabList
    //#endif

    @JvmStatic
    fun isInTab(): Boolean = getMinecraft().options.keyPlayerList.isDown

    /**
     * Gets whether the Minecraft window is active
     * and in the foreground of the user's screen.
     *
     * @return true if the game is active, false otherwise
     */
    @JvmStatic
    fun isTabbedIn(): Boolean = getMinecraft().isWindowActive

    @JvmStatic
    fun isControlDown(): Boolean = ZKeys.isCtrlDown()

    @JvmStatic
    fun isShiftDown(): Boolean = ZKeys.isShiftDown()

    @JvmStatic
    fun isAltDown(): Boolean = ZKeys.isAltDown()

    @JvmStatic
    fun getFPS(): Int = getMinecraft().fps

    @JvmStatic
    fun getPartialTicks(): Float = getMinecraft().deltaTracker.getGameTimeDeltaPartialTick(true)

    @JvmStatic
    fun stop() = getMinecraft().stop()

    @JvmStatic
    fun joinServerSession(serverId: String) {
        val user = getMinecraft().user
        getMinecraft().services().sessionService().joinServer(user.profileId, user.accessToken, serverId)
    }

    @JvmStatic
    fun getVersion(): String = getMinecraft().launchedVersion

    @JvmStatic
    fun getMaxMemory(): Long = Runtime.getRuntime().maxMemory()

    @JvmStatic
    fun getTotalMemory(): Long = Runtime.getRuntime().totalMemory()

    @JvmStatic
    fun getFreeMemory(): Long = Runtime.getRuntime().freeMemory()

    @JvmStatic
    fun getMemoryUsage(): Int = ((getTotalMemory() - getFreeMemory()) * 100 / getMaxMemory().toFloat()).roundToInt()

    @JvmStatic
    fun getSystemTime(): Long = (System.nanoTime() - referenceSystemTime) / 1_000_000

    @JvmStatic
    fun getTime(): Long = ZCore.getTime()

    @JvmStatic
    //#if MC<26.4
    //$$fun getMouseX() = getMinecraft().mouseHandler.xpos() * getMinecraft().window.guiScaledWidth / max(1, getMinecraft().window.guiScaledWidth)
    //#else
    fun getMouseX() = getMinecraft().mouseHandler.getScaledXPos(getMinecraft().window)
    //#endif

    @JvmStatic
    //#if MC<26.4
    //$$fun getMouseY() = getMinecraft().mouseHandler.ypos() * getMinecraft().window.guiScaledHeight / max(1, getMinecraft().window.guiScaledHeight)
    //#else
    fun getMouseY() = getMinecraft().mouseHandler.getScaledYPos(getMinecraft().window)
    //#endif

    @JvmStatic
    fun isInGui(): Boolean = currentGui.get() != null

    /**
     * Gets the chat message currently typed into the chat gui.
     *
     * @return A blank string if the gui isn't open, otherwise, the message
     */
    @JvmStatic
    fun getCurrentChatMessage(): String {
        return if (isInChat()) {
            val chatGui = currentGui.get() as ChatScreen
            chatGui.asMixin<ChatScreenAccessor>().input.value
        } else {
            ""
        }
    }

    /**
     * Sets the current chat message, if the chat gui is not open, one will be opened.
     *
     * @param message the message to put in the chat text box.
     */
    @JvmStatic
    fun setCurrentChatMessage(message: String) {
        if (isInChat()) {
            val chatGui = currentGui.get() as ChatScreen
            chatGui.asMixin<ChatScreenAccessor>().input.value = message
        } else {
            currentGui.set(ChatScreen(message, false))
        }
    }

    @JvmStatic
    fun getSentMessages(): List<String> = getChatGui().recentChat

    @JvmStatic
    fun sendPacket(packet: Packet<*>) {
        getConnection()?.connection?.send(packet)
    }

    /**
     * Display a title.
     *
     * @param title title text
     * @param subtitle subtitle text
     * @param fadeIn time to fade in
     * @param time time to stay on screen
     * @param fadeOut time to fade out
     */
    @JvmStatic
    fun showTitle(title: String?, subtitle: String?, fadeIn: Int, time: Int, fadeOut: Int) {
        //#if MC<26.2
        //$$getMinecraft().gui
        //#else
        getMinecraft().gui.hud
        //#endif
            .apply {
                setTimes(fadeIn, time, fadeOut)
                if (title != null) {
                    setTitle(TextComponent(title))
                }
                if (subtitle != null) {
                    setSubtitle(TextComponent(subtitle))
                }
            }
    }

    /**
     * Copies a string to the clipboard
     *
     * @param text The text to copy
     */
    @JvmStatic
    @JvmOverloads
    fun copy(text: String = "") {
        getMinecraft().keyboardHandler.clipboard = text
    }

    /**
     * Get the string currently on the clipboard
     */
    @JvmStatic
    fun paste(): String = getMinecraft().keyboardHandler.clipboard

    /**
     * Get the [KeyBinding] from an already existing Minecraft KeyBinding, otherwise, returns null.
     *
     * @param keyCode the keycode to search for, see Keyboard below. Ex. Keyboard.KEY_A
     * @return the [KeyBinding] from a Minecraft KeyBinding, or null if one doesn't exist
     * @see [org.lwjgl.input.Keyboard](http://legacy.lwjgl.org/javadoc/org/lwjgl/input/Keyboard.html)
     */
    @JvmStatic
    fun getKeyBindFromKey(keyCode: Int): KeyBind? {
        return KeyBind.getKeyBinds().find {
            it.getKeyCode() == keyCode
        } ?: getMinecraft()
            .options
            .keyMappings
            .find {
                asMixin<KeyMappingAccessor>().key.value == keyCode
            }?.let(::KeyBind)
    }

    /**
     * Get the [KeyBinding] from an already existing Minecraft KeyBinding, else, return a new one.
     *
     * @param keyCode the keycode which the keybind will respond to, see Keyboard below. Ex. Keyboard.KEY_A
     * @param description the description of the keybind
     * @param category the keybind category the keybind will be in
     * @return the [KeyBinding] from a Minecraft KeyBinding, or a new one if one doesn't exist
     * @see [org.lwjgl.input.Keyboard](http://legacy.lwjgl.org/javadoc/org/lwjgl/input/Keyboard.html)
     */
    @JvmStatic
    @JvmOverloads
    fun getKeyBindFromKey(keyCode: Int, description: String, category: String = ZJS.MOD_NAME): KeyBind {
        return getKeyBindFromKey(keyCode) ?: KeyBind(description, keyCode, category)
    }

    /**
     * Get the [KeyBinding] from an already existing
     * Minecraft KeyBinding, otherwise, returns null.
     *
     * @param description the description of the keybind
     * @return the [KeyBinding], or null if one doesn't exist
     */
    @JvmStatic
    fun getKeyBindFromDescription(description: String): KeyBind? {
        return KeyBind.getKeyBinds()
            .find { it.getDescription() == description }
            ?: getMinecraft().options.keyMappings
                .find { it.saveString() == description }
                ?.let(::KeyBind)
    }

    class CurrentGuiWrapper {
        /**
         * Gets the Java class name of the currently open gui, for example, "GuiChest"
         *
         * @return the class name of the current gui
         */
        fun getClassName(): String = get()?.javaClass?.simpleName ?: "null"

        /**
         * Gets the Minecraft gui class that is currently open
         *
         * @return the Minecraft gui
         */
        //#if MC<26.2
        //$$fun get(): Screen? = getMinecraft().screen
        //#else
        fun get(): Screen? = getMinecraft().gui.screen()
        //#endif

        fun set(screen: Screen?) {
            scheduleTask {
                //#if MC<26.2
                //$$getMinecraft().setScreen(screen)
                //#else
                getMinecraft().gui.setScreen(screen)
                //#endif
            }
        }

        /**
         * Gets the slot under the mouse in the current gui, if one exists.
         *
         * @return the [ZSlot] under the mouse
         */
        fun getSlotUnderMouse(): ZSlot? {
            val screen: Screen? = get()
            return if (screen is AbstractContainerScreen<*>) {
                //#if MC<26.4
                //$$screen.asMixin<AbstractContainerScreenAccessor>().invokeGetHoveredSlot(getMouseX(), getMouseY())?.let(::ZSlot)
                //#else
                screen.asMixin<AbstractContainerScreenAccessor>().invokeGetHoveredSlot()?.slot()?.let(::ZSlot)
                //#endif
            } else {
                null
            }
        }

        /**
         * Closes the currently open gui
         */
        fun close() {
            scheduleTask { ZPlayer.toMC()?.clientSideCloseContainer() }
        }
    }

    class CameraWrapper {
        //#if MC<26.2
        //$$fun getX(): Double = getMinecraft().gameRenderer.mainCamera.position().x
        //$$fun getY(): Double = getMinecraft().gameRenderer.mainCamera.position().y
        //$$fun getZ(): Double = getMinecraft().gameRenderer.mainCamera.position().z
        //#else
        fun getX(): Double = getMinecraft().gameRenderer.mainCamera().position().x
        fun getY(): Double = getMinecraft().gameRenderer.mainCamera().position().y
        fun getZ(): Double = getMinecraft().gameRenderer.mainCamera().position().z
        //#endif
    }
}
