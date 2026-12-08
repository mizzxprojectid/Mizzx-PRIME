package com.example.tweak

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

enum class SupportStatus {
    FULL_SUPPORT,      // Android 11+, GPU Adreno + ANGLE aktif (Tekstur & Mode Ringan terbuka)
    LIGHT_MODE_ONLY,   // GPU Mali / Non-Adreno atau tanpa ANGLE, tapi Android 12+ (Otomatis ke Mode Ringan)
    UNSUPPORTED        // Android < 11 / < 12 tanpa dukungan keduanya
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

        // 1. Cek paket driver ANGLE
        val hasAnglePm = KNOWN_ANGLE_PACKAGES.any { isPackageInstalled(context.packageManager, it) }
        val hasAngleShell = if (!hasAnglePm) {
            runShell("pm list packages | grep -i angle").contains("angle", ignoreCase = true)
        } else {
            true
        }
        val hasAngle = hasAnglePm || hasAngleShell

        // 2. Deteksi jenis GPU (Adreno vs Mali)
        val eglProp = runShell("getprop ro.hardware.egl").trim()
        val glesInfo = runShell("dumpsys SurfaceFlinger | grep -i GLES").trim()
        val combinedGpu = "$eglProp $glesInfo".trim()

        val isAdreno = combinedGpu.contains("adreno", ignoreCase = true)
        val isMali = combinedGpu.contains("mali", ignoreCase = true)

        // 3. Uji akses tulis properti LOD Bias di UID 2000
        val currentLod = runShell("getprop debug.hwui.texture_lod_bias").trim()
        val testValue = currentLod.ifEmpty { "0" }
        val propTestOut = runShell("setprop debug.hwui.texture_lod_bias $testValue 2>&1")
        val canWriteLodProp = !propTestOut.contains("Failed", ignoreCase = true) &&
                !propTestOut.contains("denied", ignoreCase = true)

        // 4. Cek dukungan Mode Ringan (cmd game --downscale mulai Android 12 / API 31)
        val supportsDownscale = sdk >= Build.VERSION_CODES.S

        // 5. Penentuan status: hanya GPU Adreno + ANGLE yang membuka fitur Tekstur Kotak-Kotak
        return when {
            sdk >= Build.VERSION_CODES.R && hasAngle && canWriteLodProp && isAdreno -> {
                DeviceTweakCompatibility(
                    status = SupportStatus.FULL_SUPPORT,
                    sdkVersion = sdk,
                    gpuRenderer = "Adreno",
                    canUseTextureTweak = true,
                    canUseLightMode = supportsDownscale,
                    statusTitle = "Didukung Penuh (Adreno)",
                    statusMessage = "Perangkat mendukung modifikasi tekstur kotak-kotak dan Mode Ringan."
                )
            }

            supportsDownscale -> {
                val gpuName = when {
                    isMali -> "Mali"
                    eglProp.isNotEmpty() -> eglProp
                    else -> "Non-Adreno"
                }
                DeviceTweakCompatibility(
                    status = SupportStatus.LIGHT_MODE_ONLY,
                    sdkVersion = sdk,
                    gpuRenderer = gpuName,
                    canUseTextureTweak = false, // Kunci tab Tekstur untuk Mali / Non-Adreno
                    canUseLightMode = true,
                    statusTitle = "Dialihkan ke Mode Ringan (GPU $gpuName)",
                    statusMessage = "GPU $gpuName tidak mendukung injeksi tekstur kotak-kotak via ANGLE. Sistem otomatis menggunakan Mode Ringan (downscale resolusi) agar FPS lebih stabil."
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
                    statusMessage = "Perangkat ini membutuhkan GPU Adreno (Android 11+) untuk tekstur kotak atau Android 12+ untuk Mode Ringan."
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
