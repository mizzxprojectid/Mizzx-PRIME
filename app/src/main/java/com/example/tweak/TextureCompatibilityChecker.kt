package com.example.tweak

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

enum class SupportStatus {
    FULL_SUPPORT,      // GPU Adreno (Android 11+) -> Tekstur & Mode Ringan terbuka
    LIGHT_MODE_ONLY,   // GPU Mali / Non-Adreno (Android 12+) -> Otomatis ke Mode Ringan
    UNSUPPORTED        // Perangkat lama tanpa dukungan keduanya
}

data class DeviceTweakCompatibility(
    val status: SupportStatus,
    val sdkVersion: Int,
    val gpuRenderer: String,
    val canUseTextureTweak: Boolean,
    val canUseLightMode: Boolean,
    val statusTitle: String,
    val statusMessage: String
)

object TextureCompatibilityChecker {

    private val KNOWN_ANGLE_PACKAGES = listOf(
        "com.android.angle",
        "org.chromium.angle",
        "com.sec.android.angle",
        "com.qualcomm.qti.angle"
    )

    suspend fun checkCompatibility(
        context: Context,
        runShell: suspend (String) -> String
    ): DeviceTweakCompatibility {
        val sdk = Build.VERSION.SDK_INT

        // 1. Deteksi jenis GPU (Adreno vs Mali) - tanpa pipe, difilter di sisi Kotlin
        val eglProp = runShell("getprop ro.hardware.egl").trim()
        val glesInfo = runShell("dumpsys SurfaceFlinger").lineSequence()
            .firstOrNull { it.contains("GLES:", ignoreCase = true) }
            .orEmpty()
        val combinedGpu = "$eglProp $glesInfo".trim()

        val isAdreno = combinedGpu.contains("adreno", ignoreCase = true)
        val isMali = combinedGpu.contains("mali", ignoreCase = true)

        // 2. Cek keberadaan driver ANGLE (info saja, bukan penentu utama):
        //    PackageManager -> pm list packages (tanpa pipe) -> file .so di folder egl sistem
        val hasAnglePm = KNOWN_ANGLE_PACKAGES.any { isPackageInstalled(context.packageManager, it) }
        val hasAnglePmShell = !hasAnglePm &&
                runShell("pm list packages angle").contains("angle", ignoreCase = true)
        val hasAngleLib = !hasAnglePm && !hasAnglePmShell &&
                runShell("ls /vendor/lib64/egl /system/lib64/egl 2>/dev/null")
                    .contains("angle", ignoreCase = true)
        val hasAngle = hasAnglePm || hasAnglePmShell || hasAngleLib

        // 3. Cek dukungan Mode Ringan (Android 12+ / API 31+)
        val supportsDownscale = sdk >= Build.VERSION_CODES.S

        // 4. Penentuan status: isAdreno (Android 11+) adalah penentu utama
        return when {
            sdk >= Build.VERSION_CODES.R && isAdreno -> {
                DeviceTweakCompatibility(
                    status = SupportStatus.FULL_SUPPORT,
                    sdkVersion = sdk,
                    gpuRenderer = "Adreno",
                    canUseTextureTweak = true,
                    canUseLightMode = supportsDownscale,
                    statusTitle = "Didukung Penuh (GPU Adreno)",
                    statusMessage = if (hasAngle) {
                        "GPU Adreno & driver ANGLE terdeteksi. Fitur tekstur kotak-kotak siap digunakan."
                    } else {
                        "GPU Adreno terdeteksi. Siap menerapkan modifikasi tekstur."
                    }
                )
            }

            supportsDownscale -> {
                val gpuName = when {
                    isMali -> "Mali"
                    eglProp.isNotEmpty() -> eglProp.replaceFirstChar { it.uppercase() }
                    else -> "Non-Adreno"
                }
                DeviceTweakCompatibility(
                    status = SupportStatus.LIGHT_MODE_ONLY,
                    sdkVersion = sdk,
                    gpuRenderer = gpuName,
                    canUseTextureTweak = false, // Kunci tab Tekstur untuk Mali / Non-Adreno
                    canUseLightMode = true,
                    statusTitle = "Dialihkan ke Mode Ringan (GPU $gpuName)",
                    statusMessage = "GPU $gpuName tidak mendukung injeksi tekstur kotak-kotak. Sistem otomatis menggunakan Mode Ringan (downscale resolusi) agar FPS lebih stabil."
                )
            }

            else -> {
                DeviceTweakCompatibility(
                    status = SupportStatus.UNSUPPORTED,
                    sdkVersion = sdk,
                    gpuRenderer = eglProp.ifEmpty { "Unknown" },
                    canUseTextureTweak = false,
                    canUseLightMode = false,
                    statusTitle = "Tidak Didukung Perangkat",
                    statusMessage = "Membutuhkan GPU Adreno (Android 11+) untuk tekstur kotak atau Android 12+ untuk Mode Ringan."
                )
            }
        }
    }

    private fun isPackageInstalled(pm: PackageManager, packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }
}
