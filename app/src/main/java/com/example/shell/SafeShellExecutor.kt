package com.example.shell

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.ArrayDeque

class SafeShellExecutor(
    private val context: Context,
    private val maxLogLines: Int = 250
) {
    private val _terminalLogs = MutableStateFlow("")
    val terminalLogs: StateFlow<String> = _terminalLogs.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val logBuffer = ArrayDeque<String>(maxLogLines)
    private var uiFlushJob: Job? = null
    private var executionJob: Job? = null

    @Volatile
    private var isDirty = false

    /**
     * Menjalankan skrip shell secara aman dengan proteksi anti-self-kill
     * dan pembatasan buffer UI agar Jetpack Compose tidak Force Close.
     */
    fun executeScriptSafely(
        scriptFile: File,
        scope: CoroutineScope,
        runCommand: (wrappedCommand: String) -> Process,
        onFinished: (exitCode: Int) -> Unit = {}
    ) {
        if (_isRunning.value) {
            appendLine("[!] Proses lain masih berjalan. Tunggu hingga selesai.")
            return
        }

        val myPackage = context.packageName

        // 1. Bungkus skrip dengan Shell Function Interceptor
        val safeWrapper = """
            am() {
                if [ "${'$'}1" = "kill-all" ]; then
                    echo "[PROTECT] Mencegah 'am kill-all' mematikan $myPackage"
                    return 0
                fi
                if [ "${'$'}1" = "force-stop" ] && { [ "${'$'}2" = "$myPackage" ] || [ "${'$'}2" = "moe.shizuku.privileged.api" ]; }; then
                    echo "[PROTECT] Mencegah force-stop pada proses inti (${'$'}2)"
                    return 0
                fi
                command am "${'$'}@"
            }

            killall() {
                for arg in "${'$'}@"; do
                    case "${'$'}arg" in
                        *"$myPackage"*|*"shizuku"*|*"adbd"*|*"system_server"*)
                            echo "[PROTECT] Mencegah killall pada proses kritis: ${'$'}arg"
                            return 0
                            ;;
                    esac
                done
                command killall "${'$'}@" 2>/dev/null
            }

            # Jalankan skrip target setelah fungsi proteksi aktif
            sh "${scriptFile.absolutePath}"
        """.trimIndent()

        _isRunning.value = true
        startUiFlushLoop(scope)

        executionJob = scope.launch(Dispatchers.IO) {
            var process: Process? = null
            var exitCode = -1
            try {
                appendLine("=== Menjalankan: ${scriptFile.name} ===")
                process = runCommand(safeWrapper)

                val stdoutJob = launch {
                    BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null && isActive) {
                            line?.let { appendLine(it) }
                        }
                    }
                }

                val stderrJob = launch {
                    BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null && isActive) {
                            val cleanLine = line ?: continue
                            if (!cleanLine.contains("Power HAL AIDL is not implemented")) {
                                appendLine("[ERR] $cleanLine")
                            }
                        }
                    }
                }

                stdoutJob.join()
                stderrJob.join()
                exitCode = process.waitFor()
                appendLine("=== Selesai (exit=$exitCode) ===")
            } catch (e: CancellationException) {
                appendLine("[!] Eksekusi dibatalkan.")
                process?.destroy()
            } catch (e: Exception) {
                appendLine("[CRASH GUARD] Gagal menjalankan skrip: ${e.message}")
            } finally {
                process?.destroy()
                flushNow()
                _isRunning.value = false
                uiFlushJob?.cancel()
                withContext(Dispatchers.Main) {
                    onFinished(exitCode)
                }
            }
        }
    }

    fun stopExecution() {
        executionJob?.cancel()
    }

    fun clearLogs() {
        synchronized(logBuffer) {
            logBuffer.clear()
            _terminalLogs.value = ""
            isDirty = false
        }
    }

    private fun appendLine(rawLine: String) {
        val safeLine = if (rawLine.length > 200) rawLine.take(200) + "..." else rawLine
        synchronized(logBuffer) {
            if (logBuffer.size >= maxLogLines) {
                logBuffer.removeFirst()
            }
            logBuffer.addLast(safeLine)
            isDirty = true
        }
    }

    private fun startUiFlushLoop(scope: CoroutineScope) {
        uiFlushJob?.cancel()
        uiFlushJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(80L)
                if (isDirty) {
                    flushNow()
                }
            }
        }
    }

    private fun flushNow() {
        synchronized(logBuffer) {
            if (isDirty) {
                _terminalLogs.value = logBuffer.joinToString("\n")
                isDirty = false
            }
        }
    }
}
