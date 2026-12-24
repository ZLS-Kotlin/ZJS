package com.zephy.zjs

import com.zephy.zjs.api.client.Client
import com.zephy.zjs.api.client.KeyBind
import com.zephy.zjs.api.client.ZSound
import com.zephy.zjs.api.commands.DynamicCommands
import com.zephy.zjs.api.message.ChatLib
import com.zephy.zjs.api.triggers.TriggerType
import com.zephy.zjs.api.world.World
import com.zephy.zjs.engine.Console
import com.zephy.zjs.engine.Register
import com.zephy.zjs.engine.printTraceToConsole
import com.zephy.zjs.internal.commands.StaticCommand
import com.zephy.zjs.internal.engine.module.ModuleManager
import com.zephy.zjs.internal.engine.module.ModuleReloader
import com.zephy.zjs.internal.utils.Initializer
import kotlinx.serialization.json.Json
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents
import net.fabricmc.api.ClientModInitializer
import org.mozilla.javascript.Context
import org.mozilla.javascript.NativeObject
import org.mozilla.javascript.ScriptRuntime
import org.zephy.zcore.TextComponent
import org.zephy.zrenderlib.Image
import org.zephy.zrenderlib.ZRenderLib
import java.io.File
import java.net.URI
import java.net.URLConnection
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class ZJS : ClientModInitializer {
    override fun onInitializeClient() {
        Client.referenceSystemTime = System.nanoTime()
        Initializer.initializers.forEach(Initializer::init)
        registerTextComponentBridges()

        ClientLifecycleEvents.CLIENT_STOPPING.register { onGameStopping() }
        Runtime.getRuntime().addShutdownHook(Thread(::onGameStopping, "$MOD_NAME Shutdown"))
    }

    private fun onGameStopping() {
        if (!stopped.compareAndSet(false, true)) return
        try {
            TriggerType.GAME_UNLOAD.triggerAll()
        } finally {
            Console.close()
        }
    }

    private fun registerTextComponentBridges() {
        TextComponent.scriptBridge = object : TextComponent.ScriptBridge {
            override fun newObject(values: Map<String, Any?>): Any {
                val cx = Context.getContext()
                return cx.newObject(cx.topCallScope).also { fill(it, values) }
            }

            override fun areEqual(a: Any?, b: Any?): Boolean = ScriptRuntime.eq(a, b)

            private fun fill(target: NativeObject, values: Map<*, *>) {
                for ((key, value) in values) {
                    val converted = if (value is Map<*, *>) NativeObject().also { fill(it, value) } else value
                    target.put(key.toString(), target, converted)
                }
            }
        }
        TextComponent.chatBridge = object : TextComponent.ChatBridge {
            override fun sendWithId(message: TextComponent) = ChatLib.sendMessageWithId(message)
            override fun edit(message: TextComponent, newText: TextComponent) = ChatLib.editChat(message, newText)
            override fun delete(message: TextComponent) = ChatLib.deleteChat(message)
        }
    }

    companion object {
        const val MOD_ID = "zjs"
        const val MOD_NAME = "ZJS"
        const val COMMAND_PREFIX = MOD_ID
        const val MOD_VERSION = "1.0.5"
        const val USER_AGENT = "Mozilla/5.0 (${MOD_NAME})"

        const val CONFIG_FOLDER_PATH = "./config"
        const val MOD_FOLDER_PATH = "${CONFIG_FOLDER_PATH}/${MOD_NAME}"
        const val MODULES_FOLDER_PATH = "${MOD_FOLDER_PATH}/modules"
        const val ASSETS_FOLDER_PATH = "${MOD_FOLDER_PATH}/assets"
        val CONFIG_FOLDER = File(CONFIG_FOLDER_PATH)
        val MOD_FOLDER = File(MOD_FOLDER_PATH)
        val MODULES_FOLDER = File(MODULES_FOLDER_PATH).apply {
            mkdirs()
        }
        val ASSETS_FOLDER = File(ASSETS_FOLDER_PATH).apply {
            mkdirs()
        }

        @JvmStatic
        var isLoaded = true
            private set

        internal val sounds = mutableListOf<ZSound>()

        private val stopped = AtomicBoolean(false)
        private val reloading = AtomicBoolean(false)

        internal val json = Json {
            useAlternativeNames = true
            ignoreUnknownKeys = true
        }

        @JvmOverloads
        internal fun makeWebRequest(url: String, userAgent: String? = USER_AGENT): URLConnection =
            URI(url).toURL().openConnection().apply {
                setRequestProperty("User-Agent", userAgent)
                connectTimeout = 3000
                readTimeout = 3000
            }

        @JvmStatic
        fun unloadModules(asCommand: Boolean = true) {
            if (asCommand && reloading.get()) {
                ChatLib.chat("&c${MOD_NAME} is already reloading!")
                return
            }

            TriggerType.WORLD_UNLOAD.triggerAll()
            TriggerType.GAME_UNLOAD.triggerAll()

            isLoaded = false

            ModuleManager.teardown()
            KeyBind.clearKeyBinds()
            Register.clearCustomTriggers()
            StaticCommand.unregisterAll()
            DynamicCommands.unregisterAll()

            Console.clear()

            val oldImages = ZRenderLib.getImages().toList()
            val oldSounds = sounds.toList()
            ZRenderLib.clearImages()
            sounds.clear()
            Client.scheduleTask {
                oldImages.forEach(Image::destroy)
                oldSounds.forEach(ZSound::destroy)
            }

            if (asCommand) {
                ChatLib.chat("&7Unloaded ${MOD_NAME}")
            }
        }

        @JvmStatic
        fun reloadModules(asCommand: Boolean = true) {
            runReload(asCommand, unload = {
                Client.getMinecraft().options.save()
                unloadModules(asCommand = false)

                if (asCommand) {
                    ChatLib.chat("&cReloading ${MOD_NAME}...")
                }
            }, load = {
                ModuleManager.setup()
                Client.synchronizedTask { Client.getMinecraft().options.load() }

                // Need to set isLoaded to true before running modules, otherwise custom triggers
                // activated at the top level will not work
                isLoaded = true

                ModuleManager.entryPass()

                if (asCommand) {
                    ChatLib.chat("&aDone reloading!")
                }

                TriggerType.GAME_LOAD.triggerAll()
                if (World.isLoaded()) {
                    TriggerType.WORLD_LOAD.triggerAll()
                }
            })
        }

        @JvmStatic
        @JvmOverloads
        fun reloadModule(name: String, asCommand: Boolean = true) = ModuleReloader.reload(name, asCommand)

        internal fun runReload(asCommand: Boolean, unload: () -> Unit, load: () -> Unit) {
            if (!reloading.compareAndSet(false, true)) {
                if (asCommand) {
                    ChatLib.chat("&c${MOD_NAME} is already reloading!")
                }
                return
            }

            try {
                unload()
            } catch (e: Throwable) {
                reloading.set(false)
                throw e
            }

            thread(isDaemon = true, name = "$MOD_NAME Module Reload") {
                try {
                    load()
                } catch (e: Throwable) {
                    e.printTraceToConsole()
                    if (asCommand) {
                        ChatLib.chat("&cReloading failed.")
                    }
                } finally {
                    reloading.set(false)
                }
            }
        }
    }
}
