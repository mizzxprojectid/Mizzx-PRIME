package com.example.gamespace

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import com.example.data.GamePerformanceProfile
import java.io.File
import kotlin.math.roundToInt

data class InstalledGameApp(
    val packageName: String,
    val appName: String,
    val isDetectedGame: Boolean,
    val isPinned: Boolean,
    val icon: Drawable? = null
)

data class GameHardwareTelemetry(
    val totalRamMb: Long = 0L,
    val availableRamMb: Long = 0L,
    val usedRamMb: Long = 0L,
    val usedRamPercent: Int = 0,
    val batteryPercent: Int = 0,
    val batteryTempC: Float = 0f,
    val gpuLoadPercent: Int? = null,
    val thermalStatusLabel: String = "Tidak tersedia",
    val isCharging: Boolean = false,
    val hasDndAccess: Boolean = false,
    val isDndActive: Boolean = false,
    val mediaVolume: Int = 0,
    val mediaMaxVolume: Int = 15
)

class GameSpaceManager(private val context: Context) {

    private val activityManager =
        context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    fun readTelemetry(): GameHardwareTelemetry {
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)
        val totalMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
        val availMb = (memInfo.availMem / (1024L * 1024L)).coerceIn(0L, totalMb)
        val usedMb = (totalMb - availMb).coerceAtLeast(0L)
        val usedPct = ((usedMb * 100f) / totalMb).roundToInt().coerceIn(0, 100)

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else 0
        val rawTemp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = rawTemp / 10f
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val gpuLoadPercent = readGpuLoadPercent()
        val thermalStatusLabel = readThermalStatusLabel()

        val hasDnd = hasDndPermission()
        val isDndActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && notificationManager != null) {
            notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        } else {
            false
        }

        val vol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        val maxVol = (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)

        return GameHardwareTelemetry(
            totalRamMb = totalMb,
            availableRamMb = availMb,
            usedRamMb = usedMb,
            usedRamPercent = usedPct,
            batteryPercent = batteryPct,
            batteryTempC = tempC,
            gpuLoadPercent = gpuLoadPercent,
            thermalStatusLabel = thermalStatusLabel,
            isCharging = isCharging,
            hasDndAccess = hasDnd,
            isDndActive = isDndActive,
            mediaVolume = vol,
            mediaMaxVolume = maxVol
        )
    }

    private fun readThermalStatusLabel(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "Tidak tersedia"
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return "Tidak tersedia"
        return when (runCatching { powerManager.currentThermalStatus }.getOrDefault(-1)) {
            PowerManager.THERMAL_STATUS_NONE -> "Normal"
            PowerManager.THERMAL_STATUS_LIGHT -> "Ringan"
            PowerManager.THERMAL_STATUS_MODERATE -> "Sedang"
            PowerManager.THERMAL_STATUS_SEVERE -> "Panas"
            PowerManager.THERMAL_STATUS_CRITICAL -> "Kritis"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "Darurat"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
            else -> "Tidak tersedia"
        }
    }

    private fun readGpuLoadPercent(): Int? {
        val candidates = mutableListOf(
            File("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage"),
            File("/sys/class/kgsl/kgsl-3d0/gpubusy")
        )
        val devfreqDirectories = runCatching {
            File("/sys/class/devfreq").listFiles().orEmpty()
        }.getOrDefault(emptyArray())
        devfreqDirectories
            .filter { it.name.contains("gpu", ignoreCase = true) || it.name.contains("mali", ignoreCase = true) }
            .forEach { directory ->
                candidates += File(directory, "load")
                candidates += File(directory, "gpu_load")
                candidates += File(directory, "utilization")
            }

        return candidates.firstNotNullOfOrNull { file ->
            runCatching {
                if (!file.canRead()) return@runCatching null
                parseGpuLoad(file.readText())
            }.getOrNull()
        }
    }

    private fun parseGpuLoad(raw: String): Int? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        if (value.endsWith("%")) {
            return value.removeSuffix("%").trim().toIntOrNull()?.coerceIn(0, 100)
        }

        val parts = value.split(Regex("\\s+"))
        if (parts.size >= 2) {
            val busy = parts[0].toLongOrNull()
            val total = parts[1].toLongOrNull()
            if (busy != null && total != null && total > 0L) {
                return ((busy * 100L) / total).toInt().coerceIn(0, 100)
            }
        }
        return value.toIntOrNull()?.takeIf { it in 0..100 }
    }

    fun hasDndPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            notificationManager?.isNotificationPolicyAccessGranted == true
        } else {
            true
        }
    }

    fun openDndPermissionSettings(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun setDoNotDisturb(enabled: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        val nm = notificationManager ?: return false
        if (!nm.isNotificationPolicyAccessGranted) return false
        return runCatching {
            nm.setInterruptionFilter(
                if (enabled) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                else NotificationManager.INTERRUPTION_FILTER_ALL
            )
            true
        }.getOrDefault(false)
    }

    fun setMediaVolume(volume: Int): Int {
        val am = audioManager ?: return 0
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val clamped = volume.coerceIn(0, max)
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, clamped, 0) }
        return clamped
    }

    /**
     * Loads launcher-visible apps using Play-compliant MAIN+LAUNCHER query and prioritizes
     * detected Android games plus user-pinned apps.
     */
    fun loadLauncherApps(pinnedPackages: Set<String>): List<InstalledGameApp> {
        val pm = context.packageManager
        val queryIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(queryIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(queryIntent, 0)
        }

        val seen = HashSet<String>()
        val results = mutableListOf<InstalledGameApp>()

        for (info in resolveInfos) {
            val activityInfo = info.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            if (pkg == context.packageName || !seen.add(pkg)) continue

            val appInfo = activityInfo.applicationInfo
            val isGame = isGameApplication(appInfo, pkg)
            val isPinned = pinnedPackages.contains(pkg)
            val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg)
            val icon = runCatching { info.loadIcon(pm) }.getOrNull()

            results.add(
                InstalledGameApp(
                    packageName = pkg,
                    appName = label,
                    isDetectedGame = isGame,
                    isPinned = isPinned,
                    icon = icon
                )
            )
        }

        return results.sortedWith(
            compareByDescending<InstalledGameApp> { it.isPinned || it.isDetectedGame }
                .thenByDescending { it.isPinned }
                .thenBy { it.appName.lowercase() }
        )
    }

    fun launchApp(packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return false
        return runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    /**
     * Performs a local memory cleanup pass on background cached processes.
     */
    fun trimLocalBackgroundRam(targetPackages: List<String>): Long {
        val beforeAvail = readTelemetry().availableRamMb
        val am = activityManager ?: return 0L
        for (pkg in targetPackages) {
            if (pkg != context.packageName) {
                runCatching { am.killBackgroundProcesses(pkg) }
            }
        }
        val afterAvail = readTelemetry().availableRamMb
        return (afterAvail - beforeAvail).coerceAtLeast(0L)
    }

    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openUsageAccessSettings(): Boolean {
        val specificIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedSpecific = runCatching {
            context.startActivity(specificIntent)
            true
        }.getOrDefault(false)
        if (launchedSpecific) return true

        val generalIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(generalIntent)
            true
        }.getOrDefault(false)
    }

    /**
     * Queries UsageStatsManager for the most recent foreground resumed package within [windowMs].
     */
    fun detectForegroundPackage(windowMs: Long = 15_000L): String? {
        if (!hasUsageStatsPermission()) return null
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val events = runCatching { usm.queryEvents(now - windowMs, now) }.getOrNull() ?: return null
        val event = UsageEvents.Event()
        var latestPackage: String? = null
        var latestTimestamp = -1L

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val isResumed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                @Suppress("DEPRECATION")
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            }
            if (isResumed && event.timeStamp >= latestTimestamp) {
                latestTimestamp = event.timeStamp
                latestPackage = event.packageName
            }
        }
        return latestPackage
    }

    /**
     * Returns the display label if [packageName] is a detected game or user-pinned app in Game Space.
     */
    fun resolveTargetGameLabel(packageName: String, pinnedPackages: Set<String>): String? {
        if (packageName.isBlank() || packageName == context.packageName) return null
        val pm = context.packageManager
        val appInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
        }.getOrNull()

        val isTarget = pinnedPackages.contains(packageName) || isGameApplication(appInfo, packageName)
        if (!isTarget) return null

        return if (appInfo != null) {
            runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(packageName)
        } else {
            packageName
        }
    }

    companion object {
        fun isGameApplication(appInfo: ApplicationInfo?, packageName: String): Boolean {
            if (appInfo != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    appInfo.category == ApplicationInfo.CATEGORY_GAME
                ) {
                    return true
                }
                @Suppress("DEPRECATION")
                if ((appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0) {
                    return true
                }
            }
            val lower = packageName.lowercase()
            return KNOWN_GAME_HINTS.any { lower.contains(it) }
        }

        /**
         * Generates a shell script for ADB/Shizuku tuning based on the selected Game Space profile.
         */
        fun buildTuningScript(
            profile: GamePerformanceProfile,
            fastAnimations: Boolean,
            targetGamePackage: String? = null,
            enableGameMode: Boolean = true,
            animationScaleOverride: String? = null,
            refreshRateHz: String? = null,
            brightnessPercent: Int? = null,
            dnsPreset: String? = null,
            targetWidthDp: String? = null,
            smoothUi: Boolean = false
        ): String {
            val animScale = when {
                !enableGameMode -> "1.0"
                !animationScaleOverride.isNullOrBlank() -> animationScaleOverride
                fastAnimations && profile == GamePerformanceProfile.PRO_GAMING -> "0.5"
                fastAnimations && profile == GamePerformanceProfile.BALANCED -> "0.75"
                else -> "1.0"
            }
            val fixedPerf = if (enableGameMode && profile == GamePerformanceProfile.PRO_GAMING) "true" else "false"
            val gameModeValue = when {
                !enableGameMode -> "standard"
                profile == GamePerformanceProfile.PRO_GAMING -> "performance"
                profile == GamePerformanceProfile.BATTERY_SAVER -> "battery"
                else -> "standard"
            }

            return buildString {
                appendLine("#!/system/bin/sh")
                appendLine("echo \"=== Mizzx PRIME Game Space (${profile.label}) ===\"")
                appendLine("errors=0")
                appendLine("run_and_report() {")
                appendLine("  label=\$1")
                appendLine("  shift")
                appendLine("  \"\$@\" 2>&1")
                appendLine("  status=\$?")
                appendLine("  if [ \"\$status\" -eq 0 ]; then echo \"\$label: applied\"; else echo \"\$label: failed or unsupported (exit \$status)\"; errors=1; fi")
                appendLine("}")
                appendLine("run_and_report 'Fixed performance mode' cmd power set-fixed-performance-mode-enabled $fixedPerf")
                appendLine("run_and_report 'Window animation scale' settings put global window_animation_scale $animScale")
                appendLine("run_and_report 'Transition animation scale' settings put global transition_animation_scale $animScale")
                appendLine("run_and_report 'Animator duration scale' settings put global animator_duration_scale $animScale")
                if (!targetGamePackage.isNullOrBlank()) {
                    appendLine("run_and_report 'Game Mode for $targetGamePackage' cmd game mode $gameModeValue \"$targetGamePackage\"")
                }
                if (enableGameMode) {
                    val hasDisplayOrDns = (!refreshRateHz.isNullOrBlank() && refreshRateHz != "default") ||
                        (brightnessPercent != null && brightnessPercent in 1..100) ||
                        (!dnsPreset.isNullOrBlank() && dnsPreset != "default") ||
                        (!targetWidthDp.isNullOrBlank() && targetWidthDp != "default") ||
                        smoothUi
                    if (hasDisplayOrDns) {
                        appendLine("BACKUP=/data/local/tmp/mizzx_prime_backup.env")
                        appendLine("if [ ! -f \"\$BACKUP\" ]; then")
                        appendLine("  echo \"orig_min_hz=\$(settings get system min_refresh_rate 2>/dev/null)\" > \"\$BACKUP\"")
                        appendLine("  echo \"orig_peak_hz=\$(settings get system peak_refresh_rate 2>/dev/null)\" >> \"\$BACKUP\"")
                        appendLine("  echo \"orig_bmode=\$(settings get system screen_brightness_mode 2>/dev/null)\" >> \"\$BACKUP\"")
                        appendLine("  echo \"orig_bval=\$(settings get system screen_brightness 2>/dev/null)\" >> \"\$BACKUP\"")
                        appendLine("  echo \"orig_dns_mode=\$(settings get global private_dns_mode 2>/dev/null)\" >> \"\$BACKUP\"")
                        appendLine("  echo \"orig_dns_spec=\$(settings get global private_dns_specifier 2>/dev/null)\" >> \"\$BACKUP\"")
                        appendLine("  echo \"orig_blur=\$(settings get global disable_window_blurs 2>/dev/null)\" >> \"\$BACKUP\"")
                        appendLine("  echo \"has_blur=1\" >> \"\$BACKUP\"")
                        appendLine("fi")
                    }
                    if (!refreshRateHz.isNullOrBlank() && refreshRateHz != "default") {
                        appendLine("settings put system min_refresh_rate $refreshRateHz.0 >/dev/null 2>&1 || true")
                        appendLine("settings put system peak_refresh_rate $refreshRateHz.0 >/dev/null 2>&1 || true")
                    }
                    if (smoothUi) {
                        // Smooth UI: refresh rate tertinggi (bila user tidak memilih Hz sendiri) + kurangi blur jendela.
                        if (refreshRateHz.isNullOrBlank() || refreshRateHz == "default") {
                            appendLine("settings put system min_refresh_rate 90.0 >/dev/null 2>&1 || true")
                            appendLine("settings put system peak_refresh_rate 120.0 >/dev/null 2>&1 || true")
                        }
                        appendLine("settings put global disable_window_blurs 1 >/dev/null 2>&1 || true")
                    }
                    if (brightnessPercent != null && brightnessPercent in 1..100) {
                        val bVal = ((brightnessPercent * 255) / 100).coerceIn(10, 255)
                        appendLine("settings put system screen_brightness_mode 0 >/dev/null 2>&1 || true")
                        appendLine("settings put system screen_brightness $bVal >/dev/null 2>&1 || true")
                    }
                    when (dnsPreset) {
                        "cloudflare" -> {
                            appendLine("settings put global private_dns_mode hostname >/dev/null 2>&1 || true")
                            appendLine("settings put global private_dns_specifier one.one.one.one >/dev/null 2>&1 || true")
                        }
                        "google" -> {
                            appendLine("settings put global private_dns_mode hostname >/dev/null 2>&1 || true")
                            appendLine("settings put global private_dns_specifier dns.google >/dev/null 2>&1 || true")
                        }
                    }
                    val dpInt = targetWidthDp?.toIntOrNull()
                    if (dpInt != null && dpInt in 320..1200) {
                        appendLine("phys=\$(wm size 2>/dev/null | sed -n 's/.*Physical size: *\\([0-9]*x[0-9]*\\).*/\\1/p' | head -n 1)")
                        appendLine("if [ -n \"\$phys\" ]; then")
                        appendLine("  pw=\$(echo \"\$phys\" | cut -dx -f1)")
                        appendLine("  ph=\$(echo \"\$phys\" | cut -dx -f2)")
                        appendLine("  short_px=\$pw")
                        appendLine("  if [ \"\$ph\" -lt \"\$pw\" ] 2>/dev/null; then short_px=\$ph; fi")
                        appendLine("  if [ \"\$short_px\" -gt 0 ] 2>/dev/null; then")
                        appendLine("    ndpi=\$(( (short_px * 160) / $dpInt ))")
                        appendLine("    if [ \"\$ndpi\" -lt 160 ]; then ndpi=160; fi")
                        appendLine("    wm density \"\$ndpi\" >/dev/null 2>&1 || true")
                        appendLine("  fi")
                        appendLine("fi")
                    }
                } else {
                    appendLine("BACKUP=/data/local/tmp/mizzx_prime_backup.env")
                    appendLine("if [ -f \"\$BACKUP\" ]; then")
                    appendLine("  . \"\$BACKUP\" 2>/dev/null || true")
                    appendLine("  if [ -z \"\$orig_min_hz\" ] || [ \"\$orig_min_hz\" = \"null\" ]; then settings delete system min_refresh_rate >/dev/null 2>&1 || true; else settings put system min_refresh_rate \"\$orig_min_hz\" >/dev/null 2>&1 || true; fi")
                    appendLine("  if [ -z \"\$orig_peak_hz\" ] || [ \"\$orig_peak_hz\" = \"null\" ]; then settings delete system peak_refresh_rate >/dev/null 2>&1 || true; else settings put system peak_refresh_rate \"\$orig_peak_hz\" >/dev/null 2>&1 || true; fi")
                    appendLine("  if [ -n \"\$orig_bmode\" ] && [ \"\$orig_bmode\" != \"null\" ]; then settings put system screen_brightness_mode \"\$orig_bmode\" >/dev/null 2>&1 || true; fi")
                    appendLine("  if [ -n \"\$orig_bval\" ] && [ \"\$orig_bval\" != \"null\" ]; then settings put system screen_brightness \"\$orig_bval\" >/dev/null 2>&1 || true; fi")
                    appendLine("  if [ -z \"\$orig_dns_mode\" ] || [ \"\$orig_dns_mode\" = \"null\" ]; then settings delete global private_dns_mode >/dev/null 2>&1 || true; else settings put global private_dns_mode \"\$orig_dns_mode\" >/dev/null 2>&1 || true; fi")
                    appendLine("  if [ -z \"\$orig_dns_spec\" ] || [ \"\$orig_dns_spec\" = \"null\" ]; then settings delete global private_dns_specifier >/dev/null 2>&1 || true; else settings put global private_dns_specifier \"\$orig_dns_spec\" >/dev/null 2>&1 || true; fi")
                    appendLine("  if [ \"\$has_blur\" = \"1\" ]; then")
                    appendLine("    if [ -z \"\$orig_blur\" ] || [ \"\$orig_blur\" = \"null\" ]; then settings delete global disable_window_blurs >/dev/null 2>&1 || true; else settings put global disable_window_blurs \"\$orig_blur\" >/dev/null 2>&1 || true; fi")
                    appendLine("  fi")
                    appendLine("  wm density reset >/dev/null 2>&1 || true")
                    appendLine("  rm -f \"\$BACKUP\" >/dev/null 2>&1 || true")
                    appendLine("fi")
                }
                appendLine("if [ \"\$errors\" -ne 0 ]; then echo 'Profile was only partially applied.'; exit 1; fi")
                appendLine("echo 'Profile applied successfully.'")
            }
        }

        fun buildRamBoostScript(): String = """
            #!/system/bin/sh
            echo "=== Mizzx PRIME Game RAM Boost ==="
            am kill-all 2>/dev/null || true
            pm trim-caches 512M 2>/dev/null || true
            grep -E "MemTotal|MemAvailable" /proc/meminfo
            echo "RAM Boost selesai."
        """.trimIndent()

        private val KNOWN_GAME_HINTS = listOf(
            "mobile.legends",
            "pubg",
            "freefire",
            "genshin",
            "honkai",
            "codm",
            "callofduty",
            "roblox",
            "minecraft",
            "valorant",
            "wildrift",
            "arenaofvalor",
            "efootball",
            "fc24",
            "brawlstars",
            "clashroyale",
            "clashofclans",
            "com.tencent.ig",
            "vng.pubgmobile",
            "proximabeta",
            "mihoyo",
            "hoyoverse",
            "activision",
            "moonton",
            "supercell",
            "innersloth",
            "mojang",
            "kiloo",
            "lilithgame",
            "levelinfinite",
            "garena.game",
            "dts.freefire",
            "ea.gp",
            "ubisoft",
            "gameloft",
            "nianticlabs"
        )
    }
}