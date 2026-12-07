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
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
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
import kotlin.math.roundToInt

/**
 * Overlay GAME PRIME (Tactical Visor Simpel):
 *  - Bilah visor transparan di tepi atas layar: FPS, CPU, RAM, PING.
 *  - Saat dibuka: hanya 1 baris tombol cepat + toggle DPI & Terminal (terlipat secara default)
 *    beserta 1 baris status ringkas agar tampilan tetap bersih dan tidak menutup game.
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
        private val VISOR_BG = Color.argb(122, 12, 14, 20)
        private val PANEL_BG = Color.argb(118, 18, 14, 18)
        private val FIELD_BG = Color.argb(115, 10, 10, 14)
        private val CHIP_BG = Color.argb(140, 36, 30, 34)
        private val MUTED = Color.parseColor("#B8AEB1")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var wm: WindowManager
    private var root: LinearLayout? = null
    private var visorBar: LinearLayout? = null
    private var crosshairView: View? = null
    @Volatile private var pingMs: Int? = null
    private var params: WindowManager.LayoutParams? = null
    private var keepScreenOn: Boolean = false
    @Volatile private var dpiChangedInOverlay: Boolean = false
    private var dpiBarView: LinearLayout? = null
    private var termBoxView: LinearLayout? = null

    private var statsText: TextView? = null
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

    private fun chamferBg(fillColor: Int, strokeColor: Int, cutDp: Int = 10): Drawable = object : Drawable() {
        private val baseFillAlpha = Color.alpha(fillColor)
        private val baseStrokeAlpha = Color.alpha(strokeColor)
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillColor
            style = Paint.Style.FILL
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = strokeColor
            style = Paint.Style.STROKE
            strokeWidth = dp(1).toFloat()
        }
        private val path = Path()

        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0f || h <= 0f) return
            val c = dp(cutDp).toFloat().coerceAtMost(minOf(w, h) / 3f)
            path.reset()
            path.moveTo(c, 0f)
            path.lineTo(w - c, 0f)
            path.lineTo(w, c)
            path.lineTo(w, h - c)
            path.lineTo(w - c, h)
            path.lineTo(c, h)
            path.lineTo(0f, h - c)
            path.lineTo(0f, c)
            path.close()
            canvas.drawPath(path, fillPaint)
            canvas.drawPath(path, strokePaint)
        }

        override fun setAlpha(alpha: Int) {
            val factor = (alpha.coerceIn(0, 255)) / 255f
            fillPaint.alpha = (baseFillAlpha * factor).roundToInt().coerceIn(0, 255)
            strokePaint.alpha = (baseStrokeAlpha * factor).roundToInt().coerceIn(80, 255)
            invalidateSelf()
        }

        override fun setColorFilter(cf: ColorFilter?) {
            fillPaint.colorFilter = cf
            strokePaint.colorFilter = cf
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private fun chip(label: String, danger: Boolean = false, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setSingleLine(true)
        setTextColor(if (danger) RED else Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(10f))
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setPadding(dp(8), dp(4), dp(8), dp(4))
        background = roundedBg(
            CHIP_BG, 7,
            if (danger) Color.argb(185, 255, 35, 66) else Color.argb(65, 255, 255, 255)
        )
        setOnClickListener { onClick() }
    }

    private fun buildOverlay() {
        wm = getSystemService(WindowManager::class.java)
        val ctx: Context = this

        val rootView = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        // --- Tactical Top Visor Bar (simpel & transparan di tepi atas) ---
        val visorRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = chamferBg(VISOR_BG, Color.argb(190, 255, 176, 32), cutDp = 10)
            setPadding(dp(12), dp(3), dp(10), dp(3))
        }
        visorBar = visorRow

        val stats = TextView(ctx).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(config.textSizeSp.toFloat()))
            typeface = Typeface.MONOSPACE
            setSingleLine(true)
            setShadowLayer(dp(2).toFloat(), 0f, dp(1).toFloat(), Color.argb(180, 0, 0, 0))
            text = "FPS -- • CPU -- • RAM -- • PING --"
            setPadding(0, 0, dp(7), 0)
        }
        statsText = stats
        visorRow.addView(stats, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val term = chip("▼") { setPanelOpen(!panelOpen) }
        toggleBtn = term
        val close = chip("×") { stopSelf() }
        visorRow.addView(term, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        visorRow.addView(close, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) })

        val alert = TextView(ctx).apply {
            setTextColor(GOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(9.5f))
            typeface = Typeface.DEFAULT_BOLD
            setSingleLine(true)
            setShadowLayer(dp(2).toFloat(), 0f, dp(1).toFloat(), Color.argb(180, 0, 0, 0))
            visibility = View.GONE
            setPadding(dp(6), dp(2), dp(6), 0)
        }
        alertText = alert

        rootView.addView(visorRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        rootView.addView(alert, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // --- Panel Kontrol Simpel (hanya tombol cepat + toggle DPI/Terminal) ---
        val panelView = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = chamferBg(PANEL_BG, Color.argb(185, 255, 35, 66), cutDp = 10)
            setPadding(dp(9), dp(6), dp(9), dp(6))
            visibility = View.GONE
        }

        // Baris 1: 6 tombol aksi utama
        val quickRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        quickRow.addView(chip("RAM") { quickCleanRam() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        quickRow.addView(chip("Aim") { quickToggleCrosshair() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4) })
        quickRow.addView(chip("DND") { quickToggleDnd() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4) })
        quickRow.addView(chip("Hemat") { quickSaverProfile() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4) })
        quickRow.addView(chip("Shot") { quickScreenshot() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4) })
        quickRow.addView(chip("Keluar", danger = true) { exitGame() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4) })
        panelView.addView(quickRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // Baris 2: Toggle DPI & Terminal + 1 baris status ringkas
        val subRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dpiToggle = chip("DPI ▾") {
            val next = dpiBarView?.visibility != View.VISIBLE
            dpiBarView?.visibility = if (next) View.VISIBLE else View.GONE
        }
        val termToggle = chip(">_ Terminal") {
            val next = termBoxView?.visibility != View.VISIBLE
            termBoxView?.visibility = if (next) View.VISIBLE else View.GONE
        }
        val statusTv = TextView(ctx).apply {
            setTextColor(MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(9.5f))
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
            text = "Siap"
            setPadding(dp(6), 0, 0, 0)
        }
        statusLine = statusTv
        subRow.addView(dpiToggle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        subRow.addView(termToggle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) })
        subRow.addView(statusTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        panelView.addView(subRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(5) })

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
            background = roundedBg(FIELD_BG, 7, Color.argb(80, 255, 255, 255))
            setPadding(dp(6), dp(3), dp(6), dp(3))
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
        val dpiScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            addView(dpiChips)
        }
        dpiBar.addView(dpiScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        panelView.addView(dpiBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(5) })

        // Bagian Terminal Mini (terlipat secara default)
        val termBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        termBoxView = termBox

        val outTv = TextView(ctx).apply {
            setTextColor(Color.parseColor("#F0ECED"))
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(9.5f))
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(false)
            setPadding(dp(7), dp(4), dp(7), dp(4))
        }
        outputText = outTv
        val scroll = ScrollView(ctx).apply {
            background = roundedBg(FIELD_BG, 7, Color.argb(55, 255, 255, 255))
            addView(outTv)
        }
        outputScroll = scroll
        termBox.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(50)).apply { topMargin = dp(5) })

        val inputRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val edit = EditText(ctx).apply {
            hint = "shell > perintah"
            setHintTextColor(MUTED)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, spPx(10f))
            typeface = Typeface.MONOSPACE
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_SEND
            background = roundedBg(FIELD_BG, 7, Color.argb(80, 255, 255, 255))
            setPadding(dp(7), dp(4), dp(7), dp(4))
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
        inputRow.addView(chip("Run") { submitCommand() }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) })
        inputRow.addView(chip(".sh") { pickScript() }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) })
        inputRow.addView(chip("Stop") { stopRunning() }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) })
        inputRow.addView(chip("Clear") { output.setLength(0); outputText?.text = ""; statusLine?.text = "Siap" }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) })
        termBox.addView(inputRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })

        panelView.addView(termBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        panel = panelView
        rootView.addView(panelView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                (if (keepScreenOn) WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON else 0),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = dp(4)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        }
        params = lp

        stats.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                val p = params ?: return false
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = p.x; startY = p.y
                        touchX = e.rawX; touchY = e.rawY
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        p.x = startX + (e.rawX - touchX).roundToInt()
                        p.y = startY + (e.rawY - touchY).roundToInt()
                        runCatching { wm.updateViewLayout(rootView, p) }
                        return true
                    }
                }
                return false
            }
        })

        root = rootView
        wm.addView(rootView, lp)
    }

    private fun setPanelOpen(open: Boolean) {
        panelOpen = open
        panel?.visibility = if (open) View.VISIBLE else View.GONE
        toggleBtn?.text = if (open) "▲" else "▼"
        val lp = params ?: return
        val dm = resources.displayMetrics
        lp.width = if (open) dp(370).coerceAtMost(dm.widthPixels - dp(24))
        else WindowManager.LayoutParams.WRAP_CONTENT
        if (!open) {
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
        val lastLine = text.trim().lineSequence().lastOrNull { it.isNotBlank() }
        if (!lastLine.isNullOrBlank()) {
            statusLine?.text = lastLine
        }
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

    // ---------- Pemantauan FPS / CPU / GPU / RAM / PING ----------

    private fun isSystemOrLauncher(pkg: String?): Boolean {
        if (pkg.isNullOrBlank()) return true
        return pkg == packageName ||
            pkg == "com.android.systemui" ||
            pkg.contains("launcher", ignoreCase = true) ||
            pkg.contains("home", ignoreCase = true)
    }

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
                val fg = withContext(Dispatchers.IO) { runCatching { gameManager.detectForegroundPackage() }.getOrNull() }
                if (!isSystemOrLauncher(fg)) {
                    detectedGamePkg = fg
                }
                if (!gamePkg.isNullOrBlank()) {
                    val isExited = !fg.isNullOrBlank() && fg != gamePkg && !isSystemOrLauncher(fg)
                    withContext(Dispatchers.Main) {
                        root?.visibility = if (isExited) View.GONE else View.VISIBLE
                    }
                }

                val raw = withContext(Dispatchers.IO) {
                    runCatching { sh.readStdout(OverlayStatsReader.STATS_COMMAND) }.getOrDefault("")
                }
                val reading = statsReader.parse(raw)
                cpu = reading.cpuPercent ?: cpu
                gpu = reading.gpuPercent
                if (config.showPing) {
                    pingMs = withContext(Dispatchers.IO) { measurePingMs() }
                }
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

        val primaryAlert = when {
            tempC >= HOT_TEMP_C -> "⚠ Suhu ${"%.1f".format(tempC)}°C tinggi, coba Hemat"
            !charging && batteryPct in 1..LOW_BATTERY -> "⚠ Baterai tinggal $batteryPct%"
            lowFpsStreak >= 3 -> "⚠ FPS rendah ($systemFps)"
            else -> null
        }

        alertText?.apply {
            if (primaryAlert == null) visibility = View.GONE else {
                text = primaryAlert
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
            text = if (items.isEmpty()) "Overlay kosong" else items.joinToString(" • ")
        }
        val bgAlpha = (config.opacityPercent * 255 / 100).coerceIn(70, 240)
        visorBar?.background?.alpha = bgAlpha
        panel?.background?.alpha = bgAlpha
        outputScroll?.background?.alpha = bgAlpha
    }

    // ---------- Tombol cepat ----------

    private fun quickCleanRam() {
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { gameModeOn(this@OverlayService, false, true) } }
            appendOutput("RAM dibersihkan.\n")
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
            appendOutput("Akses Jangan Ganggu belum diizinkan.\n")
            return
        }
        val active = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        nm.setInterruptionFilter(
            if (active) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY
        )
        appendOutput(if (active) "Jangan Ganggu dimatikan.\n" else "Jangan Ganggu aktif.\n")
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

    private fun exitGame() {
        if (exiting) return
        val sh = shell ?: return
        exiting = true
        scope.launch {
            val resolvedPkg = gamePkg?.takeIf { it.isNotBlank() }
                ?: detectedGamePkg?.takeIf { it.isNotBlank() }
                ?: withContext(Dispatchers.IO) {
                    runCatching { GameSpaceManager(applicationContext).detectForegroundPackage() }.getOrNull()
                }?.takeIf { !isSystemOrLauncher(it) }

            if (resolvedPkg.isNullOrBlank()) {
                exiting = false
                appendOutput("Paket game belum terdeteksi; kembali ke Game Space.\n")
                openGameSpace()
                return@launch
            }

            if (!Regex("[A-Za-z0-9._]+").matches(resolvedPkg)) {
                exiting = false
                appendOutput("Nama paket game tidak valid.\n")
                return@launch
            }

            appendOutput("Menutup $resolvedPkg…\n")
            val privileged = sh.isPrivileged()
            openGameSpace()
            try {
                if (privileged) {
                    val component = ComponentName(this@OverlayService, GameSpaceMainActivity::class.java)
                        .flattenToString()
                    val cmd = "am start -n $component -f 0x34000000 >/dev/null 2>&1; am force-stop $resolvedPkg"
                    withTimeoutOrNull(4_000L) { sh.runCommand(cmd).collect { } }
                } else {
                    delay(700L)
                    withContext(Dispatchers.IO) {
                        runCatching { getSystemService(ActivityManager::class.java).killBackgroundProcesses(resolvedPkg) }
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                // Tetap lanjut mengakhiri sesi.
            }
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
            appendOutput("Crosshair aktif.\n")
        } else {
            appendOutput("Crosshair mati.\n")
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