package com.zephy.zjs.internal.console

import com.zephy.zjs.ZJS
import com.zephy.zjs.api.client.Client
import com.zephy.zjs.engine.LogType
import com.zephy.zjs.internal.engine.ZEvents
import com.zephy.zjs.internal.engine.JSLoader
import com.zephy.zjs.internal.utils.Initializer
import kotlinx.serialization.json.Json
import net.minecraft.client.KeyMapping
import com.mojang.blaze3d.platform.InputConstants
import java.awt.Color
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URLClassLoader
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock
import kotlin.io.path.Path
import net.minecraft.resources.Identifier
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import org.zephy.zkeys.ZKeys

/**
 * Responsible for spawning and managing a separate Java console process (which uses AWT)
 *
 * As this console runs in a completely separate process, we use sockets to communicate
 * back and forth. The remote process is referred to as the "Client", and this process
 * (the main MC process) is referred to as the "Host". The semantics line up with the
 * naming scheme of the messages passed in the socket connection (H2C/C2H).
 *
 * Why a separate process? AWT is unfortunately incompatible with GLFW, which is an issue
 * on newer versions of MC that use LWJGL 3. So much so that [net.minecraft.client.main.Main]
 * sets the AWT headless property to prevent its use on the render thread. Spawning a
 * new process gives us a new main thread without GLFW.
 *
 */
object ConsoleHostProcess : Initializer {
    private const val MAX_PENDING_MESSAGES = 5000

    private val lock = ReentrantLock()
    private val messageAdded = lock.newCondition()
    private var process: Process? = null

    // We will buffer all message that are attempted to be sent until we connect to a
    // client socket. This allows us to handle early events (e.g. errors that happen during
    // dynamic mixin application)
    private val pendingMessages = ArrayDeque<H2CMessage>()

    init {
        thread(isDaemon = true, name = "${ZJS.MOD_NAME} Console Host") { hostMain() }
    }

    override fun init() {
        val keybind = KeyMappingHelper.registerKeyMapping(
            KeyMapping(
                "${ZJS.MOD_ID}.key.binding.console",
                //#if MC<26.3
                //$$InputConstants.Type.KEYSYM,
                //#else
                InputConstants.Type.KEYBOARD,
                //#endif
                ZKeys.getKeyCode("KEY_GRAVE")!!,
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ZJS.MOD_ID, "global")),
            ),
        )

        ZEvents.RENDER_GAME.register {
            if (keybind.consumeClick()) {
                show()
            }
        }
    }

    private fun hostMain() {
        val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())

        // Spawn the Client process. This remote process can be easily debugged in IntelliJ by
        // adding the Remote JVM Debug command line arguments after the class path argument, and
        // then simply placing a breakpoint anywhere in the RemoteConsoleClient class.
        val urlObjects = (Thread.currentThread().contextClassLoader.parent as URLClassLoader).urLs
        val urls = urlObjects
            .filter { it.protocol == "file" }
            .joinToString(File.pathSeparator) {
                File(it.toURI()).absolutePath
            }

        val started = ProcessBuilder()
            .directory(File("."))
            .command(
                Path(System.getProperty("java.home"), "bin", "java").toString(),
                ConsoleClientProcess::class.qualifiedName,
                server.localPort.toString(),
                ProcessHandle.current().pid().toString(),
            )
            .redirectOutput(ProcessBuilder.Redirect.INHERIT)
            .redirectError(ProcessBuilder.Redirect.INHERIT)
            .apply {
                environment()["CLASSPATH"] = urls
            }.start()
        lock.withLock { process = started }

        server.use {
            while (started.isAlive) {
                try {
                    server.accept().use { socket ->
                        val out = PrintWriter(socket.outputStream, true, Charsets.UTF_8)
                        val socketIn = BufferedReader(InputStreamReader(socket.inputStream, Charsets.UTF_8))

                        val initMessage = InitMessage(
                            ZJS.MOD_VERSION,
                            this::class.java.getResourceAsStream("/assets/${ZJS.MOD_ID}/FiraCode-Regular.otf")?.readAllBytes(),
                        )

                        out.println(Json.encodeToString<H2CMessage>(initMessage))

                        val writer = thread(isDaemon = true, name = "${ZJS.MOD_NAME} Console Writer") { writeMessages(out) }
                        try {
                            while (true) {
                                val messageText = socketIn.readLine() ?: break
                                when (val message = Json.decodeFromString<C2HMessage>(messageText)) {
                                    is EvalTextMessage -> {
                                        val result = JSLoader.eval(message.string) ?: continue
                                        trySendMessage(EvalResultMessage(message.id, result))
                                    }
                                    ReloadZJSMessage -> Client.scheduleTask { ZJS.reloadModules() }
                                }
                            }
                        } finally {
                            writer.interrupt()
                            writer.join(1000)
                        }
                    }
                } catch (e: Throwable) {
                    println("${ZJS.MOD_NAME} console connection lost: $e")
                }
            }
        }
    }

    private fun writeMessages(out: PrintWriter) {
        try {
            while (!out.checkError()) {
                val message = lock.withLock {
                    while (pendingMessages.isEmpty()) messageAdded.await()
                    pendingMessages.removeFirst()
                }
                out.println(Json.encodeToString(message))
            }
        } catch (_: InterruptedException) {
        }
    }

    fun clear() = trySendMessage(ClearConsoleMessage)

    fun println(obj: Any, logType: LogType, end: String, customColor: Color?) {
        trySendMessage(PrintMessage(obj.toString(), logType, end, customColor?.rgb))
        print(obj.toString() + end)
    }

    fun printStackTrace(error: Throwable) {
        fun makeError(err: Throwable): PrintErrorMessage.Error = PrintErrorMessage.Error(
            err::class.qualifiedName?.let { "$it: " } + err.message.orEmpty(),
            err.stackTrace.map {
                StackTrace(it.fileName, it.className, it.methodName, it.lineNumber)
            },
            err.cause?.let(::makeError),
        )
        trySendMessage(PrintErrorMessage(makeError(error)))
    }

    fun show() = trySendMessage(OpenMessage)

    fun close() {
        trySendMessage(TerminateMessage)
        val proc = lock.withLock { process } ?: return

        try {
            if (!proc.waitFor(1, TimeUnit.SECONDS)) {
                proc.destroyForcibly()
            }
        } catch (_: InterruptedException) {
            proc.destroyForcibly()
            Thread.currentThread().interrupt()
        }
    }

    private fun trySendMessage(message: H2CMessage) {
        lock.withLock {
            if (pendingMessages.size >= MAX_PENDING_MESSAGES) pendingMessages.removeFirst()
            pendingMessages.addLast(message)
            messageAdded.signal()
        }
    }
}
