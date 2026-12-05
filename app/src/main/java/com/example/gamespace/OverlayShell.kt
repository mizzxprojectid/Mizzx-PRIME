package com.example.gamespace

import android.content.Context
import com.example.adb.ShellStreamEvent
import com.example.shizuku.ShizukuManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Menjalankan perintah / skrip .sh untuk overlay game.
 * - Shizuku siap  -> dijalankan lewat Shizuku (hak ADB shell / root).
 * - Shizuku belum -> dijalankan sebagai shell biasa milik aplikasi (hak terbatas).
 */
class OverlayShell(context: Context) {

    val shizuku = ShizukuManager(context.applicationContext)

    fun isPrivileged(): Boolean = shizuku.status.value.isReady

    fun runCommand(command: String): Flow<ShellStreamEvent> =
        if (isPrivileged()) shizuku.executeCommand(command) else localRun(command, isScript = false)

    fun runScript(content: String): Flow<ShellStreamEvent> =
        if (isPrivileged()) shizuku.executeScript(content) else localRun(content, isScript = true)

    /** Menjalankan perintah singkat dan mengembalikan stdout-nya (maks [timeoutMs]). */
    suspend fun readStdout(command: String, timeoutMs: Long = 3_000L): String {
        val sb = StringBuilder()
        withTimeoutOrNull(timeoutMs) {
            runCommand(command).collect { if (it is ShellStreamEvent.Stdout) sb.append(it.text) }
        }
        return sb.toString()
    }

    fun dispose() {
        runCatching { shizuku.dispose() }
    }

    private fun localRun(payload: String, isScript: Boolean): Flow<ShellStreamEvent> = channelFlow {
        val process = try {
            withContext(Dispatchers.IO) {
                if (isScript) ProcessBuilder("sh", "-s").start()
                else ProcessBuilder("sh", "-c", payload).start()
            }
        } catch (e: Exception) {
            send(ShellStreamEvent.Stderr(e.message ?: "Gagal memulai shell."))
            send(ShellStreamEvent.Completed(-1))
            return@channelFlow
        }

        try {
            if (isScript) {
                launch(Dispatchers.IO) {
                    runCatching {
                        process.outputStream.bufferedWriter(Charsets.UTF_8).use { w ->
                            val text = payload.replace("\r\n", "\n").replace('\r', '\n')
                            w.write(text)
                            if (!text.endsWith("\n")) w.newLine()
                        }
                    }
                }
            } else {
                runCatching { process.outputStream.close() }
            }

            val out = launch(Dispatchers.IO) {
                val reader = process.inputStream.bufferedReader(Charsets.UTF_8)
                while (true) {
                    val line = reader.readLine() ?: break
                    send(ShellStreamEvent.Stdout(line + "\n"))
                }
            }
            val err = launch(Dispatchers.IO) {
                val reader = process.errorStream.bufferedReader(Charsets.UTF_8)
                while (true) {
                    val line = reader.readLine() ?: break
                    send(ShellStreamEvent.Stderr(line + "\n"))
                }
            }
            val code = withContext(Dispatchers.IO) { process.waitFor() }
            out.join()
            err.join()
            send(ShellStreamEvent.Completed(code))
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            send(ShellStreamEvent.Stderr(e.message ?: "Shell terputus."))
            send(ShellStreamEvent.Completed(-1))
        } finally {
            runCatching { process.destroy() }
        }
    }
}

/** Hasil satu kali pembacaan statistik perangkat untuk overlay. */
data class OverlayReading(val cpuPercent: Int?, val gpuPercent: Int?)

/**
 * Membaca CPU & GPU lewat shell. CPU dihitung dari selisih /proc/stat antar pembacaan,
 * GPU dari node sysfs (Adreno/kgsl, Mali, devfreq) yang tersedia di perangkat.
 */
class OverlayStatsReader {
    private var prevTotal = 0L
    private var prevIdle = 0L

    fun parse(raw: String): OverlayReading {
        var cpu: Int? = null
        var gpuDirect: Int? = null
        var gpuBusy: Int? = null

        for (rawLine in raw.lineSequence()) {
            val line = rawLine.trim()
            when {
                line.startsWith("cpu ") -> {
                    val n = line.split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
                    if (n.size >= 4) {
                        val idle = n[3] + (n.getOrNull(4) ?: 0L)
                        val total = n.take(8).sum()
                        if (prevTotal > 0L && total > prevTotal) {
                            val dTotal = total - prevTotal
                            val dBusy = dTotal - (idle - prevIdle)
                            cpu = (dBusy * 100 / dTotal).toInt().coerceIn(0, 100)
                        }
                        prevTotal = total
                        prevIdle = idle
                    }
                }
                line.startsWith("GPUBUSY=") -> {
                    val nums = Regex("\\d+").findAll(line.substringAfter('=')).map { it.value.toLong() }.toList()
                    if (nums.size >= 2 && nums[1] > 0L) {
                        gpuBusy = (nums[0] * 100 / nums[1]).toInt().coerceIn(0, 100)
                    }
                }
                line.startsWith("GPU=") -> {
                    val first = Regex("\\d+").find(line.substringAfter('='))?.value?.toIntOrNull()
                    if (first != null) gpuDirect = first.coerceIn(0, 100)
                }
            }
        }
        return OverlayReading(cpu, gpuDirect ?: gpuBusy)
    }

    companion object {
        /** Satu perintah shell yang mengeluarkan baris "cpu ...", "GPU=..." dan "GPUBUSY=...". */
        val STATS_COMMAND: String = listOf(
            "head -n 1 /proc/stat 2>/dev/null",
            "for f in /sys/class/kgsl/kgsl-3d0/gpu_busy_percentage /sys/kernel/gpu/gpu_busy " +
                "/sys/class/misc/mali0/device/utilisation /sys/devices/platform/*.mali/utilization " +
                "/sys/class/devfreq/*gpu*/load /sys/class/devfreq/*mali*/load; do",
            "  if [ -r \"\$f\" ]; then echo \"GPU=\$(cat \"\$f\" 2>/dev/null)\"; break; fi",
            "done",
            "if [ -r /sys/class/kgsl/kgsl-3d0/gpubusy ]; then " +
                "echo \"GPUBUSY=\$(cat /sys/class/kgsl/kgsl-3d0/gpubusy 2>/dev/null)\"; fi"
        ).joinToString("\n")
    }
}
