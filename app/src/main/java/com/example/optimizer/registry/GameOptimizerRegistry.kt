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
            applyCmdBuilder = { "setprop debug.hwui.force_async 1" },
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
            applyCmdBuilder = { "setprop debug.sf.latch_unsignaled 1" },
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
            applyCmdBuilder = { "setprop debug.egl.hw 1" },
            readCmdBuilder = { "getprop debug.egl.hw" },
            restoreCmdBuilder = { orig, _ ->
                if (orig.isBlank()) "setprop debug.egl.hw \"\"" else "setprop debug.egl.hw $orig"
            }
        ),
        TweakItem(
            id = "render.composition.type",
            module = OptimizerModule.RENDER_TUNING,
            name = "GPU Composition Mode",
            description = "Memaksa komposisi layar diproses penuh oleh GPU (bukan perangkat lunak C2D/CPU).",
            risk = TweakRisk.MEDIUM,
            minSdk = 24,
            applyCmdBuilder = { "setprop debug.composition.type gpu" },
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
            applyCmdBuilder = { "setprop debug.hwui.renderer skiagl" },
            readCmdBuilder = { "getprop debug.hwui.renderer" },
            restoreCmdBuilder = { orig, _ ->
                if (orig.isBlank()) "setprop debug.hwui.renderer \"\"" else "setprop debug.hwui.renderer $orig"
            }
        ),

        // === RESPONSIVITAS ===
        TweakItem(
            id = "resp.touch.pressure",
            module = OptimizerModule.RESPONSIVENESS,
            name = "Sensitivitas Skala Sentuhan",
            description = "Meningkatkan pembacaan respon titik tekan layar pada pengontrol game.",
            risk = TweakRisk.LOW,
            minSdk = 26,
            applyCmdBuilder = { "setprop persist.sys.touch.pressure.scale 0.001" },
            readCmdBuilder = { "getprop persist.sys.touch.pressure.scale" },
            restoreCmdBuilder = { orig, _ ->
                if (orig.isBlank()) "setprop persist.sys.touch.pressure.scale \"\"" else "setprop persist.sys.touch.pressure.scale $orig"
            }
        ),
        TweakItem(
            id = "resp.fifo_ui",
            module = OptimizerModule.RESPONSIVENESS,
            name = "Prioritas Thread FIFO UI",
            description = "Memberikan skedul FIFO pada thread antarmuka agar input tidak tertunda oleh proses lain.",
            risk = TweakRisk.MEDIUM,
            minSdk = 28,
            applyCmdBuilder = { "setprop sys.use_fifo_ui 1" },
            readCmdBuilder = { "getprop sys.use_fifo_ui" },
            restoreCmdBuilder = { orig, _ ->
                if (orig.isBlank()) "setprop sys.use_fifo_ui \"\"" else "setprop sys.use_fifo_ui $orig"
            }
        ),
        TweakItem(
            id = "resp.cached_processes",
            module = OptimizerModule.RESPONSIVENESS,
            name = "Batas Cache Proses Moderat",
            description = "Membatasi maksimum 32 proses latar belakang (aman & mencegah lag mendadak).",
            risk = TweakRisk.MEDIUM,
            minSdk = 28,
            applyCmdBuilder = { "settings put global max_cached_processes 32" },
            readCmdBuilder = { "settings get global max_cached_processes" },
            restoreCmdBuilder = { orig, _ ->
                if (orig.isBlank() || orig == "null") "settings delete global max_cached_processes" else "settings put global max_cached_processes $orig"
            }
        ),
        TweakItem(
            id = "resp.anim_fast",
            module = OptimizerModule.RESPONSIVENESS,
            name = "Skala Animasi Cepat (0.5x)",
            description = "Mempercepat durasi pergeseran jendela dan transisi sistem.",
            risk = TweakRisk.LOW,
            minSdk = 21,
            applyCmdBuilder = {
                "settings put global window_animation_scale 0.5 && " +
                "settings put global transition_animation_scale 0.5 && " +
                "settings put global animator_duration_scale 0.5"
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
            description = "Meminta layar memakai refresh rate tertinggi yang didukung (hingga 120 Hz) agar scroll dan animasi terasa lebih halus. Baterai bisa sedikit lebih boros.",
            risk = TweakRisk.LOW,
            minSdk = 30,
            applyCmdBuilder = {
                "settings put system peak_refresh_rate 120.0 && " +
                "settings put system min_refresh_rate 90.0"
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
            description = "Menonaktifkan blur/transparansi jendela sistem (Android 12+) untuk meringankan GPU dan mencegah frame drop di panel & notifikasi.",
            risk = TweakRisk.LOW,
            minSdk = 31,
            applyCmdBuilder = { "settings put global disable_window_blurs 1" },
            readCmdBuilder = { "settings get global disable_window_blurs" },
            restoreCmdBuilder = { orig, _ ->
                if (orig.isBlank() || orig == "null") "settings delete global disable_window_blurs"
                else "settings put global disable_window_blurs $orig"
            }
        ),

        // === GAME PROFILE ===
        TweakItem(
            id = "game.mode.performance",
            module = OptimizerModule.GAME_PROFILE,
            name = "Game Mode Performance (Per App)",
            description = "Mengaktifkan profil Performa Game Service Android (cmd game mode performance) untuk game terpilih.",
            risk = TweakRisk.LOW,
            minSdk = 31,
            applyCmdBuilder = { pkg ->
                if (!pkg.isNullOrBlank()) "cmd game mode performance $pkg" else "echo 'Skipped: Pilih game terpilih'"
            },
            readCmdBuilder = { pkg ->
                if (!pkg.isNullOrBlank()) "cmd game mode $pkg" else "echo 'standard'"
            },
            restoreCmdBuilder = { _, pkg ->
                if (!pkg.isNullOrBlank()) "cmd game mode standard $pkg" else "echo 'Restored'"
            }
        ),
        TweakItem(
            id = "game.fps.target60",
            module = OptimizerModule.GAME_PROFILE,
            name = "Target Frame Rate (60 FPS)",
            description = "Mengatur target frekuensi gambar ke 60 FPS pada game terpilih.",
            risk = TweakRisk.LOW,
            minSdk = 31,
            applyCmdBuilder = { pkg ->
                if (!pkg.isNullOrBlank()) "cmd game set --fps 60 $pkg" else "echo 'Skipped'"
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
            description = "Memastikan game yang dipilih tidak dibatasi oleh penghemat baterai Doze.",
            risk = TweakRisk.MEDIUM,
            minSdk = 28,
            applyCmdBuilder = { pkg ->
                if (!pkg.isNullOrBlank()) "am set-standby-bucket $pkg ACTIVE" else "echo 'Skipped'"
            },
            readCmdBuilder = { pkg ->
                if (!pkg.isNullOrBlank()) "am get-standby-bucket $pkg" else "echo 'ACTIVE'"
            },
            restoreCmdBuilder = { _, pkg ->
                if (!pkg.isNullOrBlank()) "am set-standby-bucket $pkg WORKING_SET" else "echo 'Restored'"
            }
        ),
        TweakItem(
            id = "bg.gms_limit_temporary",
            module = OptimizerModule.BACKGROUND_CONTROL,
            name = "Batasi Layanan GMS Latar Belakang (Sementara)",
            description = "Hanya aktif di preset Performa Maksimal. Menonaktifkan layanan pemeta latar belakang Google Play Services secara terbatas.",
            risk = TweakRisk.HIGH,
            minSdk = 26,
            isDestructive = false,
            applyCmdBuilder = { "cmd appops set com.google.android.gms RUN_IN_BACKGROUND ignore" },
            readCmdBuilder = { "cmd appops get com.google.android.gms RUN_IN_BACKGROUND" },
            restoreCmdBuilder = { _, _ -> "cmd appops set com.google.android.gms RUN_IN_BACKGROUND allow" }
        ),

        // === DEX COMPILER ===
        TweakItem(
            id = "dex.compile.speed",
            module = OptimizerModule.DEX_COMPILER,
            name = "Kompilasi AOT Dex (Mode Speed)",
            description = "Mengompilasi ulang berkas bytecode APK game ke kode mesin native untuk membuka game lebih cepat.",
            risk = TweakRisk.LOW,
            minSdk = 24,
            applyCmdBuilder = { pkg ->
                if (!pkg.isNullOrBlank()) "cmd package compile -m speed -f $pkg" else "echo 'Skipped'"
            },
            readCmdBuilder = { pkg ->
                if (!pkg.isNullOrBlank()) "dumpsys package $pkg | grep -E \"dexopt|compilation\" | head -n 3" else "echo 'unknown'"
            },
            restoreCmdBuilder = { _, pkg ->
                if (!pkg.isNullOrBlank()) "cmd package compile --reset $pkg" else "echo 'Restored'"
            }
        ),

        // === CLEANER ===
        TweakItem(
            id = "cleaner.trim_caches",
            module = OptimizerModule.CLEANER,
            name = "Pemangkasan Cache Aplikasi (512MB)",
            description = "Membersihkan cache sistem dan file sementara tanpa menghapus data penting.",
            risk = TweakRisk.LOW,
            minSdk = 21,
            applyCmdBuilder = { "pm trim-caches 512M" },
            readCmdBuilder = { "df -h /data | grep -v Filesystem" },
            restoreCmdBuilder = { _, _ -> "echo 'Pembersihan tidak perlu dipulihkan.'" }
        ),
        TweakItem(
            id = "cleaner.tmp_trace_files",
            module = OptimizerModule.CLEANER,
            name = "Pembersihan Jejak Temp & Trace",
            description = "Menghapus sisa berkas log trace dan cache thumbnail sementara di /data/local/tmp.",
            risk = TweakRisk.HIGH,
            isDestructive = true,
            minSdk = 24,
            applyCmdBuilder = { "rm -rf /data/local/tmp/*trace* /data/local/tmp/*.tmp 2>/dev/null || true" },
            readCmdBuilder = { "ls -la /data/local/tmp | head -n 5" },
            restoreCmdBuilder = { _, _ -> "echo 'Pembersihan temporary tidak perlu dipulihkan.'" }
        )
    )

    fun getTweaksForPreset(preset: OptimizerPreset, selectedModules: Set<OptimizerModule>): List<TweakItem> {
        val currentSdk = if (Build.VERSION.SDK_INT == 0) 33 else Build.VERSION.SDK_INT
        return allTweaks.filter { tweak ->
            tweak.module in selectedModules &&
            currentSdk >= tweak.minSdk &&
            currentSdk <= tweak.maxSdk
        }
    }
}
