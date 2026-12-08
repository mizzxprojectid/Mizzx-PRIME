package com.example.tweak

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

enum class SupportStatus {
    FULL_SUPPORT,      // Android 11+, ANGLE ada, GPU Adreno/mendukung penuh
    PARTIAL_SUPPORT,   // ANGLE ada tapi GPU Mali/Exynos (efek tergantung game)
    LIGHT_MODE_ONLY,   // ANGLE tidak ada, tapi Android 12+ (bisa pakai Mode Ringan downscale)
    UNSUPPORTED        // Android < 11 dan tidak ada ANGLE maupun cmd game
}

data class DeviceTweakCompatibility(
    val status: SupportStatus,
    val sdkVersion: Int,
    val gpuRenderer: String,
    val hasAnglePackage: Boolean,
    val supportsLodProp: Boolean,
    val supportsGameDownscale: Boolean,
    val statusTitle: String,
    val statusMessage: String
)

object TextureCompatibilityChecker {

    // Daftar package name resmi driver ANGLE di berbagai merek HP (AOSP, Samsung, Xiaomi, BBK)
    private val KNOWN_ANGLE_PACKAGES = listOf(
        "com.android.angle",
        "org.chromium.angle",
        "com.sec.android.angle",
        "com.qualcomm.qti.angle"
    )

    /**
     * Mengecek kompabilitas perangkat user.
     * @param context Context aplikasi
     * @param runShell Fungsi eksekutor shell UID 2000 milikmu yang mengembalikan output string
     */
    suspend fun checkCompatibility(
        context: Context,
        runShell: suspend (String) -> String
    ): DeviceTweakCompatibility {
        val sdk = Build.VERSION.SDK_INT

        // 1. Cek keberadaan paket driver ANGLE lewat PackageManager
        val hasAnglePm = KNOWN_ANGLE_PACKAGES.any { pkg ->
            isPackageInstalled(context.packageManager, pkg)
        }

        // Cadangan: cek via shell jika ROM menyembunyikan paket sistem dari PackageManager
        val hasAngleShell = if (!hasAnglePm) {
            val pmOutput = runShell("pm list packages | grep -i angle")
            pmOutput.contains("angle", ignoreCase = true)
        } else {
            true
        }
        val hasAngle = hasAnglePm || hasAngleShell

        // 2. Cek jenis GPU (Adreno vs Mali vs PowerVR)
        val hardwareInfo = runShell("getprop ro.hardware.egl").trim().ifEmpty {
            runShell("dumpsys SurfaceFlinger | grep -i GLES").trim()
        }
        val isAdreno = hardwareInfo.contains("adreno", ignoreCase = true)
        val isMali = hardwareInfo.contains("mali", ignoreCase = true)

        // 3. Uji tulis-baca properti LOD Bias di shell UID 2000
        val currentLod = runShell("getprop debug.hwui.texture_lod_bias").trim()
        val testValue = if (currentLod.isEmpty()) "0" else currentLod
        val propTestOut = runShell("setprop debug.hwui.texture_lod_bias $testValue 2>&1")
        val canWriteLodProp = !propTestOut.contains("Failed", ignoreCase = true) &&
                !propTestOut.contains("denied", ignoreCase = true)

        // 4. Cek dukungan Mode Ringan (cmd game downscale mulai Android 12 / API 31)
        val supportsDownscale = sdk >= Build.VERSION_CODES.S

        // 5. Tentukan kesimpulan status & pesan untuk ditampilkan di UI
        return when {
            sdk >= Build.VERSION_CODES.R && hasAngle && canWriteLodProp && isAdreno -> {
                DeviceTweakCompatibility(
                    status = SupportStatus.FULL_SUPPORT,
                    sdkVersion = sdk,
                    gpuRenderer = "Adreno ($hardwareInfo)",
                    hasAnglePackage = true,
                    supportsLodProp = true,
                    supportsGameDownscale = supportsDownscale,
                    statusTitle = "Didukung Penuh",
                    statusMessage = "Perangkat menggunakan GPU Adreno & driver ANGLE. Tekstur kotak-kotak dan Piksel Tajam siap digunakan."
                )
            }

            sdk >= Build.VERSION_CODES.R && hasAngle && canWriteLodProp -> {
                val gpuLabel = if (isMali) "Mali" else hardwareInfo.ifEmpty { "Standard GPU" }
                DeviceTweakCompatibility(
                    status = SupportStatus.PARTIAL_SUPPORT,
                    sdkVersion = sdk,
                    gpuRenderer = gpuLabel,
                    hasAnglePackage = true,
                    supportsLodProp = true,
                    supportsGameDownscale = supportsDownscale,
                    statusTitle = "Didukung Sebagian ($gpuLabel)",
                    statusMessage = "Driver ANGLE tersedia, namun beberapa game di GPU $gpuLabel mungkin mengunci ketajaman piksel. Gunakan Mode Ringan jika tekstur tidak berubah."
                )
            }

            supportsDownscale -> {
                DeviceTweakCompatibility(
                    status = SupportStatus.LIGHT_MODE_ONLY,
                    sdkVersion = sdk,
                    gpuRenderer = hardwareInfo.ifEmpty { "Unknown" },
                    hasAnglePackage = false,
                    supportsLodProp = canWriteLodProp,
                    supportsGameDownscale = true,
                    statusTitle = "Hanya Mendukung Mode Ringan",
                    statusMessage = "HP ini tidak menyertakan driver ANGLE untuk tekstur kotak-kotak, tetapi kamu tetap bisa memakai tab Mode Ringan (skala resolusi)."
                )
            }

            else -> {
                DeviceTweakCompatibility(
                    status = SupportStatus.UNSUPPORTED,
                    sdkVersion = sdk,
                    gpuRenderer = hardwareInfo.ifEmpty { "Unknown" },
                    hasAnglePackage = false,
                    supportsLodProp = false,
                    supportsGameDownscale = false,
                    statusTitle = "Tidak Didukung Perangkat",
                    statusMessage = "Membutuhkan minimal Android 11 dengan driver ANGLE atau Android 12+ untuk Mode Ringan."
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
