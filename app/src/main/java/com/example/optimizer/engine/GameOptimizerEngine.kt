package com.example.optimizer.engine

import com.example.data.OptimizerBackupEntity
import com.example.data.OptimizerLogEntity
import com.example.data.ShellBridgeRepository
import com.example.optimizer.model.OptimizationRunSummary
import com.example.optimizer.model.OptimizerModule
import com.example.optimizer.model.OptimizerPreset
import com.example.optimizer.model.TweakExecutionResult
import com.example.optimizer.model.TweakItem
import com.example.optimizer.registry.GameOptimizerRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class GameOptimizerEngine(
    private val repository: ShellBridgeRepository
) {
    private val json = Json { ignoreUnknownKeys = true }

    sealed class EngineProgressEvent {
        data class ReadingOriginal(val tweak: TweakItem, val stepIndex: Int, val totalSteps: Int) : EngineProgressEvent()
        data class ExecutingTweak(val tweak: TweakItem, val stepIndex: Int, val totalSteps: Int) : EngineProgressEvent()
        data class StepCompleted(val result: TweakExecutionResult, val stepIndex: Int, val totalSteps: Int) : EngineProgressEvent()
        data class Finished(val summary: OptimizationRunSummary) : EngineProgressEvent()
        data class Error(val message: String) : EngineProgressEvent()
    }

    /**
     * Membangun daftar tugas (TweakItem + targetPackage) sehingga tweak per-aplikasi
     * dijalankan untuk SEMUA game yang dipilih pengguna.
     */
    private fun expandExecutionPlan(
        preset: OptimizerPreset,
        selectedModules: Set<OptimizerModule>,
        targetPackages: List<String>
    ): List<Pair<TweakItem, String?>> {
        val tweaks = GameOptimizerRegistry.getTweaksForPreset(preset, selectedModules)
        val plan = mutableListOf<Pair<TweakItem, String?>>()

        for (tweak in tweaks) {
            if (tweak.isPerPackage) {
                if (targetPackages.isEmpty()) {
                    // Tandai dengan null agar masuk ke hitungan Skipped saat eksekusi
                    plan.add(tweak to null)
                } else {
                    for (pkg in targetPackages) {
                        plan.add(tweak to pkg)
                    }
                }
            } else {
                plan.add(tweak to null)
            }
        }
        return plan
    }

    suspend fun preparePreview(
        preset: OptimizerPreset,
        selectedModules: Set<OptimizerModule>,
        targetPackages: List<String>,
        commandExecutor: suspend (String) -> Pair<Int, String>
    ): List<Pair<TweakItem, String?>> {
        val tweaks = GameOptimizerRegistry.getTweaksForPreset(preset, selectedModules)
        val previewList = mutableListOf<Pair<TweakItem, String?>>()

        for (tweak in tweaks) {
            val pkg = if (tweak.isPerPackage) targetPackages.firstOrNull() else null
            if (tweak.isPerPackage && pkg.isNullOrBlank()) {
                previewList.add(tweak to "Belum ada game dipilih")
                continue
            }
            val readCmd = tweak.readCmdBuilder(pkg)
            val (exitCode, output) = runCatching { commandExecutor(readCmd) }.getOrDefault(-1 to "")
            val cleanValue = if (exitCode == 0 && output.isNotBlank()) output.trim() else null
            previewList.add(tweak to cleanValue)
        }

        return previewList
    }

    fun runOptimization(
        preset: OptimizerPreset,
        selectedModules: Set<OptimizerModule>,
        targetPackages: List<String>,
        commandExecutor: suspend (String) -> Pair<Int, String>
    ): Flow<EngineProgressEvent> = flow {
        val startMs = System.currentTimeMillis()
        val runId = UUID.randomUUID().toString()
        val plan = expandExecutionPlan(preset, selectedModules, targetPackages)
        val results = mutableListOf<TweakExecutionResult>()
        val backupsToSave = mutableListOf<OptimizerBackupEntity>()

        var totalSuccess = 0
        var totalFailed = 0
        var totalSkipped = 0

        val totalSteps = plan.size.coerceAtLeast(1)

        for ((index, entry) in plan.withIndex()) {
            val (tweak, targetPkg) = entry
            val stepIndex = index + 1
            val displayTitle = if (!targetPkg.isNullOrBlank()) "${tweak.name} ($targetPkg)" else tweak.name

            // Lewati tweak per-aplikasi jika pengguna belum memilih target game
            if (tweak.isPerPackage && targetPkg.isNullOrBlank()) {
                totalSkipped++
                val skippedResult = TweakExecutionResult(
                    tweakId = tweak.id,
                    tweakName = tweak.name,
                    module = tweak.module,
                    commandApplied = "(dilewati - pilih game target terlebih dahulu)",
                    originalValue = null,
                    newValue = null,
                    success = false,
                    skipped = true,
                    exitCode = 0,
                    output = "Dilewati: tidak ada aplikasi game yang dipilih.",
                    risk = tweak.risk
                )
                results.add(skippedResult)
                emit(EngineProgressEvent.StepCompleted(skippedResult, stepIndex, totalSteps))
                continue
            }

            emit(EngineProgressEvent.ReadingOriginal(tweak, stepIndex, totalSteps))

            // 1. Baca nilai asli untuk backup
            val readCmd = tweak.readCmdBuilder(targetPkg)
            val (readExit, readOut) = runCatching { commandExecutor(readCmd) }.getOrDefault(-1 to "")
            val origVal = if (readExit == 0) readOut.trim() else ""

            val backupId = if (!targetPkg.isNullOrBlank()) "${tweak.id}::$targetPkg" else tweak.id
            if (origVal.isNotBlank() && origVal != "null") {
                backupsToSave.add(
                    OptimizerBackupEntity(
                        tweakId = backupId,
                        key = displayTitle,
                        originalValue = origVal,
                        targetPackage = targetPkg,
                        preset = preset.label
                    )
                )
            }

            // 2. Terapkan tweak sesuai preset
            emit(EngineProgressEvent.ExecutingTweak(tweak, stepIndex, totalSteps))

            val applyCmd = tweak.applyCmdBuilder(targetPkg, preset)
            val (applyExit, applyOut) = runCatching { commandExecutor(applyCmd) }
                .getOrDefault(-1 to "Gagal menjalankan perintah shell")
            val isSuccess = (applyExit == 0)

            if (isSuccess) totalSuccess++ else totalFailed++

            // 3. Verifikasi nilai setelah diterapkan
            val (verifyExit, verifyOut) = runCatching { commandExecutor(readCmd) }.getOrDefault(-1 to "")
            val newCleanVal = if (verifyExit == 0 && verifyOut.isNotBlank()) verifyOut.trim() else applyOut.trim()

            val stepResult = TweakExecutionResult(
                tweakId = backupId,
                tweakName = displayTitle,
                module = tweak.module,
                commandApplied = applyCmd,
                originalValue = origVal.ifBlank { null },
                newValue = newCleanVal.ifBlank { null },
                success = isSuccess,
                skipped = false,
                exitCode = applyExit,
                output = applyOut.ifBlank { if (isSuccess) "Berhasil diterapkan" else "Gagal (exit=$applyExit)" },
                risk = tweak.risk
            )
            results.add(stepResult)

            emit(EngineProgressEvent.StepCompleted(stepResult, stepIndex, totalSteps))
        }

        if (backupsToSave.isNotEmpty()) {
            repository.saveOptimizerBackups(backupsToSave)
        }

        val durationMs = System.currentTimeMillis() - startMs
        val summary = OptimizationRunSummary(
            runId = runId,
            preset = preset,
            targetPackages = targetPackages,
            results = results,
            totalSuccess = totalSuccess,
            totalFailed = totalFailed,
            totalSkipped = totalSkipped,
            durationMs = durationMs
        )

        val logDetails = json.encodeToString(results)
        repository.recordOptimizerLog(
            OptimizerLogEntity(
                preset = preset.label,
                targetPackagesJson = targetPackages.joinToString(","),
                totalTweaks = plan.size,
                successCount = totalSuccess,
                failedCount = totalFailed,
                durationMs = durationMs,
                detailsJson = logDetails
            )
        )

        emit(EngineProgressEvent.Finished(summary))
    }

    suspend fun restoreAllBackups(
        commandExecutor: suspend (String) -> Pair<Int, String>
    ): Pair<Int, Int> {
        val backups = repository.getAllOptimizerBackups()
        if (backups.isEmpty()) return 0 to 0

        var restoredCount = 0
        var failedCount = 0

        val tweaksMap = GameOptimizerRegistry.allTweaks.associateBy { it.id }

        for (backup in backups) {
            // Ekstrak ID tweak dasar jika backup disimpan dengan format "tweakId::packageName"
            val baseTweakId = backup.tweakId.substringBefore("::")
            val tweak = tweaksMap[baseTweakId]
            val restoreCmd = tweak?.restoreCmdBuilder?.invoke(backup.originalValue, backup.targetPackage)
                ?: "echo 'Pulihkan ${backup.key}: ${backup.originalValue}'"

            val (exitCode, _) = runCatching { commandExecutor(restoreCmd) }.getOrDefault(-1 to "")
            if (exitCode == 0) {
                restoredCount++
                repository.removeOptimizerBackup(backup.tweakId)
            } else {
                failedCount++
            }
        }

        return restoredCount to failedCount
    }
}
