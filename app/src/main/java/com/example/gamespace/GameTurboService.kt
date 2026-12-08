package com.example.gamespace

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.data.GameGraphicsSettings
import com.example.data.GamePerformanceProfile
import com.example.data.PreferencesManager
import com.example.data.WirelessPreferences
import com.example.smartdpi.SmartDpiResolutionEngine
import com.example.smartdpi.SmartSwitchProfile
import com.example.overlay.FpsMetrics
import com.example.overlay.FpsMonitor
import com.example.overlay.FpsOverlayService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Foreground service powering Mizzx PRIME Game Turbo (ROG / Black Shark Edge Sidebar Style):
 * - Collapsed state: slim translucent edge handle snapped to left or right screen edge
 * - Tap or swipe inward from edge to expand sleek vertical gaming sidebar
 * - Monitors foreground game launches and provides live FPS, RAM, Temp, Profile, Boost, DND & Volume controls
 */
class GameTurboService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private lateinit var gameSpaceManager: GameSpaceManager
    private lateinit var preferencesManager: PreferencesManager
    private var fpsMonitor: FpsMonitor? = null
    private var ownsMonitor = false

    private var currentPrefs = WirelessPreferences()
    private var latestMetrics = FpsMetrics()
    private var latestTelemetry = GameHardwareTelemetry()

    private var isPanelExpanded = false
    private var isPreviewPinned = false
    private var isDockedRight = false
    private var activeGamePackage: String? = null
    private var activeGameLabel: String? = null
    private var gameSessionStartMs: Long = 0L
    private var nonGameStreak = 0
    private var dndActivatedBySession = false
    private var smartSwitchActive = false
    private var statusBannerMessage: String? = null

    private var rootContainer: LinearLayout? = null
    private var collapsedHandleView: LinearLayout? = null
    private var expandedPanelView: LinearLayout? = null
    private var rootParams: WindowManager.LayoutParams? = null
    private var rootDrawable: GradientDrawable? = null

    // Collapsed edge bar widgets
    private var edgeAccentBarView: View? = null
    private var edgeFpsMiniTextView: TextView? = null

    // Expanded sidebar widgets
    private var panelGameTitleView: TextView? = null
    private var panelTimerView: TextView? = null
    private var panelFpsValueView: TextView? = null
    private var panelRamValueView: TextView? = null
    private var panelTempValueView: TextView? = null
    private var panelProfileButtons: Map<GamePerformanceProfile, TextView> = emptyMap()
    private var panelBoostBtnView: TextView? = null
    private var panelDndBtnView: TextView? = null
    private var panelFpsHudBtnView: TextView? = null
    private var panelVolumeLabelView: TextView? = null
    private var panelStatusView: TextView? = null

    private var jobs = mutableListOf<Job>()

    companion object {
        private const val CHANNEL_ID = "mizzx_game_turbo_channel"
        private const val NOTIFICATION_ID = 4209

        const val ACTION_START_MONITOR = "com.example.gamespace.ACTION_START_MONITOR"
        const val ACTION_SHOW_PANEL = "com.example.gamespace.ACTION_SHOW_PANEL"
        const val ACTION_GAME_LAUNCHED = "com.example.gamespace.ACTION_GAME_LAUNCHED"
        const val ACTION_STOP = "com.example.gamespace.ACTION_STOP_TURBO"

        const val EXTRA_GAME_PACKAGE = "extra_game_package"
        const val EXTRA_GAME_NAME = "extra_game_name"

        private val _isServiceRunning = MutableStateFlow(false)
        val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

        private val _activeGameName = MutableStateFlow<String?>(null)
        val activeGameName: StateFlow<String?> = _activeGameName.asStateFlow()

        private var sharedMonitorProvider: (() -> FpsMonitor)? = null
        private var bridgeTuningHandler: (suspend (GamePerformanceProfile, String?, Boolean) -> Unit)? = null
        private var bridgeRamBoostHandler: (suspend () -> Unit)? = null
        private var bridgeSmartSwitchHandler: (suspend (SmartSwitchProfile, Boolean) -> Unit)? = null

        fun attachRuntimeHooks(
            monitorProvider: () -> FpsMonitor,
            tuningHandler: suspend (GamePerformanceProfile, String?, Boolean) -> Unit,
            ramBoostHandler: suspend () -> Unit,
            smartSwitchHandler: (suspend (SmartSwitchProfile, Boolean) -> Unit)? = null
        ) {
            sharedMonitorProvider = monitorProvider
            bridgeTuningHandler = tuningHandler
            bridgeRamBoostHandler = ramBoostHandler
            bridgeSmartSwitchHandler = smartSwitchHandler
        }

        fun startMonitor(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, GameTurboService::class.java).apply {
                action = ACTION_START_MONITOR
            }
            startCompat(context, intent)
            return true
        }

        fun showPanelPreview(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, GameTurboService::class.java).apply {
                action = ACTION_SHOW_PANEL
            }
            startCompat(context, intent)
            return true
        }

        fun notifyGameLaunched(context: Context, packageName: String, gameName: String): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            val intent = Intent(context, GameTurboService::class.java).apply {
                action = ACTION_GAME_LAUNCHED
                putExtra(EXTRA_GAME_PACKAGE, packageName)
                putExtra(EXTRA_GAME_NAME, gameName)
            }
            startCompat(context, intent)
            return true
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, GameTurboService::class.java))
        }

        private fun startCompat(context: Context, intent: Intent) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        gameSpaceManager = GameSpaceManager(applicationContext)
        preferencesManager = PreferencesManager(applicationContext)

        val shared = sharedMonitorProvider?.invoke()
        if (shared != null) {
            fpsMonitor = shared
            ownsMonitor = false
        } else {
            fpsMonitor = FpsMonitor(applicationContext).also { it.start() }
            ownsMonitor = true
        }

        latestTelemetry = gameSpaceManager.readTelemetry()
        attachOverlayWindow()
        _isServiceRunning.value = true

        jobs += serviceScope.launch {
            preferencesManager.preferences.collect { prefs ->
                currentPrefs = prefs
                refreshUi()
            }
        }

        fpsMonitor?.let { monitor ->
            jobs += serviceScope.launch {
                monitor.metrics.collect { metrics ->
                    latestMetrics = metrics
                    refreshUi()
                }
            }
        }

        // Foreground app & telemetry monitor loop
        jobs += serviceScope.launch {
            while (isActive) {
                val telemetry = withContext(Dispatchers.IO) { gameSpaceManager.readTelemetry() }
                latestTelemetry = telemetry
                pollForegroundGame()
                refreshUi()
                delay(1200L)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                serviceScope.launch {
                    preferencesManager.setGameTurboMonitorEnabled(false)
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_SHOW_PANEL -> {
                isPreviewPinned = true
                if (gameSessionStartMs == 0L) {
                    gameSessionStartMs = System.currentTimeMillis()
                }
                setPanelExpanded(true)
            }
            ACTION_GAME_LAUNCHED -> {
                val pkg = intent.getStringExtra(EXTRA_GAME_PACKAGE)
                val name = intent.getStringExtra(EXTRA_GAME_NAME)
                if (!pkg.isNullOrBlank()) {
                    onGameDetected(pkg, name ?: pkg, fromExplicitLaunch = true)
                }
            }
            ACTION_START_MONITOR, null -> {
                refreshUi()
            }
        }
        return START_STICKY
    }

    private suspend fun pollForegroundGame() {
        val foregroundPkg = withContext(Dispatchers.IO) {
            gameSpaceManager.detectForegroundPackage()
        } ?: return

        if (foregroundPkg == packageName || foregroundPkg == "com.android.systemui") {
            return
        }

        val gameLabel = withContext(Dispatchers.IO) {
            gameSpaceManager.resolveTargetGameLabel(foregroundPkg, currentPrefs.pinnedGamePackages)
        }

        if (gameLabel != null) {
            nonGameStreak = 0
            if (activeGamePackage != foregroundPkg) {
                onGameDetected(foregroundPkg, gameLabel, fromExplicitLaunch = false)
            }
        } else if (activeGamePackage != null) {
            nonGameStreak++
            if (nonGameStreak >= 2) {
                onGameExited()
            }
        }
    }

    private fun onGameDetected(packageName: String, label: String, fromExplicitLaunch: Boolean) {
        val isNewGame = activeGamePackage != packageName
        activeGamePackage = packageName
        activeGameLabel = label
        _activeGameName.value = label
        nonGameStreak = 0
        if (isNewGame || gameSessionStartMs == 0L) {
            gameSessionStartMs = System.currentTimeMillis()
        }
        syncSmartSwitchForGame(packageName)

        if (isNewGame || fromExplicitLaunch) {
            val gameProfile = currentPrefs.gameGraphicsProfiles[packageName]?.performanceProfile
                ?: currentPrefs.gameProfile
            isPreviewPinned = false
            setStatusBanner("Sidebar aktif: $label (${gameProfile.label})")
            if (currentPrefs.gamePanelAutoExpand || fromExplicitLaunch) {
                setPanelExpanded(true)
            } else {
                refreshUi()
            }

            serviceScope.launch {
                if (currentPrefs.gameDndEnabled && gameSpaceManager.hasDndPermission()) {
                    if (gameSpaceManager.setDoNotDisturb(true)) {
                        dndActivatedBySession = true
                    }
                }
                if (currentPrefs.gameAutoFpsOverlay && Settings.canDrawOverlays(applicationContext) &&
                    !FpsOverlayService.isOverlayRunning.value
                ) {
                    FpsOverlayService.start(applicationContext)
                }
                runCatching {
                    bridgeTuningHandler?.invoke(gameProfile, packageName, true)
                }
                latestTelemetry = withContext(Dispatchers.IO) { gameSpaceManager.readTelemetry() }
                refreshUi()
            }
        }
    }

    private fun onGameExited() {
        val wasActive = activeGamePackage != null
        activeGamePackage = null
        activeGameLabel = null
        _activeGameName.value = null
        nonGameStreak = 0
        if (!isPreviewPinned) {
            setPanelExpanded(false)
        }
        if (wasActive) {
            releaseSmartSwitch()
            if (dndActivatedBySession && gameSpaceManager.hasDndPermission()) {
                gameSpaceManager.setDoNotDisturb(false)
                dndActivatedBySession = false
            }
            serviceScope.launch {
                runCatching {
                    bridgeTuningHandler?.invoke(currentPrefs.gameProfile, null, false)
                }
            }
        }
        refreshUi()
    }

    /**
     * Semi Otomatis Smart Switch DPI: terapkan resolusi/DPI "Open Game" saat game target masuk layar,
     * dan kembalikan ("Close Game") saat pindah ke aplikasi non-game atau game non-target.
     */
    private fun syncSmartSwitchForGame(gamePackage: String) {
        val handler = bridgeSmartSwitchHandler ?: return
        val profile = currentPrefs.smartSwitch
        val targets = SmartDpiResolutionEngine.resolveTargetPackages(currentPrefs.pinnedGamePackages)
        val shouldBeActive = profile.isSemiAuto && gamePackage in targets
        if (shouldBeActive && !smartSwitchActive) {
            smartSwitchActive = true
            serviceScope.launch { runCatching { handler(profile, true) } }
        } else if (!shouldBeActive && smartSwitchActive) {
            smartSwitchActive = false
            serviceScope.launch { runCatching { handler(profile, false) } }
        }
    }

    private fun releaseSmartSwitch() {
        if (!smartSwitchActive) return
        smartSwitchActive = false
        val handler = bridgeSmartSwitchHandler ?: return
        val profile = currentPrefs.smartSwitch
        serviceScope.launch { runCatching { handler(profile, false) } }
    }

    private fun setStatusBanner(message: String) {
        statusBannerMessage = message
        serviceScope.launch {
            delay(3200L)
            if (statusBannerMessage == message) {
                statusBannerMessage = null
                refreshUi()
            }
        }
    }

    private fun startForegroundNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Game Turbo Mizzx PRIME",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Sidebar Edge ROG/Black Shark untuk kontrol game mengambang"
            }
            manager.createNotificationChannel(channel)
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showPanelIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, GameTurboService::class.java).apply { action = ACTION_SHOW_PANEL },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, GameTurboService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Mizzx PRIME • Edge Sidebar Aktif")
            .setContentText("Geser bilah tipis di tepi layar untuk membuka Game Sidebar.")
            .setContentIntent(openAppIntent)
            .addAction(0, "Buka Sidebar", showPanelIntent)
            .addAction(0, "Matikan", stopIntent)
            .setOngoing(true)
            .build()

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private fun attachOverlayWindow() {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        val density = resources.displayMetrics.density
        val bg = buildEdgeSurfaceDrawable(density, expanded = false, accent = profileAccentColor(currentPrefs.gameProfile))
        rootDrawable = bg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            elevation = 14 * density
        }
        rootContainer = root

        val collapsed = buildCollapsedEdgeHandle(density)
        val expanded = buildExpandedSidebarPanel(density)
        expanded.visibility = View.GONE

        collapsedHandleView = collapsed
        expandedPanelView = expanded

        root.addView(collapsed)
        root.addView(expanded)

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = (160 * density).roundToInt()
        }
        rootParams = params

        attachEdgeHandleGestureListener(collapsed, params)
        attachSidebarDragListener(expanded, params)

        runCatching { windowManager?.addView(root, params) }
        refreshUi()
    }

    /**
     * Bilah tepi tipis ala ROG / Black Shark (menempel rata ke sisi kiri/kanan layar)
     */
    private fun buildCollapsedEdgeHandle(density: Float): LinearLayout {
        val handleWidth = (22 * density).roundToInt()
        val handleHeight = (74 * density).roundToInt()
        val handle = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(handleWidth, handleHeight)
            setPadding((3 * density).roundToInt(), (8 * density).roundToInt(), (3 * density).roundToInt(), (8 * density).roundToInt())
        }

        val accentBar = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                (3.5f * density).roundToInt(),
                (44 * density).roundToInt()
            )
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 4 * density
                setColor(profileAccentColor(currentPrefs.gameProfile))
            }
        }
        edgeAccentBarView = accentBar

        val miniFps = TextView(this).apply {
            text = "⚡"
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(226, 232, 240))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = (2 * density).roundToInt()
            }
        }
        edgeFpsMiniTextView = miniFps

        handle.addView(accentBar)
        handle.addView(miniFps)
        return handle
    }

    /**
     * Sidebar vertikal ramping ala ROG / Black Shark saat diperluas
     */
    private fun buildExpandedSidebarPanel(density: Float): LinearLayout {
        val sidebarWidth = (238 * density).roundToInt()
        val maxScrollHeight = (resources.displayMetrics.heightPixels * 0.78f).roundToInt()
        val pad = (12 * density).roundToInt()

        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(sidebarWidth, LinearLayout.LayoutParams.WRAP_CONTENT)
            setPadding(pad, pad, pad, pad)
        }

        // Header: Emblem + Game Name + Collapse & Stop buttons
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val gameTitle = TextView(this).apply {
            text = "⚡ GAME SIDEBAR"
            setTextColor(Color.rgb(248, 250, 252))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(Typeface.DEFAULT_BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val timerLabel = TextView(this).apply {
            text = "Siaga • 00:00"
            setTextColor(Color.rgb(148, 163, 184))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.MONOSPACE
        }
        panelGameTitleView = gameTitle
        panelTimerView = timerLabel
        titleCol.addView(gameTitle)
        titleCol.addView(timerLabel)

        val collapseArrow = if (isDockedRight) "›" else "‹"
        val minBtn = createHeaderChip(density, collapseArrow) {
            isPreviewPinned = false
            setPanelExpanded(false)
        }
        val closeBtn = createHeaderChip(density, "×") {
            serviceScope.launch {
                preferencesManager.setGameTurboMonitorEnabled(false)
                stopSelf()
            }
        }.apply {
            (layoutParams as LinearLayout.LayoutParams).marginStart = (5 * density).roundToInt()
        }

        header.addView(titleCol)
        header.addView(minBtn)
        header.addView(closeBtn)
        outer.addView(header)

        // Scrollable body so sidebar remains accessible even in landscape mode
        val scrollBody = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (8 * density).roundToInt()
            }
        }

        val contentCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Telemetry strip: FPS | RAM | SUHU
        val metricsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val fpsTile = createMetricBox(density, "FPS")
        val ramTile = createMetricBox(density, "RAM")
        val tempTile = createMetricBox(density, "SUHU")
        panelFpsValueView = fpsTile.second
        panelRamValueView = ramTile.second
        panelTempValueView = tempTile.second

        metricsRow.addView(fpsTile.first, metricLp(density, endMargin = 5))
        metricsRow.addView(ramTile.first, metricLp(density, endMargin = 5))
        metricsRow.addView(tempTile.first, metricLp(density, endMargin = 0))
        contentCol.addView(metricsRow)

        // Section: MODE PERFORMA
        contentCol.addView(createSectionCaption(density, "MODE PERFORMA"))

        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val profileMap = LinkedHashMap<GamePerformanceProfile, TextView>()
        val labels = mapOf(
            GamePerformanceProfile.BATTERY_SAVER to "Hemat",
            GamePerformanceProfile.BALANCED to "Normal",
            GamePerformanceProfile.PRO_GAMING to "X-Mode"
        )
        GamePerformanceProfile.entries.forEachIndexed { idx, profile ->
            val btn = createActionPill(density, labels[profile] ?: profile.label) {
                selectProfileFromPanel(profile)
            }
            profileMap[profile] = btn
            modeRow.addView(
                btn,
                metricLp(density, endMargin = if (idx < GamePerformanceProfile.entries.lastIndex) 5 else 0)
            )
        }
        panelProfileButtons = profileMap
        contentCol.addView(modeRow)

        // Section: FITUR CEPAT (2x2 Grid ala ROG Armoury Crate)
        contentCol.addView(createSectionCaption(density, "ALAT GAMING"))

        val gridRow1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val boostBtn = createActionPill(density, "Boost RAM") { boostRamFromPanel() }
        val dndBtn = createActionPill(density, "Fokus DND") { toggleDndFromPanel() }
        panelBoostBtnView = boostBtn
        panelDndBtnView = dndBtn
        gridRow1.addView(boostBtn, metricLp(density, endMargin = 5))
        gridRow1.addView(dndBtn, metricLp(density, endMargin = 0))
        contentCol.addView(gridRow1)

        val gridRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (5 * density).roundToInt()
            }
        }
        val hudBtn = createActionPill(density, "FPS HUD") { toggleFpsOverlayFromPanel() }
        val openAppBtn = createActionPill(density, "Mizzx App") {
            val openIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            runCatching { startActivity(openIntent) }
        }
        panelFpsHudBtnView = hudBtn
        gridRow2.addView(hudBtn, metricLp(density, endMargin = 5))
        gridRow2.addView(openAppBtn, metricLp(density, endMargin = 0))
        contentCol.addView(gridRow2)

        // Section: AUDIO MEDIA
        contentCol.addView(createSectionCaption(density, "VOLUME MEDIA"))

        val volRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val volDown = createActionPill(density, "−") { adjustVolume(-1) }
        val volLabel = TextView(this).apply {
            text = "--%"
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(226, 232, 240))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
        }
        val volUp = createActionPill(density, "+") { adjustVolume(1) }
        panelVolumeLabelView = volLabel

        volRow.addView(volDown, metricLp(density, endMargin = 4))
        volRow.addView(volLabel, metricLp(density, endMargin = 4))
        volRow.addView(volUp, metricLp(density, endMargin = 0))
        contentCol.addView(volRow)

        // Status feedback banner
        val statusLine = TextView(this).apply {
            visibility = View.GONE
            setTextColor(Color.rgb(46, 229, 157))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (7 * density).roundToInt()
            }
        }
        panelStatusView = statusLine
        contentCol.addView(statusLine)

        scrollBody.addView(contentCol)
        if (resources.displayMetrics.heightPixels < (480 * density)) {
            scrollBody.layoutParams.height = maxScrollHeight
        }
        outer.addView(scrollBody)
        return outer
    }

    private fun createSectionCaption(density: Float, label: String): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.rgb(148, 163, 184))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (9 * density).roundToInt()
                bottomMargin = (4 * density).roundToInt()
            }
        }
    }

    private fun createHeaderChip(density: Float, textValue: String, onClick: () -> Unit): TextView {
        val sizePx = (26 * density).roundToInt()
        return TextView(this).apply {
            text = textValue
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(226, 232, 240))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(Typeface.DEFAULT_BOLD)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(190, 30, 41, 59))
            }
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
            setOnClickListener { onClick() }
        }
    }

    private fun createMetricBox(density: Float, label: String): Pair<LinearLayout, TextView> {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding((4 * density).roundToInt(), (5 * density).roundToInt(), (4 * density).roundToInt(), (5 * density).roundToInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8 * density
                setColor(Color.argb(195, 20, 27, 38))
                setStroke((1 * density).roundToInt(), Color.argb(115, 71, 85, 105))
            }
        }
        val title = TextView(this).apply {
            text = label
            setTextColor(Color.rgb(148, 163, 184))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
        }
        val value = TextView(this).apply {
            text = "--"
            setTextColor(Color.rgb(46, 229, 157))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
        }
        box.addView(title)
        box.addView(value)
        return box to value
    }

    private fun createActionPill(density: Float, label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.rgb(226, 232, 240))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding((5 * density).roundToInt(), (7 * density).roundToInt(), (5 * density).roundToInt(), (7 * density).roundToInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8 * density
                setColor(Color.argb(205, 24, 33, 46))
                setStroke((1 * density).roundToInt(), Color.argb(130, 71, 85, 105))
            }
            setOnClickListener { onClick() }
        }
    }

    private fun metricLp(density: Float, endMargin: Int): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = (endMargin * density).roundToInt()
        }
    }

    private fun selectProfileFromPanel(profile: GamePerformanceProfile) {
        serviceScope.launch {
            preferencesManager.setGameSpaceEnabled(true)
            val packageName = activeGamePackage
            if (packageName == null) {
                preferencesManager.setGameProfile(profile)
            } else {
                val settings = currentPrefs.gameGraphicsProfiles[packageName] ?: GameGraphicsSettings()
                preferencesManager.setGameGraphicsProfile(
                    packageName,
                    settings.copy(performanceProfile = profile)
                )
            }
            runCatching {
                bridgeTuningHandler?.invoke(profile, packageName, true)
            }
            setStatusBanner("Mode ${profile.label} diterapkan")
            refreshUi()
        }
    }

    private fun boostRamFromPanel() {
        serviceScope.launch {
            setStatusBanner("Membersihkan RAM latar belakang...")
            refreshUi()
            val freed = withContext(Dispatchers.IO) {
                val pinned = currentPrefs.pinnedGamePackages
                val candidates = gameSpaceManager.loadLauncherApps(pinned)
                    .filter { !it.isPinned && !it.isDetectedGame && it.packageName != activeGamePackage }
                    .map { it.packageName }
                gameSpaceManager.trimLocalBackgroundRam(candidates)
            }
            runCatching { bridgeRamBoostHandler?.invoke() }
            latestTelemetry = withContext(Dispatchers.IO) { gameSpaceManager.readTelemetry() }
            setStatusBanner(
                if (freed > 0) "RAM +$freed MB • Bebas ${latestTelemetry.availableRamMb} MB"
                else "RAM siap (${latestTelemetry.availableRamMb} MB bebas)"
            )
            refreshUi()
        }
    }

    private fun toggleDndFromPanel() {
        if (!gameSpaceManager.hasDndPermission()) {
            gameSpaceManager.openDndPermissionSettings()
            setStatusBanner("Berikan izin Jangan Ganggu untuk mode fokus")
            refreshUi()
            return
        }
        val target = !latestTelemetry.isDndActive
        gameSpaceManager.setDoNotDisturb(target)
        dndActivatedBySession = target
        latestTelemetry = gameSpaceManager.readTelemetry()
        serviceScope.launch { preferencesManager.setGameDndEnabled(target) }
        setStatusBanner(if (target) "Mode Fokus DND diaktifkan" else "Mode Fokus DND dimatikan")
        refreshUi()
    }

    private fun toggleFpsOverlayFromPanel() {
        if (FpsOverlayService.isOverlayRunning.value) {
            FpsOverlayService.stop(applicationContext)
            setStatusBanner("FPS HUD mengambang dimatikan")
        } else if (Settings.canDrawOverlays(applicationContext)) {
            FpsOverlayService.start(applicationContext)
            setStatusBanner("FPS HUD mengambang aktif")
        }
        refreshUi()
    }

    private fun adjustVolume(delta: Int) {
        val next = (latestTelemetry.mediaVolume + delta).coerceIn(0, latestTelemetry.mediaMaxVolume)
        gameSpaceManager.setMediaVolume(next)
        latestTelemetry = gameSpaceManager.readTelemetry()
        refreshUi()
    }

    private fun setPanelExpanded(expanded: Boolean) {
        isPanelExpanded = expanded
        collapsedHandleView?.visibility = if (expanded) View.GONE else View.VISIBLE
        expandedPanelView?.visibility = if (expanded) View.VISIBLE else View.GONE
        snapOverlayToEdge(expanded)
        refreshUi()
    }

    /**
     * Memastikan bilah tepi / sidebar selalu menempel rapat ke sisi kiri atau kanan layar
     */
    private fun snapOverlayToEdge(expanded: Boolean) {
        val container = rootContainer ?: return
        val params = rootParams ?: return
        val density = resources.displayMetrics.density
        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels

        val targetWidth = if (expanded) (238 * density).roundToInt() else (22 * density).roundToInt()
        params.x = if (isDockedRight) (screenW - targetWidth).coerceAtLeast(0) else 0
        params.y = params.y.coerceIn((24 * density).roundToInt(), (screenH - (96 * density).roundToInt()).coerceAtLeast(48))
        runCatching { windowManager?.updateViewLayout(container, params) }
    }

    private fun buildEdgeSurfaceDrawable(density: Float, expanded: Boolean, accent: Int): GradientDrawable {
        val r = if (expanded) 16 * density else 12 * density
        val radii = if (isDockedRight) {
            floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
        } else {
            floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
        }
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = radii
            setColor(if (expanded) Color.argb(242, 10, 14, 20) else Color.argb(175, 10, 14, 20))
            setStroke((1.5f * density).roundToInt(), accent)
        }
    }

    private fun refreshUi() {
        val density = resources.displayMetrics.density
        val activeProfile = activeGamePackage?.let {
            currentPrefs.gameGraphicsProfiles[it]?.performanceProfile
        } ?: currentPrefs.gameProfile
        val accent = profileAccentColor(activeProfile)

        val newBg = buildEdgeSurfaceDrawable(density, expanded = isPanelExpanded, accent = accent)
        rootDrawable = newBg
        rootContainer?.background = newBg

        (edgeAccentBarView?.background as? GradientDrawable)?.setColor(accent)
        val fpsVal = if (latestMetrics.fps > 0) "${latestMetrics.fps}" else "⚡"
        edgeFpsMiniTextView?.apply {
            text = fpsVal
            setTextColor(accent)
        }

        val gameTitle = activeGameLabel
        panelGameTitleView?.text = if (gameTitle != null) "⚡ $gameTitle" else "⚡ GAME SIDEBAR"

        val elapsedSec = if (gameSessionStartMs > 0L) {
            ((System.currentTimeMillis() - gameSessionStartMs) / 1000L).coerceAtLeast(0L)
        } else {
            0L
        }
        val min = elapsedSec / 60L
        val sec = elapsedSec % 60L
        val timerFormatted = "%02d:%02d".format(min, sec)
        val statusMode = if (gameTitle != null) "Aktif" else "Siaga"
        panelTimerView?.text = "$statusMode • ${activeProfile.label} • $timerFormatted"

        panelFpsValueView?.apply {
            text = if (latestMetrics.fps > 0) "${latestMetrics.fps}" else "--"
            setTextColor(accent)
        }
        panelRamValueView?.text = "${latestTelemetry.availableRamMb}M"
        panelTempValueView?.text = if (latestTelemetry.batteryTempC > 0f) {
            "${"%.1f".format(latestTelemetry.batteryTempC)}°"
        } else {
            "${latestTelemetry.batteryPercent}%"
        }

        panelProfileButtons.forEach { (profile, btn) ->
            val selected = activeProfile == profile
            val pAccent = profileAccentColor(profile)
            btn.setTextColor(if (selected) Color.rgb(11, 15, 20) else Color.rgb(226, 232, 240))
            btn.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8 * density
                if (selected) {
                    setColor(pAccent)
                } else {
                    setColor(Color.argb(205, 24, 33, 46))
                    setStroke((1 * density).roundToInt(), Color.argb(120, 71, 85, 105))
                }
            }
        }

        panelDndBtnView?.apply {
            val active = latestTelemetry.isDndActive
            text = if (active) "DND: On" else "Fokus DND"
            setTextColor(if (active) Color.rgb(11, 15, 20) else Color.rgb(226, 232, 240))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8 * density
                if (active) {
                    setColor(Color.rgb(56, 189, 248))
                } else {
                    setColor(Color.argb(205, 24, 33, 46))
                    setStroke((1 * density).roundToInt(), Color.argb(130, 71, 85, 105))
                }
            }
        }

        panelFpsHudBtnView?.apply {
            val active = FpsOverlayService.isOverlayRunning.value
            text = if (active) "HUD: On" else "FPS HUD"
            setTextColor(if (active) Color.rgb(11, 15, 20) else Color.rgb(226, 232, 240))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8 * density
                if (active) {
                    setColor(Color.rgb(46, 229, 157))
                } else {
                    setColor(Color.argb(205, 24, 33, 46))
                    setStroke((1 * density).roundToInt(), Color.argb(130, 71, 85, 105))
                }
            }
        }

        val volPct = ((latestTelemetry.mediaVolume.toFloat() / latestTelemetry.mediaMaxVolume.coerceAtLeast(1)) * 100f)
            .roundToInt()
        panelVolumeLabelView?.text = "$volPct%"

        val msg = statusBannerMessage
        panelStatusView?.apply {
            visibility = if (msg != null) View.VISIBLE else View.GONE
            text = msg ?: ""
            setTextColor(accent)
        }
    }

    private fun profileAccentColor(profile: GamePerformanceProfile): Int = when (profile) {
        GamePerformanceProfile.BATTERY_SAVER -> Color.rgb(46, 229, 157)
        GamePerformanceProfile.BALANCED -> Color.rgb(56, 189, 248)
        GamePerformanceProfile.PRO_GAMING -> Color.rgb(245, 158, 11)
    }

    /**
     * Gesture khusus bilah tepi:
     * - Tap atau geser ke arah dalam layar -> buka sidebar
     * - Geser vertikal / pindah sisi -> auto-snap ke tepi kiri atau kanan layar
     */
    private fun attachEdgeHandleGestureListener(
        target: View,
        params: WindowManager.LayoutParams
    ) {
        target.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            private var moved = false

            override fun onTouch(v: View?, event: MotionEvent): Boolean {
                val density = resources.displayMetrics.density
                val screenW = resources.displayMetrics.widthPixels
                val screenH = resources.displayMetrics.heightPixels

                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        moved = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - touchX).roundToInt()
                        val dy = (event.rawY - touchY).roundToInt()
                        if (abs(dx) > 6 || abs(dy) > 6) moved = true
                        params.x = (startX + dx).coerceIn(0, (screenW - (22 * density).roundToInt()).coerceAtLeast(0))
                        params.y = (startY + dy).coerceIn((24 * density).roundToInt(), (screenH - (96 * density).roundToInt()).coerceAtLeast(48))
                        rootContainer?.let { root ->
                            runCatching { windowManager?.updateViewLayout(root, params) }
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        val dx = event.rawX - touchX
                        val dy = event.rawY - touchY
                        val swipedInward = (!isDockedRight && dx > 28 * density && abs(dx) > abs(dy)) ||
                            (isDockedRight && dx < -28 * density && abs(dx) > abs(dy))

                        if (!moved || swipedInward) {
                            isPreviewPinned = true
                            setPanelExpanded(true)
                            v?.performClick()
                        } else {
                            // Auto-snap ke tepi kiri atau kanan terdekat
                            isDockedRight = event.rawX > (screenW / 2f)
                            snapOverlayToEdge(expanded = false)
                            refreshUi()
                        }
                        return true
                    }
                }
                return false
            }
        })
    }

    /**
     * Gesture pada sidebar yang sedang terbuka: geser ke arah tepi luar untuk melipat kembali
     */
    private fun attachSidebarDragListener(
        target: View,
        params: WindowManager.LayoutParams
    ) {
        target.setOnTouchListener(object : View.OnTouchListener {
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f

            override fun onTouch(v: View?, event: MotionEvent): Boolean {
                val density = resources.displayMetrics.density
                val screenH = resources.displayMetrics.heightPixels

                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dy = (event.rawY - touchY).roundToInt()
                        params.y = (startY + dy).coerceIn((24 * density).roundToInt(), (screenH - (160 * density).roundToInt()).coerceAtLeast(48))
                        rootContainer?.let { root ->
                            runCatching { windowManager?.updateViewLayout(root, params) }
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        val dx = event.rawX - touchX
                        val dy = event.rawY - touchY
                        val swipedOutward = (!isDockedRight && dx < -36 * density && abs(dx) > abs(dy)) ||
                            (isDockedRight && dx > 36 * density && abs(dx) > abs(dy))
                        if (swipedOutward) {
                            isPreviewPinned = false
                            setPanelExpanded(false)
                        }
                        return true
                    }
                }
                return false
            }
        })
    }

    override fun onDestroy() {
        super.onDestroy()
        _isServiceRunning.value = false
        _activeGameName.value = null
        jobs.forEach { it.cancel() }
        jobs.clear()
        serviceScope.cancel()
        if (smartSwitchActive) {
            // Service berhenti saat game masih aktif: pastikan layar tidak tertinggal di resolusi game.
            smartSwitchActive = false
            val handler = bridgeSmartSwitchHandler
            val profile = currentPrefs.smartSwitch
            if (handler != null) {
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { runCatching { handler(profile, false) } }
            }
        }
        if (dndActivatedBySession && gameSpaceManager.hasDndPermission()) {
            gameSpaceManager.setDoNotDisturb(false)
            dndActivatedBySession = false
        }
        rootContainer?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        rootContainer = null
        if (ownsMonitor) {
            fpsMonitor?.stop()
        }
    }
}
