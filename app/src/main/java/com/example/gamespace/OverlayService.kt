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
import android.os.BatteryManager
import android.widget.HorizontalScrollView
import com.example.data.GamePerformanceProfile
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.graphics.ColorFilter
import android.graphics.Path
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ServiceCompat
import com.example.adb.ShellStreamEvent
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
 * Overlay GAME PRIME: panel mengambang di atas game.
 *  - Baris statistik: FPS, CPU, GPU, RAM tersedia.
 *  - Tombol ">_" membuka terminal shell mini (ketik perintah atau pasang file .sh).
 * Panel bisa digeser. Saat terminal ditutup, overlay tidak mengambil fokus dari game.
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
        private val CYAN = Color.parseColor("#00E5FF")
        private val WING_BG = Color.argb(235, 14, 16, 22)
        private val PANEL_BG = Color.argb(230, 24, 20, 22)
        private val FIELD_BG = Color.parseColor("#0E0C0D")
        private val MUTED = Color.parseColor("#9A8F92")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var wm: WindowManager
    private var root: LinearLayout? = null
    private var crosshairView: View? = null
    @Volatile private var pingMs: Int? = null
    private var params: WindowManager.LayoutParams? = null
    private var keepScreenOn: Boolean = false
    @Volatile private var dpiChangedInOverlay: Boolean = false
    private var dpiBarView: LinearLayout? = null

    private var statsText: TextView? = null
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
        }

        if (i?.action == ACTION_RUN_SCRIPT) {
            val paths = i.getStringArrayExtra(EXTRA_SCRIPT_PATHS)?.toList().orEmpty()
            if (paths.isNotEmpty()) {
                setPanelOpen(true)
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
            .setContentTitle("GAME PRIME aktif")
            .setContentText("Overlay game: FPS, CPU, GPU, RAM & terminal")
            .addAction(Notification.Action.Builder(null, "Berhenti", stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(this, 1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    // ---------- Pembuatan tampilan ----------

    private fun effectiveDensity(): Float {
        val dm = resources.displayMetrics
        val shortSide = minOf(dm.widthPixels, dm.heightPixels).toFloat()
        return (shortSide / 400f).coerceIn(0.6f, 3.5f)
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

    private fun chip(label: String, danger: Boolean = false, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setSingleLine(true)
        setTextColor(if (danger) RED else Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(11f))
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setPadding(dp(10), dp(6), dp(10), dp(6))
        background = roundedBg(
            Color.parseColor("#2A2225"), 8,
            if (danger) RED else Color.parseColor("#2E2629")
        )
        setOnClickListener { onClick() }
    }

    private fun hexWingBg(strokeColor: Int, chamferLeft: Boolean): Drawable = object : Drawable() {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = WING_BG
            style = Paint.Style.FILL
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = strokeColor
            strokeWidth = dp(2).toFloat()
            style = Paint.Style.STROKE
        }
        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0f || h <= 0f) return
            val c = dp(14).toFloat().coerceAtMost(minOf(w, h) / 3f)
            val pad = dp(1).toFloat()
            val path = Path()
            if (chamferLeft) {
                path.moveTo(pad + c, pad)
                path.lineTo(w - pad, pad)
                path.lineTo(w - pad, h - pad - c)
                path.lineTo(w - pad - c, h - pad)
                path.lineTo(pad, h - pad)
                path.lineTo(pad, pad + c)
                path.close()
            } else {
                path.moveTo(pad, pad)
                path.lineTo(w - pad - c, pad)
                path.lineTo(w - pad, pad + c)
                path.lineTo(w - pad, h - pad)
                path.lineTo(pad + c, h - pad)
                path.lineTo(pad, h - pad - c)
                path.close()
            }
            canvas.drawPath(path, fillPaint)
            canvas.drawPath(path, strokePaint)
        }
        override fun setAlpha(alpha: Int) { fillPaint.alpha = alpha }
        override fun setColorFilter(colorFilter: ColorFilter?) { fillPaint.colorFilter = colorFilter }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private fun hexBadgeView(ctx: Context): View = object : View(ctx) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#18131A")
            style = Paint.Style.FILL
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = CYAN
            strokeWidth = dp(2).toFloat()
            style = Paint.Style.STROKE
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = RED
            textSize = spPx(14f)
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val r = minOf(cx, cy) - dp(2)
            val path = Path()
            for (k in 0 until 6) {
                val angle = Math.toRadians((60 * k - 30).toDouble())
                val px = (cx + r * kotlin.math.cos(angle)).toFloat()
                val py = (cy + r * kotlin.math.sin(angle)).toFloat()
                if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            canvas.drawPath(path, bgPaint)
            canvas.drawPath(path, borderPaint)
            val fm = textPaint.fontMetrics
            canvas.drawText("M", cx, cy - (fm.ascent + fm.descent) / 2f, textPaint)
        }
    }

    private fun buildOverlay() {
        wm = getSystemService(WindowManager::class.java)
        val ctx: Context = this

        val rootView = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }

        // --- Compact Hex-Core Pill (saat panel tertutup) ---
        val compactPill = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = hexWingBg(CYAN, chamferLeft = false)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            elevation = dp(6).toFloat()
        }
        val emblem = hexBadgeView(ctx)
        compactPill.addView(emblem, LinearLayout.LayoutParams(dp(30), dp(30)))

        val stats = TextView(ctx).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(config.textSizeSp.toFloat()))
            typeface = Typeface.MONOSPACE
            text = "FPS --  CPU --\nGPU --  RAM --"
            setPadding(dp(8), 0, dp(8), 0)
        }
        statsText = stats
        compactPill.addView(stats, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val term = chip("HUD") { setPanelOpen(!panelOpen) }
        toggleBtn = term
        val close = chip("×") { stopSelf() }
        compactPill.addView(term, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        compactPill.addView(close, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(6) })

        val alert = TextView(ctx).apply {
            setTextColor(Color.parseColor("#FFB020"))
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(10f))
            typeface = Typeface.DEFAULT_BOLD
            visibility = View.GONE
            setPadding(dp(4), dp(4), dp(4), 0)
        }
        alertText = alert

        val compactWrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(compactPill)
            addView(alert)
        }
        rootView.addView(compactWrap)

        // --- Hex-Core Cyber Wing Dual-Panel (saat HUD dibuka) ---
        val panelView = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }

        // Sayap Kiri (Crimson): Kontrol Cepat & Profil
        val leftWing = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = hexWingBg(RED, chamferLeft = false)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            elevation = dp(8).toFloat()
        }
        val leftTitle = TextView(ctx).apply {
            text = "MIZZX CORE"
            setTextColor(RED)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(11f))
            typeface = Typeface.DEFAULT_BOLD
        }
        leftWing.addView(leftTitle)

        val quickRow1 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        quickRow1.addView(chip("RAM") { quickCleanRam() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        quickRow1.addView(chip("DND") { quickToggleDnd() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })
        leftWing.addView(quickRow1, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })

        val quickRow2 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        quickRow2.addView(chip("Hemat") { quickSaverProfile() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        quickRow2.addView(chip("Aim") { quickToggleCrosshair() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })
        leftWing.addView(quickRow2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })

        val quickRow3 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        quickRow3.addView(chip("Shot") { quickScreenshot() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        quickRow3.addView(chip("Keluar", danger = true) { exitGame() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })
        leftWing.addView(quickRow3, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })

        panelView.addView(leftWing, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.95f))

        // Ruang tengah transparan (ketuk untuk tutup HUD)
        val centerGap = View(ctx).apply {
            setOnClickListener { setPanelOpen(false) }
        }
        panelView.addView(centerGap, LinearLayout.LayoutParams(0, dp(160), 0.35f))

        // Sayap Kanan (Electric Cyan): DPI & Terminal Shell
        val rightWing = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = hexWingBg(CYAN, chamferLeft = true)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            elevation = dp(8).toFloat()
        }
        val rightHeader = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val rightTitle = TextView(ctx).apply {
            text = "DPI & TERMINAL"
            setTextColor(CYAN)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(11f))
            typeface = Typeface.DEFAULT_BOLD
        }
        rightHeader.addView(rightTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        rightHeader.addView(chip("Tutup") { setPanelOpen(false) })
        rightWing.addView(rightHeader)

        val dpiBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        dpiBarView = dpiBar
        val dpiChips = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        dpiChips.addView(chip("Reset") { applyLiveDpi(null) })
        listOf(500, 600, 720).forEach { dpVal ->
            dpiChips.addView(
                chip("${dpVal}dp") { applyLiveDpi(dpVal) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(5) }
            )
        }
        val dpiInput = EditText(ctx).apply {
            hint = "dp"
            setHintTextColor(MUTED)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(11f))
            typeface = Typeface.MONOSPACE
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_NUMBER
            background = roundedBg(FIELD_BG, 8, Color.parseColor("#2E2629"))
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnTouchListener { v, ev ->
                if (ev.action == MotionEvent.ACTION_DOWN) setWindowFocusable(true)
                v.onTouchEvent(ev)
            }
        }
        dpiChips.addView(dpiInput, LinearLayout.LayoutParams(dp(52), LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(5) })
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
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(5) }
        )
        val dpiScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            addView(dpiChips)
        }
        dpiBar.addView(dpiScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        rightWing.addView(dpiBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })

        val outTv = TextView(ctx).apply {
            setTextColor(Color.parseColor("#E6E0E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(10f))
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(false)
            setPadding(dp(8), dp(5), dp(8), dp(5))
        }
        outputText = outTv
        val scroll = ScrollView(ctx).apply {
            background = roundedBg(FIELD_BG, 8)
            addView(outTv)
        }
        outputScroll = scroll
        rightWing.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(88)).apply { topMargin = dp(6) })

        val inputRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val edit = EditText(ctx).apply {
            hint = "shell > perintah"
            setHintTextColor(MUTED)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(11f))
            typeface = Typeface.MONOSPACE
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_SEND
            background = roundedBg(FIELD_BG, 8, Color.parseColor("#2E2629"))
            setPadding(dp(8), dp(5), dp(8), dp(5))
            setOnTouchListener { v, ev ->
                if (ev.action == MotionEvent.ACTION_DOWN) setWindowFocusable(true)
                v.onTouchEvent(ev)
            }
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    submitCommand()
                    true
                } else false
            }
        }
        input = edit
        inputRow.addView(edit, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        inputRow.addView(
            chip("Run") { submitCommand() },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(5) }
        )
        rightWing.addView(inputRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })

        val actions = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(chip("Pasang .sh") { pickScript() })
        actions.addView(chip("Stop") { stopRunning() }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(5) })
        actions.addView(chip("Clear") { output.setLength(0); outputText?.text = "" }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(5) })
        rightWing.addView(actions, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })

        panelView.addView(rightWing, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.35f))

        panel = panelView
        rootView.addView(panelView)

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                (if (keepScreenOn) WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON else 0),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(14)
            y = dp(14)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        }
        params = lp

        val dragListener = object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            private var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                val p = params ?: return false
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = p.x; startY = p.y
                        touchX = e.rawX; touchY = e.rawY
                        moved = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - touchX).roundToInt()
                        val dy = (e.rawY - touchY).roundToInt()
                        if (abs(dx) > 6 || abs(dy) > 6) moved = true
                        p.x = startX + dx
                        p.y = startY + dy
                        runCatching { wm.updateViewLayout(rootView, p) }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved && v === emblem) setPanelOpen(!panelOpen)
                        return moved
                    }
                }
                return false
            }
        }
        stats.setOnTouchListener(dragListener)
        emblem.setOnTouchListener(dragListener)

        root = rootView
        wm.addView(rootView, lp)
    }

    private fun setPanelOpen(open: Boolean) {
        panelOpen = open
        panel?.visibility = if (open) View.VISIBLE else View.GONE
        toggleBtn?.text = if (open) "Mini" else "HUD"
        val lp = params ?: return
        val dm = resources.displayMetrics
        if (open) {
            lp.width = (dm.widthPixels - dp(16)).coerceAtLeast(dp(300))
            lp.x = dp(8)
            lp.y = dp(40)
        } else {
            lp.width = WindowManager.LayoutParams.WRAP_CONTENT
            lp.x = dp(14)
            lp.y = dp(14)
            lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        runCatching { root?.let { wm.updateViewLayout(it, lp) } }
    }

    private fun setWindowFocusable(focusable: Boolean) {
        val lp = params ?: return
        lp.flags = if (focusable) {
            lp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            lp.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        runCatching { root?.let { wm.updateViewLayout(it, lp) } }
    }

    private fun hideKeyboard() {
        val e = input ?: return
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(e.windowToken, 0)
        e.clearFocus()
    }

    private fun submitCommand() {
        val cmd = input?.text?.toString()?.trim().orEmpty()
        if (cmd.isEmpty()) return
        input?.setText("")
        hideKeyboard()
        setWindowFocusable(false)
        runCommand(cmd)
    }

    private fun appendOutput(text: String) {
        output.append(text)
        if (output.length > MAX_OUTPUT_CHARS) output.delete(0, output.length - MAX_OUTPUT_CHARS)
        outputText?.text = output.toString()
        outputScroll?.post { outputScroll?.fullScroll(View.FOCUS_DOWN) }
    }

    private suspend fun collectToOutput(flow: Flow<ShellStreamEvent>) {
        flow.collect { ev ->
            when (ev) {
                is ShellStreamEvent.Stdout -> appendOutput(ev.text)
                is ShellStreamEvent.Stderr -> appendOutput(ev.text)
                is ShellStreamEvent.Info -> appendOutput(ev.text + "\n")
                is ShellStreamEvent.Completed -> appendOutput("[exit ${ev.exitCode}]\n")
            }
        }
    }

    private fun runCommand(cmd: String) {
        val sh = shell ?: return
        if (runJob?.isActive == true) {
            appendOutput("Masih ada proses berjalan. Tekan Stop dulu.\n")
            return
        }
        appendOutput("\$ $cmd\n")
        runJob = scope.launch {
            try {
                collectToOutput(sh.runCommand(cmd))
            } catch (c: CancellationException) {
                appendOutput("[dihentikan]\n")
                throw c
            } catch (e: Exception) {
                appendOutput("Error: ${e.message}\n")
            }
        }
    }

    private fun runScriptFiles(paths: List<String>) {
        val sh = shell ?: return
        if (runJob?.isActive == true) {
            appendOutput("Masih ada proses berjalan. Tekan Stop dulu.\n")
            return
        }
        runJob = scope.launch {
            try {
                for (path in paths) {
                    val file = File(path)
                    val content = withContext(Dispatchers.IO) { runCatching { file.readText() }.getOrNull() }
                    if (content == null) {
                        appendOutput("Gagal membaca ${file.name}\n")
                        continue
                    }
                    appendOutput("▶ Pasang & jalankan ${file.name}\n")
                    collectToOutput(sh.runScript(content))
                    withContext(Dispatchers.IO) { runCatching { file.delete() } }
                }
            } catch (c: CancellationException) {
                appendOutput("[dihentikan]\n")
                throw c
            } catch (e: Exception) {
                appendOutput("Error: ${e.message}\n")
            }
        }
    }

    private fun stopRunning() {
        if (runJob?.isActive == true) runJob?.cancel() else appendOutput("Tidak ada proses yang berjalan.\n")
    }

    private fun pickScript() {
        val i = Intent(this, ScriptPickerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(i) }.onFailure {
            appendOutput("Tidak bisa membuka pemilih file: ${it.message}\n")
        }
    }

    // ---------- Pemantauan FPS / CPU / GPU / RAM ----------

    private fun startMonitoring() {
        val sh = OverlayShell(applicationContext)
        shell = sh
        if (!sh.isPrivileged()) {
            appendOutput(
                "Shizuku belum aktif: shell berjalan dengan hak terbatas. " +
                    "CPU/GPU dan FPS game mungkin tidak terbaca.\n"
            )
        }

        val monitor = FpsMonitor(applicationContext, null, sh.shizuku).also { it.start() }
        fpsMonitor = monitor
        fpsJob = scope.launch {
            monitor.metrics.collect { m: FpsMetrics ->
                fps = m.fps
                fpsSource = m.sourceLabel
                renderStats()
            }
        }

        statsJob = scope.launch {
            val gameManager = GameSpaceManager(applicationContext)
            while (isActive) {
                if (!gamePkg.isNullOrBlank()) {
                    val fg = withContext(Dispatchers.IO) { runCatching { gameManager.detectForegroundPackage() }.getOrNull() }
                    val isExited = !fg.isNullOrBlank() && fg != gamePkg && fg != packageName && fg != "com.android.systemui" && !fg.contains("launcher") && !fg.contains("home")
                    withContext(Dispatchers.Main) {
                        if (isExited) {
                            root?.visibility = View.GONE
                        } else {
                            root?.visibility = View.VISIBLE
                        }
                    }
                }

                val raw = withContext(Dispatchers.IO) {
                    runCatching { sh.readStdout(OverlayStatsReader.STATS_COMMAND) }.getOrDefault("")
                }
                val reading = statsReader.parse(raw)
                cpu = reading.cpuPercent ?: cpu
                gpu = reading.gpuPercent
                readBattery()
                config = PrimeStore.loadOverlayConfig(this@OverlayService)
                onSample()
                renderStats()
                delay(2_000L)
            }
        }
    }

    private fun readBattery() {
        val b = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return
        tempC = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        val level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        batteryPct = if (level >= 0) level * 100 / scale else 0
        charging = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) > 0
        if (tempC > maxTempC) maxTempC = tempC
    }

    /** Dipanggil tiap 2 detik: catat data sesi + grafik dan evaluasi peringatan. */
    private fun onSample() {
        val systemFps = if (fpsSource != "UI") fps else 0
        if (systemFps > 0) fpsSamples.add(systemFps)
        PrimeLive.push(LiveSample(systemFps, cpu, tempC))

        lowFpsStreak = if (systemFps in 1..29) lowFpsStreak + 1 else 0

        val alerts = ArrayList<String>()
        if (tempC >= HOT_TEMP_C) alerts += "⚠ Suhu ${"%.1f".format(tempC)}°C tinggi, coba tombol Hemat"
        if (!charging && batteryPct in 1..LOW_BATTERY) alerts += "⚠ Baterai tinggal $batteryPct%"
        if (lowFpsStreak >= 3) alerts += "⚠ FPS rendah ($systemFps)"

        alertText?.apply {
            if (alerts.isEmpty()) visibility = View.GONE else {
                text = alerts.joinToString("\n")
                visibility = View.VISIBLE
            }
        }
        val now = System.currentTimeMillis()
        if (tempC >= HOT_TEMP_C && now - lastHotToast > 120_000L) {
            lastHotToast = now
            Toast.makeText(this, "Suhu perangkat ${"%.1f".format(tempC)}°C. Pertimbangkan profil Hemat.", Toast.LENGTH_LONG).show()
        }
    }

    private fun renderStats() {
        val mi = ActivityManager.MemoryInfo()
        getSystemService(ActivityManager::class.java).getMemoryInfo(mi)
        val ramGb = mi.availMem / 1_073_741_824.0
        val items = ArrayList<String>()
        if (config.showFps) items += "FPS ${if (fps > 0) "$fps" else "--"}"
        if (config.showCpu) items += "CPU ${cpu?.let { "$it%" } ?: "--"}"
        if (config.showGpu) items += "GPU ${gpu?.let { "$it%" } ?: "--"}"
        if (config.showRam) items += "RAM ${"%.1f".format(ramGb)} GB"
        if (config.showTemp) items += "${"%.1f".format(tempC)}°C"
        if (config.showBattery) items += "BAT $batteryPct%"
        if (config.showPing) items += "PING ${pingMs?.let { "${it}ms" } ?: "--"}"
        statsText?.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(config.textSizeSp.toFloat()))
            text = if (items.isEmpty()) "Overlay kosong" else items.chunked(2).joinToString("\n") { it.joinToString("  ") }
        }
        (root?.background as? GradientDrawable)?.alpha = (config.opacityPercent * 255 / 100).coerceIn(80, 255)
    }

    // ---------- Tombol cepat ----------

    private fun quickCleanRam() {
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { gameModeOn(this@OverlayService, false, true) } }
            appendOutput("RAM dibersihkan (proses latar belakang dihentikan).\n")
        }
    }

    private fun quickScreenshot() {
        val sh = shell ?: return
        if (runJob?.isActive == true) {
            appendOutput("Masih ada proses berjalan. Tekan Stop dulu.\n")
            return
        }
        val path = "/sdcard/Pictures/GamePrime_${System.currentTimeMillis()}.png"
        runJob = scope.launch {
            try {
                root?.visibility = View.INVISIBLE
                delay(400)
                appendOutput("Mengambil screenshot…\n")
                collectToOutput(sh.runCommand("mkdir -p /sdcard/Pictures; screencap -p $path && echo \"Tersimpan: $path\""))
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                appendOutput("Error: ${e.message}\n")
            } finally {
                root?.visibility = View.VISIBLE
            }
        }
    }

    private fun quickToggleDnd() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm == null || !nm.isNotificationPolicyAccessGranted) {
            appendOutput("Akses Jangan Ganggu belum diizinkan untuk aplikasi ini.\n")
            return
        }
        val active = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        nm.setInterruptionFilter(
            if (active) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY
        )
        appendOutput(if (active) "Jangan Ganggu dimatikan.\n" else "Jangan Ganggu dinyalakan (suara game tetap jalan).\n")
    }

    private fun quickSaverProfile() {
        val sh = shell ?: return
        if (runJob?.isActive == true) {
            appendOutput("Masih ada proses berjalan. Tekan Stop dulu.\n")
            return
        }
        if (!sh.isPrivileged()) {
            appendOutput("Profil Hemat butuh Shizuku aktif.\n")
            return
        }
        appendOutput("▶ Menerapkan profil Hemat Daya…\n")
        val script = GameSpaceManager.buildTuningScript(GamePerformanceProfile.BATTERY_SAVER, true, null, true)
        runJob = scope.launch {
            try {
                collectToOutput(sh.runScript(script))
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                appendOutput("Error: ${e.message}\n")
            }
        }
    }

    // ---------- Keluar dari game ----------

    /**
     * Menutup game yang sedang dimainkan lalu kembali ke Game Space, dan mengakhiri sesi overlay
     * (riwayat tercatat, profil performa & DND dipulihkan di onDestroy).
     * Dengan Shizuku: `am force-stop`. Tanpa Shizuku: Game Space dibawa ke depan dulu supaya game
     * pindah ke latar belakang, baru killBackgroundProcesses (kemampuannya terbatas).
     */
    private fun exitGame() {
        if (exiting) return
        val pkg = gamePkg
        val sh = shell
        if (pkg.isNullOrBlank() || sh == null) {
            appendOutput("Game aktif tidak diketahui, tidak bisa keluar otomatis.\n")
            return
        }
        // Nama paket hanya boleh berisi karakter paket Android yang sah (dipakai di perintah shell).
        if (!Regex("[A-Za-z0-9._]+").matches(pkg)) {
            appendOutput("Nama paket game tidak valid.\n")
            return
        }
        exiting = true
        appendOutput("Menutup game dan kembali ke Game Space…\n")
        scope.launch {
            val privileged = sh.isPrivileged()
            // 1) Game Space ke depan lebih dulu agar terasa instan.
            openGameSpace()
            // 2) Tutup game.
            try {
                if (privileged) {
                    val component = ComponentName(this@OverlayService, GameSpaceMainActivity::class.java)
                        .flattenToString()
                    // `am start` dari shell tidak terkena batasan start activity dari latar belakang.
                    val cmd = "am start -n $component -f 0x34000000 >/dev/null 2>&1; am force-stop $pkg"
                    withTimeoutOrNull(4_000L) { sh.runCommand(cmd).collect { } }
                } else {
                    delay(700L)
                    withContext(Dispatchers.IO) {
                        runCatching { getSystemService(ActivityManager::class.java).killBackgroundProcesses(pkg) }
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                // Tetap lanjut mengakhiri sesi.
            }
            // 3) Akhiri sesi overlay (onDestroy mencatat riwayat & memulihkan profil performa).
            stopSelf()
        }
    }

    private fun openGameSpace() {
        val i = Intent(this, GameSpaceMainActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        )
        runCatching { startActivity(i) }.onFailure {
            appendOutput("Gagal membuka Game Space: ${it.message}\n")
        }
    }

    // ---------- Siklus hidup ----------

    override fun onDestroy() {
        if (sessionTs > 0L) {
            val dur = ((System.currentTimeMillis() - sessionStartMs) / 1000).toInt()
            val avg = if (fpsSamples.isEmpty()) 0 else fpsSamples.average().roundToInt()
            runCatching { PrimeStore.finishSession(this, sessionTs, dur, avg, maxTempC.roundToInt()) }
        }
        runJob?.cancel()
        statsJob?.cancel()
        fpsJob?.cancel()
        fpsMonitor?.stop()
        fpsMonitor = null
        val sh = shell
        shell = null
        if (sh != null && sessionTs > 0L && sh.isPrivileged()) {
            // Pulihkan profil performa (fixed performance, animasi, Game Mode) lalu lepas koneksi shell.
            val baseRestore = GameSpaceManager.buildTuningScript(GamePerformanceProfile.BALANCED, false, gamePkg, false)
            val restore = if (dpiChangedInOverlay) baseRestore + "\nwm density reset >/dev/null 2>&1 || true\n" else baseRestore
            CoroutineScope(Dispatchers.IO).launch {
                runCatching { withTimeoutOrNull(6_000L) { sh.runScript(restore).collect { } } }
                sh.dispose()
            }
        } else {
            sh?.dispose()
        }
        scope.cancel()
        crosshairView?.let { runCatching { wm.removeView(it) } }
        crosshairView = null
        root?.let { runCatching { wm.removeView(it) } }
        root = null
        gameModeOff(this)
        super.onDestroy()
    }

    private fun buildCrosshair() {
        val ch = PrimeStore.loadCrosshairConfig(this)
        if (!ch.enabled) return
        val sizePx = dp(ch.sizeDp * 2)
        val view = object : View(this) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = runCatching { Color.parseColor(ch.colorHex) }.getOrDefault(Color.GREEN)
                strokeWidth = dp(2).toFloat()
                style = Paint.Style.STROKE
            }
            private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = paint.color
                style = Paint.Style.FILL
            }
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val cx = width / 2f
                val cy = height / 2f
                val r = dp(ch.sizeDp / 2).toFloat()
                when (ch.style) {
                    0 -> canvas.drawCircle(cx, cy, dp(3).toFloat(), fillPaint)
                    2 -> {
                        canvas.drawCircle(cx, cy, r, paint)
                        canvas.drawCircle(cx, cy, dp(2).toFloat(), fillPaint)
                    }
                    else -> {
                        val gap = dp(3).toFloat()
                        canvas.drawLine(cx - r, cy, cx - gap, cy, paint)
                        canvas.drawLine(cx + gap, cy, cx + r, cy, paint)
                        canvas.drawLine(cx, cy - r, cx, cy - gap, paint)
                        canvas.drawLine(cx, cy + gap, cx, cy + r, paint)
                    }
                }
            }
        }
        val lp = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }
        runCatching {
            wm.addView(view, lp)
            crosshairView = view
        }
    }

    private fun quickToggleCrosshair() {
        val current = PrimeStore.loadCrosshairConfig(this)
        val next = current.copy(enabled = !current.enabled)
        PrimeStore.saveCrosshairConfig(this, next)
        crosshairView?.let { runCatching { wm.removeView(it) } }
        crosshairView = null
        if (next.enabled) {
            buildCrosshair()
            appendOutput("Crosshair diaktifkan.\n")
        } else {
            appendOutput("Crosshair dimatikan.\n")
        }
    }

    private fun applyLiveDpi(targetWidthDp: Int?) {
        val sh = shell ?: return
        if (!sh.isPrivileged()) {
            appendOutput("Ubah DPI butuh Shizuku aktif.\n")
            return
        }
        if (runJob?.isActive == true) {
            appendOutput("Masih ada proses berjalan. Tekan Stop dulu.\n")
            return
        }
        val cmd = if (targetWidthDp == null) {
            dpiChangedInOverlay = false
            "wm density reset && echo 'DPI dikembalikan ke default.'"
        } else {
            dpiChangedInOverlay = true
            "phys=\$(wm size 2>/dev/null | sed -n 's/.*Physical size: *\\([0-9]*x[0-9]*\\).*/\\1/p' | head -n 1); " +
                "pw=\$(echo \"\$phys\" | cut -dx -f1); ph=\$(echo \"\$phys\" | cut -dx -f2); " +
                "short_px=\$pw; if [ \"\$ph\" -lt \"\$pw\" ] 2>/dev/null; then short_px=\$ph; fi; " +
                "ndpi=\$(( (short_px * 160) / $targetWidthDp )); if [ \"\$ndpi\" -lt 160 ]; then ndpi=160; fi; " +
                "wm density \"\$ndpi\" && echo \"DPI disetel ke ${targetWidthDp}dp (density \$ndpi).\""
        }
        runJob = scope.launch {
            try {
                collectToOutput(sh.runCommand(cmd))
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                appendOutput("Error: ${e.message}\n")
            }
        }
    }

    private fun measurePingMs(): Int? = runCatching {
        val start = android.os.SystemClock.elapsedRealtime()
        Socket().use { s ->
            s.connect(InetSocketAddress("1.1.1.1", 53), 1200)
        }
        (android.os.SystemClock.elapsedRealtime() - start).toInt().coerceAtLeast(1)
    }.getOrNull()
}