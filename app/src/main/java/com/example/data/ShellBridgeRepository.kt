package com.example.data

import kotlinx.coroutines.flow.Flow

class ShellBridgeRepository(private val dao: ShellBridgeDao) {

    val scripts: Flow<List<ShellScriptEntity>> = dao.observeScripts()
    val logs: Flow<List<ExecutionLogEntity>> = dao.observeLogs()

    companion object {
        private val DEFAULT_SCRIPTS = listOf(
            ShellScriptEntity(
                name = "Trim Cache Aplikasi",
                fileName = "trim_caches.sh",
                description = "Membersihkan cache aplikasi untuk mengosongkan RAM dan penyimpanan.",
                category = ScriptCategory.PACKAGES,
                content = "#!/system/bin/sh\npm trim-caches 512M",
                autoRunOnConnect = false,
                runOrder = 1
            ),
            ShellScriptEntity(
                name = "Status Doze & DeviceIdle",
                fileName = "check_doze.sh",
                description = "Mengecek status mode hemat daya Doze pada perangkat.",
                category = ScriptCategory.SYSTEM,
                content = "#!/system/bin/sh\ndumpsys deviceidle get deep",
                autoRunOnConnect = false,
                runOrder = 2
            ),
            ShellScriptEntity(
                name = "Optimasi Kompilasi ART Speed",
                fileName = "compile_speed.sh",
                description = "Mengompilasi aplikasi dengan mode speed untuk meningkatkan kecepatan eksekusi.",
                category = ScriptCategory.SYSTEM,
                content = "#!/system/bin/sh\ncmd package compile -m speed -a",
                autoRunOnConnect = false,
                runOrder = 3
            )
        )

        private val SYSTEM_PERFORMANCE_SCRIPTS = listOf(
            ShellScriptEntity(
                name = "Optimasi Thermal & CPU Governor",
                fileName = "opt_thermal_cpu.sh",
                description = "Optimasi penjadwalan CPU dan manajemen thermal untuk performa gaming.",
                category = ScriptCategory.SYSTEM,
                content = "#!/system/bin/sh\nsettings put global thermal_limit_mode 0",
                autoRunOnConnect = false,
                runOrder = 4
            )
        )
    }

    suspend fun seedDefaultScriptsIfEmpty() {
        if (dao.getScriptCount() == 0) {
            dao.insertScripts(DEFAULT_SCRIPTS)
        }
    }

    suspend fun ensureSystemPerformanceScripts() {
        val existingFileNames = dao.getAllScriptFileNames().toSet()
        val missing = SYSTEM_PERFORMANCE_SCRIPTS.filter { it.fileName !in existingFileNames }
        if (missing.isNotEmpty()) {
            dao.insertScripts(missing)
        }
    }

    suspend fun restoreDefaultScripts(): Int {
        val existingFileNames = dao.getAllScriptFileNames().toSet()
        val allDefaults = DEFAULT_SCRIPTS + SYSTEM_PERFORMANCE_SCRIPTS
        val missing = allDefaults.filter { it.fileName !in existingFileNames }
        if (missing.isNotEmpty()) {
            dao.insertScripts(missing)
        }
        return missing.size
    }

    /** Hapus semua skrip bawaan/lama; hanya module VVIP dan plugin AxManager yang disimpan. */
    suspend fun purgeNonModuleScripts() {
        dao.deleteNonModuleScripts()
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
}
