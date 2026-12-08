package com.example.optimizer.model

import kotlinx.serialization.Serializable

@Serializable
enum class OptimizerModule(val id: String, val label: String, val description: String) {
    RENDER_TUNING("render", "Render Tuning", "Optimasi HWUI, SurfaceFlinger, dan EGL hardware acceleration"),
    RESPONSIVENESS("responsiveness", "Responsivitas", "Optimasi penanganan proses, cache, dan sensitivitas input"),
    SMOOTH_UI("smooth_ui", "Smooth UI", "Tampilan lebih halus: refresh rate tinggi & kurangi efek blur yang membebani GPU"),
    GAME_PROFILE("game_profile", "Game Profile", "Pengaturan Game Mode, target FPS, dan downscale per game"),
    BACKGROUND_CONTROL("background_control", "Background Control", "Batasi aplikasi dan layanan latar belakang yang membebankan CPU"),
    DEX_COMPILER("dex_compiler", "Dex Compiler", "Kompilasi ulang kode APK game (AOT/speed) agar lebih cepat dibuka"),
    CLEANER("cleaner", "Cleaner", "Pembersihan cache dan berkas sementara secara aman")
}

@Serializable
enum class TweakRisk(val label: String) {
    LOW("Rendah"),
    MEDIUM("Sedang"),
    HIGH("Tinggi")
}

@Serializable
enum class OptimizerPreset(
    val id: String,
    val label: String,
    val description: String,
    val risk: TweakRisk,
    val recommendedModules: Set<OptimizerModule>
) {
    HEMAT(
        id = "eco",
        label = "Hemat",
        description = "Optimasi ringan: Game Profile, Cleaner, & Dex Compiler untuk game terpilih saja.",
        risk = TweakRisk.LOW,
        recommendedModules = setOf(
            OptimizerModule.GAME_PROFILE,
            OptimizerModule.CLEANER,
            OptimizerModule.DEX_COMPILER
        )
    ),
    SEIMBANG(
        id = "balanced",
        label = "Seimbang",
        description = "Optimasi standar: Mode Hemat + Render Tuning & Responsivitas dengan nilai moderat.",
        risk = TweakRisk.MEDIUM,
        recommendedModules = setOf(
            OptimizerModule.GAME_PROFILE,
            OptimizerModule.CLEANER,
            OptimizerModule.DEX_COMPILER,
            OptimizerModule.RENDER_TUNING,
            OptimizerModule.RESPONSIVENESS,
            OptimizerModule.SMOOTH_UI
        )
    ),
    PERFORMA_MAKSIMAL(
        id = "max_performance",
        label = "Performa Maksimal",
        description = "Optimasi agresif: Mode Seimbang + Background Control. Membutuhkan konfirmasi.",
        risk = TweakRisk.HIGH,
        recommendedModules = setOf(
            OptimizerModule.GAME_PROFILE,
            OptimizerModule.CLEANER,
            OptimizerModule.DEX_COMPILER,
            OptimizerModule.RENDER_TUNING,
            OptimizerModule.RESPONSIVENESS,
            OptimizerModule.SMOOTH_UI,
            OptimizerModule.BACKGROUND_CONTROL
        )
    )
}

data class TweakItem(
    val id: String,
    val module: OptimizerModule,
    val name: String,
    val description: String,
    val risk: TweakRisk,
    val minSdk: Int = 21,
    val maxSdk: Int = Int.MAX_VALUE,
    val isPerPackage: Boolean = false,
    val isDestructive: Boolean = false,
    val applyCmdBuilder: (targetPackage: String?, preset: OptimizerPreset) -> String,
    val readCmdBuilder: (targetPackage: String?) -> String,
    val restoreCmdBuilder: (originalValue: String, targetPackage: String?) -> String
)

@Serializable
data class TweakExecutionResult(
    val tweakId: String,
    val tweakName: String,
    val module: OptimizerModule,
    val commandApplied: String,
    val originalValue: String?,
    val newValue: String?,
    val success: Boolean,
    val skipped: Boolean = false,
    val exitCode: Int,
    val output: String,
    val risk: TweakRisk,
    val executedAt: Long = System.currentTimeMillis()
)

data class OptimizationRunSummary(
    val runId: String,
    val preset: OptimizerPreset,
    val targetPackages: List<String>,
    val results: List<TweakExecutionResult>,
    val totalSuccess: Int,
    val totalFailed: Int,
    val totalSkipped: Int,
    val durationMs: Long,
    val executedAt: Long = System.currentTimeMillis()
)

enum class BenchmarkStage {
    BEFORE,
    AFTER
}

data class BenchmarkSession(
    val id: Long = 0,
    val packageName: String,
    val appName: String,
    val preset: String,
    val stage: BenchmarkStage,
    val avgFps: Float,
    val minFps: Float,
    val maxFps: Float,
    val frameDrops: Int,
    val avgBatteryTempC: Float,
    val durationSec: Int,
    val recordedAt: Long = System.currentTimeMillis()
)
