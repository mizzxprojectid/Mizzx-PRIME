package com.example.smartdpi

import android.content.Context
import android.util.DisplayMetrics
import android.view.WindowManager
import com.example.tweak.TextureTweakManager
import kotlin.math.roundToInt

data class PhysicalDisplayInfo(
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int,
    val defaultSmallestWidthDp: Int
)

data class SmartResolutionPreset(
    val id: String,
    val label: String,
    val width: Int?,   // null = Default / tidak diubah
    val height: Int?
)

data class SmartSwitchProfile(
    val selectedPresetId: String = "default",
    val customWidth: Int? = null,
    val customHeight: Int? = null,
    val openGameSwDp: Int = SmartDpiResolutionEngine.DEFAULT_OPEN_SW, // Smallest Width saat game dibuka
    val closeGameSwDp: Int? = null,  // null = reset ke DPI bawaan saat keluar game
    val isSemiAuto: Boolean = false  // false = Manual, true = Semi Otomatis
)

object SmartDpiResolutionEngine {

    const val SW_MIN = 400
    const val SW_MAX = 1100
    const val DEFAULT_OPEN_SW = 650

    private val PHYSICAL_SIZE_REGEX = Regex("""Physical size:\s*(\d+)\s*x\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val PHYSICAL_DENSITY_REGEX = Regex("""Physical density:\s*(\d+)""", RegexOption.IGNORE_CASE)

    fun isValidSw(value: Int): Boolean = value in SW_MIN..SW_MAX

    /**
     * Game yang memicu Semi Otomatis: game yang di-pin pengguna; bila belum ada, Free Fire & FF MAX.
     */
    fun resolveTargetPackages(pinned: Set<String>): Set<String> =
        pinned.ifEmpty { TextureTweakManager.FREE_FIRE_PACKAGES.toSet() }

    /**
     * Cadangan saja (tanpa shell). CATATAN: getRealMetrics mengikuti override `wm size/density`
     * yang sedang aktif, jadi hasilnya belum tentu ukuran fisik. Utamakan [readPhysicalDisplayOrNull].
     */
    fun getPhysicalDisplay(context: Context): PhysicalDisplayInfo {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)
        return buildDisplay(metrics.widthPixels, metrics.heightPixels, metrics.densityDpi)
    }

    fun buildDisplay(widthPx: Int, heightPx: Int, densityDpi: Int): PhysicalDisplayInfo {
        val w = minOf(widthPx, heightPx).coerceAtLeast(360)
        val h = maxOf(widthPx, heightPx).coerceAtLeast(640)
        val dpi = densityDpi.coerceAtLeast(120)
        return PhysicalDisplayInfo(
            widthPx = w,
            heightPx = h,
            densityDpi = dpi,
            defaultSmallestWidthDp = ((w * 160f) / dpi).roundToInt()
        )
    }

    /**
     * Membaca baris "Physical size" / "Physical density" dari output `wm size` & `wm density`.
     * Baris "Override ..." diabaikan, jadi aman dipanggil saat resolusi sedang diubah.
     */
    fun parsePhysicalDisplay(wmSizeOutput: String, wmDensityOutput: String): PhysicalDisplayInfo? {
        val size = PHYSICAL_SIZE_REGEX.find(wmSizeOutput) ?: return null
        val density = PHYSICAL_DENSITY_REGEX.find(wmDensityOutput) ?: return null
        val w = size.groupValues[1].toIntOrNull() ?: return null
        val h = size.groupValues[2].toIntOrNull() ?: return null
        val dpi = density.groupValues[1].toIntOrNull() ?: return null
        if (w <= 0 || h <= 0 || dpi <= 0) return null
        return buildDisplay(w, h, dpi)
    }

    suspend fun readPhysicalDisplayOrNull(runShell: suspend (String) -> String): PhysicalDisplayInfo? {
        val size = runCatching { runShell("wm size") }.getOrDefault("")
        val density = runCatching { runShell("wm density") }.getOrDefault("")
        return parsePhysicalDisplay(size, density)
    }

    /**
     * Daftar preset resolusi: Default + beberapa lebar target dengan rasio layar fisik.
     */
    fun getPresets(display: PhysicalDisplayInfo): List<SmartResolutionPreset> {
        val aspect = display.heightPx.toFloat() / display.widthPx.toFloat()
        fun heightFor(targetW: Int): Int = ((targetW * aspect) / 2f).roundToInt() * 2
        fun preset(id: String, w: Int) =
            SmartResolutionPreset(id, "${w}x${heightFor(w)}", w, heightFor(w))

        return listOf(
            SmartResolutionPreset("default", "Default (${display.widthPx}x${display.heightPx})", null, null),
            preset("res_720", 720),
            preset("res_1260", 1260),
            preset("res_1335", 1335),
            preset("res_1536", 1536)
        )
    }

    /**
     * Smallest Width (dp) -> nilai `wm density` berdasarkan lebar resolusi aktif.
     */
    fun calculateTargetDensity(targetSwDp: Int, activeWidthPx: Int): Int {
        val clampedSw = targetSwDp.coerceIn(SW_MIN, SW_MAX)
        val rawDpi = (activeWidthPx * 160f) / clampedSw
        return rawDpi.roundToInt().coerceIn(120, 960)
    }

    /** Perintah saat game dibuka. */
    fun buildOpenGameCommand(display: PhysicalDisplayInfo, profile: SmartSwitchProfile): String {
        val w = profile.customWidth
        val h = profile.customHeight
        val hasCustomSize = w != null && h != null
        val activeW = if (hasCustomSize) w!! else display.widthPx

        val commands = mutableListOf<String>()
        commands += if (hasCustomSize) "wm size ${w}x${h}" else "wm size reset"
        commands += "wm density ${calculateTargetDensity(profile.openGameSwDp, activeW)}"
        return commands.joinToString(" && ")
    }

    /** Perintah saat game ditutup / keluar ke Home. */
    fun buildCloseGameCommand(display: PhysicalDisplayInfo, profile: SmartSwitchProfile): String {
        val closeSw = profile.closeGameSwDp
        return if (closeSw == null || closeSw == display.defaultSmallestWidthDp) {
            buildFullResetCommand()
        } else {
            "wm size reset && wm density ${calculateTargetDensity(closeSw, display.widthPx)}"
        }
    }

    /** Reset penuh ke pengaturan pabrik. */
    fun buildFullResetCommand(): String = "wm size reset && wm density reset"
}
