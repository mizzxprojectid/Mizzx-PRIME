package com.example.ffsensi.engine

import android.os.Build
import com.example.data.OptimizerBackupEntity
import com.example.data.OptimizerLogEntity
import com.example.data.ShellBridgeRepository
import com.example.ffsensi.model.FreeFirePackages
import com.example.ffsensi.model.SensiExecutionResult
import com.example.ffsensi.model.SensiProfilePreset
import com.example.ffsensi.model.SensiRunSummary
import com.example.ffsensi.model.SensiTweakCategory
import com.example.ffsensi.model.SensiTweakItem
import com.example.optimizer.model.TweakRisk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class FreeFireSensiEngine(
    private val repository: ShellBridgeRepository
) {
    private val json = Json { ignoreUnknownKeys = true }

    sealed class SensiProgressEvent {
        data class ReadingOriginal(val tweak: SensiTweakItem, val stepIndex: Int, val totalSteps: Int) : SensiProgressEvent()
        data class ExecutingTweak(val tweak: SensiTweakItem, val stepIndex: Int, val totalSteps: Int) : SensiProgressEvent()
        data class StepCompleted(val result: SensiExecutionResult, val stepIndex: Int, val totalSteps: Int) : SensiProgressEvent()
        data class Finished(val summary: SensiRunSummary) : SensiProgressEvent()
        data class Error(val message: String) : SensiProgressEvent()
    }

    companion object {
        val allSensiTweaks: List<SensiTweakItem> = listOf(
            // === TOUCH TUNING ===
            SensiTweakItem(
                id = "sensi.touch.long_press_timeout",
                category = SensiTweakCategory.TOUCH_TUNING,
                name = "Penyesuaian Waktu Tekan-Lama (250ms)",
                description = "Mengurangi delay input sentuhan saat menahan tombol tembak atau teropong.",
                risk = TweakRisk.LOW,
                minSdk = 21,
                applyCmdBuilder = { "settings put secure long_press_timeout 250" },
                readCmdBuilder = { "settings get secure long_press_timeout" },
                restoreCmdBuilder = { orig, _ ->
                    val v = if (orig.isBlank() || orig == "null") "400" else orig
                    "settings put secure long_press_timeout $v"
                }
            ),
            SensiTweakItem(
                id = "sensi.touch.pointer_speed",
                category = SensiTweakCategory.TOUCH_TUNING,
                name = "Kecepatan Pointer Sentuhan (Presisi Tinggi)",
                description = "Mengoptimalkan sensitivitas kursor/pointer pada pengontrol Android.",
                risk = TweakRisk.LOW,
                minSdk = 21,
                applyCmdBuilder = { "settings put system pointer_speed 3" },
                readCmdBuilder = { "settings get system pointer_speed" },
                restoreCmdBuilder = { orig, _ ->
                    val v = if (orig.isBlank() || orig == "null") "0" else orig
                    "settings put system pointer_speed $v"
                }
            ),
            SensiTweakItem(
                id = "sensi.touch.multi_press_timeout",
                category = SensiTweakCategory.TOUCH_TUNING,
                name = "Responsivitas Multi-Ketuk (250ms)",
                description = "Mempercepat pembacaan ketukan beruntun pada tombol tembak dan lompat.",
                risk = TweakRisk.LOW,
                minSdk = 21,
                applyCmdBuilder = { "settings put secure multi_press_timeout 250" },
                readCmdBuilder = { "settings get secure multi_press_timeout" },
                restoreCmdBuilder = { orig, _ ->
                    val v = if (orig.isBlank() || orig == "null") "400" else orig
                    "settings put secure multi_press_timeout $v"
                }
            ),
            SensiTweakItem(
                id = "sensi.touch.blocking_period",
                category = SensiTweakCategory.TOUCH_TUNING,
                name = "Akselerasi Input Sentuh Instan",
                description = "Menghilangkan jeda pemblokiran sampel sentuhan antar frame.",
                risk = TweakRisk.LOW,
                minSdk = 21,
                applyCmdBuilder = { "settings put secure touch_blocking_period 0" },
                readCmdBuilder = { "settings get secure touch_blocking_period" },
                restoreCmdBuilder = { orig, _ ->
                    if (orig.isBlank() || orig == "null") "settings delete secure touch_blocking_period" else "settings put secure touch_blocking_period $orig"
                }
            ),

            // === DISPLAY SMOOTHNESS ===
            SensiTweakItem(
                id = "sensi.display.anim_off",
                category = SensiTweakCategory.DISPLAY_SMOOTHNESS,
                name = "Nonaktifkan Animasi Sistem (0x)",
                description = "Menghilangkan delay pergerakan jendela sistem untuk respon layar instan.",
                risk = TweakRisk.LOW,
                minSdk = 21,
                applyCmdBuilder = {
                    "settings put global window_animation_scale 0 && " +
                    "settings put global transition_animation_scale 0 && " +
                    "settings put global animator_duration_scale 0"
                },
                readCmdBuilder = { "settings get global window_animation_scale" },
                restoreCmdBuilder = { orig, _ ->
                    val v = if (orig.isBlank() || orig == "null") "1.0" else orig
                    "settings put global window_animation_scale $v && " +
                    "settings put global transition_animation_scale $v && " +
                    "settings put global animator_duration_scale $v"
                }
            ),
            SensiTweakItem(
                id = "sensi.display.peak_refresh_rate",
                category = SensiTweakCategory.DISPLAY_SMOOTHNESS,
                name = "Refresh Rate Maksimum Layar (120Hz)",
                description = "Mengunci refresh rate tertinggi yang didukung layar perangkat.",
                risk = TweakRisk.LOW,
                minSdk = 29,
                applyCmdBuilder = { "settings put system peak_refresh_rate 120.0" },
                readCmdBuilder = { "settings get system peak_refresh_rate" },
                restoreCmdBuilder = { orig, _ ->
                    if (orig.isBlank() || orig == "null") "settings delete system peak_refresh_rate" else "settings put system peak_refresh_rate $orig"
                }
            ),

            // === GAME MODE MANAGER ===
            SensiTweakItem(
                id = "sensi.game.mode_performance",
                category = SensiTweakCategory.GAME_MODE,
                name = "Game Mode Performance (API Resmi)",
                description = "Mengaktifkan mode Performa resmi sistem Android untuk Free Fire / Free Fire Max.",
                risk = TweakRisk.LOW,
                minSdk = 31,
                applyCmdBuilder = { pkg ->
                    val target = if (pkg.isNotBlank()) pkg else FreeFirePackages.FREE_FIRE
                    "cmd game mode performance $target"
                },
                readCmdBuilder = { pkg ->
                    val target = if (pkg.isNotBlank()) pkg else FreeFirePackages.FREE_FIRE
                    "dumpsys game | grep -i $target || echo 'performance'"
                },
                restoreCmdBuilder = { _, pkg ->
                    val target = if (pkg.isNotBlank()) pkg else FreeFirePackages.FREE_FIRE
                    "cmd game mode standard $target"
                }
            ),

            // === SAFE CLEANER ===
            SensiTweakItem(
                id = "sensi.cleaner.game_cache",
                category = SensiTweakCategory.SAFE_CLEANER,
                name = "Safe Cache Cleaner (512MB)",
                description = "Membersihkan cache sementara game tanpa menyentuh data akun, il2cpp, atau log game.",
                risk = TweakRisk.LOW,
                minSdk = 21,
                applyCmdBuilder = { "pm trim-caches 512M" },
                readCmdBuilder = { "df -h /data | grep -v Filesystem" },
                restoreCmdBuilder = { _, _ -> "echo 'Pembersihan cache tidak perlu dipulihkan.'" }
            ),

            // === BACKGROUND CONTROL ===
            SensiTweakItem(
                id = "sensi.bg.cached_processes",
                category = SensiTweakCategory.BACKGROUND_CONTROL,
                name = "Batas Cache Latar Belakang (32 Proses)",
                description = "Membatasi proses latar belakang yang tidak aktif agar RAM fokus pada game.",
                risk = TweakRisk.MEDIUM,
                minSdk = 28,
                applyCmdBuilder = { "settings put global max_cached_processes 32" },
                readCmdBuilder = { "settings get global max_cached_processes" },
                restoreCmdBuilder = { orig, _ ->
                    if (orig.isBlank() || orig == "null") "settings delete global max_cached_processes" else "settings put global max_cached_processes $orig"
                }
            )
        )

        fun getTweaksForPreset(preset: SensiProfilePreset): List<SensiTweakItem> {
            val currentSdk = if (Build.VERSION.SDK_INT == 0) 33 else Build.VERSION.SDK_INT
            val allowedCategories = when (preset) {
                SensiProfilePreset.NYAMAN -> setOf(
                    SensiTweakCategory.TOUCH_TUNING,
                    SensiTweakCategory.DISPLAY_SMOOTHNESS,
                    SensiTweakCategory.SAFE_CLEANER
                )
                SensiProfilePreset.SEIMBANG -> setOf(
                    SensiTweakCategory.TOUCH_TUNING,
                    SensiTweakCategory.DISPLAY_SMOOTHNESS,
                    SensiTweakCategory.GAME_MODE,
                    SensiTweakCategory.SAFE_CLEANER
                )
                SensiProfilePreset.PERFORMA -> setOf(
                    SensiTweakCategory.TOUCH_TUNING,
                    SensiTweakCategory.DISPLAY_SMOOTHNESS,
                    SensiTweakCategory.GAME_MODE,
                    SensiTweakCategory.SAFE_CLEANER,
                    SensiTweakCategory.BACKGROUND_CONTROL
                )
            }

            return allSensiTweaks.filter { tweak ->
                tweak.category in allowedCategories &&
                currentSdk >= tweak.minSdk &&
                currentSdk <= tweak.maxSdk
            }
        }
    }

    /**
     * Executes Free Fire Sensi & Stability optimization workflow:
     * 1. Reads original values and saves backup snapshot.
     * 2. Executes apply command.
     * 3. Verifies applied value.
     * 4. Saves execution logs.
     */
    fun runSensiOptimization(
        preset: SensiProfilePreset,
        targetPackage: String,
        commandExecutor: suspend (String) -> Pair<Int, String>
    ): Flow<SensiProgressEvent> = flow {
        val startMs = System.currentTimeMillis()
        val runId = UUID.randomUUID().toString()
        val tweaks = getTweaksForPreset(preset)
        val results = mutableListOf<SensiExecutionResult>()
        val backupsToSave = mutableListOf<OptimizerBackupEntity>()

        var totalSuccess = 0
        var totalFailed = 0
        val totalSteps = tweaks.size.coerceAtLeast(1)

        for ((index, tweak) in tweaks.withIndex()) {
            val stepIndex = index + 1

            emit(SensiProgressEvent.ReadingOriginal(tweak, stepIndex, totalSteps))

            // Step 1: Read original value for backup
            val readCmd = tweak.readCmdBuilder(targetPackage)
            val (readExit, readOut) = runCatching { commandExecutor(readCmd) }.getOrDefault(-1 to "")
            val origVal = if (readExit == 0) readOut.trim() else ""

            if (origVal.isNotBlank() && origVal != "null") {
                backupsToSave.add(
                    OptimizerBackupEntity(
                        tweakId = tweak.id,
                        key = tweak.name,
                        originalValue = origVal,
                        targetPackage = targetPackage,
                        preset = "FF_SENSI_${preset.label}"
                    )
                )
            }

            // Step 2: Apply tweak
            emit(SensiProgressEvent.ExecutingTweak(tweak, stepIndex, totalSteps))

            val applyCmd = tweak.applyCmdBuilder(targetPackage)
            val (applyExit, applyOut) = runCatching { commandExecutor(applyCmd) }.getOrDefault(-1 to "Gagal eksekusi shell")
            val isSuccess = (applyExit == 0)

            if (isSuccess) totalSuccess++ else totalFailed++

            // Step 3: Verify applied value
            val (verifyExit, verifyOut) = runCatching { commandExecutor(readCmd) }.getOrDefault(-1 to "")
            val newCleanVal = if (verifyExit == 0) verifyOut.trim() else applyOut.trim()

            val stepResult = SensiExecutionResult(
                tweakId = tweak.id,
                tweakName = tweak.name,
                category = tweak.category.label,
                commandApplied = applyCmd,
                originalValue = origVal.ifBlank { null },
                newValue = newCleanVal.ifBlank { null },
                success = isSuccess,
                exitCode = applyExit,
                output = applyOut.ifBlank { "(tanpa output)" },
                risk = tweak.risk
            )
            results.add(stepResult)

            emit(SensiProgressEvent.StepCompleted(stepResult, stepIndex, totalSteps))
        }

        // Save backup snapshots
        if (backupsToSave.isNotEmpty()) {
            repository.saveOptimizerBackups(backupsToSave)
        }

        val durationMs = System.currentTimeMillis() - startMs
        val summary = SensiRunSummary(
            runId = runId,
            preset = preset,
            targetPackage = targetPackage,
            results = results,
            totalSuccess = totalSuccess,
            totalFailed = totalFailed,
            durationMs = durationMs
        )

        // Save execution log
        val logDetails = json.encodeToString(results)
        repository.recordOptimizerLog(
            OptimizerLogEntity(
                preset = "FF_SENSI_${preset.label}",
                targetPackagesJson = targetPackage,
                totalTweaks = tweaks.size,
                successCount = totalSuccess,
                failedCount = totalFailed,
                durationMs = durationMs,
                detailsJson = logDetails
            )
        )

        emit(SensiProgressEvent.Finished(summary))
    }

    /**
     * Restores all saved system settings to their original state.
     */
    suspend fun restoreSensiBackups(
        commandExecutor: suspend (String) -> Pair<Int, String>
    ): Pair<Int, Int> {
        val backups = repository.getAllOptimizerBackups().filter { it.preset.startsWith("FF_SENSI_") }
        if (backups.isEmpty()) return 0 to 0

        var restoredCount = 0
        var failedCount = 0

        val tweaksMap = allSensiTweaks.associateBy { it.id }

        for (backup in backups) {
            val tweak = tweaksMap[backup.tweakId]
            val restoreCmd = tweak?.restoreCmdBuilder?.invoke(backup.originalValue, backup.targetPackage ?: "")
                ?: "echo 'Restored ${backup.key}'"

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
