package com.example.optimizer.registry

import android.os.Build
import com.example.optimizer.model.OptimizerModule
import com.example.optimizer.model.OptimizerPreset
import com.example.optimizer.model.TweakItem
import com.example.optimizer.model.TweakRisk

object GameOptimizerRegistry {

    val allTweaks: List<TweakItem> = listOf(
        // === RENDER TUNING ===
        TweakItem(
            id = "render.hwui.force_async",
            module = OptimizerModule.RENDER_TUNING,
            name = "HWUI Force Async Render",
            description = "Mengaktifkan eksekusi rendering UI secara asinkron untuk mengurangi frame stutter.",
            risk = TweakRisk.LOW,
            minSdk = 26,
            applyCmdBuilder = { _, _ -> "setprop debug.hwui.force_async true" },
            readCmdBuilder = { "getprop debug.hwui.force_async" },
            restoreCmdBuilder = { orig, _ ->
                if (orig.isBlank()) "setprop debug.hwui.force_async \"\"" else "setprop debug.hwui.force_async $orig"
            }
        ),
        TweakItem(
            id = "render.sf.latch_unsignaled",
            module = OptimizerModule.RENDER_TUNING,
            name = "SurfaceFlinger Unsignaled Latch",
            description = "Memungkinkan SurfaceFlinger menangkap buffer grafik segera tanpa menunggu sinyal pengunci.",
            risk = TweakRisk.LOW,
            minSdk = 29,
            applyCmdBuilder = { _, _ -> "setprop debug.sf.latch_unsignaled 1" },
            readCmdBuilder = { "getprop debug.sf.latch_unsignaled" },
            restoreCmdBuilder = { orig, _ ->
                if (orig.isBlank()) "setprop debug.sf.latch_unsignaled \"\"" else "setprop debug.sf.latch_unsignaled $orig"
            }
        ),
        TweakItem(
            id = "render.egl.hw",
            module = OptimizerModule.RENDER_TUNING,
            name = "Force Hardware EGL Acceleration",
            description = "Memaksa pustaka EGL menggunakan akselerasi GPU secara langsung.",
            risk = TweakRisk.LOW,
            minSdk = 24,
            applyCmdBuilder = { _, _ -> "setprop debug.egl.hw 1" },
            readCmdBuilder = { "getprop debug.egl.hw" },
            restoreCmdBuilder = { orig, _ ->
                if (orig.isBlank()) "setprop debug.egl.hw \"\"" else "setprop debug.egl.hw $orig"
            }
        ),
        TweakItem(
            id = "render.composition.type",
            module = OptimizerModule.RENDER_TUNING,
            name = "GPU Composition Mode",
            description = "Memaksa komposisi layar diproses penuh oleh GPU (bukan C2D/CPU).",
            risk = TweakRisk.MEDIUM,
            minSdk = 24,
            applyCmdBuilder = { _, _ -> "setprop debug.composition.type gpu" },
            readCmdBuilder = { "getprop debug.composition.type" },
            restoreCmdBuilder = { orig, _ ->
                if (orig.isBlank()) "setprop debug.composition.type \"\"" else "setprop debug.composition.type $orig"
            }
        ),
        TweakItem(
            id = "render.hwui.renderer",
            module = OptimizerModule.RENDER_TUNING,
            name = "HWUI SkiaGL Engine",
            description = "Mengoptimalkan pipeline HWUI menggunakan SkiaGL untuk konsistensi FPS.",
            risk = TweakRisk.LOW,
            minSdk = 28,
            applyCmdBuilder = { _, _ -> "setprop debug.hwui.renderer skiagl" },
            readCmdBuilder = { "getprop debug.hwui.renderer" },
            restoreCmdBuilder = { orig, _ ->
                if (orig.isBlank()) "setprop debug.hwui.renderer \"\"" else "setprop debug.hwui.renderer $orig"
            }
        ),

        // === RESPONSIVITAS ===
        TweakItem(
            id = "resp.fixed_performance",
            module = OptimizerModule.RESPONSIVENESS,
            name = "Fixed Performance Mode (CPU/GPU)",
            description = "Mengunci frekuensi CPU/GPU pada batas stabil untuk mencegah thermal throttling mendadak.",
            risk = TweakRisk.MEDIUM,
            minSdk = 30,
            applyCmdBuilder = { _, preset ->
                val enable = preset != OptimizerPreset.HEMAT
                "cmd power set-fixed-performance-mode-enabled $enable"
            },
            readCmdBuilder = { "dumpsys power | grep -i mFixedPerformanceModeEnabled | head -n 1" },
            restoreCmdBuilder = { _, _ -> "cmd power set-fixed-performance-mode-enabled false" }
        ),
        TweakItem(
            id = "resp.pointer_speed",
            module = OptimizerModule.RESPONSIVENESS,
            name = "Responsivitas Sentuhan & Pointer",
            description = "Meningkatkan sensitivitas respons geser layar sesuai preset.",
            risk = TweakRisk.LOW,
            minSdk = 24,
            applyCmdBuilder = { _, preset ->
                val speed = when (preset) {
                    OptimizerPreset.HEMAT -> 3
                    OptimizerPreset.SEIMBANG -> 5
                    OptimizerPreset.PERFORMA_MAKSIMAL -> 7
                }
                "settings put system pointer_speed $speed"
            },
            readCmdBuilder = { "settings get system pointer_speed" },
            restoreCmdBuilder = { orig, _ ->
                val v = if (orig.isBlank() || orig == "null") "0" else orig
                "settings put system pointer_speed $v"
            }
        ),
        TweakItem(
            id = "resp.cached_processes",
            module = OptimizerModule.RESPONSIVENESS,
            name = "Batas Cache Proses Latar Belakang",
            description = "Membatasi jumlah proses cache di RAM agar ruang memori game lebih lega.",
            risk = TweakRisk.MEDIUM,
            minSdk = 28,
            applyCmdBuilder = { _, preset ->
                val limit = when (preset) {
                    OptimizerPreset.HEMAT -> 32
                    OptimizerPreset.SEIMBANG -> 16
                    OptimizerPreset.PERFORMA_MAKSIMAL -> 8
                }
                "device_config put activity_manager max_cached_processes $limit"
            },
            readCmdBuilder = { "device_config get activity_manager max_cached_processes" },
            restoreCmdBuilder = { orig, _ ->
                if (orig.isBlank() || orig == "null") "device_config delete activity_manager max_cached_processes"
                else "device_config put activity_manager max_cached_processes $orig"
            }
        ),
        TweakItem(
            id = "resp.anim_fast",
            module = OptimizerModule.RESPONSIVENESS,
            name = "Skala Animasi Sistem Cepat",
            description = "Mempercepat durasi transisi jendela sistem.",
            risk = TweakRisk.LOW,
            minSdk = 21,
            applyCmdBuilder = { _, preset ->
                val scale = if (preset == OptimizerPreset.PERFORMA_MAKSIMAL) "0.25" else "0.5"
                "settings put global window_animation_scale $scale && " +
                "settings put global transition_animation_scale $scale && " +
                "settings put global animator_duration_scale $scale"
            },
            readCmdBuilder = { "settings get global window_animation_scale" },
            restoreCmdBuilder = { orig, _ ->
                val v = if (orig.isBlank() || orig == "null") "1.0" else orig
                "settings put global window_animation_scale $v && " +
                "settings put global transition_animation_scale $v && " +
                "settings put global animator_duration_scale $v"
            }
        ),

        // === SMOOTH UI ===
        TweakItem(
            id = "smooth.refresh_rate",
            module = OptimizerModule.SMOOTH_UI,
            name = "Refresh Rate Tinggi (Smooth Scroll)",
            description = "Meminta layar memakai refresh rate tertinggi yang didukung perangkat.",
            risk = TweakRisk.LOW,
            minSdk = 30,
            applyCmdBuilder = { _, preset ->
                val minHz = if (preset == OptimizerPreset.PERFORMA_MAKSIMAL) "120.0" else "90.0"
                "settings put system peak_refresh_rate 120.0 && settings put system min_refresh_rate $minHz"
            },
            readCmdBuilder = { "settings get system peak_refresh_rate" },
            restoreCmdBuilder = { orig, _ ->
                if (orig.isBlank() || orig == "null") {
                    "settings delete system peak_refresh_rate && settings delete system min_refresh_rate"
                } else {
                    "settings put system peak_refresh_rate $orig && settings delete system min_refresh_rate"
                }
            }
        ),
        TweakItem(
            id = "smooth.disable_blur",
            module = OptimizerModule.SMOOTH_UI,
            name = "Kurangi Efek Blur Jendela",
            description = "Menonaktifkan blur/transparansi jendela sistem (Android 12+) untuk meringankan beban GPU.",
            risk = TweakRisk.LOW,
            minSdk = 31,
            applyCmdBuilder = { _, _ -> "settings put global disable_window_blurs 1" },
            readCmdBuilder = { "settings get global disable_window_blurs" },
            restoreCmdBuilder = { orig, _ ->
                if (orig.isBlank() || orig == "null") "settings delete global disable_window_blurs"
                else "settings put global disable_window_blurs $orig"
            }
        ),

        // === GAME PROFILE (PER PACKAGE) ===
        TweakItem(
            id = "game.mode.performance",
            module = OptimizerModule.GAME_PROFILE,
            name = "Game Mode Performance (Per App)",
            description = "Mengaktifkan profil Game Mode Android untuk setiap game yang dipilih.",
            risk = TweakRisk.LOW,
            minSdk = 31,
            isPerPackage = true,
            applyCmdBuilder = { pkg, preset ->
                val mode = if (preset == OptimizerPreset.HEMAT) "standard" else "performance"
                "cmd game mode $mode $pkg"
            },
            readCmdBuilder = { pkg ->
                if (!pkg.isNullOrBlank()) "cmd game mode $pkg" else "echo 'standard'"
            },
            restoreCmdBuilder = { _, pkg ->
                if (!pkg.isNullOrBlank()) "cmd game mode standard $pkg" else "echo 'Restored'"
            }
        ),
        TweakItem(
            id = "game.fps.target",
            module = OptimizerModule.GAME_PROFILE,
            name = "Override Frame Rate Game",
            description = "Mengatur target FPS pada Game Manager Android (60 FPS / 90 FPS).",
            risk = TweakRisk.LOW,
            minSdk = 33,
            isPerPackage = true,
            applyCmdBuilder = { pkg, preset ->
                val fps = if (preset == OptimizerPreset.PERFORMA_MAKSIMAL) 90 else 60
                // Gunakan mode 2 (performance) agar didukung Android 13-16
                "cmd game set --mode 2 --fps $fps $pkg 2>/dev/null || cmd game set --fps $fps $pkg"
            },
            readCmdBuilder = { pkg ->
                if (!pkg.isNullOrBlank()) "cmd game mode $pkg" else "echo 'standard'"
            },
            restoreCmdBuilder = { _, pkg ->
                if (!pkg.isNullOrBlank()) "cmd game reset $pkg" else "echo 'Restored'"
            }
        ),

        // === BACKGROUND CONTROL ===
        TweakItem(
            id = "bg.standby_bucket_active",
            module = OptimizerModule.BACKGROUND_CONTROL,
            name = "Prioritas Status Standby Game (Active)",
            description = "Memastikan game tidak dibatasi oleh penghemat baterai App Standby / Doze.",
            risk = TweakRisk.MEDIUM,
            minSdk = 28,
            isPerPackage = true,
            applyCmdBuilder = { pkg, _ -> "am set-standby-bucket $pkg active" },
            readCmdBuilder = { pkg ->
                if (!pkg.isNullOrBlank()) "am get-standby-bucket $pkg" else "echo 'active'"
            },
            restoreCmdBuilder = { _, pkg ->
                if (!pkg.isNullOrBlank()) "am set-standby-bucket $pkg working_set" else "echo 'Restored'"
            }
        ),
        TweakItem(
            id = "bg.kill_background",
            module = OptimizerModule.BACKGROUND_CONTROL,
            name = "Hentikan Proses Latar Belakang Non-Sistem",
            description = "Membebaskan CPU & RAM dari aplikasi latar belakang yang tidak aktif.",
            risk = TweakRisk.MEDIUM,
            minSdk = 24,
            applyCmdBuilder = { _, _ -> "am kill-all" },
            readCmdBuilder = { "cat /proc/meminfo | grep MemAvailable" },
            restoreCmdBuilder = { _, _ -> "echo 'Proses latar belakang akan berjalan normal kembali secara otomatis.'" }
        ),

        // === DEX COMPILER (PER PACKAGE) ===
        TweakItem(
            id = "dex.compile.speed",
            module = OptimizerModule.DEX_COMPILER,
            name = "Kompilasi AOT Dex (Mode Speed)",
            description = "Mengompilasi ulang bytecode APK game ke kode mesin native agar loading lebih cepat.",
            risk = TweakRisk.LOW,
            minSdk = 24,
            isPerPackage = true,
            applyCmdBuilder = { pkg, preset ->
                val mode = if (preset == OptimizerPreset.HEMAT) "speed-profile" else "speed"
                "cmd package compile -m $mode -f $pkg"
            },
            readCmdBuilder = { pkg ->
                if (!pkg.isNullOrBlank()) "dumpsys package $pkg | grep -E \"dexopt|compilation\" | head -n 2" else "echo 'unknown'"
            },
            restoreCmdBuilder = { _, pkg ->
                if (!pkg.isNullOrBlank()) "cmd package compile --reset $pkg" else "echo 'Restored'"
            }
        ),

        // === CLEANER ===
        TweakItem(
            id = "cleaner.trim_caches",
            module = OptimizerModule.CLEANER,
            name = "Pemangkasan Cache Aplikasi",
            description = "Membersihkan cache sementara sistem tanpa menghapus data akun/game.",
            risk = TweakRisk.LOW,
            minSdk = 21,
            applyCmdBuilder = { _, preset ->
                val size = if (preset == OptimizerPreset.PERFORMA_MAKSIMAL) "1G" else "512M"
                "pm trim-caches $size"
            },
            readCmdBuilder = { "df -h /data | grep -v Filesystem" },
            restoreCmdBuilder = { _, _ -> "echo 'Pembersihan tidak perlu dipulihkan.'" }
        ),
        TweakItem(
            id = "cleaner.tmp_trace_files",
            module = OptimizerModule.CLEANER,
            name = "Pembersihan Jejak Temp & Trace",
            description = "Menghapus sisa berkas log trace sementara di /data/local/tmp.",
            risk = TweakRisk.MEDIUM,
            isDestructive = true,
            minSdk = 24,
            applyCmdBuilder = { _, _ -> "rm -rf /data/local/tmp/*trace* /data/local/tmp/*.tmp 2>/dev/null || true" },
            readCmdBuilder = { "ls -la /data/local/tmp | head -n 5" },
            restoreCmdBuilder = { _, _ -> "echo 'Pembersihan temporary tidak perlu dipulihkan.'" }
        )
    )

    fun getTweaksForPreset(preset: OptimizerPreset, selectedModules: Set<OptimizerModule>): List<TweakItem> {
        val currentSdk = if (Build.VERSION.SDK_INT == 0) 33 else Build.VERSION.SDK_INT
        return allTweaks.filter { tweak ->
            tweak.module in selectedModules &&
            currentSdk >= tweak.minSdk
        }
    }
}
