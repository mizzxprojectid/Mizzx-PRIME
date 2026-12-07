package com.example.gamespace

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ServiceCompat
import com.example.adb.ShellStreamEvent
import com.example.data.GamePerformanceProfile
import com.example.overlay.FpsMetrics
import com.example.overlay.FpsMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Overlay GAME PRIME (Sidebar Edge ala ROG / Black Shark):
 * - Bilah tipis transparan di tepi kiri/kanan layar (auto-snap ke tepi saat digeser)
 * - Ketuk atau geser ke arah dalam layar untuk membuka Sidebar Gaming vertikal
 * - Memuat telemetri lengkap (FPS, CPU, GPU, RAM, Suhu, Baterai, Ping) serta kontrol
 *   RAM, Aim, DND, Hemat, Shot, DPI, Terminal mini, dan Keluar game.
 */
class OverlayService : Service() {

    companion object {
        const val ACTION_STOP = "STOP"
        const val ACTION_RUN_SCRIPT = "com.example.gamespace.ACTION_RUN_SCRIPT"
        const val EXTRA_SCRIPT_PATHS = "script_paths"
        const val EXTRA_SESSION_TS = "session_ts"
        const val EXTRA_GAME_PKG = "game_pkg"
        const val EXTRA_KEEP_SCREEN_ON = "keep_screen_on"
        private const val HOT_TEMP_C = 42f
        private const val LOW_BATTERY = 15

        private const val MAX_OUTPUT_CHARS = 12_000
        private val RED = Color.parseColor("#FF2342")
        private val GOLD = Color.parseColor("#FFB020")
        private val CYAN = Color.parseColor("#38BDF8")
        private val GREEN = Color.parseColor("#2EE59D")
        private val SIDEBAR_BG = Color.argb(232, 11, 14, 21)
        private val HANDLE_BG = Color.argb(185, 11, 14, 21)
        private val CARD_BG = Color.argb(195, 20, 26, 38)
        private val FIELD_BG = Color.argb(190, 14, 18, 27)
        private val CHIP_BG = Color.argb(200, 26, 34, 48)
        private val MUTED = Color.parseColor("#94A3B8")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var wm: WindowManager
    private var root: LinearLayout? = null
    private var edgeHandleView: LinearLayout? = null
    private var edgeAccentBar: View? = null
    private var edgeMiniFpsText: TextView? = null
    private var crosshairView: View? = null

    @Volatile private var pingMs: Int? = null
    private var params: WindowManager.LayoutParams? = null
    private var keepScreenOn: Boolean = false
    @Volatile private var dpiChangedInOverlay: Boolean = false
    private var isDockedRight: Boolean = false

    private var dpiBarView: LinearLayout? = null
    private var termBoxView: LinearLayout? = null

    private var statsText: TextView? = null
    private var subStatsText: TextView? = null
    private var statusLine: TextView? = null
    private var panel: LinearLayout? = null
    private var outputText: TextView? = null
    private var outputScroll: ScrollView? = null
    private var input: EditText? = null
    private var toggleBtn: TextView? = null

    private var shell: OverlayShell? = null
    private var fpsMonitor: FpsMonitor? = null
    private var statsJob: Job? = null
    private var fpsJob: Job? = null
    private var runJob: Job? = null

    private val statsReader = OverlayStatsReader()
    private var alertText: TextView? = null
    private var config = OverlayConfig()
    private var fps = 0
    private var fpsSource = "UI"
    private var tempC = 0f
    private var batteryPct = 0
    private var charging = false
    private var lowFpsStreak = 0
    private var lastHotToast = 0L
    private var sessionTs = 0L
    private var gamePkg: String? = null
    @Volatile private var detectedGamePkg: String? = null
    private var sessionStartMs = 0L
    private var maxTempC = 0f
    private val fpsSamples = ArrayList<Int>()
    private var cpu: Int? = null
    private var gpu: Int? = null
    private var panelOpen = false
    private var exiting = false
    private val output = StringBuilder()

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        if (i?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        startAsForeground()

        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Izinkan \"Tampil di atas aplikasi lain\" untuk overlay GAME PRIME.", Toast.LENGTH_LONG).show()
            stopSelf()
            return START_NOT_STICKY
        }

        if (root == null) {
            sessionTs = i?.getLongExtra(EXTRA_SESSION_TS, 0L) ?: 0L
            gamePkg = i?.getStringExtra(EXTRA_GAME_PKG)
            keepScreenOn = i?.getBooleanExtra(EXTRA_KEEP_SCREEN_ON, false) ?: false
            sessionStartMs = System.currentTimeMillis()
            PrimeLive.clear()
            config = PrimeStore.loadOverlayConfig(this)
            buildOverlay()
            buildCrosshair()
            startMonitoring()
        }

        if (i?.action == ACTION_RUN_SCRIPT) {
            val paths = i.getStringArrayExtra(EXTRA_SCRIPT_PATHS)?.toList().orEmpty()
            if (paths.isNotEmpty()) {
                setPanelOpen(true)
                termBoxView?.visibility = View.VISIBLE
                runScriptFiles(paths)
            }
        }
        return START_NOT_STICKY
    }

    // ---------- Notifikasi foreground ----------

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("gs", "GAME PRIME", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(
            this, 0, Intent(this, OverlayService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, "gs")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("GAME PRIME • Edge Sidebar Aktif")
            .setContentText("Geser bilah tepi di pinggir layar untuk membuka Game Sidebar")
            .addAction(Notification.Action.Builder(null, "Berhenti", stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(this, 1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    // ---------- Pembuatan tampilan Edge Sidebar ----------

    private fun effectiveDensity(): Float {
        val dm = resources.displayMetrics
        val shortSide = minOf(dm.widthPixels, dm.heightPixels).toFloat()
        return (shortSide / 400f).coerceIn(0.65f, 3.2f)
    }

    private fun dp(v: Int): Int = (v * effectiveDensity()).roundToInt().coerceAtLeast(1)

    private fun spPx(v: Float): Float = v * effectiveDensity()

    private fun roundedBg(color: Int, radiusDp: Int, strokeColor: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(color)
            if (strokeColor != null) setStroke(dp(1), strokeColor)
        }

    private fun buildEdgeSurfaceBg(expanded: Boolean): GradientDrawable {
        val r = dp(if (expanded) 16 else 12).toFloat()
        val radii = if (isDockedRight) {
            floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
        } else {
            floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
        }
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = radii
            setColor(if (expanded) SIDEBAR_BG else HANDLE_BG)
            setStroke(dp(1), if (expanded) Color.argb(190, 255, 35, 66) else Color.argb(210, 255, 176, 32))
        }
    }

    private fun chip(label: String, danger: Boolean = false, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setSingleLine(true)
        ellipsize = TextUtils.TruncateAt.END
        setTextColor(if (danger) RED else Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(10f))
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setPadding(dp(7), dp(6), dp(7), dp(6))
        background = roundedBg(
            CHIP_BG, 8,
            if (danger) Color.argb(195, 255, 35, 66) else Color.argb(85, 148, 163, 184)
        )
        setOnClickListener { onClick() }
    }

    private fun sectionLabel(title: String): TextView = TextView(this).apply {
        text = title
        setTextColor(MUTED)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(9f))
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dp(6), 0, dp(3))
    }

    private fun buildOverlay() {
        wm = getSystemService(WindowManager::class.java)
        val ctx: Context = this

        val rootView = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = buildEdgeSurfaceBg(expanded = false)
            elevation = dp(12).toFloat()
        }

        // --- 1. Bilah Tepi Tipis (Collapsed Edge Handle ala ROG / Black Shark) ---
        val handle = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(76))
            setPadding(dp(3), dp(8), dp(3), dp(8))
        }
        edgeHandleView = handle

        val accentBar = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(3), dp(46))
            background = roundedBg(GOLD, 4)
        }
        edgeAccentBar = accentBar

        val miniFps = TextView(ctx).apply {
            text = "⚡"
            gravity = Gravity.CENTER
            setTextColor(GOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(8.5f))
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(2) }
        }
        edgeMiniFpsText = miniFps

        handle.addView(accentBar)
        handle.addView(miniFps)
        rootView.addView(handle)

        // --- 2. Sidebar Gaming Vertikal (Expanded ROG / Black Shark Panel) ---
        val sidebarWidth = dp(248)
        val panelView = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(sidebarWidth, LinearLayout.LayoutParams.WRAP_CONTENT)
            setPadding(dp(11), dp(10), dp(11), dp(10))
            visibility = View.GONE
        }

        // Header Sidebar: Judul + Tombol Lipat (‹) + Tutup Overlay (×)
        val headerRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val headerTitle = TextView(ctx).apply {
            text = "⚡ GAME PRIME"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(12f))
            typeface = Typeface.DEFAULT_BOLD
            setSingleLine(true)
        }
        val collapseChip = chip("‹") { setPanelOpen(false) }.apply {
            setPadding(dp(9), dp(4), dp(9), dp(4))
        }
        toggleBtn = collapseChip
        val closeChip = chip("×", danger = true) { stopSelf() }.apply {
            setPadding(dp(9), dp(4), dp(9), dp(4))
        }
        headerRow.addView(headerTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        headerRow.addView(collapseChip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        headerRow.addView(closeChip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) })
        panelView.addView(headerRow)

        // Kartu Telemetri Real-Time
        val telemetryCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(CARD_BG, 10, Color.argb(90, 255, 176, 32))
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        val stats = TextView(ctx).apply {
            setTextColor(GREEN)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(config.textSizeSp.toFloat().coerceIn(9.5f, 12.5f)))
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
            text = "FPS -- • CPU -- • RAM --"
        }
        statsText = stats

        val subStats = TextView(ctx).apply {
            setTextColor(MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(9f))
            typeface = Typeface.MONOSPACE
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
            text = "GPU -- • --°C • PING --"
            setPadding(0, dp(2), 0, 0)
        }
        subStatsText = subStats

        val alert = TextView(ctx).apply {
            setTextColor(GOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(9f))
            typeface = Typeface.DEFAULT_BOLD
            setSingleLine(true)
            visibility = View.GONE
            setPadding(0, dp(3), 0, 0)
        }
        alertText = alert

        telemetryCard.addView(stats)
        telemetryCard.addView(subStats)
        telemetryCard.addView(alert)
        panelView.addView(telemetryCard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(7) })

        // Kontainer Scroll agar nyaman di mode Landscape maupun Portrait
        val maxBodyHeight = (minOf(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels) * 0.68f).roundToInt()
        val bodyScroll = ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = false
        }
        val bodyCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Kontrol Cepat (Grid 3 kolom x 2 baris)
        bodyCol.addView(sectionLabel("KONTROL CEPAT"))

        val row1 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(chip("RAM") { quickCleanRam() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row1.addView(chip("Aim") { quickToggleCrosshair() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4) })
        row1.addView(chip("DND") { quickToggleDnd() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4) })
        bodyCol.addView(row1)

        val row2 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        row2.addView(chip("Hemat") { quickSaverProfile() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row2.addView(chip("Shot") { quickScreenshot() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4) })
        row2.addView(chip("Keluar", danger = true) { exitGame() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4) })
        bodyCol.addView(row2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })

        // Alat Lanjutan: Toggle DPI & Terminal
        bodyCol.addView(sectionLabel("ALAT & SHELL"))
        val toolsRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val dpiToggle = chip("DPI ▾") {
            val next = dpiBarView?.visibility != View.VISIBLE
            dpiBarView?.visibility = if (next) View.VISIBLE else View.GONE
        }
        val termToggle = chip(">_ Terminal") {
            val next = termBoxView?.visibility != View.VISIBLE
            termBoxView?.visibility = if (next) View.VISIBLE else View.GONE
        }
        toolsRow.addView(dpiToggle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        toolsRow.addView(termToggle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4) })
        bodyCol.addView(toolsRow)

        // Bagian DPI (terlipat secara default)
        val dpiBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
        }
        dpiBarView = dpiBar
        val dpiChips = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        dpiChips.addView(chip("Reset") { applyLiveDpi(null) })
        listOf(500, 600, 720).forEach { dpVal ->
            dpiChips.addView(
                chip("${dpVal}dp") { applyLiveDpi(dpVal) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) }
            )
        }
        val dpiInput = EditText(ctx).apply {
            hint = "dp"
            setHintTextColor(MUTED)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(10f))
            typeface = Typeface.MONOSPACE
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_NUMBER
            background = roundedBg(FIELD_BG, 7, Color.argb(85, 255, 255, 255))
            setPadding(dp(6), dp(4), dp(6), dp(4))
            setOnTouchListener { v, ev ->
                if (ev.action == MotionEvent.ACTION_DOWN) setWindowFocusable(true)
                v.onTouchEvent(ev)
            }
        }
        dpiChips.addView(dpiInput, LinearLayout.LayoutParams(dp(44), LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) })
        dpiChips.addView(
            chip("Set") {
                val v = dpiInput.text?.toString()?.trim()?.toIntOrNull()
                if (v != null && v in 320..1200) {
                    setWindowFocusable(false)
                    applyLiveDpi(v)
                } else {
                    appendOutput("Masukkan angka DPI 320–1200.\n")
                }
            },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) }
        )
        val dpiScroll = HorizontalS