package com.example.gamespace

import androidx.compose.ui.text.input.KeyboardType

import androidx.compose.foundation.text.KeyboardOptions

import androidx.compose.material3.OutlinedTextField

import android.app.Activity
import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Layers
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.GamePerformanceProfile
import com.example.data.ShellPackageLoader
import com.example.ffsensi.model.FreeFirePackages
import com.example.ffsensi.ui.SensiCalibratorDialog
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.drawable.toBitmap
import com.example.prime.drawLogo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val MAXE = 5
const val REGEN = 60_000L // 1 min per energy for demo / 30 mins for production

// true  = setelah saklar MODE PRIME + intro, langsung masuk dashboard (tanpa layar Home/Launch kedua).
// false = tampilkan lagi layar Home + energi/iklan + animasi Launch seperti semula.
const val SKIP_HOME_SCREEN = true

class EnergyManager(ctx: Context) {
    private val p = ctx.getSharedPreferences("gs1", 0)
    var e by mutableIntStateOf(p.getInt("e", MAXE)); private set
    private var et = p.getLong("et", System.currentTimeMillis())

    fun tick(now: Long = System.currentTimeMillis()) {
        if (e >= MAXE) et = now else {
            val k = ((now - et) / REGEN).toInt()
            if (k > 0) { e = minOf(MAXE, e + k); et = if (e >= MAXE) now else et + k * REGEN }
        }
        save()
    }
    fun leftSec(now: Long) = if (e >= MAXE) 0L else ((REGEN - (now - et)) / 1000).coerceAtLeast(0)
    fun spend(): Boolean {
        tick(); if (e < 1) return false
        if (e == MAXE) et = System.currentTimeMillis()
        e--; save(); return true
    }
    fun add() { tick(); e = minOf(MAXE, e + 1); if (e >= MAXE) et = System.currentTimeMillis(); save() }
    private fun save() = p.edit().putInt("e", e).putLong("et", et).apply()
}

class AdsManager(private val a: Activity) {
    private var ad: RewardedAd? = null
    fun load() {
        RewardedAd.load(a, com.example.BuildConfig.ADMOB_REWARDED_ID, AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(r: RewardedAd) { ad = r }
                override fun onAdFailedToLoad(e: LoadAdError) { ad = null }
            })
    }
    fun show(onReward: () -> Unit, onNone: () -> Unit) {
        val r = ad ?: run { load(); onNone(); return }
        ad = null
        r.show(a) { onReward() }
        load()
    }
}

// ---------- Warna & konstanta tampilan PRIME ----------
private val PBg = Color(0xFF0e0c0d)
private val PCard = Color(0xFF181416)
private val PCardHi = Color(0xFF211b1e)
private val PLine = Color(0xFF2e2629)
private val PText = Color(0xFFf2eeee)
private val PMuted = Color(0xFF9a8f92)
private val PRed = Color(0xFFff2342)

val PROFILES = mapOf(
    "Hemat" to "Batasi 60 FPS dan turunkan suhu. Baterai lebih awet.",
    "Seimbang" to "Performa stabil untuk sebagian besar game.",
    "Turbo" to "FPS maksimal. Suhu dan baterai lebih terkuras."
)
val TOGGLES = listOf("Blokir notifikasi", "Bersihkan RAM", "Kunci kecerahan layar", "Tolak panggilan masuk", "Layar 120 Hz", "Overlay game (FPS, CPU, GPU, RAM, terminal)")

/** Satu game terpasang (hasil deteksi aplikasi game saja). */
data class GameItem(val pkg: String, val name: String, val icon: ImageBitmap?)

/** Memuat daftar aplikasi GAME saja (kategori game / flag game / paket game dikenal). Panggil dari thread background. */
fun loadInstalledGames(ctx: Context): List<GameItem> =
    GameSpaceManager(ctx).loadLauncherApps(emptySet())
        .filter { it.isDetectedGame }
        .map { app ->
            GameItem(
                pkg = app.packageName,
                name = app.appName,
                icon = runCatching { app.icon?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull()
            )
        }

@Serializable
data class SessionRecord(
    val gameName: String,
    val timestamp: Long,
    val durationSec: Int,
    val avgFps: Int,
    val maxTemp: Int,
    val profile: String,
    val pkg: String = ""
)

class GameSpaceMainActivity : ComponentActivity() {
    lateinit var ads: AdsManager
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Activity ini exported: tolak bila lisensi tidak valid (cegah buka langsung lewat intent).
        if (!com.example.license.LicenseManager.get(this).check().isValid) {
            startActivity(
                Intent(this, com.example.MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
            finish()
            return
        }
        MobileAds.initialize(this) {}
        ads = AdsManager(this).also { it.load() }
        val energy = EnergyManager(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFFF2342), surface = Color(0xFF181416), background = Color(0xFF0e0c0d))) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    GameSpaceAppContainer(this@GameSpaceMainActivity, energy)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Lisensi dimatikan/kedaluwarsa saat layar ini terbuka: tutup.
        if (!com.example.license.LicenseManager.get(this).check().isValid) finish()
    }
}

@Composable
fun GameSpaceAppContainer(activity: GameSpaceMainActivity, energy: EnergyManager) {
    var currentScreen by remember { mutableStateOf(if (SKIP_HOME_SCREEN) "gs" else "home") } // "home", "launch", "gs"
    var activeTab by remember { mutableStateOf("v1") } // "v1": Game, "v2": Mode, "v3": Riwayat
    var selectedGame by remember { mutableStateOf<GameItem?>(null) }
    var globalProfile by remember { mutableStateOf("Seimbang") }
    var togglesState by remember { mutableStateOf(listOf(true, true, false, false, true, true)) }
    val prefs = remember { activity.getSharedPreferences("gs1", 0) }

    // Profil per game (disimpan per paket)
    var gameProfiles by remember {
        mutableStateOf(
            prefs.all.entries
                .filter { it.key.startsWith("profile:") && it.value is String }
                .associate { it.key.removePrefix("profile:") to (it.value as String) }
        )
    }

    var sessions by remember { mutableStateOf(PrimeStore.loadSessions(activity)) }
    val saveHistory = { list: List<SessionRecord> ->
        sessions = list
        PrimeStore.saveSessions(activity, list)
    }

    // Muat ulang riwayat saat kembali ke dashboard (overlay mengisi durasi/FPS/suhu saat sesi selesai)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) sessions = PrimeStore.loadSessions(activity)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var pins by remember { mutableStateOf(PrimeStore.pins(activity)) }
    var overlayConfig by remember { mutableStateOf(PrimeStore.loadOverlayConfig(activity)) }
    var sensiGame by remember { mutableStateOf<GameItem?>(null) }
    var sensiVersion by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    // Daftar game terpasang (hanya aplikasi game)
    var games by remember { mutableStateOf<List<GameItem>?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(reloadKey) {
        games = null
        games = withContext(Dispatchers.IO) {
            runCatching { loadInstalledGames(activity) }.getOrDefault(emptyList())
        }
    }

    // Telemetri perangkat (RAM, baterai, suhu) selama dashboard tampil
    val manager = remember { GameSpaceManager(activity) }
    var telemetry by remember { mutableStateOf<GameHardwareTelemetry?>(null) }
    LaunchedEffect(currentScreen) {
        if (currentScreen == "gs") {
            while (true) {
                telemetry = withContext(Dispatchers.IO) { runCatching { manager.readTelemetry() }.getOrNull() }
                delay(4000)
            }
        }
    }

    val full = currentScreen != "home"
    LaunchedEffect(currentScreen) {
        activity.requestedOrientation = if (full) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val c = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (full) c.hide(WindowInsetsCompat.Type.systemBars()) else c.show(WindowInsetsCompat.Type.systemBars())
    }

    val exitGameSpace = {
        activity.stopService(Intent(activity, OverlayService::class.java))
        gameModeOff(activity)
        if (SKIP_HOME_SCREEN) { activity.finish() } else { currentScreen = "home" }
    }

    BackHandler(currentScreen == "gs") { exitGameSpace() }

    val playGame: (GameItem) -> Unit = playGame@{ game ->
        val profile = gameProfiles[game.pkg] ?: globalProfile
        val overlayOn = togglesState.getOrElse(5) { true }
        if (overlayOn && !android.provider.Settings.canDrawOverlays(activity)) {
            Toast.makeText(activity, "Izinkan \"Tampil di atas aplikasi lain\" dulu agar overlay game muncul, lalu tekan Main lagi.", Toast.LENGTH_LONG).show()
            activity.startActivity(
                Intent(
                    android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:${activity.packageName}")
                )
            )
            return@playGame
        }
        selectedGame = null
        gameModeOn(activity, togglesState[0], togglesState[1])
        val ts = System.currentTimeMillis()
        if (overlayOn) {
            ContextCompat.startForegroundService(
                activity,
                Intent(activity, OverlayService::class.java)
                    .putExtra(OverlayService.EXTRA_SESSION_TS, ts)
                    .putExtra(OverlayService.EXTRA_GAME_PKG, game.pkg)
                    .putExtra(OverlayService.EXTRA_KEEP_SCREEN_ON, PrimeStore.keepScreenOn(activity, game.pkg))
            )
        }
        saveHistory(listOf(SessionRecord(game.name, ts, 0, 0, 0, profile, game.pkg)) + sessions)

        val script = PrimeStore.gameScript(activity, game.pkg)
        val animScale = PrimeStore.animScale(activity, game.pkg)
        val hz = PrimeStore.refreshRate(activity, game.pkg)
        val bright = PrimeStore.brightnessPercent(activity, game.pkg)
        val dns = PrimeStore.dnsPreset(activity, game.pkg)
        val dpiDp = PrimeStore.dpiScale(activity, game.pkg)
        val smooth = PrimeStore.smoothUi(activity, game.pkg)
        val tuning = when (profile) {
            "Hemat" -> GamePerformanceProfile.BATTERY_SAVER
            "Turbo" -> GamePerformanceProfile.PRO_GAMING
            else -> GamePerformanceProfile.BALANCED
        }
        scope.launch {
            val sh = OverlayShell(activity)
            try {
                // Profil performa hanya diterapkan bila overlay aktif, karena overlay yang memulihkannya saat sesi selesai.
                val applyTuning = overlayOn && sh.isPrivileged()
                if (!applyTuning && (animScale != "1.0" || hz != "default" || bright > 0 || dns != "default" || dpiDp != "default" || smooth)) {
                    Toast.makeText(
                        activity,
                        "Aktifkan Overlay & Shizuku agar skala animasi, refresh rate, Smooth UI, kecerahan, & DNS diterapkan.",
                        Toast.LENGTH_LONG
                    ).show()
                }
                if (applyTuning || script != null) {
                    Toast.makeText(activity, "Menyiapkan ${game.name}…", Toast.LENGTH_SHORT).show()
                    withTimeoutOrNull(12_000L) {
                        if (applyTuning) {
                            sh.runScript(
                                GameSpaceManager.buildTuningScript(
                                    profile = tuning,
                                    fastAnimations = false,
                                    targetGamePackage = game.pkg,
                                    enableGameMode = true,
                                    animationScaleOverride = animScale,
                                    refreshRateHz = hz,
                                    brightnessPercent = bright,
                                    dnsPreset = dns,
                                    targetWidthDp = dpiDp,
                                    smoothUi = smooth
                                )
                            ).collect { }
                        }
                        script?.let { sh.runScript(it.content).collect { } }
                    }
                }
            } finally {
                sh.dispose()
            }
            val launchIntent = activity.packageManager.getLaunchIntentForPackage(game.pkg)
            if (launchIntent != null) {
                activity.startActivity(launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } else {
                Toast.makeText(activity, "Tidak bisa membuka ${game.name}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val lastPlayed: GameItem? = sessions.firstOrNull { it.pkg.isNotBlank() }
        ?.let { rec -> games?.firstOrNull { it.pkg == rec.pkg } }

    Box(Modifier.fillMaxSize()) {
        when (currentScreen) {
            "home" -> HomeScreen(
                energy = energy,
                onLaunch = { currentScreen = "launch" },
                onWatchAd = {
                    activity.ads.show({ energy.add(); Toast.makeText(activity, "+1 energi ditambahkan", Toast.LENGTH_SHORT).show() }) {
                        Toast.makeText(activity, "Iklan belum siap, coba lagi sebentar", Toast.LENGTH_SHORT).show()
                    }
                },
                onBackToMain = { activity.finish() }
            )
            "launch" -> LaunchAnimationScreen { currentScreen = "gs" }
            else -> GameSpaceDashboard(
                activeTab = activeTab,
                onTabChange = { activeTab = it },
                globalProfile = globalProfile,
                onProfileChange = { globalProfile = it },
                toggles = togglesState,
                onToggleChange = { idx, v ->
                    val mutable = togglesState.toMutableList()
                    mutable[idx] = v
                    togglesState = mutable
                },
                sessions = sessions,
                onClearHistory = { saveHistory(emptyList()) },
                games = games,
                telemetry = telemetry,
                gameProfiles = gameProfiles,
                pins = pins,
                lastPlayed = lastPlayed,
                overlayConfig = overlayConfig,
                onOverlayConfigChange = {
                    overlayConfig = it
                    PrimeStore.saveOverlayConfig(activity, it)
                },
                onTogglePin = { pkg -> pins = PrimeStore.setPinned(activity, pkg, pkg !in pins) },
                onQuickPlay = playGame,
                onSelectGame = { selectedGame = it },
                onRefresh = { reloadKey++ },
                onExit = exitGameSpace
            )
        }

        selectedGame?.let { game ->
            val profile = gameProfiles[game.pkg] ?: globalProfile
            GameDetailBottomSheet(
                game = game,
                profile = profile,
                sensiVersion = sensiVersion,
                onDismiss = { selectedGame = null },
                onUpdateProfile = { p ->
                    gameProfiles = gameProfiles + (game.pkg to p)
                    prefs.edit().putString("profile:${game.pkg}", p).apply()
                },
                onOpenSensi = { sensiGame = game },
                onPlayNow = { playGame(game) }
            )
        }

        sensiGame?.let { g ->
            SensiCalibratorDialog(
                onDismiss = { sensiGame = null },
                onSaveRecommendation = { rec ->
                    PrimeStore.saveSensi(activity, g.pkg, rec)
                    sensiVersion++
                    sensiGame = null
                    Toast.makeText(activity, "Rekomendasi sensitivitas disimpan.", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

@Composable
fun HomeScreen(energy: EnergyManager, onLaunch: () -> Unit, onWatchAd: () -> Unit, onBackToMain: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { energy.tick(); now = System.currentTimeMillis(); delay(1000) } }
    val left = energy.leftSec(now)

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Mizzx PRIME", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFFf2eeee))
            TextButton(onClick = onBackToMain) { Text("Keluar App", color = Color(0xFFff2342)) }
        }
        Text("Selamat datang kembali", color = Color(0xFF9a8f92), fontSize = 14.sp)

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF181416)),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color(0xFF2e2629), RoundedCornerShape(16.dp))
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("GAME PRIME", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFFf2eeee))
                Text("Mode khusus untuk main game. Performa maksimal, notifikasi diam, dan pengaturan siap pakai.", color = Color(0xFF9a8f92), fontSize = 13.sp)

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(MAXE) { i ->
                        Box(
                            Modifier
                                .weight(1f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (i < energy.e) Color(0xFFff2342) else Color(0xFF2a2225))
                        )
                    }
                }
                Text(
                    if (energy.e >= MAXE) "Energi penuh ${energy.e}/$MAXE" else "Energi ${energy.e}/$MAXE, +1 dalam ${left / 60}:${"%02d".format(left % 60)}",
                    color = Color(0xFF9a8f92), fontSize = 12.sp
                )

                Text("Satu kali Launch memakai 1 energi. Energi habis? Tonton iklan untuk +1.", color = Color(0xFF9a8f92), fontSize = 12.sp)

                Button(
                    enabled = energy.e >= 1,
                    onClick = { if (energy.spend()) onLaunch() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFff2342)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (energy.e >= 1) "Launch" else "Energi habis", fontWeight = FontWeight.Bold)
                }

                if (energy.e < MAXE) {
                    OutlinedButton(
                        onClick = onWatchAd,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFf2eeee)),
                        border = BorderStroke(1.dp, Color(0xFF2e2629)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Tonton iklan, +1 energi", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun LaunchAnimationScreen(onComplete: () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(1800, easing = LinearEasing))
        onComplete()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0a0708))
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val t = (progress.value / 0.35f).coerceIn(0f, 1f)
            val w = size.width
            val h = size.height
            val x = -w * 0.6f + w * 2.2f * t
            drawPath(
                Path().apply {
                    moveTo(x + w * 0.15f, 0f)
                    lineTo(x + w * 0.75f, 0f)
                    lineTo(x + w * 0.6f, h)
                    lineTo(x, h)
                    close()
                },
                Color(0xFFff2342)
            )
        }

        Column(
            Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "MIZZX PRIME",
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.alpha(((progress.value - 0.2f) / 0.2f).coerceIn(0f, 1f))
            )
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier
                    .fillMaxWidth(0.7f)
                    .height(4.dp)
                    .background(Color(0x33FFFFFF))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(((progress.value - 0.35f) / 0.55f).coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(Color(0xFFff2342))
                )
            }
        }
    }
}

@Composable
fun GameSpaceDashboard(
    activeTab: String,
    onTabChange: (String) -> Unit,
    globalProfile: String,
    onProfileChange: (String) -> Unit,
    toggles: List<Boolean>,
    onToggleChange: (Int, Boolean) -> Unit,
    sessions: List<SessionRecord>,
    onClearHistory: () -> Unit,
    games: List<GameItem>?,
    telemetry: GameHardwareTelemetry?,
    gameProfiles: Map<String, String>,
    pins: Set<String>,
    lastPlayed: GameItem?,
    overlayConfig: OverlayConfig,
    onOverlayConfigChange: (OverlayConfig) -> Unit,
    onTogglePin: (String) -> Unit,
    onQuickPlay: (GameItem) -> Unit,
    onSelectGame: (GameItem) -> Unit,
    onRefresh: () -> Unit,
    onExit: () -> Unit
) {
    Row(
        Modifier
            .fillMaxSize()
            .background(PBg)
            .safeDrawingPadding()
    ) {
        NavigationRail(
            modifier = Modifier.width(92.dp),
            containerColor = PCard,
            header = {
                Spacer(Modifier.height(10.dp))
                Canvas(Modifier.size(40.dp)) {
                    drawLogo(center, size.minDimension / 2f * .92f, glow = .3f)
                }
                Spacer(Modifier.height(14.dp))
            }
        ) {
            RailTab(activeTab == "v1", "Game", Icons.Filled.SportsEsports) { onTabChange("v1") }
            RailTab(activeTab == "v2", "Mode", Icons.Filled.Tune) { onTabChange("v2") }
            RailTab(activeTab == "v5", "Tweak", Icons.Filled.Speed) { onTabChange("v5") }
            RailTab(activeTab == "v3", "Riwayat", Icons.Filled.History) { onTabChange("v3") }
            RailTab(activeTab == "v4", "Overlay", Icons.Filled.Layers) { onTabChange("v4") }
        }

        Column(
            Modifier
                .fillMaxSize()
                .weight(1f)
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("GAME PRIME", fontSize = 20.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp, color = PText)
                    ProfileChip(globalProfile)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (activeTab == "v1") {
                        IconButton(onClick = onRefresh) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Segarkan daftar game", tint = PMuted)
                        }
                    }
                    OutlinedButton(
                        onClick = onExit,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PText),
                        border = BorderStroke(1.dp, PLine),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                    ) {
                        Text("Keluar", fontSize = 12.sp)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Box(Modifier.fillMaxSize().weight(1f)) {
                when (activeTab) {
                    "v2" -> ModeTabContent(globalProfile, onProfileChange, toggles, onToggleChange)
                    "v5" -> TweakTabContent(games, lastPlayed)
                    "v3" -> HistoryTabContent(sessions, onClearHistory)
                    "v4" -> OverlayTabContent(overlayConfig, onOverlayConfigChange)
                    else -> GameTabContent(games, telemetry, gameProfiles, globalProfile, pins, lastPlayed, onTogglePin, onQuickPlay, onSelectGame)
                }
            }
        }
    }
}

@Composable
private fun RailTab(selected: Boolean, label: String, icon: ImageVector, onClick: () -> Unit) {
    NavigationRailItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(icon, contentDescription = label) },
        label = { Text(label, fontWeight = FontWeight.Bold, fontSize = 12.sp) },
        colors = NavigationRailItemDefaults.colors(
            selectedIconColor = PRed,
            selectedTextColor = PRed,
            indicatorColor = PCardHi,
            unselectedIconColor = PMuted,
            unselectedTextColor = PMuted
        )
    )
}

@Composable
private fun ProfileChip(profile: String) {
    Surface(shape = RoundedCornerShape(6.dp), color = PCardHi) {
        Text(
            profile, color = PRed, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = PCard),
        border = BorderStroke(1.dp, PLine),
        modifier = modifier
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = PText)
            Text(label, color = PMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun GameIcon(game: GameItem, size: Dp) {
    val shape = RoundedCornerShape(12.dp)
    if (game.icon != null) {
        Image(
            bitmap = game.icon,
            contentDescription = game.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(shape)
        )
    } else {
        Box(
            Modifier.size(size).clip(shape).background(PCardHi),
            contentAlignment = Alignment.Center
        ) {
            Text(game.name.take(1).uppercase(), color = PRed, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
    }
}

@Composable
private fun GameCard(game: GameItem, profile: String, pinned: Boolean, onPin: () -> Unit, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = PCard),
        border = BorderStroke(1.dp, PLine),
        modifier = Modifier.fillMaxWidth().clip(shape).clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GameIcon(game, 48.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    game.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PText,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                ProfileChip(profile)
            }
            IconButton(onClick = onPin, modifier = Modifier.size(36.dp)) {
                Icon(
                    if (pinned) Icons.Filled.Star else Icons.Filled.StarBorder,
                    contentDescription = if (pinned) "Lepas favorit" else "Jadikan favorit",
                    tint = if (pinned) PRed else PMuted
                )
            }
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = PRed)
        }
    }
}

@Composable
fun GameTabContent(
    games: List<GameItem>?,
    telemetry: GameHardwareTelemetry?,
    gameProfiles: Map<String, String>,
    globalProfile: String,
    pins: Set<String>,
    lastPlayed: GameItem?,
    onTogglePin: (String) -> Unit,
    onQuickPlay: (GameItem) -> Unit,
    onSelectGame: (GameItem) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(220.dp),
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("${games?.size ?: 0}", "Game terdeteksi", Modifier.weight(1f))
                StatTile(
                    telemetry?.let { "%.1f GB".format(it.availableRamMb / 1024f) } ?: "-",
                    "RAM tersedia", Modifier.weight(1f)
                )
                StatTile(telemetry?.let { "${it.batteryPercent}%" } ?: "-", "Baterai", Modifier.weight(1f))
                StatTile(
                    telemetry?.let { "%.1f°C".format(it.batteryTempC) } ?: "-",
                    "Suhu baterai", Modifier.weight(1f)
                )
            }
        }

        lastPlayed?.let { lp ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PCard),
                    border = BorderStroke(1.dp, PRed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GameIcon(lp, 44.dp)
                        Column(Modifier.weight(1f)) {
                            Text("Terakhir dimainkan", color = PMuted, fontSize = 11.sp)
                            Text(lp.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = PText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(onClick = { onQuickPlay(lp) }, colors = ButtonDefaults.buttonColors(containerColor = PRed)) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Main", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) { LiveMonitorCard() }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Game terpasang", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PText)
        }

        when {
            games == null -> item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = PRed, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Memindai game…", color = PMuted, fontSize = 13.sp)
                }
            }
            games.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PCard),
                    border = BorderStroke(1.dp, PLine),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Belum ada game terdeteksi", fontWeight = FontWeight.Bold, color = PText, fontSize = 15.sp)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Hanya aplikasi game yang ditampilkan di sini. Pasang game, lalu ketuk tombol segarkan.",
                            color = PMuted, fontSize = 12.sp, textAlign = TextAlign.Center
                        )
                    }
                }
            }
            else -> items(
                games.sortedWith(compareByDescending<GameItem> { it.pkg in pins }.thenBy { it.name.lowercase() }),
                key = { it.pkg }
            ) { game ->
                GameCard(game, gameProfiles[game.pkg] ?: globalProfile, game.pkg in pins, { onTogglePin(game.pkg) }) { onSelectGame(game) }
            }
        }
    }
}

@Composable
private fun OptionChipRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            val sel = value == selected
            Button(
                onClick = { onSelect(value) },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = if (sel) PRed else PBg),
                border = BorderStroke(1.dp, if (sel) PRed else PLine),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(label, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = if (sel) Color.White else PText, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ProfilePicker(selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PROFILES.keys.forEach { p ->
            val sel = p == selected
            Button(
                onClick = { onSelect(p) },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = if (sel) PRed else PBg),
                border = BorderStroke(1.dp, if (sel) PRed else PLine),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(p, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (sel) Color.White else PText)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModeTabContent(
    globalProfile: String,
    onProfileChange: (String) -> Unit,
    toggles: List<Boolean>,
    onToggleChange: (Int, Boolean) -> Unit
) {
    val ctx = LocalContext.current
    var whitelist by remember { mutableStateOf(PrimeStore.ramWhitelist(ctx)) }
    var showWhitelistSheet by remember { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize().widthIn(max = 720.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = PCard),
                border = BorderStroke(1.dp, PLine),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Profil performa bawaan", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PText)
                    ProfilePicker(globalProfile, onProfileChange)
                    Text(PROFILES[globalProfile] ?: "", color = PMuted, fontSize = 12.sp)
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = PCard),
                border = BorderStroke(1.dp, PLine),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        "Saat game dibuka", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PText,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                    TOGGLES.forEachIndexed { idx, label ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, color = PText, fontSize = 14.sp)
                            Switch(
                                checked = toggles[idx],
                                onCheckedChange = { onToggleChange(idx, it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = PRed)
                            )
                        }
                        if (idx < TOGGLES.size - 1) {
                            HorizontalDivider(color = PLine, thickness = 1.dp)
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = PCard),
                border = BorderStroke(1.dp, PLine),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Whitelist RAM Boost", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PText)
                    Text(
                        if (whitelist.isEmpty()) "Belum ada pengecualian. Aplikasi seperti WhatsApp/Discord bisa ikut dihentikan saat RAM Boost."
                        else "${whitelist.size} aplikasi dikecualikan agar tetap berjalan saat RAM Boost.",
                        color = PMuted,
                        fontSize = 12.sp
                    )
                    OutlinedButton(
                        onClick = { showWhitelistSheet = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PText),
                        border = BorderStroke(1.dp, PLine)
                    ) {
                        Text("Pilih aplikasi whitelist")
                    }
                }
            }
        }
    }

    if (showWhitelistSheet) {
        val installedApps = remember {
            val pm = ctx.packageManager
            pm.getInstalledApplications(0)
                .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != ctx.packageName }
                .map { it.packageName to (runCatching { pm.getApplicationLabel(it).toString() }.getOrDefault(it.packageName)) }
                .sortedBy { it.second.lowercase() }
        }
        ModalBottomSheet(
            onDismissRequest = { showWhitelistSheet = false },
            containerColor = PCard
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Whitelist RAM Boost", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PText)
                Text("Centang aplikasi yang tidak boleh dihentikan saat RAM Boost.", color = PMuted, fontSize = 12.sp)
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(installedApps, key = { it.first }) { (pkg, label) ->
                        val checked = whitelist.contains(pkg)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    whitelist = PrimeStore.setRamWhitelisted(ctx, pkg, !checked)
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    whitelist = PrimeStore.setRamWhitelisted(ctx, pkg, it)
                                }
                            )
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text(label, color = PText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(pkg, color = PMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { showWhitelistSheet = false },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PText),
                    border = BorderStroke(1.dp, PLine),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Selesai") }
            }
        }
    }
}


@Composable
fun TweakTabContent(
    games: List<GameItem>?,
    lastPlayed: GameItem?
) {
    val ctx = LocalContext.current
    val gameList = games.orEmpty()
    var selectedPkg by remember(gameList.size, lastPlayed?.pkg) {
        mutableStateOf(lastPlayed?.pkg ?: gameList.firstOrNull()?.pkg ?: "")
    }
    val activeGame = gameList.firstOrNull { it.pkg == selectedPkg } ?: gameList.firstOrNull()
    val pkg = activeGame?.pkg.orEmpty()

    var animScale by remember(pkg) { mutableStateOf(if (pkg.isNotEmpty()) PrimeStore.animScale(ctx, pkg) else "1.0") }
    var hz by remember(pkg) { mutableStateOf(if (pkg.isNotEmpty()) PrimeStore.refreshRate(ctx, pkg) else "default") }
    var dpiDp by remember(pkg) { mutableStateOf(if (pkg.isNotEmpty()) PrimeStore.dpiScale(ctx, pkg) else "default") }
    var customDpiInput by remember(pkg) { mutableStateOf(if (dpiDp != "default") dpiDp else "") }
    var bright by remember(pkg) { mutableStateOf(if (pkg.isNotEmpty()) PrimeStore.brightnessPercent(ctx, pkg) else -1) }
    var dns by remember(pkg) { mutableStateOf(if (pkg.isNotEmpty()) PrimeStore.dnsPreset(ctx, pkg) else "default") }
    var keepScreenOn by remember(pkg) { mutableStateOf(if (pkg.isNotEmpty()) PrimeStore.keepScreenOn(ctx, pkg) else false) }
    var smoothUi by remember(pkg) { mutableStateOf(if (pkg.isNotEmpty()) PrimeStore.smoothUi(ctx, pkg) else false) }
    var crosshair by remember { mutableStateOf(PrimeStore.loadCrosshairConfig(ctx)) }

    LazyColumn(
        Modifier.fillMaxSize().widthIn(max = 720.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = PCard),
                border = BorderStroke(1.dp, PLine),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Target Game", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PText)
                    if (gameList.isEmpty()) {
                        Text("Belum ada game terdeteksi.", color = PMuted, fontSize = 12.sp)
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(gameList, key = { it.pkg }) { g ->
                                val sel = g.pkg == pkg
                                Button(
                                    onClick = { selectedPkg = g.pkg },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = if (sel) PRed else PBg),
                                    border = BorderStroke(1.dp, if (sel) PRed else PLine),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(g.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else PText, maxLines = 1)
                                }
                            }
                        }
                        Text(
                            "Pengaturan di bawah diterapkan untuk ${activeGame?.name ?: "game"} saat Overlay & Shizuku aktif.",
                            color = PMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        if (pkg.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PCard),
                    border = BorderStroke(1.dp, PLine),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Layar & Sentuhan", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PText)

                        Text("Skala animasi", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PText)
                        OptionChipRow(
                            options = listOf("0.0" to "0x (Mati)", "0.5" to "0.5x", "0.75" to "0.75x", "1.0" to "1x"),
                            selected = animScale,
                            onSelect = { animScale = it; PrimeStore.setAnimScale(ctx, pkg, it) }
                        )

                        HorizontalDivider(color = PLine, thickness = 1.dp)
                        Text("Refresh rate layar", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PText)
                        OptionChipRow(
                            options = listOf("default" to "Default", "60" to "60Hz", "90" to "90Hz", "120" to "120Hz"),
                            selected = hz,
                            onSelect = { hz = it; PrimeStore.setRefreshRate(ctx, pkg, it) }
                        )

                        HorizontalDivider(color = PLine, thickness = 1.dp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Smooth UI", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PText)
                                Text("Refresh rate tertinggi + kurangi blur sistem saat game dibuka. Dipulihkan otomatis saat sesi selesai.", color = PMuted, fontSize = 11.sp)
                            }
                            Switch(checked = smoothUi, onCheckedChange = {
                                smoothUi = it
                                PrimeStore.setSmoothUi(ctx, pkg, it)
                            })
                        }

                        HorizontalDivider(color = PLine, thickness = 1.dp)
                        Text("DPI Licin (Smallest Width)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PText)
                        OptionChipRow(
                            options = listOf("default" to "Default", "500" to "500dp", "600" to "600dp", "720" to "720dp"),
                            selected = dpiDp,
                            onSelect = {
                                dpiDp = it
                                customDpiInput = if (it == "default") "" else it
                                PrimeStore.setDpiScale(ctx, pkg, it)
                            }
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = customDpiInput,
                                onValueChange = { txt -> customDpiInput = txt.filter { it.isDigit() }.take(4) },
                                placeholder = { Text("Custom dp (320–1200)", fontSize = 12.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val v = customDpiInput.toIntOrNull()
                                    if (v != null && v in 320..1200) {
                                        dpiDp = v.toString()
                                        PrimeStore.setDpiScale(ctx, pkg, dpiDp)
                                        Toast.makeText(ctx, "DPI custom ${dpiDp}dp disimpan", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(ctx, "Masukkan angka 320 sampai 1200", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = PRed),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Simpan", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.sp)
                            }
                        }
                        Text(
                            "Aktif: ${if (dpiDp == "default") "Default" else "${dpiDp}dp"} • Membuat aim lebih enteng tanpa menurunkan grafik (otomatis reset saat keluar Overlay).",
                            color = PMuted,
                            fontSize = 11.sp
                        )

                        HorizontalDivider(color = PLine, thickness = 1.dp)
                        Text("Kunci kecerahan layar", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PText)
                        OptionChipRow(
                            options = listOf("-1" to "Default", "50" to "50%", "75" to "75%", "100" to "100%"),
                            selected = bright.toString(),
                            onSelect = {
                                val v = it.toIntOrNull() ?: -1
                                bright = v
                                PrimeStore.setBrightnessPercent(ctx, pkg, v)
                            }
                        )

                        HorizontalDivider(color = PLine, thickness = 1.dp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Anti-Redup Layar (Keep Screen On)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PText)
                                Text("Layar tetap menyala selama berada di lobi/game.", color = PMuted, fontSize = 11.sp)
                            }
                            Switch(checked = keepScreenOn, onCheckedChange = {
                                keepScreenOn = it
                                PrimeStore.setKeepScreenOn(ctx, pkg, it)
                            })
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = PCard),
                border = BorderStroke(1.dp, PLine),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Jaringan & Bidikan", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PText)

                    if (pkg.isNotEmpty()) {
                        Text("Private DNS Gaming", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PText)
                        OptionChipRow(
                            options = listOf("default" to "Default", "cloudflare" to "1.1.1.1", "google" to "Google"),
                            selected = dns,
                            onSelect = { dns = it; PrimeStore.setDnsPreset(ctx, pkg, it) }
                        )
                        HorizontalDivider(color = PLine, thickness = 1.dp)
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Crosshair (Titik Bidik)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = PText)
                            Text("Tampilkan bidikan di tengah layar selama Overlay aktif.", color = PMuted, fontSize = 11.sp)
                        }
                        Switch(checked = crosshair.enabled, onCheckedChange = {
                            crosshair = crosshair.copy(enabled = it)
                            PrimeStore.saveCrosshairConfig(ctx, crosshair)
                        })
                    }
                    if (crosshair.enabled) {
                        OptionChipRow(
                            options = listOf("0" to "Titik", "1" to "Plus (+)", "2" to "Lingkar"),
                            selected = crosshair.style.toString(),
                            onSelect = {
                                crosshair = crosshair.copy(style = it.toIntOrNull() ?: 1)
                                PrimeStore.saveCrosshairConfig(ctx, crosshair)
                            }
                        )
                        OptionChipRow(
                            options = listOf("#00FF88" to "Hijau", "#FF3B30" to "Merah", "#00E5FF" to "Cyan", "#FFD60A" to "Kuning"),
                            selected = crosshair.colorHex,
                            onSelect = {
                                crosshair = crosshair.copy(colorHex = it)
                                PrimeStore.saveCrosshairConfig(ctx, crosshair)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryTabContent(sessions: List<SessionRecord>, onClearHistory: () -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().widthIn(max = 720.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item { WeeklyStatsRow(PrimeStore.weeklyStats(sessions)) }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Riwayat sesi", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PText)
                if (sessions.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) { Text("Hapus riwayat", color = PRed) }
                }
            }
        }

        if (sessions.isEmpty()) {
            item {
                Text(
                    "Belum ada sesi. Buka sebuah game dari tab Game dengan “Main sekarang”, sesinya akan tercatat di sini.",
                    color = PMuted, fontSize = 13.sp
                )
            }
        } else {
            items(sessions) { s ->
                val dateStr = SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(s.timestamp))
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PCard),
                    border = BorderStroke(1.dp, PLine),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                s.gameName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PText,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Text("$dateStr • profil ${s.profile}", color = PMuted, fontSize = 12.sp)
                        }
                        if (s.durationSec > 0) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${s.durationSec / 60} m ${s.durationSec % 60} dtk", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PText)
                                if (s.avgFps > 0) Text("${s.avgFps} FPS, ${s.maxTemp}°C", color = PMuted, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameDetailBottomSheet(
    game: GameItem,
    profile: String,
    sensiVersion: Int,
    onDismiss: () -> Unit,
    onUpdateProfile: (String) -> Unit,
    onOpenSensi: () -> Unit,
    onPlayNow: () -> Unit
) {
    var selectedProfile by remember(game.pkg) { mutableStateOf(profile) }
    val ctx = LocalContext.current
    var script by remember(game.pkg) { mutableStateOf(PrimeStore.gameScript(ctx, game.pkg)) }
    val isFreeFire = game.pkg == FreeFirePackages.FREE_FIRE || game.pkg == FreeFirePackages.FREE_FIRE_MAX
    val savedSensi = remember(game.pkg, sensiVersion) { PrimeStore.loadSensi(ctx, game.pkg) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val result = ShellPackageLoader.loadFromUris(ctx.contentResolver, listOf(uri))
            val first = result.candidates.firstOrNull()
            if (first != null) {
                PrimeStore.setGameScript(ctx, game.pkg, first.fileName, first.content)
                script = PrimeStore.gameScript(ctx, game.pkg)
            } else {
                Toast.makeText(ctx, result.errorMessage ?: "Skrip .sh tidak valid.", Toast.LENGTH_LONG).show()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = PCard
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GameIcon(game, 48.dp)
                Column {
                    Text(game.name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = PText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(game.pkg, color = PMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Text("Profil untuk game ini", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PText)
            ProfilePicker(selectedProfile) { p ->
                selectedProfile = p
                onUpdateProfile(p)
            }
            Text(PROFILES[selectedProfile] ?: "", color = PMuted, fontSize = 12.sp)

            HorizontalDivider(color = PLine, thickness = 1.dp)
            Text("Skrip otomatis (.sh)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PText)
            Text(
                script?.let { "Terpasang: ${it.name}. Dijalankan sebelum game dibuka." }
                    ?: "Belum ada. Skrip dijalankan otomatis tiap kali game dibuka dari sini.",
                color = PMuted, fontSize = 12.sp
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { picker.launch(arrayOf("*/*")) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PText),
                    border = BorderStroke(1.dp, PLine)
                ) { Text(if (script == null) "Pilih .sh" else "Ganti .sh") }
                if (script != null) {
                    OutlinedButton(
                        onClick = { PrimeStore.clearGameScript(ctx, game.pkg); script = null },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PRed),
                        border = BorderStroke(1.dp, PLine)
                    ) { Text("Hapus") }
                }
            }

            if (isFreeFire) {
                HorizontalDivider(color = PLine, thickness = 1.dp)
                Text("Sensitivitas Free Fire", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = PText)
                Text(
                    savedSensi?.let {
                        "Tersimpan: Umum ${it.generalSensi} • Red Dot ${it.redDotSensi} • 2x ${it.scope2xSensi} • 4x ${it.scope4xSensi} • AWM ${it.awmSensi} • DPI ${it.dpiRecommendation}"
                    } ?: "Kalibrasi singkat untuk mendapat rekomendasi sensitivitas sesuai sentuhanmu.",
                    color = PMuted, fontSize = 12.sp
                )
                OutlinedButton(
                    onClick = onOpenSensi,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PText),
                    border = BorderStroke(1.dp, PLine)
                ) { Text(if (savedSensi == null) "Kalibrasi sensitivitas" else "Kalibrasi ulang") }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PText),
                    border = BorderStroke(1.dp, PLine),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Tutup")
                }
                Button(
                    onClick = onPlayNow,
                    colors = ButtonDefaults.buttonColors(containerColor = PRed),
                    modifier = Modifier.weight(2f)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Main sekarang", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun LiveMonitorCard() {
    val samples by PrimeLive.samples.collectAsState()
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = PCard),
        border = BorderStroke(1.dp, PLine),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Pemantauan langsung", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PText)
            if (samples.size < 2) {
                Text(
                    "Buka game lewat “Main sekarang” (overlay aktif) untuk melihat grafik FPS dan suhu di sini.",
                    color = PMuted, fontSize = 12.sp
                )
            } else {
                val fpsVals = samples.map { it.fps.toFloat() }
                val tempVals = samples.map { it.tempC }
                val lastFps = samples.last().fps
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    MiniGraph(
                        "FPS", if (lastFps > 0) "$lastFps" else "--", fpsVals,
                        0f, (fpsVals.maxOrNull() ?: 60f).coerceAtLeast(60f), PRed, Modifier.weight(1f)
                    )
                    MiniGraph(
                        "Suhu baterai", "%.1f°C".format(samples.last().tempC), tempVals,
                        (tempVals.minOrNull() ?: 30f) - 1f, (tempVals.maxOrNull() ?: 40f) + 1f,
                        Color(0xFFffb020), Modifier.weight(1f)
                    )
                }
                if (fpsVals.all { it == 0f }) {
                    Text("FPS game yang akurat butuh Shizuku aktif.", color = PMuted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun MiniGraph(
    title: String, value: String, values: List<Float>,
    minV: Float, maxV: Float, color: Color, modifier: Modifier
) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, color = PMuted, fontSize = 11.sp)
            Text(value, color = PText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Canvas(Modifier.fillMaxWidth().height(56.dp)) {
            if (values.size >= 2) {
                val span = (maxV - minV).coerceAtLeast(1f)
                val step = size.width / (values.size - 1)
                val path = Path()
                values.forEachIndexed { i, v ->
                    val x = i * step
                    val y = size.height - ((v - minV) / span).coerceIn(0f, 1f) * size.height
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color, style = Stroke(width = 3f))
            }
        }
    }
}

private fun formatDuration(sec: Long): String =
    if (sec >= 3600) "${sec / 3600} j ${(sec % 3600) / 60} m" else "${sec / 60} m"

@Composable
private fun WeeklyStatsRow(stats: WeeklyStats) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("7 hari terakhir", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PText)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(formatDuration(stats.totalSec), "Total waktu main", Modifier.weight(1f))
            StatTile("${stats.sessions}", "Sesi", Modifier.weight(1f))
            StatTile(stats.topGame ?: "-", "Game terbanyak", Modifier.weight(1.4f))
        }
    }
}

@Composable
private fun ConfigSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = PText, fontSize = 14.sp)
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = PRed)
        )
    }
}

@Composable
fun OverlayTabContent(config: OverlayConfig, onChange: (OverlayConfig) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().widthIn(max = 720.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = PCard),
                border = BorderStroke(1.dp, PLine),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Tampilkan di overlay", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PText)
                    Spacer(Modifier.height(6.dp))
                    ConfigSwitch("FPS", config.showFps) { onChange(config.copy(showFps = it)) }
                    ConfigSwitch("CPU", config.showCpu) { onChange(config.copy(showCpu = it)) }
                    ConfigSwitch("GPU", config.showGpu) { onChange(config.copy(showGpu = it)) }
                    ConfigSwitch("RAM tersedia", config.showRam) { onChange(config.copy(showRam = it)) }
                    ConfigSwitch("Suhu baterai", config.showTemp) { onChange(config.copy(showTemp = it)) }
                    ConfigSwitch("Baterai", config.showBattery) { onChange(config.copy(showBattery = it)) }
                }
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = PCard),
                border = BorderStroke(1.dp, PLine),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Ukuran teks: ${config.textSizeSp} sp", color = PText, fontSize = 14.sp)
                    Slider(
                        value = config.textSizeSp.toFloat(),
                        onValueChange = { onChange(config.copy(textSizeSp = it.roundToInt())) },
                        valueRange = 9f..16f,
                        steps = 6,
                        colors = SliderDefaults.colors(thumbColor = PRed, activeTrackColor = PRed)
                    )
                    Text("Kepekatan latar: ${config.opacityPercent}%", color = PText, fontSize = 14.sp)
                    Slider(
                        value = config.opacityPercent.toFloat(),
                        onValueChange = { onChange(config.copy(opacityPercent = it.roundToInt())) },
                        valueRange = 40f..100f,
                        colors = SliderDefaults.colors(thumbColor = PRed, activeTrackColor = PRed)
                    )
                }
            }
        }
        item {
            Text(
                "Perubahan otomatis diterapkan ke overlay yang sedang berjalan (maks. 2 detik). " +
                    "Peringatan suhu ≥ 42°C, baterai ≤ 15%, dan FPS rendah tetap muncul di overlay.",
                color = PMuted, fontSize = 12.sp
            )
        }
    }
}

fun gameModeOn(ctx: Context, dnd: Boolean, clean: Boolean) {
    val nm = ctx.getSystemService(NotificationManager::class.java)
    if (dnd && nm?.isNotificationPolicyAccessGranted == true) {
        // Simpan mode DND sebelumnya supaya bisa dipulihkan persis saat keluar.
        val prefs = ctx.getSharedPreferences("gs1", 0)
        if (!prefs.contains("prev_dnd")) {
            prefs.edit().putInt("prev_dnd", nm.currentInterruptionFilter).apply()
        }
        // PRIORITY (bukan NONE): notifikasi diam tapi suara game/media tetap keluar.
        // INTERRUPTION_FILTER_NONE = "Total silence" yang membisukan semua suara game.
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
    }
    if (clean) {
        val am = ctx.getSystemService(ActivityManager::class.java)
        val whitelist = PrimeStore.ramWhitelist(ctx)
        ctx.packageManager.getInstalledApplications(0)
            .filter {
                (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 &&
                    it.packageName != ctx.packageName &&
                    !whitelist.contains(it.packageName)
            }
            .forEach { am?.killBackgroundProcesses(it.packageName) }
    }
}

fun gameModeOff(ctx: Context) {
    val nm = ctx.getSystemService(NotificationManager::class.java)
    if (nm?.isNotificationPolicyAccessGranted == true) {
        val prefs = ctx.getSharedPreferences("gs1", 0)
        val prev = prefs.getInt("prev_dnd", NotificationManager.INTERRUPTION_FILTER_ALL)
        if (prefs.contains("prev_dnd")) {
            nm.setInterruptionFilter(
                if (prev == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) NotificationManager.INTERRUPTION_FILTER_ALL else prev
            )
            prefs.edit().remove("prev_dnd").apply()
        }
    }
}