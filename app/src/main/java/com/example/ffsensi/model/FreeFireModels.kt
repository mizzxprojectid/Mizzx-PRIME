package com.example.ffsensi.model

import com.example.optimizer.model.TweakRisk
import kotlinx.serialization.Serializable

object FreeFirePackages {
    const val FREE_FIRE = "com.dts.freefireth"
    const val FREE_FIRE_MAX = "com.dts.freefiremax"

    const val FF_MAIN_ACTIVITY = "com.dts.freefireth.FFMainActivity"
    const val FF_MAX_MAIN_ACTIVITY = "com.dts.freefireth.FFMainActivity" // Max also uses FFMainActivity
}

@Serializable
data class FreeFireApp(
    val packageName: String,
    val appName: String,
    val isInstalled: Boolean,
    val versionName: String? = null,
    val isMaxEdition: Boolean = false,
    val installPath: String? = null
)

@Serializable
enum class SensiProfilePreset(
    val id: String,
    val label: String,
    val description: String,
    val risk: TweakRisk
) {
    NYAMAN(
        id = "nyaman",
        label = "Nyaman",
        description = "Animasi dimatikan, penyesuaian waktu tekan-lama & kecepatan pointer, pembersihan cache game.",
        risk = TweakRisk.LOW
    ),
    SEIMBANG(
        id = "seimbang",
        label = "Seimbang",
        description = "Mode Nyaman + Game Mode Performance (cmd game mode) + akselerasi responsivitas sentuhan.",
        risk = TweakRisk.MEDIUM
    ),
    PERFORMA(
        id = "performa",
        label = "Performa",
        description = "Mode Seimbang + pembatasan cache proses latar belakang yang aman. Pemantauan suhu aktif.",
        risk = TweakRisk.HIGH
    )
}

enum class SensiTweakCategory(val label: String) {
    GAME_DETECTOR("Game Detector"),
    GAME_MODE("Game Mode Manager"),
    TOUCH_TUNING("Touch Tuning"),
    DISPLAY_SMOOTHNESS("Display Smoothness"),
    SAFE_CLEANER("Safe Cleaner"),
    BACKGROUND_CONTROL("Background Control")
}

data class SensiTweakItem(
    val id: String,
    val category: SensiTweakCategory,
    val name: String,
    val description: String,
    val risk: TweakRisk,
    val minSdk: Int = 21,
    val maxSdk: Int = 36,
    val applyCmdBuilder: (targetPackage: String) -> String,
    val readCmdBuilder: (targetPackage: String) -> String,
    val restoreCmdBuilder: (originalValue: String, targetPackage: String) -> String
)

@Serializable
data class SensiExecutionResult(
    val tweakId: String,
    val tweakName: String,
    val category: String,
    val commandApplied: String,
    val originalValue: String?,
    val newValue: String?,
    val success: Boolean,
    val exitCode: Int,
    val output: String,
    val risk: TweakRisk,
    val executedAt: Long = System.currentTimeMillis()
)

@Serializable
data class SensiRunSummary(
    val runId: String,
    val preset: SensiProfilePreset,
    val targetPackage: String,
    val results: List<SensiExecutionResult>,
    val totalSuccess: Int,
    val totalFailed: Int,
    val durationMs: Long,
    val executedAt: Long = System.currentTimeMillis()
)

@Serializable
data class SensitivityRecommendation(
    val generalSensi: Int = 96,
    val redDotSensi: Int = 92,
    val scope2xSensi: Int = 88,
    val scope4xSensi: Int = 82,
    val awmSensi: Int = 62,
    val freeLookSensi: Int = 78,
    val dpiRecommendation: Int = 420,
    val measuredTouchLatencyMs: Float = 32f,
    val touchPrecisionPercent: Float = 95f,
    val calibratedAt: Long = System.currentTimeMillis()
)

@Serializable
data class FreeFireThermalStatus(
    val batteryTempC: Float = 36.5f,
    val isThermalSafe: Boolean = true, // Thermal protection is NEVER disabled
    val statusText: String = "Normal",
    val warningMessage: String? = null
)
