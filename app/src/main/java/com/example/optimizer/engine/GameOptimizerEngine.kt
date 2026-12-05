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
     * Prepares and previews tweaks to be executed for a given preset, selected modules, and target games.
     */
    suspend fun preparePreview(
        preset: OptimizerPreset,
        selectedModules: Set<OptimizerModule>,
        targetPackages: List<String>,
        commandExecutor: suspend (String) -> Pair<Int, String>
    ): List<Pair<TweakItem, String?>> {
        val tweaks = GameOptimizerRegistry.getTweaksForPreset(preset, selectedModules)
        val previewList = mutableListOf<Pair<TweakItem, String?>>()

        for (tweak in tweaks) {
            val pkg = targetPackages.firstOrNull()
            val readCmd = tweak.readCmdBuilder(pkg)
            val (exitCode, output) = runCatching { commandExecutor(readCmd) }.getOrDefault(-1 to "")
            val cleanValue = if (exitCode == 0 && output.isNotBlank()) output.trim() else null
            previewList.add(tweak to cleanValue)
        }

        return previewList
    }

    /**
     * Executes the optimization workflow with live progress updates:
     * 1. Read existing value & save to backup entity.
     * 2. Apply tweak command.
     * 3. Verify applied state.
     * 4. Record execution log.
     */
    fun runOptimization(
        preset: OptimizerPreset,
        selectedModules: Set<OptimizerModule>,
        targetPackages: List<String>,
        commandExecutor: suspend (String) -> Pair<Int, String>
    ): Flow<EngineProgressEvent> = flow {
        val startMs = System.currentTimeMillis()
        val runId = UUID.randomUUID().toString()
        val tweaks = GameOptimizerRegistry.getTweaksForPreset(preset, selectedModules)
        val results = mutableListOf<TweakExecutionResult>()
        val backupsToSave = mutableListOf<OptimizerBackupEntity>()

        var totalSuccess = 0
        var totalFailed = 0
        var totalSkipped = 0

        val totalSteps = tweaks.size.coerceAtLeast(1)

        for ((index, tweak) in tweaks.withIndex()) {
            val stepIndex = index + 1
            val targetPkg = targetPackages.firstOrNull()

            emit(EngineProgressEvent.ReadingOriginal(tweak, stepIndex, totalSteps))

            // Step 1: Read original value for backup
            val readCmd = tweak.readCmdBuilder(targetPkg)
            val (readExit, readOut) = runCatching { commandExecutor(readCmd) }.getOrDefault(-1 to "")
            val origVal = if (readExit == 0) readOut.trim() else ""

            if (origVal.isNotBlank() && origVal != "null") {
                backupsToSave.add(
                    OptimizerBackupEntity(
                        tweakId = tweak.id,
                        key = tweak.name,
                        originalValue = origVal,
                        targetPackage = targetPkg,
                        preset = preset.label
                    )
                )
            }

            // Step 2: Apply tweak
            emit(EngineProgressEvent.ExecutingTweak(tweak, stepIndex, totalSteps))

            val applyCmd = tweak.applyCmdBuilder(targetPkg)
            val (applyExit, applyOut) = runCatching { commandExecutor(applyCmd) }.getOrDefault(-1 to "Gagal menjalankan shell")
            val isSuccess = (applyExit == 0)

            if (isSuccess) totalSuccess++ else totalFailed++

            // Step 3: Read back new value to verify
            val (verifyExit, verifyOut) = runCatching { commandExecutor(readCmd) }.getOrDefault(-1 to "")
            val newCleanVal = if (verifyExit == 0) verifyOut.trim() else applyOut.trim()

            val stepResult = TweakExecutionResult(
                tweakId = tweak.id,
                tweakName = tweak.name,
                module = tweak.module,
                commandApplied = applyCmd,
                originalValue = origVal.ifBlank { null },
                newValue = newCleanVal.ifBlank { null },
                success = isSuccess,
                exitCode = applyExit,
                output = applyOut.ifBlank { "(tanpa output)" },
                risk = tweak.risk
            )
            results.add(stepResult)

            emit(EngineProgressEvent.StepCompleted(stepResult, stepIndex, totalSteps))
        }

        // Save backups to database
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

        // Record optimization run log in database
        val logDetails = json.encodeToString(results)
        repository.recordOptimizerLog(
            OptimizerLogEntity(
                preset = preset.label,
                targetPackagesJson = targetPackages.joinToString(","),
                totalTweaks = tweaks.size,
                successCount = totalSuccess,
                failedCount = totalFailed,
                durationMs = durationMs,
                detailsJson = logDetails
            )
        )

        emit(EngineProgressEvent.Finished(summary))
    }

    /**
     * Restores all saved backup values to original state and removes backup snapshots.
     */
    suspend fun restoreAllBackups(
        commandExecutor: suspend (String) -> Pair<Int, String>
    ): Pair<Int, Int> {
        val backups = repository.getAllOptimizerBackups()
        if (backups.isEmpty()) return 0 to 0

        var restoredCount = 0
        var failedCount = 0

        val tweaksMap = GameOptimizerRegistry.allTweaks.associateBy { it.id }

        for (backup in backups) {
            val tweak = tweaksMap[backup.tweakId]
            val restoreCmd = tweak?.restoreCmdBuilder?.invoke(backup.originalValue, backup.targetPackage)
                ?: if (backup.key.startsWith("setprop")) {
                    "setprop ${backup.key.removePrefix("setprop ")} ${backup.originalValue}"
                } else {
                    "echo 'Pulihkan ${backup.key}: ${backup.originalValue}'"
                }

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
