package com.example.data

import kotlinx.coroutines.flow.Flow

class ShellBridgeRepository(private val dao: ShellBridgeDao) {

    val scripts: Flow<List<ShellScriptEntity>> = dao.observeScripts()
    val logs: Flow<List<ExecutionLogEntity>> = dao.observeLogs()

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
