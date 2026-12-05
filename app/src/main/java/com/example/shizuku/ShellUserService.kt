package com.example.shizuku

import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Shizuku UserService shell runner. Shell processes execute with the UID supplied by Shizuku.
 * Output is sent in small Binder callbacks so long output does not overflow a Bundle transaction.
 */
class ShellUserService : IShellUserService.Stub() {

    private val processes = ConcurrentHashMap<String, Process>()

    override fun destroy() {
        processes.values.forEach { runCatching { it.destroy() } }
        processes.clear()
        exitProcess(0)
    }

    override fun executeShell(
        requestId: String,
        payload: String,
        isScriptFile: Boolean,
        callback: IShellOutputCallback
    ) {
        if (requestId.isBlank()) {
            runCatching { callback.onComplete(requestId, -1, "ID eksekusi tidak valid.") }
            return
        }

        thread(name = "shizuku-shell-$requestId", isDaemon = true) {
            runCommand(requestId, payload, isScriptFile, callback)
        }
    }

    override fun cancelShell(requestId: String) {
        runCatching { processes[requestId]?.destroy() }
    }

    private fun runCommand(
        requestId: String,
        payload: String,
        isScriptFile: Boolean,
        callback: IShellOutputCallback
    ) {
        var process: Process? = null
        var registered = false
        try {
            process = if (isScriptFile) {
                ProcessBuilder("sh", "-s").start()
            } else {
                ProcessBuilder("sh", "-c", payload).start()
            }

            val activeProcess = process
            if (processes.putIfAbsent(requestId, activeProcess) != null) {
                activeProcess.destroy()
                callback.onComplete(requestId, -1, "ID eksekusi sudah digunakan.")
                return
            }
            registered = true
            val stdoutReader = startOutputReader(requestId, activeProcess.inputStream, false, callback, activeProcess)
            val stderrReader = startOutputReader(requestId, activeProcess.errorStream, true, callback, activeProcess)
            val stdinWriter = if (isScriptFile) {
                thread(name = "shizuku-stdin-$requestId", isDaemon = true) {
                    try {
                        val normalized = payload.replace("\r\n", "\n").replace('\r', '\n')
                        activeProcess.outputStream.bufferedWriter(StandardCharsets.UTF_8).use { writer ->
                            writer.write(normalized)
                            if (!normalized.endsWith("\n")) writer.newLine()
                        }
                    } catch (_: Exception) {
                        // The process may exit before consuming all input; its exit code is authoritative.
                    }
                }
            } else {
                runCatching { activeProcess.outputStream.close() }
                null
            }

            val exitCode = activeProcess.waitFor()
            stdinWriter?.join(2_000L)
            stdoutReader.join(2_000L)
            stderrReader.join(2_000L)
            callback.onComplete(requestId, exitCode, null)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            process?.let { runCatching { it.destroy() } }
            runCatching { callback.onComplete(requestId, 130, "Eksekusi shell dihentikan.") }
        } catch (e: Exception) {
            process?.let { runCatching { it.destroy() } }
            runCatching {
                callback.onComplete(
                    requestId,
                    -1,
                    e.message ?: "Gagal mengeksekusi perintah melalui Shizuku."
                )
            }
        } finally {
            if (registered) processes.remove(requestId, process)
        }
    }

    private fun startOutputReader(
        requestId: String,
        stream: InputStream,
        isStderr: Boolean,
        callback: IShellOutputCallback,
        process: Process
    ): Thread = thread(
        name = if (isStderr) "shizuku-stderr-$requestId" else "shizuku-stdout-$requestId",
        isDaemon = true
    ) {
        try {
            InputStreamReader(stream, StandardCharsets.UTF_8).use { reader ->
                val buffer = CharArray(2_048)
                val pending = StringBuilder()
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    if (count == 0) continue
                    for (index in 0 until count) {
                        val char = buffer[index]
                        pending.append(char)
                        if (char == '\n' || pending.length >= 4_096) {
                            callback.onOutput(requestId, isStderr, pending.toString())
                            pending.setLength(0)
                        }
                    }
                }
                if (pending.isNotEmpty()) {
                    callback.onOutput(requestId, isStderr, pending.toString())
                }
            }
        } catch (_: Exception) {
            // Cancellation closes the process streams; no further output is expected.
            runCatching { process.destroy() }
        }
    }
}
