package com.zephy.zjs.internal.console

import kotlinx.serialization.json.Json
import java.awt.Color
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.PrintWriter
import java.io.StringWriter
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import kotlin.system.exitProcess

/**
 * Runs in a separate process and is responsible for rendering the CT consoles.
 *
 * Note that this should not reference any MC classes or CT classes outside of
 * this package.
 *
 * @see Console
 */
class ConsoleClientProcess(private val port: Int) {
    private var frame: ConsoleFrame? = null
    private val pendingEvalFutures = ConcurrentHashMap<Int, CompletableFuture<String>>()
    private var nextEvalId = 0
    @Volatile
    private var socketOut: PrintWriter? = null

    fun start(): Nothing {
        while (true) {
            socketLoop()
            Thread.sleep(500)
        }
    }

    private fun socketLoop() {
        debug("Connecting...")
        try {
            Socket(InetAddress.getLoopbackAddress(), port).use { socket ->
                debug("Connected!")
                socketOut = PrintWriter(socket.outputStream, true, Charsets.UTF_8)
                val socketIn = BufferedReader(InputStreamReader(socket.inputStream, Charsets.UTF_8))

                while (true) {
                    val messageText = socketIn.readLine() ?: break
                    debug("Received message \"${messageText.take(300)}\"\n")
                    when (val message = Json.decodeFromString<H2CMessage>(messageText)) {
                        is InitMessage -> {
                            // The frame won't be null if this message is a result of a reconnection to
                            // the socket (i.e. this is not the first InitMessage we've received)
                            if (frame == null) {
                                frame = ConsoleFrame(
                                    this,
                                    message,
                                    onEval = { text ->
                                        val future = CompletableFuture<String>()
                                        val id = nextEvalId++
                                        pendingEvalFutures[id] = future
                                        socketOut?.println(Json.encodeToString<C2HMessage>(EvalTextMessage(id, text)))
                                        future
                                    },
                                    onReload = {
                                        socketOut?.println(Json.encodeToString<C2HMessage>(ReloadZJSMessage))
                                    },
                                )
                            }
                        }
                        is EvalResultMessage -> {
                            pendingEvalFutures.remove(message.id)?.complete(message.result)
                                ?: error("Unknown eval id ${message.id}")
                        }
                        OpenMessage -> {
                            frame?.showConsole() ?: error("Received OpenMessage before InitMessage")
                        }
                        TerminateMessage -> {
                            debug("Terminate requested, closing console process...")
                            exitProcess(0)
                        }
                        ClearConsoleMessage -> {
                            frame?.clearConsole() ?: error("Received ClearConsoleMessage before InitMessage")
                        }
                        is PrintMessage -> {
                            frame?.println(message.text, message.logType, message.end, message.color?.let(::Color))
                                ?: error("Received PrintMessage before InitMessage")
                        }
                        is PrintErrorMessage -> {
                            frame?.printError(message.error)
                                ?: error("Received PrintStackTraceMessage before InitMessage")
                        }
                    }
                }
                debug("Socket closed\n")
            }
        } catch (e: Throwable) {
            reportException(e)
        }
    }

    internal fun reportException(e: Throwable) {
        if (ENABLE_DEBUG) {
            val sw = StringWriter()
            e.printStackTrace(PrintWriter(sw))
            debugOutput.appendText(sw.toString())
        }
    }

    // Since this is a separate process, the easiest way to print debug output is to just
    // write it to a file. Use the port number in the name to ensure its unique.
    private val debugOutput by lazy { File("./console_output_$port.txt").also { it.writeText("") } }
    private fun debug(message: String) {
        if (ENABLE_DEBUG) {
            debugOutput.appendText(message)
        }
    }

    companion object {
        private const val ENABLE_DEBUG = false

        @JvmStatic
        fun main(args: Array<String>) {
            val port = args.getOrNull(0)?.toIntOrNull() ?: error("Expected port as first argument")
            val hostPid = args.getOrNull(1)?.toLongOrNull() ?: error("Expected host PID as second argument")
            val host = ProcessHandle.of(hostPid).orElse(null) ?: exitProcess(0)
            host.onExit().thenRun { exitProcess(0) }
            ConsoleClientProcess(port).start()
        }
    }
}
