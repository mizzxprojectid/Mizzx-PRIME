package com.example.data

import kotlinx.coroutines.flow.Flow

class ShellBridgeRepository(private val dao: ShellBridgeDao) {

    val scripts: Flow<List<ShellScriptEntity>> = dao.observeScripts()
    val logs: Flow<List<ExecutionLogEntity>> = dao.observeLogs()

    suspend fun seedDefaultScriptsIfEmpty() {
        dao.deleteLegacyBreventStarter()
        dao.migrateLegacyBreventCategory()
        if (dao.getScriptCount() == 0) {
            dao.insertScripts(defaultStarterScripts())
        }
    }

    suspend fun ensureSystemPerformanceScripts() {
        val existingNames = dao.getAllScriptFileNames().toSet()
        val missingPerformanceScripts = systemPerformanceScripts()
            .filter { it.fileName !in existingNames }
        if (missingPerformanceScripts.isNotEmpty()) {
            dao.insertScripts(missingPerformanceScripts)
        }
    }

    suspend fun restoreDefaultScripts(): Int {
        val existingNames = dao.getAllScriptFileNames().toSet()
        val missing = defaultStarterScripts().filter { it.fileName !in existingNames }
        if (missing.isNotEmpty()) {
            dao.insertScripts(missing)
        }
        return missing.size
    }

    suspend fun getAutoRunScripts(): List<ShellScriptEntity> = dao.getAutoRunScripts()

    suspend fun saveScript(script: ShellScriptEntity): Long {
        return if (script.id == 0L) {
            dao.insertScript(script)
        } else {
            dao.updateScript(script)
            script.id
        }
    }

    suspend fun deleteScript(id: Long) = dao.deleteScriptById(id)

    suspend fun setAutoRun(id: Long, enabled: Boolean) = dao.setAutoRun(id, enabled)

    suspend fun recordScriptRun(scriptId: Long?, exitCode: Int) {
        if (scriptId != null) {
            dao.updateScriptRunResult(scriptId, System.currentTimeMillis(), exitCode)
        }
    }

    suspend fun insertLog(log: ExecutionLogEntity): Long {
        val trimmedOutput = if (log.output.length > 16_000) {
            log.output.take(16_000) + "\n... [output dipotong]"
        } else {
            log.output
        }
        return dao.insertLog(log.copy(output = trimmedOutput))
    }

    suspend fun clearLogs() = dao.clearLogs()

    // === GAME BOOST OPTIMIZER DATA ===
    val optimizerBackups: Flow<List<OptimizerBackupEntity>> = dao.observeOptimizerBackups()
    val optimizerLogs: Flow<List<OptimizerLogEntity>> = dao.observeOptimizerLogs()
    val optimizerBenchmarks: Flow<List<BenchmarkResultEntity>> = dao.observeBenchmarks()

    suspend fun saveOptimizerBackups(backups: List<OptimizerBackupEntity>) {
        if (backups.isNotEmpty()) {
            dao.insertOptimizerBackups(backups)
        }
    }

    suspend fun getAllOptimizerBackups(): List<OptimizerBackupEntity> = dao.getAllOptimizerBackups()

    suspend fun removeOptimizerBackup(tweakId: String) = dao.deleteOptimizerBackupByTweakId(tweakId)

    suspend fun clearOptimizerBackups() = dao.clearOptimizerBackups()

    suspend fun recordOptimizerLog(log: OptimizerLogEntity): Long = dao.insertOptimizerLog(log)

    suspend fun clearOptimizerLogs() = dao.clearOptimizerLogs()

    suspend fun saveBenchmarkResult(result: BenchmarkResultEntity): Long = dao.insertBenchmarkResult(result)

    suspend fun clearBenchmarks() = dao.clearBenchmarks()

    companion object {
        fun defaultStarterScripts(): List<ShellScriptEntity> = listOf(
            ShellScriptEntity(
                name = "Monitor Aplikasi Aktif",
                fileName = "active_apps.sh",
                description = "Menampilkan proses aplikasi pihak ketiga yang sedang berjalan beserta penggunaan memori (RSS).",
                category = ScriptCategory.SYSTEM,
                autoRunOnConnect = false,
                runOrder = 1,
                content = """
                    #!/system/bin/sh
                    echo "=== Proses Aktif & Memori ==="
                    ps -A -o PID,RSS,NAME | grep -E "com\.|org\.|id\." | head -n 25
                    echo ""
                    echo "=== Ringkasan Memori ==="
                    cat /proc/meminfo | head -n 5
                """.trimIndent()
            ),
            ShellScriptEntity(
                name = "Bersihkan Cache Sistem",
                fileName = "trim_caches.sh",
                description = "Memangkas cache aplikasi dengan aman via PackageManager dan mengecek sisa penyimpanan.",
                category = ScriptCategory.PACKAGES,
                autoRunOnConnect = false,
                runOrder = 3,
                content = """
                    #!/system/bin/sh
                    echo "Memangkas cache hingga 512 MB..."
                    pm trim-caches 512M
                    echo ""
                    echo "=== Kapasitas Penyimpanan /data ==="
                    df -h /data
                """.trimIndent()
            ),
            ShellScriptEntity(
                name = "Diagnostik Baterai & Doze",
                fileName = "battery_doze.sh",
                description = "Memeriksa status baterai, suhu, dan state Deep Doze pada perangkat.",
                category = ScriptCategory.SYSTEM,
                autoRunOnConnect = false,
                runOrder = 4,
                content = """
                    #!/system/bin/sh
                    echo "=== Status Baterai ==="
                    dumpsys battery | grep -E "level|status|temperature|voltage|powered"
                    echo ""
                    echo "=== Status Deep Doze ==="
                    dumpsys deviceidle get deep
                """.trimIndent()
            )
        ) + systemPerformanceScripts()

        private fun systemPerformanceScripts(): List<ShellScriptEntity> = listOf(
            ShellScriptEntity(
                name = "Mode Performa Tetap Aktif",
                fileName = "fixed_performance_on.sh",
                description = "Meminta Android 11+ menjaga titik operasi CPU/GPU tetap untuk pengujian. Bisa menambah panas dan pemakaian baterai; jalankan skrip nonaktifkan setelah selesai.",
                category = ScriptCategory.SYSTEM,
                autoRunOnConnect = false,
                runOrder = 5,
                content = """
                    #!/system/bin/sh
                    echo "Meminta Fixed Performance Mode aktif (Android 11+)..."
                    echo "Pantau suhu dan baterai; mode ini bukan jaminan performa maksimum."
                    cmd power set-fixed-performance-mode-enabled true
                """.trimIndent()
            ),
            ShellScriptEntity(
                name = "Mode Performa Tetap Nonaktif",
                fileName = "fixed_performance_off.sh",
                description = "Mengembalikan Fixed Performance Mode ke nonaktif setelah pengujian.",
                category = ScriptCategory.SYSTEM,
                autoRunOnConnect = false,
                runOrder = 6,
                content = """
                    #!/system/bin/sh
                    echo "Meminta Fixed Performance Mode nonaktif..."
                    cmd power set-fixed-performance-mode-enabled false
                """.trimIndent()
            ),
            ShellScriptEntity(
                name = "Animasi UI Cepat (0.5x)",
                fileName = "ui_animations_fast.sh",
                description = "Mempercepat transisi antarmuka agar terasa lebih responsif; tidak mengubah clock CPU/GPU.",
                category = ScriptCategory.SYSTEM,
                autoRunOnConnect = false,
                runOrder = 7,
                content = """
                    #!/system/bin/sh
                    if settings put global window_animation_scale 0.5 &&
                       settings put global transition_animation_scale 0.5 &&
                       settings put global animator_duration_scale 0.5; then
                        echo "Skala animasi UI diatur ke 0.5x."
                    else
                        echo "Gagal mengubah satu atau lebih skala animasi."
                        exit 1
                    fi
                """.trimIndent()
            ),
            ShellScriptEntity(
                name = "Pulihkan Animasi UI (1.0x)",
                fileName = "ui_animations_default.sh",
                description = "Mengatur ulang skala animasi sistem ke nilai standar 1.0x.",
                category = ScriptCategory.SYSTEM,
                autoRunOnConnect = false,
                runOrder = 8,
                content = """
                    #!/system/bin/sh
                    if settings put global window_animation_scale 1.0 &&
                       settings put global transition_animation_scale 1.0 &&
                       settings put global animator_duration_scale 1.0; then
                        echo "Skala animasi UI dipulihkan ke 1.0x."
                    else
                        echo "Gagal memulihkan satu atau lebih skala animasi."
                        exit 1
                    fi
                """.trimIndent()
            ),
            ShellScriptEntity(
                name = "Status Performa Sistem",
                fileName = "system_performance_status.sh",
                description = "Memeriksa versi Android, skala animasi, status performa yang tersedia, dan ringkasan termal tanpa mengubah setelan.",
                category = ScriptCategory.SYSTEM,
                autoRunOnConnect = false,
                runOrder = 9,
                content = """
                    #!/system/bin/sh
                    echo "=== Android ==="
                    getprop ro.build.version.release
                    getprop ro.build.version.sdk
                    echo ""
                    echo "=== Skala Animasi UI ==="
                    echo "Window:"
                    settings get global window_animation_scale
                    echo "Transition:"
                    settings get global transition_animation_scale
                    echo "Animator:"
                    settings get global animator_duration_scale
                    echo ""
                    echo "=== Fixed Performance Mode (jika tersedia) ==="
                    dumpsys power 2>/dev/null | grep -i "fixed performance" || echo "Status tidak dilaporkan oleh build ini."
                    echo ""
                    echo "=== Thermal Service ==="
                    dumpsys thermalservice 2>/dev/null | head -n 12 || echo "Data thermal tidak tersedia."
                """.trimIndent()
            )
        )
    }
}
