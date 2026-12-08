package com.example.optimizer

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class GamingDnsPreset(val label: String, val host: String?) {
    AUTO("Auto", null),
    CLOUDFLARE("Cloudflare", "1dot1dot1dot1.cloudflare-dns.com"),
    GOOGLE("Google", "dns.google"),
    ADGUARD("AdGuard", "dns.adguard-dns.com")
}

data class TouchBoostConfig(
    val pointerSpeed: Int = 7,         // -7 sampai 7 (7 = paling responsif)
    val longPressTimeoutMs: Int = 200  // 150 sampai 500 ms (bawaan Android ~400ms)
)

object ProGamingFeaturesEngine {

    /**
     * 1. TOUCH & RESPONSE BOOST (Pointer Speed + Touch Responsiveness)
     */
    fun buildApplyTouchBoostCommand(config: TouchBoostConfig): String {
        val speed = config.pointerSpeed.coerceIn(-7, 7)
        val timeout = config.longPressTimeoutMs.coerceIn(150, 500)
        return listOf(
            "settings put system pointer_speed $speed",
            "settings put secure long_press_timeout $timeout",
            "settings put secure multi_press_timeout 200"
        ).joinToString(" && ")
    }

    fun buildResetTouchBoostCommand(): String {
        return listOf(
            "settings put system pointer_speed 0",
            "settings put secure long_press_timeout 400",
            "settings put secure multi_press_timeout 300"
        ).joinToString(" && ")
    }

    /**
     * 2. BACKGROUND APP FREEZER (Bekukan & Pulihkan Aplikasi Latar Belakang)
     */
    fun buildFreezeAppsCommand(packages: Set<String>, ownPackage: String): String {
        val targets = packages.filter { it.isNotBlank() && it != ownPackage }
        if (targets.isEmpty()) return "echo no_targets"

        return targets.joinToString(" && ") { pkg ->
            "cmd appops set $pkg RUN_IN_BACKGROUND ignore && am force-stop $pkg"
        }
    }

    fun buildUnfreezeAppsCommand(packages: Set<String>): String {
        val targets = packages.filter { it.isNotBlank() }
        if (targets.isEmpty()) return "echo no_targets"

        return targets.joinToString(" && ") { pkg ->
            "cmd appops set $pkg RUN_IN_BACKGROUND allow"
        }
    }

    /**
     * 3. NETWORK PING STABILIZER (Private DNS Switcher tanpa VPN)
     */
    fun buildDnsSwitchCommand(preset: GamingDnsPreset): String {
        return if (preset.host == null) {
            "settings put global private_dns_mode opportunistic"
        } else {
            "settings put global private_dns_mode hostname && settings put global private_dns_specifier ${preset.host}"
        }
    }

    /**
     * 4. THERMAL GUARD (Baca Suhu Baterai Real-time)
     */
    fun readBatteryTemperatureCelsius(context: Context): Float {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        return tenths / 10f
    }

    suspend fun runShell(
        command: String,
        shellExecutor: suspend (String) -> Result<String>
    ): Result<String> = withContext(Dispatchers.IO) {
        shellExecutor(command)
    }
}
