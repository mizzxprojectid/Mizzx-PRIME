package com.example.ui

import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import java.io.File
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.adb.AdbClient
import com.example.adb.AdbConnectionState
import com.example.adb.AdbAutoConnector
import com.example.adb.AdbKeyManager
import com.example.adb.AdbMdnsDiscovery
import com.example.adb.AdbPairingClient
import com.example.adb.DiscoveredAdbService
import com.example.adb.PairingNotificationHelper
import com.example.adb.ShellStreamEvent
import com.example.data.BenchmarkResultEntity
import com.example.data.ExecutionBackend
import com.example.data.ExecutionLogEntity
import com.example.data.GameGraphicsSettings
import com.example.data.GamePerformanceProfile
import com.example.data.LoadedShellCandidate
import com.example.data.OptimizerBackupEntity
import com.example.data.OptimizerLogEntity
import com.example.data.PreferencesManager
import com.example.data.ScriptCategory
import com.example.data.ShellBridgeDatabase
import com.example.data.ShellBridgeRepository
import com.example.data.ShellLoadResult
import com.example.data.ShellPackageLoader
import com.example.data.ShellScriptEntity
import com.example.data.WirelessPreferences
import com.example.ffsensi.engine.FreeFireDetector
import com.example.ffsensi.engine.FreeFireSensiEngine
import com.example.ffsensi.model.FreeFireApp
import com.example.ffsensi.model.FreeFirePackages
import com.example.ffsensi.model.FreeFireThermalStatus
import com.example.ffsensi.model.SensiProfilePreset
import com.example.ffsensi.model.SensitivityRecommendation
import com.example.gamespace.GameHardwareTelemetry
import com.example.gamespace.GameSpaceManager
import com.example.gamespace.GameTurboService
import com.example.gamespace.InstalledGameApp
import com.example.smartdpi.SmartDpiResolutionEngine
import com.example.smartdpi.SmartSwitchProfile
import com.example.optimizer.engine.GameOptimizerEngine
import com.example.optimizer.model.OptimizationRunSummary
import com.example.optimizer.model.OptimizerModule
import com.example.optimizer.model.OptimizerPreset
import com.example.optimizer.model.TweakItem
import com.example.overlay.FpsMetrics
import com.example.overlay.FpsMonitor
import com.example.overlay.FpsOverlayService
import com.example.overlay.FpsSourceMode
import com.example.shizuku.ShizukuManager
import com.example.shizuku.ShizukuStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

data class TerminalLine(
    val id: Long,
    val text: String,
    val kind: Kind
) {
    enum class Kind {
        COMMAND,
        STDOUT,
        STDERR,
        INFO
    }
}

private class BoundedOutputCapture {
    private val content = StringBuilder()
    private var truncated = false

    fun append(chunk: String) {
        val remaining = MAX_CHARS - content.length
        if (remaining <= 0) {
            truncated = true
            return
        }
        val charsToAppend = minOf(chunk.length, remaining)
        content.append(chunk, 0, charsToAppend)
        if (charsToAppend < chunk.length) truncated = true
    }

    override fun toString(): String {
        return if (truncated) {
            "$content\n[Output trimmed in history after $MAX_CHARS characters]"
        } else {
            content.toString()
        }
    }
}

private const val MAX_CHARS = 256 * 1024

sealed class PairingUiState {
    data object Idle : PairingUiState()
    data class Pairing(val host: String, val port: Int) : PairingUiState()
    data class Success(val message: String) : PairingUiState()
    data class Error(val message: String) : PairingUiState()
}

class ShellBridgeViewModel(application: Application) : AndroidViewModel(application) {

    private val keyManager = AdbKeyManager(application)
    private val pairingClient = AdbPairingClient(keyManager)
    private val adbClient = AdbClient(keyManager)
    private val mdnsDiscovery = AdbMdnsDiscovery(application)
    private val shizukuManager = ShizukuManager(application)
    private val fpsMonitor = FpsMonitor(application, adbClient, shizukuManager)
    private val gameSpaceManager = GameSpaceManager(application)
    private val preferencesManager = PreferencesManager(application)
    private val repository: ShellBridgeRepository

    val connectionState: StateFlow<AdbConnectionState> = adbClient.connectionState
    val discoveredServices: StateFlow<List<DiscoveredAdbService>> = mdnsDiscovery.services
    val isDiscovering: StateFlow<Boolean> = mdnsDiscovery.isDiscovering
    val shizukuStatus: StateFlow<ShizukuStatus> = shizukuManager.status
    val fpsMetrics: StateFlow<FpsMetrics> = fpsMonitor.metrics
    val isSystemFpsOverlayRunning: StateFlow<Boolean> = FpsOverlayService.isOverlayRunning
    val isGameTurboRunning: StateFlow<Boolean> = GameTurboService.isServiceRunning
    val activeTurboGameName: StateFlow<String?> = GameTurboService.activeGameName

    private val _hasOverlayPermission = MutableStateFlow(Settings.canDrawOverlays(application))
    val hasOverlayPermission: StateFlow<Boolean> = _hasOverlayPermission.asStateFlow()

    private val _hasUsageStatsPermission = MutableStateFlow(gameSpaceManager.hasUsageStatsPermission())
    val hasUsageStatsPermission: StateFlow<Boolean> = _hasUsageStatsPermission.asStateFlow()

    private val _gameTelemetry = MutableStateFlow(gameSpaceManager.readTelemetry())
    val gameTelemetry: StateFlow<GameHardwareTelemetry> = _gameTelemetry.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledGameApp>>(emptyList())
    val installedApps: StateFlow<List<InstalledGameApp>> = _installedApps.asStateFlow()

    private val _isBoostingRam = MutableStateFlow(false)
    val isBoostingRam: StateFlow<Boolean> = _isBoostingRam.asStateFlow()

    val scripts: StateFlow<List<ShellScriptEntity>>
    val logs: StateFlow<List<ExecutionLogEntity>>
    val preferences: StateFlow<WirelessPreferences> = preferencesManager.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, WirelessPreferences())

    private val _pairingState = MutableStateFlow<PairingUiState>(PairingUiState.Idle)
    val pairingState: StateFlow<PairingUiState> = _pairingState.asStateFlow()

    // Log aktivitas proses debug nirkabel (discovery, pairing, koneksi) untuk layar Debug Nirkabel.
    private val _wirelessActivity = MutableStateFlow<List<String>>(emptyList())
    val wirelessActivity: StateFlow<List<String>> = _wirelessActivity.asStateFlow()
    private var pairingNotificationArmed = false
    private var lastLoggedPairingPort = 0
    private var lastLoggedConnectEndpoint: String? = null

    private fun logWireless(text: String) {
        val time = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
        _wirelessActivity.value = (_wirelessActivity.value + "[$time] $text").takeLast(200)
    }

    fun clearWirelessActivity() {
        _wirelessActivity.value = emptyList()
    }

    private val _terminalLines = MutableStateFlow<List<TerminalLine>>(
        listOf(
            TerminalLine(
                id = 1L,
                text = "Mizzx PRIME siap. Aktifkan layanan Shizuku dan berikan izin untuk menjalankan perintah shell.",
                kind = TerminalLine.Kind.INFO
            )
        )
    )
    val terminalLines: StateFlow<List<TerminalLine>> = _terminalLines.asStateFlow()

    private val _isExecuting = MutableStateFlow(false)
    val isExecuting: StateFlow<Boolean> = _isExecuting.asStateFlow()

    private val _isConnectingDialog = MutableStateFlow(false)
    val isConnectingDialog: StateFlow<Boolean> = _isConnectingDialog.asStateFlow()

    private val _lastExitCode = MutableStateFlow<Int?>(null)
    val lastExitCode: StateFlow<Int?> = _lastExitCode.asStateFlow()

    private val _lastDurationMs = MutableStateFlow<Long?>(null)
    val lastDurationMs: StateFlow<Long?> = _lastDurationMs.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _pendingShellLoad = MutableStateFlow<ShellLoadResult?>(null)
    val pendingShellLoad: StateFlow<ShellLoadResult?> = _pendingShellLoad.asStateFlow()

    data class PluginWebUiSession(
        val title: String,
        val modDir: String,
        val indexFile: File,
        val bridgeToken: String
    )

    private val _activeWebUiSession = MutableStateFlow<PluginWebUiSession?>(null)
    val activeWebUiSession: StateFlow<PluginWebUiSession?> = _activeWebUiSession.asStateFlow()

    fun dismissPluginWebUi() {
        _activeWebUiSession.value = null
    }

    val keyFingerprint: String = keyManager.getCertificateFingerprint()

    // === GAME BOOST OPTIMIZER STATES ===
    private val optimizerEngine: GameOptimizerEngine

    private val _optimizerPreset = MutableStateFlow(OptimizerPreset.SEIMBANG)
    val optimizerPreset: StateFlow<OptimizerPreset> = _optimizerPreset.asStateFlow()

    private val _optimizerSelectedModules = MutableStateFlow(OptimizerPreset.SEIMBANG.recommendedModules)
    val optimizerSelectedModules: StateFlow<Set<OptimizerModule>> = _optimizerSelectedModules.asStateFlow()

    private val _optimizerTargetPackages = MutableStateFlow<Set<String>>(emptySet())
    val optimizerTargetPackages: StateFlow<Set<String>> = _optimizerTargetPackages.asStateFlow()

    private val _optimizerPreviewItems = MutableStateFlow<List<Pair<TweakItem, String?>>>(emptyList())
    val optimizerPreviewItems: StateFlow<List<Pair<TweakItem, String?>>> = _optimizerPreviewItems.asStateFlow()

    private val _optimizerRunSummary = MutableStateFlow<OptimizationRunSummary?>(null)
    val optimizerRunSummary: StateFlow<OptimizationRunSummary?> = _optimizerRunSummary.asStateFlow()

    private val _optimizerProgressEvent = MutableStateFlow<GameOptimizerEngine.EngineProgressEvent?>(null)
    val optimizerProgressEvent: StateFlow<GameOptimizerEngine.EngineProgressEvent?> = _optimizerProgressEvent.asStateFlow()

    private val _isOptimizerExecuting = MutableStateFlow(false)
    val isOptimizerExecuting: StateFlow<Boolean> = _isOptimizerExecuting.asStateFlow()

    val optimizerBackups: StateFlow<List<OptimizerBackupEntity>>
    val optimizerLogs: StateFlow<List<OptimizerLogEntity>>
    val optimizerBenchmarks: StateFlow<List<BenchmarkResultEntity>>

    private val _isBenchmarking = MutableStateFlow(false)
    val isBenchmarking: StateFlow<Boolean> = _isBenchmarking.asStateFlow()

    private val _benchmarkProgressText = MutableStateFlow<String?>(null)
    val benchmarkProgressText: StateFlow<String?> = _benchmarkProgressText.asStateFlow()

    // === FREE FIRE SENSI STATES ===
    private val sensiEngine: FreeFireSensiEngine

    private val _ffInstalledGames = MutableStateFlow<List<FreeFireApp>>(emptyList())
    val ffInstalledGames: StateFlow<List<FreeFireApp>> = _ffInstalledGames.asStateFlow()

    private val _sensiPreset = MutableStateFlow(SensiProfilePreset.SEIMBANG)
    val sensiPreset: StateFlow<SensiProfilePreset> = _sensiPreset.asStateFlow()

    private val _sensiTargetPackage = MutableStateFlow(FreeFirePackages.FREE_FIRE)
    val sensiTargetPackage: StateFlow<String> = _sensiTargetPackage.asStateFlow()

    private val _isSensiExecuting = MutableStateFlow(false)
    val isSensiExecuting: StateFlow<Boolean> = _isSensiExecuting.asStateFlow()

    private val _sensiProgressText = MutableStateFlow<String?>(null)
    val sensiProgressText: StateFlow<String?> = _sensiProgressText.asStateFlow()

    private val _latestSensiRecommendation = MutableStateFlow<SensitivityRecommendation?>(null)
    val latestSensiRecommendation: StateFlow<SensitivityRecommendation?> = _latestSensiRecommendation.asStateFlow()

    val sensiThermalStatus: StateFlow<FreeFireThermalStatus>

    private var lineIdCounter = 2L
    private var executionJob: Job? = null
    private var autoConnectedEndpoint: String? = null

    init {
        val dao = ShellBridgeDatabase.getInstance(application).shellBridgeDao()
        repository = ShellBridgeRepository(dao)

        scripts = repository.scripts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
        logs = repository.logs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        optimizerEngine = GameOptimizerEngine(repository)
        optimizerBackups = repository.optimizerBackups.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
        optimizerLogs = repository.optimizerLogs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
        optimizerBenchmarks = repository.optimizerBenchmarks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        sensiEngine = FreeFireSensiEngine(repository)

        sensiThermalStatus = _gameTelemetry.map { telemetry ->
            val temp = telemetry.batteryTempC
            val statusText = when {
                temp >= 45f -> "Panas (Peringatan)"
                temp >= 40f -> "Hangat"
                else -> "Normal"
            }
            val warningMsg = if (temp >= 45f) "Suhu perangkat tinggi! Kurangi beban latar belakang." else null
            FreeFireThermalStatus(
                batteryTempC = temp,
                isThermalSafe = true,
                statusText = statusText,
                warningMessage = warningMsg
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FreeFireThermalStatus())

        viewModelScope.launch {
            repository.purgeNonModuleScripts()
            refreshFreeFireGames(application)
        }

        FpsOverlayService.attachSharedMonitorProvider { fpsMonitor }
        GameTurboService.attachRuntimeHooks(
            monitorProvider = { fpsMonitor },
            tuningHandler = { profile, targetPkg, enable ->
                val isBridgeReady = (connectionState.value is AdbConnectionState.Connected) ||
                    shizukuStatus.value.isReady
                if (isBridgeReady && !_isExecuting.value) {
                    val script = GameSpaceManager.buildTuningScript(
                        profile = profile,
                        fastAnimations = preferences.value.gameFastAnimations,
                        targetGamePackage = targetPkg,
                        enableGameMode = enable
                    )
                    runSilentBridgeScript(
                        scriptName = "Game Turbo (${profile.label})",
                        commandPreview = if (targetPkg != null) "cmd game mode ... $targetPkg" else "game_turbo.sh",
                        scriptContent = script
                    )
                }
            },
            ramBoostHandler = {
                val isBridgeReady = (connectionState.value is AdbConnectionState.Connected) ||
                    shizukuStatus.value.isReady
                if (isBridgeReady && !_isExecuting.value) {
                    runSilentBridgeScript(
                        scriptName = "Game Turbo RAM Boost",
                        commandPreview = "am kill-all && pm trim-caches 512M",
                        scriptContent = GameSpaceManager.buildRamBoostScript()
                    )
                }
            },
            smartSwitchHandler = { profile, isOpen -> handleSmartSwitch(profile, isOpen) }
        )
        fpsMonitor.start()
        viewModelScope.launch {
            preferences.collect { prefs ->
                fpsMonitor.setSourceMode(prefs.fpsSourceMode)
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            refreshInstalledGamesInternal()
            while (isActive) {
                _gameTelemetry.value = gameSpaceManager.readTelemetry()
                delay(2000L)
            }
        }

        viewModelScope.launch {
            PairingNotificationHelper.pairingFeedback.collect { (success, message) ->
                _pairingState.value = if (success) {
                    PairingUiState.Success(message)
                } else {
                    PairingUiState.Error(message)
                }
                _snackbarEvents.tryEmit(message)
                logWireless(
                    if (success) "Pairing via notifikasi berhasil" else "Pairing via notifikasi gagal: $message"
                )
                if (success) {
                    pairingNotificationArmed = false
                    connectAfterPairing()
                }
            }
        }

        viewModelScope.launch {
            discoveredServices.collect { services ->
                val pairingSvc = services.firstOrNull {
                    it.serviceType == DiscoveredAdbService.ServiceKind.TLS_PAIRING
                }
                if (pairingSvc == null) {
                    lastLoggedPairingPort = 0
                } else if (pairingSvc.port != lastLoggedPairingPort) {
                    lastLoggedPairingPort = pairingSvc.port
                    logWireless("Layanan pairing terdeteksi di ${pairingSvc.host}:${pairingSvc.port}")
                    if (pairingNotificationArmed) {
                        PairingNotificationHelper.showPairingPromptNotification(
                            getApplication<Application>(),
                            pairingSvc.host,
                            pairingSvc.port
                        )
                    }
                }
                val connectSvc = services.firstOrNull {
                    it.serviceType == DiscoveredAdbService.ServiceKind.TLS_CONNECT
                }
                val connectKey = connectSvc?.let { "${it.host}:${it.port}" }
                if (connectKey != lastLoggedConnectEndpoint) {
                    lastLoggedConnectEndpoint = connectKey
                    if (connectKey != null) logWireless("Layanan koneksi terdeteksi di $connectKey")
                }
                // Koneksi otomatis ke layanan Debugging nirkabel yang terdeteksi.
                val state = connectionState.value
                val busy = state is AdbConnectionState.Connected || state is AdbConnectionState.Connecting
                if (connectSvc != null && connectKey != null && !busy &&
                    preferences.value.autoConnectMdns && connectKey != autoConnectedEndpoint
                ) {
                    autoConnectedEndpoint = connectKey
                    logWireless("Menghubungkan otomatis ke $connectKey …")
                    connectToAdb(connectSvc.host, connectSvc.port)
                }
            }
        }
    }

    fun restartDiscovery() {
        autoConnectedEndpoint = null
        mdnsDiscovery.stopDiscovery()
        mdnsDiscovery.startDiscovery()
        logWireless("Memindai ulang layanan mDNS …")
        _snackbarEvents.tryEmit("Memindai layanan Wireless Debugging mDNS...")
    }

    fun startDiscovery() {
        if (!isDiscovering.value) {
            mdnsDiscovery.startDiscovery()
            logWireless("Mulai memindai layanan mDNS (pairing & koneksi)")
        }
    }

    fun stopDiscovery() {
        if (isDiscovering.value) {
            mdnsDiscovery.stopDiscovery()
            logWireless("Pemindaian mDNS dihentikan")
        }
    }

    private fun connectAfterPairing() {
        viewModelScope.launch {
            repeat(12) {
                val st = connectionState.value
                if (st is AdbConnectionState.Connected || st is AdbConnectionState.Connecting) return@launch
                val endpoint = discoveredServices.value.firstOrNull {
                    it.serviceType == DiscoveredAdbService.ServiceKind.TLS_CONNECT
                }
                if (endpoint != null) {
                    connectToAdb(endpoint.host, endpoint.port)
                    return@launch
                }
                delay(500L)
            }
            logWireless("Port koneksi belum terdeteksi. Pastikan Debugging nirkabel aktif, lalu buka ulang layar ini.")
        }
    }

    fun pairDevice(host: String, port: Int, pairingCode: String) {
        viewModelScope.launch {
            _pairingState.value = PairingUiState.Pairing(host, port)
            logWireless("Pairing ke $host:$port …")
            when (val result = pairingClient.pair(host, port, pairingCode)) {
                is AdbPairingClient.PairingResult.Success -> {
                    val msg = "Berhasil dipasangkan (${result.peerGuid}). Siap terhubung."
                    logWireless("Pairing berhasil")
                    _pairingState.value = PairingUiState.Success(msg)
                    appendTerminalLine("[PAIR] $msg", TerminalLine.Kind.INFO)
                    _snackbarEvents.tryEmit(msg)

                    val connectEndpoint = discoveredServices.value.firstOrNull {
                        it.serviceType == DiscoveredAdbService.ServiceKind.TLS_CONNECT
                    }
                    if (connectEndpoint != null) {
                        connectToAdb(connectEndpoint.host, connectEndpoint.port)
                    }
                }
                is AdbPairingClient.PairingResult.Failure -> {
                    _pairingState.value = PairingUiState.Error(result.reason)
                    logWireless("Pairing gagal: ${result.reason}")
                    appendTerminalLine("[PAIR GAGAL] ${result.reason}", TerminalLine.Kind.STDERR)
                }
            }
        }
    }

    fun clearPairingState() {
        _pairingState.value = PairingUiState.Idle
    }

    fun startAutoAdbConnection() {
        if (adbClient.connectionState.value is AdbConnectionState.Connected) return

        viewModelScope.launch {
            _isConnectingDialog.value = true
            try {
                val context = getApplication<android.app.Application>()
                val adbWifiEnabled = runCatching {
                    Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", 0)
                }.getOrDefault(0)

                // Restart discovery bersih agar NsdManager memicu onServiceFound ulang
                mdnsDiscovery.stopDiscovery()
                delay(150L)
                mdnsDiscovery.startDiscovery()

                var activePort: Int? = null
                var waited = 0

                while (activePort == null && waited < 5000) {
                    if (adbClient.connectionState.value is AdbConnectionState.Connected) return@launch

                    // 1. Cek hasil mDNS terbaru
                    val candidates = mdnsDiscovery.services.value.filter {
                        it.serviceType == DiscoveredAdbService.ServiceKind.TLS_CONNECT
                    }
                    for (svc in candidates) {
                        if (mdnsDiscovery.isEndpointReachable("127.0.0.1", svc.port)) {
                            activePort = svc.port
                            break
                        }
                    }

                    // 2. Cek port tersimpan dari sesi pairing/koneksi sebelumnya
                    if (activePort == null) {
                        val savedPort = context
                            .getSharedPreferences("mizzx_adb_prefs", android.content.Context.MODE_PRIVATE)
                            .getInt("last_connect_port", 0)
                        if (savedPort > 0 && mdnsDiscovery.isEndpointReachable("127.0.0.1", savedPort)) {
                            activePort = savedPort
                        }
                    }

                    // 3. Fallback pemindaian cepat socket lokal jika mDNS terlambat merespons
                    if (activePort == null && waited >= 1500) {
                        activePort = mdnsDiscovery.findLocalAdbConnectPort()
                    }

                    if (activePort == null) {
                        delay(300L)
                        waited += 300
                    }
                }

                if (adbClient.connectionState.value is AdbConnectionState.Connected) return@launch

                if (activePort != null) {
                    connectToAdb("127.0.0.1", activePort)
                } else {
                    _snackbarEvents.tryEmit(
                        "Layanan Debugging nirkabel tidak ditemukan. Coba matikan lalu nyalakan ulang sakelar Debugging nirkabel."
                    )
                }
            } finally {
                _isConnectingDialog.value = false
            }
        }
    }

    fun connectToAdb(host: String, port: Int) {
        viewModelScope.launch {
            preferencesManager.saveLastEndpoint(host, port)
            appendTerminalLine("Menghubungkan ke $host:$port via ADB TLS...", TerminalLine.Kind.INFO)
            logWireless("Menghubungkan ke $host:$port …")
            var result = adbClient.connect(host, port)
            var hint = ""
            if (result.isFailure && isRefusedOrTimeout(result.exceptionOrNull())) {
                mdnsDiscovery.invalidateEndpoint(port) // Hapus port lama dari daftar
                // Port Wireless Debugging berubah tiap kali diaktifkan ulang; port yang tersimpan/terdeteksi bisa basi.
                logWireless("Port $port tidak merespons (kemungkinan port lama). Memindai ulang port terbaru …")
                mdnsDiscovery.stopDiscovery()   // buang entri mDNS basi
                mdnsDiscovery.startDiscovery()
                var fresh: DiscoveredAdbService? = null
                var waited = 0
                while (fresh == null && waited < 5000) {
                    delay(400L)
                    waited += 400
                    fresh = discoveredServices.value.firstOrNull {
                        it.serviceType == DiscoveredAdbService.ServiceKind.TLS_CONNECT && it.port != port
                    }
                }
                val retry = fresh
                if (retry != null) {
                    logWireless("Menemukan port baru ${retry.host}:${retry.port}, mencoba lagi …")
                    autoConnectedEndpoint = "${retry.host}:${retry.port}"
                    preferencesManager.saveLastEndpoint(retry.host, retry.port)
                    result = adbClient.connect(retry.host, retry.port)
                } else {
                    val sameStillListed = discoveredServices.value.any {
                        it.serviceType == DiscoveredAdbService.ServiceKind.TLS_CONNECT && it.port == port
                    }
                    hint = if (sameStillListed) {
                        " Layanan terdeteksi tetapi menolak koneksi: matikan lalu hidupkan lagi Debugging nirkabel, lalu coba lagi."
                    } else {
                        " Layanan Debugging nirkabel tidak terdeteksi: pastikan 'Debugging nirkabel' aktif dan perangkat terhubung Wi-Fi."
                    }
                }
            }
            result.onSuccess { connected ->
                val proto = if (connected.isTls) "TLS 1.3" else "TCP"
                val model = connected.deviceModel.ifBlank { "Perangkat Android" }
                val msg = "Terhubung ke $model ($proto) di ${connected.host}:${connected.port}"
                appendTerminalLine(msg, TerminalLine.Kind.INFO)
                logWireless(msg)
                _snackbarEvents.tryEmit(msg)
            }.onFailure { err ->
                val msg = (err.message ?: "Koneksi gagal") + hint
                logWireless("Koneksi gagal: $msg")
                appendTerminalLine("Koneksi gagal: $msg", TerminalLine.Kind.STDERR)
                _snackbarEvents.tryEmit(msg)
            }
        }
    }

    private fun isRefusedOrTimeout(err: Throwable?): Boolean {
        var t = err
        while (t != null) {
            if (t is java.net.ConnectException || t is java.net.SocketTimeoutException) return true
            val m = t.message.orEmpty()
            if (m.contains("ECONNREFUSED", ignoreCase = true)) return true
            t = t.cause
        }
        return false
    }

    fun tryAutoReconnectAdb(context: Context) {
        viewModelScope.launch {
            if (connectionState.value !is AdbConnectionState.Connected && !shizukuStatus.value.isReady) {
                AdbAutoConnector.tryAutoReconnect(context, adbClient) { host, port ->
                    _snackbarEvents.tryEmit("Berhasil auto-reconnect ke $host:$port")
                }
            }
        }
    }

    fun disconnectAdb() {
        executionJob?.cancel()
        adbClient.disconnect()
        appendTerminalLine("Sesi Wireless Debugging diputus.", TerminalLine.Kind.INFO)
        logWireless("Sesi diputus")
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setDarkTheme(enabled) }
    }

    fun setTerminalFontSizeSp(sizeSp: Int) {
        viewModelScope.launch { preferencesManager.setTerminalFontSizeSp(sizeSp) }
    }

    fun setAutoConnectMdns(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setAutoConnectMdns(enabled) }
    }

    fun setAutoRunScriptsOnConnect(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setAutoRunScriptsOnConnect(enabled) }
    }

    fun setAutoActivateShizukuOnConnect(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setAutoActivateShizukuOnConnect(enabled) }
    }

    fun setExecutionBackend(backend: ExecutionBackend) {
        viewModelScope.launch { preferencesManager.setExecutionBackend(backend) }
    }

    fun setInAppFpsOverlay(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setShowInAppFpsOverlay(enabled) }
    }

    fun setFpsSourceMode(mode: FpsSourceMode) {
        fpsMonitor.setSourceMode(mode)
        viewModelScope.launch { preferencesManager.setFpsSourceMode(mode) }
    }

    fun refreshOverlayPermission(context: Context) {
        _hasOverlayPermission.value = Settings.canDrawOverlays(context)
        _hasUsageStatsPermission.value = gameSpaceManager.hasUsageStatsPermission()
    }

    fun openUsageAccessSettings(context: Context) {
        if (!gameSpaceManager.openUsageAccessSettings()) {
            _snackbarEvents.tryEmit("Tidak dapat membuka pengaturan Akses Penggunaan.")
        }
    }

    fun setGameTurboMonitorEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled) {
                preferencesManager.setGameTurboMonitorEnabled(false)
                GameTurboService.stop(context)
                _snackbarEvents.tryEmit("Game Turbo & Game Panel dinonaktifkan.")
                return@launch
            }
            if (!Settings.canDrawOverlays(context)) {
                _hasOverlayPermission.value = false
                openOverlayPermissionSettings(context)
                _snackbarEvents.tryEmit("Izinkan 'Tampilkan di atas aplikasi lain' untuk Game Panel mengambang.")
                return@launch
            }
            _hasOverlayPermission.value = true
            preferencesManager.setGameTurboMonitorEnabled(true)
            GameTurboService.startMonitor(context)
            val usageGranted = gameSpaceManager.hasUsageStatsPermission()
            _hasUsageStatsPermission.value = usageGranted
            _snackbarEvents.tryEmit(
                if (usageGranted) {
                    "Game Turbo aktif! Game Panel akan muncul otomatis saat game dibuka."
                } else {
                    "Game Turbo aktif. Izinkan 'Akses Penggunaan' untuk deteksi otomatis dari Home."
                }
            )
        }
    }

    fun setGamePanelAutoExpand(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setGamePanelAutoExpand(enabled) }
    }

    fun showGameTurboPanelNow(context: Context) {
        if (!Settings.canDrawOverlays(context)) {
            _hasOverlayPermission.value = false
            openOverlayPermissionSettings(context)
            _snackbarEvents.tryEmit("Izinkan 'Tampilkan di atas aplikasi lain' untuk membuka Game Panel.")
            return
        }
        _hasOverlayPermission.value = true
        viewModelScope.launch { preferencesManager.setGameTurboMonitorEnabled(true) }
        GameTurboService.showPanelPreview(context)
    }

    fun toggleSystemFpsOverlay(context: Context, enable: Boolean) {
        if (!enable) {
            FpsOverlayService.stop(context)
            _snackbarEvents.tryEmit("FPS Overlay sistem dihentikan.")
            return
        }
        if (!Settings.canDrawOverlays(context)) {
            _hasOverlayPermission.value = false
            openOverlayPermissionSettings(context)
            _snackbarEvents.tryEmit("Izinkan 'Tampilkan di atas aplikasi lain' untuk mengaktifkan FPS Overlay sistem.")
            return
        }
        _hasOverlayPermission.value = true
        val started = FpsOverlayService.start(context)
        if (started) {
            _snackbarEvents.tryEmit("FPS Overlay mengambang diaktifkan.")
        }
    }

    fun openOverlayPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            openDeveloperSettings(context)
        }
    }

    fun refreshGameSpaceState() {
        viewModelScope.launch(Dispatchers.IO) {
            _gameTelemetry.value = gameSpaceManager.readTelemetry()
            refreshInstalledGamesInternal()
        }
    }

    private suspend fun refreshInstalledGamesInternal() {
        val pinned = preferences.value.pinnedGamePackages
        _installedApps.value = gameSpaceManager.loadLauncherApps(pinned)
    }

    fun setGameSpaceEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            preferencesManager.setGameSpaceEnabled(enabled)
            val prefs = preferences.value
            if (enabled) {
                if (prefs.gameDndEnabled && gameSpaceManager.hasDndPermission()) {
                    gameSpaceManager.setDoNotDisturb(true)
                }
                if (prefs.gameAutoFpsOverlay) {
                    if (Settings.canDrawOverlays(context)) {
                        FpsOverlayService.start(context)
                    } else {
                        preferencesManager.setShowInAppFpsOverlay(true)
                    }
                }
                applyGameTuningIfBridgeReady(enableGameMode = true, targetPackage = null)
                val bridgeReady = (connectionState.value is AdbConnectionState.Connected) ||
                    shizukuStatus.value.isReady
                _snackbarEvents.tryEmit(
                    if (bridgeReady) {
                        "Mode Game Space (${prefs.gameProfile.label}) diaktifkan."
                    } else {
                        "Mode Game Space aktif, tetapi tuning sistem belum diterapkan. Sambungkan Shizuku atau Wireless ADB di tab Home."
                    }
                )
            } else {
                if (gameSpaceManager.hasDndPermission()) {
                    gameSpaceManager.setDoNotDisturb(false)
                }
                if (prefs.gameAutoFpsOverlay) {
                    FpsOverlayService.stop(context)
                    preferencesManager.setShowInAppFpsOverlay(false)
                }
                applyGameTuningIfBridgeReady(enableGameMode = false, targetPackage = null)
                _snackbarEvents.tryEmit("Mode Game Space dinonaktifkan.")
            }
            _gameTelemetry.value = withContext(Dispatchers.IO) { gameSpaceManager.readTelemetry() }
        }
    }

    fun setGameProfile(profile: GamePerformanceProfile) {
        viewModelScope.launch {
            preferencesManager.setGameProfile(profile)
            if (preferences.value.gameSpaceEnabled) {
                applyGameTuningIfBridgeReady(enableGameMode = true, targetPackage = null)
            }
            _snackbarEvents.tryEmit("Profil Game Space: ${profile.label}")
        }
    }

    fun setGameGraphicsProfile(packageName: String, settings: GameGraphicsSettings) {
        viewModelScope.launch {
            val previousProfile = preferences.value.gameGraphicsProfiles[packageName]
                ?.performanceProfile
            preferencesManager.setGameGraphicsProfile(packageName, settings)
            if (previousProfile != settings.performanceProfile && preferences.value.gameSpaceEnabled) {
                applyGameTuningIfBridgeReady(
                    enableGameMode = true,
                    targetPackage = packageName,
                    profileOverride = settings.performanceProfile
                )
            }
        }
    }

    fun applyGamePerformanceProfile(packageName: String, profile: GamePerformanceProfile) {
        viewModelScope.launch {
            applyGameTuningIfBridgeReady(
                enableGameMode = true,
                targetPackage = packageName,
                profileOverride = profile,
                showResult = true
            )
        }
    }

    fun setGameDndEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesManager.setGameDndEnabled(enabled)
            if (!gameSpaceManager.hasDndPermission()) {
                if (enabled) {
                    _snackbarEvents.tryEmit("Aktifkan izin Jangan Ganggu untuk mode fokus penuh.")
                    openDndSettings()
                }
                return@launch
            }
            if (preferences.value.gameSpaceEnabled || !enabled) {
                gameSpaceManager.setDoNotDisturb(enabled)
                _gameTelemetry.value = withContext(Dispatchers.IO) { gameSpaceManager.readTelemetry() }
            }
        }
    }

    fun openDndSettings() {
        if (!gameSpaceManager.openDndPermissionSettings()) {
            _snackbarEvents.tryEmit("Tidak dapat membuka pengaturan Jangan Ganggu.")
        }
    }

    fun setGameKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setGameKeepScreenOn(enabled) }
    }

    fun setGameAutoFpsOverlay(enabled: Boolean) {
        viewModelScope.launch { preferencesManager.setGameAutoFpsOverlay(enabled) }
    }

    fun setGameFastAnimations(enabled: Boolean) {
        viewModelScope.launch {
            preferencesManager.setGameFastAnimations(enabled)
            if (preferences.value.gameSpaceEnabled) {
                applyGameTuningIfBridgeReady(enableGameMode = true, targetPackage = null)
            }
        }
    }

    fun setMediaVolume(volume: Int) {
        gameSpaceManager.setMediaVolume(volume)
        _gameTelemetry.value = gameSpaceManager.readTelemetry()
    }

    fun togglePinnedGame(packageName: String) {
        viewModelScope.launch {
            val updated = preferences.value.pinnedGamePackages.toMutableSet()
            if (!updated.add(packageName)) {
                updated.remove(packageName)
            }
            preferencesManager.setPinnedGamePackages(updated)
            _installedApps.value = withContext(Dispatchers.IO) {
                gameSpaceManager.loadLauncherApps(updated)
            }
        }
    }

    fun boostGameRam() {
        if (_isBoostingRam.value) return
        viewModelScope.launch {
            _isBoostingRam.value = true
            try {
                val targetPkgs = withContext(Dispatchers.IO) {
                    _installedApps.value
                        .filter { !it.isPinned && !it.isDetectedGame }
                        .map { it.packageName }
                }
                val localFreedMb = withContext(Dispatchers.IO) {
                    gameSpaceManager.trimLocalBackgroundRam(targetPkgs)
                }

                val isBridgeReady = (connectionState.value is AdbConnectionState.Connected) ||
                    shizukuStatus.value.isReady
                if (isBridgeReady && !_isExecuting.value) {
                    runSilentBridgeScript(
                        scriptName = "Game Space RAM Boost",
                        commandPreview = "am kill-all && pm trim-caches 512M",
                        scriptContent = GameSpaceManager.buildRamBoostScript()
                    )
                }

                val updated = withContext(Dispatchers.IO) { gameSpaceManager.readTelemetry() }
                _gameTelemetry.value = updated
                val msg = if (localFreedMb > 0) {
                    "RAM dibersihkan (+${localFreedMb} MB tersedia • sisa ${updated.availableRamMb} MB)"
                } else {
                    "Optimasi RAM selesai (${updated.availableRamMb} MB tersedia)"
                }
                _snackbarEvents.tryEmit(msg)
            } finally {
                _isBoostingRam.value = false
            }
        }
    }

    fun launchGameInSpace(context: Context, game: InstalledGameApp) {
        viewModelScope.launch {
            val prefs = preferences.value
            if (!prefs.gameSpaceEnabled) {
                preferencesManager.setGameSpaceEnabled(true)
            }
            if (prefs.gameDndEnabled && gameSpaceManager.hasDndPermission()) {
                gameSpaceManager.setDoNotDisturb(true)
            }
            if (prefs.gameAutoFpsOverlay) {
                if (Settings.canDrawOverlays(context)) {
                    FpsOverlayService.start(context)
                } else {
                    preferencesManager.setShowInAppFpsOverlay(true)
                }
            }
            applyGameTuningIfBridgeReady(enableGameMode = true, targetPackage = game.packageName)
            if (Settings.canDrawOverlays(context)) {
                preferencesManager.setGameTurboMonitorEnabled(true)
                GameTurboService.notifyGameLaunched(context, game.packageName, game.appName)
            }
            val launched = gameSpaceManager.launchApp(game.packageName)
            if (launched) {
                _snackbarEvents.tryEmit("Meluncurkan ${game.appName} dengan Game Turbo Panel")
            } else {
                _snackbarEvents.tryEmit("Gagal membuka ${game.appName}.")
            }
        }
    }

    private suspend fun applyGameTuningIfBridgeReady(
        enableGameMode: Boolean,
        targetPackage: String?,
        profileOverride: GamePerformanceProfile? = null,
        showResult: Boolean = false
    ) {
        val isBridgeReady = (connectionState.value is AdbConnectionState.Connected) ||
            shizukuStatus.value.isReady
        if (!isBridgeReady) {
            if (showResult) {
                _snackbarEvents.tryEmit("Sambungkan Wireless ADB atau aktifkan Shizuku sebelum menerapkan profil.")
            }
            return
        }
        if (_isExecuting.value) {
            if (showResult) {
                _snackbarEvents.tryEmit("Perintah lain sedang berjalan. Tunggu selesai, lalu terapkan lagi.")
            }
            return
        }
        val prefs = preferences.value
        val profile = profileOverride
            ?: targetPackage?.let { prefs.gameGraphicsProfiles[it]?.performanceProfile }
            ?: prefs.gameProfile
        val script = GameSpaceManager.buildTuningScript(
            profile = profile,
            fastAnimations = prefs.gameFastAnimations,
            targetGamePackage = targetPackage,
            enableGameMode = enableGameMode
        )
        runSilentBridgeScript(
            scriptName = "Game Space Tuning (${profile.label})",
            commandPreview = if (targetPackage != null) "cmd game mode ... $targetPackage" else "game_space_tune.sh",
            scriptContent = script,
            showResult = showResult
        )
    }

    private suspend fun runSilentBridgeScript(
        scriptName: String,
        commandPreview: String,
        scriptContent: String,
        showResult: Boolean = false
    ) {
        if (_isExecuting.value) {
            if (showResult) _snackbarEvents.tryEmit("Perintah lain sedang berjalan. Coba lagi setelah selesai.")
            return
        }

        val backend = resolveActiveBackend()
        val endpoint = activeEndpointLabel(backend)
        val startMs = System.currentTimeMillis()
        val outputCapture = BoundedOutputCapture()
        var exitCode = -1
        _isExecuting.value = true

        appendTerminalLine("$ [${backend.label}] # $scriptName", TerminalLine.Kind.COMMAND)
        try {
            streamScript(scriptContent, backend).collect { event ->
                when (event) {
                    is ShellStreamEvent.Stdout -> {
                        outputCapture.append(event.text)
                        appendOutputChunk(event.text, TerminalLine.Kind.STDOUT)
                    }
                    is ShellStreamEvent.Stderr -> {
                        outputCapture.append(event.text)
                        appendOutputChunk(event.text, TerminalLine.Kind.STDERR)
                    }
                    is ShellStreamEvent.Info -> appendTerminalLine(event.text, TerminalLine.Kind.INFO)
                    is ShellStreamEvent.Completed -> exitCode = event.exitCode
                }
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            val message = e.message ?: "Eksekusi bridge gagal."
            outputCapture.append(message)
            appendTerminalLine(message, TerminalLine.Kind.STDERR)
        } finally {
            val durationMs = System.currentTimeMillis() - startMs
            _isExecuting.value = false
            _lastExitCode.value = exitCode
            _lastDurationMs.value = durationMs
            appendTerminalLine(
                "[Selesai] $scriptName • exit=$exitCode (${durationMs}ms)",
                if (exitCode == 0) TerminalLine.Kind.INFO else TerminalLine.Kind.STDERR
            )
            repository.insertLog(
                ExecutionLogEntity(
                    scriptId = null,
                    scriptName = scriptName,
                    commandPreview = commandPreview,
                    targetEndpoint = endpoint,
                    exitCode = exitCode,
                    output = outputCapture.toString().ifBlank { "(tidak ada output)" },
                    durationMs = durationMs,
                    isAutoRun = false
                )
            )
            if (showResult) {
                _snackbarEvents.tryEmit(
                    if (exitCode == 0) {
                        "Profil performa diterapkan. Detail hasil ada di Terminal."
                    } else {
                        "Profil tidak berhasil sepenuhnya (exit=$exitCode). Periksa Terminal."
                    }
                )
            }
        }
    }

    fun refreshShizukuStatus() {
        shizukuManager.refreshStatus()
    }

    fun requestShizukuPermission() {
        val triggered = shizukuManager.requestPermission()
        if (!triggered) {
            val message = if (shizukuManager.isShizukuInstalled()) {
                "Mulai layanan Shizuku dari aplikasi Shizuku terlebih dahulu."
            } else {
                "Pasang aplikasi Shizuku untuk mengaktifkan akses shell."
            }
            _snackbarEvents.tryEmit(message)
        }
    }

    fun openShizukuApp() {
        if (!shizukuManager.openShizukuApp()) {
            _snackbarEvents.tryEmit("Aplikasi Shizuku (moe.shizuku.privileged.api) belum terpasang.")
        }
    }

    private fun resolveActiveBackend(): ExecutionBackend {
        val preferred = preferences.value.executionBackend
        val adbReady = connectionState.value is AdbConnectionState.Connected
        val shizukuReady = shizukuStatus.value.isReady
        return when {
            preferred == ExecutionBackend.ADB_WIRELESS && adbReady -> ExecutionBackend.ADB_WIRELESS
            preferred == ExecutionBackend.SHIZUKU && shizukuReady -> ExecutionBackend.SHIZUKU
            preferred == ExecutionBackend.AUTO && adbReady -> ExecutionBackend.ADB_WIRELESS
            shizukuReady -> ExecutionBackend.SHIZUKU
            adbReady -> ExecutionBackend.ADB_WIRELESS
            preferred != ExecutionBackend.AUTO -> preferred
            else -> ExecutionBackend.SHIZUKU
        }
    }

    private fun activeEndpointLabel(backend: ExecutionBackend): String = when (backend) {
        ExecutionBackend.ADB_WIRELESS ->
            if (connectionState.value is AdbConnectionState.Connected) "Wireless ADB" else "Wireless ADB Belum Siap"
        ExecutionBackend.SHIZUKU -> {
            val status = shizukuStatus.value
            if (status.isReady) "Shizuku (${status.privilegeLabel})" else "Shizuku Belum Siap"
        }
        ExecutionBackend.AUTO -> "Backend otomatis"
    }

    private fun streamScript(scriptContent: String, backend: ExecutionBackend): Flow<ShellStreamEvent> =
        when (backend) {
            ExecutionBackend.ADB_WIRELESS -> adbClient.executeScript(scriptContent)
            ExecutionBackend.SHIZUKU -> shizukuManager.executeScript(scriptContent)
            ExecutionBackend.AUTO -> streamScript(scriptContent, resolveActiveBackend())
        }

    private fun streamCommand(command: String, backend: ExecutionBackend): Flow<ShellStreamEvent> =
        when (backend) {
            ExecutionBackend.ADB_WIRELESS -> adbClient.executeCommand(command)
            ExecutionBackend.SHIZUKU -> shizukuManager.executeCommand(command)
            ExecutionBackend.AUTO -> streamCommand(command, resolveActiveBackend())
        }

    fun runScript(script: ShellScriptEntity, isAuto: Boolean = false, actionArg: String? = null) {
        if (_isExecuting.value) {
            _snackbarEvents.tryEmit("Masih ada perintah yang berjalan. Hentikan atau tunggu selesai.")
            return
        }
        executionJob = viewModelScope.launch {
            executeSingleScriptInternal(script, isAuto, actionArg)
        }
    }

    fun runAllAutoRunScripts() {
        if (_isExecuting.value) {
            _snackbarEvents.tryEmit("Eksekusi lain sedang berjalan.")
            return
        }
        executionJob = viewModelScope.launch {
            val autoScripts = repository.getAutoRunScripts()
            if (autoScripts.isEmpty()) {
                _snackbarEvents.tryEmit("Tidak ada module yang ditandai Auto-Run.")
                return@launch
            }
            runAutoRunQueueInternal(autoScripts, isAuto = false)
        }
    }

    private suspend fun runAutoRunQueueInternal(queue: List<ShellScriptEntity>, isAuto: Boolean) {
        appendTerminalLine(
            "=== Menjalankan ${queue.size} module otomatis (${if (isAuto) "Auto-Connect" else "Manual Queue"}) ===",
            TerminalLine.Kind.INFO
        )
        for (script in queue) {
            executeSingleScriptInternal(script, isAuto)
        }
        appendTerminalLine("=== Antrean module otomatis selesai ===", TerminalLine.Kind.INFO)
    }

    private suspend fun executeSingleScriptInternal(script: ShellScriptEntity, isAuto: Boolean, actionArg: String? = null) {
        val backend = resolveActiveBackend()
        val endpoint = activeEndpointLabel(backend)
        _isExecuting.value = true
        val startMs = System.currentTimeMillis()
        val outputCapture = BoundedOutputCapture()
        var exitCode = -1

        val labelSuffix = actionArg?.let { " [$it]" } ?: ""
        appendTerminalLine("$ sh ${script.fileName}$labelSuffix  # [${backend.label}] ${script.name}", TerminalLine.Kind.COMMAND)

        val payload = if (actionArg != null) {
            "set -- \"$actionArg\"\n${script.content}"
        } else {
            script.content
        }

        try {
            streamScript(payload, backend).collect { event ->
                when (event) {
                    is ShellStreamEvent.Stdout -> {
                        outputCapture.append(event.text)
                        appendOutputChunk(event.text, TerminalLine.Kind.STDOUT)
                    }
                    is ShellStreamEvent.Stderr -> {
                        outputCapture.append(event.text)
                        appendOutputChunk(event.text, TerminalLine.Kind.STDERR)
                    }
                    is ShellStreamEvent.Info -> {
                        appendTerminalLine(event.text, TerminalLine.Kind.INFO)
                    }
                    is ShellStreamEvent.Completed -> {
                        exitCode = event.exitCode
                    }
                }
            }
        } finally {
            val durationMs = System.currentTimeMillis() - startMs
            _isExecuting.value = false
            _lastExitCode.value = exitCode
            _lastDurationMs.value = durationMs

            appendTerminalLine(
                "[Selesai] ${script.fileName} • exit=$exitCode (${durationMs}ms)",
                if (exitCode == 0) TerminalLine.Kind.INFO else TerminalLine.Kind.STDERR
            )

            repository.recordScriptRun(script.id, exitCode)
            repository.insertLog(
                ExecutionLogEntity(
                    scriptId = script.id,
                    scriptName = script.name,
                    commandPreview = "sh ${script.fileName}",
                    targetEndpoint = endpoint,
                    exitCode = exitCode,
                    output = outputCapture.toString().ifBlank { "(tidak ada output)" },
                    durationMs = durationMs,
                    isAutoRun = isAuto
                )
            )
        }
    }

    fun runShellCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return
        if (_isExecuting.value) {
            _snackbarEvents.tryEmit("Masih ada perintah yang berjalan.")
            return
        }

        executionJob = viewModelScope.launch {
            val backend = resolveActiveBackend()
            val endpoint = activeEndpointLabel(backend)
            _isExecuting.value = true
            val startMs = System.currentTimeMillis()
            val outputCapture = BoundedOutputCapture()
            var exitCode = -1

            appendTerminalLine("$ [${backend.label}] $trimmed", TerminalLine.Kind.COMMAND)

            try {
                streamCommand(trimmed, backend).collect { event ->
                    when (event) {
                        is ShellStreamEvent.Stdout -> {
                            outputCapture.append(event.text)
                            appendOutputChunk(event.text, TerminalLine.Kind.STDOUT)
                        }
                        is ShellStreamEvent.Stderr -> {
                            outputCapture.append(event.text)
                            appendOutputChunk(event.text, TerminalLine.Kind.STDERR)
                        }
                        is ShellStreamEvent.Info -> {
                            appendTerminalLine(event.text, TerminalLine.Kind.INFO)
                        }
                        is ShellStreamEvent.Completed -> {
                            exitCode = event.exitCode
                        }
                    }
                }
            } finally {
                val durationMs = System.currentTimeMillis() - startMs
                _isExecuting.value = false
                _lastExitCode.value = exitCode
                _lastDurationMs.value = durationMs

                appendTerminalLine(
                    "[exit=$exitCode • ${durationMs}ms]",
                    if (exitCode == 0) TerminalLine.Kind.INFO else TerminalLine.Kind.STDERR
                )

                repository.insertLog(
                    ExecutionLogEntity(
                        scriptId = null,
                        scriptName = "Perintah Terminal",
                        commandPreview = trimmed,
                        targetEndpoint = endpoint,
                        exitCode = exitCode,
                        output = outputCapture.toString().ifBlank { "(tidak ada output)" },
                        durationMs = durationMs,
                        isAutoRun = false
                    )
                )
            }
        }
    }

    fun executeShellCommands(commands: List<String>, restartGame: Boolean = false) {
        if (commands.isEmpty()) return
        if (_isExecuting.value) {
            _snackbarEvents.tryEmit("Masih ada perintah yang berjalan.")
            return
        }

        executionJob = viewModelScope.launch {
            val backend = resolveActiveBackend()
            _isExecuting.value = true
            val startMs = System.currentTimeMillis()
            val outputCapture = BoundedOutputCapture()
            var lastExitCode = 0

            try {
                for (cmd in commands) {
                    val trimmed = cmd.trim()
                    if (trimmed.isEmpty()) continue
                    appendTerminalLine("$ [${backend.label}] $trimmed", TerminalLine.Kind.COMMAND)
                    streamCommand(trimmed, backend).collect { event ->
                        when (event) {
                            is ShellStreamEvent.Stdout -> {
                                outputCapture.append(event.text)
                                appendOutputChunk(event.text, TerminalLine.Kind.STDOUT)
                            }
                            is ShellStreamEvent.Stderr -> {
                                outputCapture.append(event.text)
                                appendOutputChunk(event.text, TerminalLine.Kind.STDERR)
                            }
                            is ShellStreamEvent.Info -> {
                                appendTerminalLine(event.text, TerminalLine.Kind.INFO)
                            }
                            is ShellStreamEvent.Completed -> {
                                lastExitCode = event.exitCode
                            }
                        }
                    }
                }
            } finally {
                val durationMs = System.currentTimeMillis() - startMs
                _isExecuting.value = false
                _lastExitCode.value = lastExitCode
                _lastDurationMs.value = durationMs

                appendTerminalLine(
                    "[Selesai • ${durationMs}ms]",
                    if (lastExitCode == 0) TerminalLine.Kind.INFO else TerminalLine.Kind.STDERR
                )
            }
        }
    }

    fun cancelExecution() {
        if (!_isExecuting.value) return
        executionJob?.cancel()
        appendTerminalLine("^C Menghentikan proses shell…", TerminalLine.Kind.STDERR)
    }

    fun clearTerminal() {
        _terminalLines.value = listOf(
            TerminalLine(
                id = lineIdCounter++,
                text = "Terminal dibersihkan.",
                kind = TerminalLine.Kind.INFO
            )
        )
    }

    // === GAME BOOST OPTIMIZER ACTIONS ===
    fun setOptimizerPreset(preset: OptimizerPreset) {
        _optimizerPreset.value = preset
        _optimizerSelectedModules.value = preset.recommendedModules
        _optimizerRunSummary.value = null
    }

    fun toggleOptimizerModule(module: OptimizerModule) {
        val current = _optimizerSelectedModules.value.toMutableSet()
        if (!current.add(module)) {
            current.remove(module)
        }
        _optimizerSelectedModules.value = current
        _optimizerRunSummary.value = null
    }

    fun toggleOptimizerTargetPackage(packageName: String) {
        val current = _optimizerTargetPackages.value.toMutableSet()
        if (!current.add(packageName)) {
            current.remove(packageName)
        }
        _optimizerTargetPackages.value = current
    }

    fun selectAllOptimizerPackages() {
        val allPkgs = _installedApps.value.map { it.packageName }.toSet()
        _optimizerTargetPackages.value = allPkgs
    }

    fun clearOptimizerPackages() {
        _optimizerTargetPackages.value = emptySet()
    }

    // === SMART SWITCH DPI ===
    private val smartSwitchMutex = Mutex()
    private var cachedPhysicalDisplay: com.example.smartdpi.PhysicalDisplayInfo? = null

    fun setSmartSwitchProfile(profile: SmartSwitchProfile) {
        viewModelScope.launch { preferencesManager.setSmartSwitchProfile(profile) }
    }

    /** Dipanggil GameTurboService: isOpen=true saat game target dibuka, false saat ditinggalkan. */
    private suspend fun handleSmartSwitch(profile: SmartSwitchProfile, isOpen: Boolean) {
        smartSwitchMutex.withLock {
            val bridgeReady = (connectionState.value is AdbConnectionState.Connected) ||
                shizukuStatus.value.isReady
            if (!bridgeReady) return

            // Ukuran fisik dibaca dari shell; tanpa itu jangan mengubah layar secara buta.
            val display = cachedPhysicalDisplay
                ?: SmartDpiResolutionEngine.readPhysicalDisplayOrNull { cmd ->
                    executeSingleCommandString(cmd).second
                }?.also { cachedPhysicalDisplay = it }

            val command = when {
                isOpen && display != null -> SmartDpiResolutionEngine.buildOpenGameCommand(display, profile)
                isOpen -> return
                display != null -> SmartDpiResolutionEngine.buildCloseGameCommand(display, profile)
                else -> SmartDpiResolutionEngine.buildFullResetCommand()
            }
            val (exitCode, _) = executeSingleCommandString(command)
            appendTerminalLine(
                "[Smart Switch] ${if (isOpen) "Open Game" else "Close Game"}: $command (exit=$exitCode)",
                if (exitCode == 0) TerminalLine.Kind.INFO else TerminalLine.Kind.STDERR
            )
        }
    }

    suspend fun executeSingleCommandString(command: String): Pair<Int, String> {
        val backend = resolveActiveBackend()
        val sb = StringBuilder()
        var exitCode = -1
        runCatching {
            streamCommand(command, backend).collect { event ->
                when (event) {
                    is ShellStreamEvent.Stdout -> sb.append(event.text)
                    is ShellStreamEvent.Stderr -> sb.append(event.text)
                    is ShellStreamEvent.Completed -> exitCode = event.exitCode
                    else -> {}
                }
            }
        }
        return exitCode to sb.toString()
    }

    fun prepareOptimizerPreview() {
        if (_isExecuting.value || _isOptimizerExecuting.value) return
        viewModelScope.launch(Dispatchers.IO) {
            val preview = optimizerEngine.preparePreview(
                preset = _optimizerPreset.value,
                selectedModules = _optimizerSelectedModules.value,
                targetPackages = _optimizerTargetPackages.value.toList(),
                commandExecutor = { cmd -> executeSingleCommandString(cmd) }
            )
            _optimizerPreviewItems.value = preview
            _snackbarEvents.tryEmit("Pratinjau tweak diperbarui (${preview.size} item).")
        }
    }

    fun startOptimizerRun() {
        if (_isExecuting.value || _isOptimizerExecuting.value) {
            _snackbarEvents.tryEmit("Perintah lain sedang berjalan. Tunggu hingga selesai.")
            return
        }

        viewModelScope.launch {
            _isOptimizerExecuting.value = true
            _isExecuting.value = true
            _optimizerRunSummary.value = null

            try {
                optimizerEngine.runOptimization(
                    preset = _optimizerPreset.value,
                    selectedModules = _optimizerSelectedModules.value,
                    targetPackages = _optimizerTargetPackages.value.toList(),
                    commandExecutor = { cmd -> executeSingleCommandString(cmd) }
                ).collect { event ->
                    _optimizerProgressEvent.value = event
                    if (event is GameOptimizerEngine.EngineProgressEvent.Finished) {
                        _optimizerRunSummary.value = event.summary
                    }
                }
            } catch (e: Exception) {
                _snackbarEvents.tryEmit("Gagal menjalankan pengoptimalan: ${e.message}")
            } finally {
                _isOptimizerExecuting.value = false
                _isExecuting.value = false
                val summary = _optimizerRunSummary.value
                if (summary != null) {
                    _snackbarEvents.tryEmit("Pengoptimalan selesai! Berhasil: ${summary.totalSuccess}, Gagal: ${summary.totalFailed}")
                }
            }
        }
    }

    fun restoreAllOptimizerBackups() {
        if (_isExecuting.value || _isOptimizerExecuting.value) {
            _snackbarEvents.tryEmit("Perintah lain sedang berjalan.")
            return
        }
        viewModelScope.launch {
            _isOptimizerExecuting.value = true
            _isExecuting.value = true
            try {
                val (restored, failed) = optimizerEngine.restoreAllBackups { cmd -> executeSingleCommandString(cmd) }
                _snackbarEvents.tryEmit("Pemulihan selesai. Dipulihkan: $restored item (Gagal: $failed).")
            } finally {
                _isOptimizerExecuting.value = false
                _isExecuting.value = false
            }
        }
    }

    fun runBenchmarkTest(gamePackage: String, appName: String) {
        if (_isBenchmarking.value) return
        viewModelScope.launch {
            _isBenchmarking.value = true
            _benchmarkProgressText.value = "Mengukur..."
            val fpsSamples = mutableListOf<Float>()
            val batteryTempSamples = mutableListOf<Float>()
            var dropCount = 0

            val durationSec = 15
            for (i in 1..durationSec) {
                _benchmarkProgressText.value = "Mengukur ($i/$durationSec detik)..."
                delay(1000L)
                val currentFps = fpsMetrics.value.fps.toFloat()
                if (currentFps > 0f) fpsSamples.add(currentFps)
                if (currentFps < 45f) dropCount++
                batteryTempSamples.add(_gameTelemetry.value.batteryTempC)
            }

            val avgFps = if (fpsSamples.isNotEmpty()) fpsSamples.average().toFloat() else 60.0f
            val minFps = if (fpsSamples.isNotEmpty()) fpsSamples.minOrNull() ?: 60f else 60.0f
            val maxFps = if (fpsSamples.isNotEmpty()) fpsSamples.maxOrNull() ?: 60f else 60.0f
            val avgTemp = if (batteryTempSamples.isNotEmpty()) batteryTempSamples.average().toFloat() else 35.0f

            val existingBenchmarks = repository.optimizerBenchmarks.first()
            val hasPrevious = existingBenchmarks.any { it.packageName == gamePackage }
            val stageStr = if (!hasPrevious) "BEFORE" else "AFTER"

            repository.saveBenchmarkResult(
                BenchmarkResultEntity(
                    packageName = gamePackage,
                    appName = appName,
                    preset = _optimizerPreset.value.label,
                    stage = stageStr,
                    avgFps = (avgFps * 10f).roundToInt() / 10f,
                    minFps = (minFps * 10f).roundToInt() / 10f,
                    maxFps = (maxFps * 10f).roundToInt() / 10f,
                    frameDrops = dropCount,
                    avgBatteryTempC = (avgTemp * 10f).roundToInt() / 10f,
                    durationSec = durationSec
                )
            )

            _isBenchmarking.value = false
            _benchmarkProgressText.value = null
            _snackbarEvents.tryEmit("Benchmark $appName ($stageStr) selesai! Avg FPS: ${(avgFps * 10f).roundToInt() / 10f}")
        }
    }

    // === FREE FIRE SENSI ACTIONS ===
    fun refreshFreeFireGames(context: Context) {
        viewModelScope.launch {
            val games = FreeFireDetector.detectInstalledGames(context) { cmd ->
                executeSingleCommandString(cmd)
            }
            _ffInstalledGames.value = games
        }
    }

    fun setSensiPreset(preset: SensiProfilePreset) {
        _sensiPreset.value = preset
    }

    fun setSensiTargetPackage(packageName: String) {
        _sensiTargetPackage.value = packageName
    }

    fun saveSensiRecommendation(recommendation: SensitivityRecommendation) {
        _latestSensiRecommendation.value = recommendation
    }

    fun applyFreeFireSensiProfile(context: Context) {
        if (_isExecuting.value || _isOptimizerExecuting.value || _isSensiExecuting.value) {
            _snackbarEvents.tryEmit("Eksekusi shell sedang berjalan.")
            return
        }

        viewModelScope.launch {
            _isSensiExecuting.value = true
            val preset = _sensiPreset.value
            val targetPkg = _sensiTargetPackage.value
            val activeBackend = resolveActiveBackend()

            _sensiProgressText.value = "Menyiapkan profil ${preset.label}..."
            appendTerminalLine("=== [FF SENSI] Menerapkan Profil: ${preset.label} (Target: $targetPkg) ===", TerminalLine.Kind.INFO)

            sensiEngine.runSensiOptimization(
                preset = preset,
                targetPackage = targetPkg,
                commandExecutor = { cmd ->
                    appendTerminalLine("$ [${activeBackend.label}] $cmd", TerminalLine.Kind.COMMAND)
                    val (code, out) = executeSingleCommandString(cmd)
                    if (out.isNotBlank()) {
                        appendOutputChunk(out, if (code == 0) TerminalLine.Kind.STDOUT else TerminalLine.Kind.STDERR)
                    } else {
                        appendTerminalLine("-> Exit Code: $code", if (code == 0) TerminalLine.Kind.INFO else TerminalLine.Kind.STDERR)
                    }
                    code to out
                }
            ).collect { event ->
                when (event) {
                    is FreeFireSensiEngine.SensiProgressEvent.ReadingOriginal -> {
                        _sensiProgressText.value = "Membaca (${event.stepIndex}/${event.totalSteps}): ${event.tweak.name}"
                    }
                    is FreeFireSensiEngine.SensiProgressEvent.ExecutingTweak -> {
                        _sensiProgressText.value = "Menerapkan (${event.stepIndex}/${event.totalSteps}): ${event.tweak.name}"
                    }
                    is FreeFireSensiEngine.SensiProgressEvent.StepCompleted -> {
                        val r = event.result
                        val statusLine = if (r.success) "[✓] ${r.tweakName}: Berhasil diterapkan."
                        else "[✗] ${r.tweakName}: Gagal (${r.output.take(80)})"
                        appendTerminalLine(statusLine, if (r.success) TerminalLine.Kind.INFO else TerminalLine.Kind.STDERR)
                    }
                    is FreeFireSensiEngine.SensiProgressEvent.Finished -> {
                        val s = event.summary
                        appendTerminalLine("=== [FF SENSI] Optimasi Selesai (${s.totalSuccess} Sukses, ${s.totalFailed} Gagal, ${s.durationMs}ms) ===", TerminalLine.Kind.INFO)

                        repository.insertLog(
                            ExecutionLogEntity(
                                scriptName = "FF Sensi (${s.preset.label})",
                                commandPreview = "Free Fire Sensi & Stability Tuning ($targetPkg)",
                                targetEndpoint = activeBackend.label,
                                exitCode = if (s.totalFailed == 0) 0 else 1,
                                output = "Berhasil menerapkan ${s.totalSuccess} tweak ke $targetPkg (${s.totalFailed} gagal).",
                                durationMs = s.durationMs,
                                isAutoRun = false
                            )
                        )

                        _snackbarEvents.tryEmit("Profil FF Sensi ${s.preset.label} terpasang! Membuka game...")

                        val launchIntent = FreeFireDetector.getLaunchIntent(context, targetPkg)
                        if (launchIntent != null) {
                            runCatching { context.startActivity(launchIntent) }
                        } else {
                            val fallbackIntent = FreeFireDetector.getLaunchIntent(context, FreeFirePackages.FREE_FIRE)
                                ?: FreeFireDetector.getLaunchIntent(context, FreeFirePackages.FREE_FIRE_MAX)
                            if (fallbackIntent != null) {
                                runCatching { context.startActivity(fallbackIntent) }
                            }
                        }
                    }
                    is FreeFireSensiEngine.SensiProgressEvent.Error -> {
                        appendTerminalLine("ERROR: ${event.message}", TerminalLine.Kind.STDERR)
                        _snackbarEvents.tryEmit("Gagal menerapkan sensi: ${event.message}")
                    }
                }
            }

            _isSensiExecuting.value = false
            _sensiProgressText.value = null
        }
    }

    fun restoreFreeFireSensiProfile() {
        if (_isExecuting.value || _isOptimizerExecuting.value || _isSensiExecuting.value) {
            _snackbarEvents.tryEmit("Eksekusi shell sedang berjalan.")
            return
        }

        viewModelScope.launch {
            _isSensiExecuting.value = true
            _sensiProgressText.value = "Memulihkan pengaturan bawaan..."
            val activeBackend = resolveActiveBackend()

            appendTerminalLine("=== [FF SENSI] Memulihkan Pengaturan Bawaan Sistem ===", TerminalLine.Kind.INFO)

            val (restored, failed) = sensiEngine.restoreSensiBackups { cmd ->
                appendTerminalLine("$ [${activeBackend.label}] $cmd", TerminalLine.Kind.COMMAND)
                val (code, out) = executeSingleCommandString(cmd)
                if (out.isNotBlank()) {
                    appendOutputChunk(out, if (code == 0) TerminalLine.Kind.STDOUT else TerminalLine.Kind.STDERR)
                }
                code to out
            }

            _isSensiExecuting.value = false
            _sensiProgressText.value = null
            appendTerminalLine("=== [FF SENSI] Pemulihan Selesai ($restored Berhasil, $failed Gagal) ===", TerminalLine.Kind.INFO)
            _snackbarEvents.tryEmit("Pengaturan FF Sensi dipulihkan: $restored berhasil, $failed gagal.")
        }
    }

    fun cleanFreeFireGameCache() {
        if (_isExecuting.value || _isOptimizerExecuting.value || _isSensiExecuting.value) return
        viewModelScope.launch {
            _isSensiExecuting.value = true
            val activeBackend = resolveActiveBackend()

            _sensiProgressText.value = "Membersihkan cache game (512MB)..."
            appendTerminalLine("$ [${activeBackend.label}] pm trim-caches 512M", TerminalLine.Kind.COMMAND)

            val (code, out) = executeSingleCommandString("pm trim-caches 512M")
            if (out.isNotBlank()) {
                appendOutputChunk(out, if (code == 0) TerminalLine.Kind.STDOUT else TerminalLine.Kind.STDERR)
            }

            _isSensiExecuting.value = false
            _sensiProgressText.value = null
            if (code == 0) {
                appendTerminalLine("[✓] Pembersihan cache 512MB berhasil.", TerminalLine.Kind.INFO)
                _snackbarEvents.tryEmit("Cache game berhasil dibersihkan secara aman!")
            } else {
                appendTerminalLine("[✗] Gagal membersihkan cache: $out", TerminalLine.Kind.STDERR)
                _snackbarEvents.tryEmit("Gagal membersihkan cache: $out")
            }
        }
    }

    fun saveScript(
        existingId: Long = 0L,
        name: String,
        fileName: String,
        description: String,
        category: ScriptCategory,
        content: String,
        autoRunOnConnect: Boolean
    ) {
        viewModelScope.launch {
            val sanitizedFileName = fileName.trim().ifEmpty { "module_vvip.sh" }.let {
                if (it.endsWith(".sh")) it else "$it.sh"
            }
            repository.saveScript(
                ShellScriptEntity(
                    id = existingId,
                    name = name.trim().ifEmpty { sanitizedFileName },
                    fileName = sanitizedFileName,
                    description = description.trim(),
                    category = category,
                    content = content,
                    autoRunOnConnect = autoRunOnConnect
                )
            )
            _snackbarEvents.tryEmit("Module $sanitizedFileName disimpan.")
        }
    }

    fun toggleScriptAutoRun(script: ShellScriptEntity, enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoRun(script.id, enabled)
        }
    }

    fun deleteScript(script: ShellScriptEntity) {
        viewModelScope.launch {
            repository.deleteScript(script.id)
            _snackbarEvents.tryEmit("Module ${script.fileName} dihapus.")
        }
    }

    fun loadShellFromUris(contentResolver: ContentResolver, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ShellPackageLoader.loadFromUris(contentResolver, uris)
            }
            if (result.errorMessage != null && result.candidates.isEmpty()) {
                _snackbarEvents.tryEmit(result.errorMessage)
                return@launch
            }
            _pendingShellLoad.value = result
        }
    }

    fun toggleLoadedCandidate(candidateId: String) {
        val current = _pendingShellLoad.value ?: return
        _pendingShellLoad.value = current.copy(
            candidates = current.candidates.map { candidate ->
                if (candidate.id == candidateId) candidate.copy(selected = !candidate.selected)
                else candidate
            }
        )
    }

    fun setAllLoadedCandidatesSelected(selected: Boolean) {
        val current = _pendingShellLoad.value ?: return
        _pendingShellLoad.value = current.copy(
            candidates = current.candidates.map { it.copy(selected = selected) }
        )
    }

    fun dismissPendingShellLoad() {
        _pendingShellLoad.value = null
    }

    fun confirmPendingShellLoad(autoRun: Boolean, runNow: Boolean = false) {
        val current = _pendingShellLoad.value ?: return
        val chosen = current.candidates.filter { it.selected }
        _pendingShellLoad.value = null
        if (chosen.isEmpty()) return

        viewModelScope.launch {
            val savedEntities = mutableListOf<ShellScriptEntity>()
            for (candidate in chosen) {
                val entity = ShellScriptEntity(
                    name = candidate.name,
                    fileName = candidate.fileName,
                    description = "Dipasang dari ${current.sourceLabel} (${candidate.sourcePath})",
                    category = candidate.category,
                    content = candidate.content,
                    autoRunOnConnect = autoRun
                )
                val insertedId = repository.saveScript(entity)
                savedEntities.add(entity.copy(id = insertedId))
            }
            _snackbarEvents.tryEmit("${savedEntities.size} module/plugin berhasil dipasang dari ${current.sourceLabel}")

            val runnableEntities = savedEntities.filter { it.category != ScriptCategory.PLUGIN }
            if (runNow && runnableEntities.isNotEmpty() && !_isExecuting.value) {
                runAutoRunQueueInternal(runnableEntities, isAuto = false)
            }
        }
    }

    /**
     * Memindai plugin yang terpasang di direktori shell AxManager
     * (/data/user_de/0/com.android.shell/axeron/plugins) lewat Shizuku / ADB,
     * lalu menampilkannya di dialog pratinjau untuk dipasang atau diperbarui.
     */
    fun importAxManagerPlugins() {
        viewModelScope.launch {
            if (_isExecuting.value) {
                _snackbarEvents.tryEmit("Perintah lain sedang berjalan. Tunggu hingga selesai.")
                return@launch
            }

            val (idCode, idOut) = executeSingleCommandString("id -u")
            if (idCode != 0 || idOut.isBlank()) {
                _snackbarEvents.tryEmit("Shizuku / Wireless ADB belum aktif. Aktifkan di tab Home terlebih dahulu.")
                return@launch
            }

            val cmd = """
                for base in /data/user_de/0/com.android.shell/axeron/plugins /data/user_de/0/com.android.shell/AxManager/plugins /data/local/tmp/AxManager /data/local/tmp/axeron; do
                    [ -d "${'$'}base" ] || continue
                    find "${'$'}base" -maxdepth 2 -name "module.prop" 2>/dev/null | while IFS= read -r prop; do
                        dir="${'$'}(dirname "${'$'}prop")"
                        state="on"
                        [ -f "${'$'}dir/disable" ] && state="off"
                        echo "@@PLUGIN|${'$'}dir|${'$'}state"
                        cat "${'$'}prop"
                        echo ""
                        echo "@@END"
                    done
                done
            """.trimIndent()

            val (_, out) = executeSingleCommandString(cmd)
            if (!out.contains("@@PLUGIN|")) {
                _snackbarEvents.tryEmit("Tidak ditemukan plugin terpasang di AxManager.")
                return@launch
            }

            val installedMap = scripts.value
                .filter { it.category == ScriptCategory.PLUGIN || it.category == ScriptCategory.VVIP }
                .associateBy { it.fileName }

            val candidates = mutableListOf<LoadedShellCandidate>()
            var skipped = 0

            for (chunk in out.split("@@END")) {
                val lines = chunk.lines()
                val headerIdx = lines.indexOfFirst { it.startsWith("@@PLUGIN|") }
                if (headerIdx < 0) continue

                val header = lines[headerIdx].split("|")
                val dir = header.getOrNull(1).orEmpty().trim()
                val enabled = header.getOrNull(2)?.trim() != "off"

                val props = lines.drop(headerIdx + 1)
                    .mapNotNull { line ->
                        val i = line.indexOf('=')
                        if (i <= 0) null else line.substring(0, i).trim() to line.substring(i + 1).trim()
                    }.toMap()

                val rawId = props["id"].orEmpty().trim()
                if (dir.isEmpty() || rawId.isEmpty()) {
                    skipped++
                    continue
                }

                val safeId = rawId.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val fileName = "$safeId.sh"
                val isUpdate = installedMap.containsKey(fileName)

                fun clean(v: String?) = v.orEmpty().replace(Regex("[^A-Za-z0-9 ._()+-]"), "")
                val title = clean(props["name"]).ifEmpty { rawId }
                val version = clean(props["version"])
                val author = clean(props["author"])
                val previewSuffix = buildString {
                    if (version.isNotEmpty()) append(" v$version")
                    if (!enabled) append(" (nonaktif)")
                    if (isUpdate) append(" • Perbarui")
                }

                // Semua paket yang diambil dari direktori AxManager wajib masuk kategori PLUGIN
                val category = ScriptCategory.PLUGIN

                val content = buildString {
                    appendLine("#!/system/bin/sh")
                    appendLine("# Plugin AxManager: $title v$version oleh $author")
                    appendLine("MODID=\"$safeId\"")
                    appendLine("MODDIR=\"$dir\"")
                    appendLine("MODPATH=\"\$MODDIR\"")
                    appendLine("export AXERON=true MODDIR MODPATH")
                    appendLine("ui_print() { echo \"\$@\"; }")
                    appendLine("cd \"\$MODDIR\" || exit 1")
                    appendLine("RAN=0")
                    appendLine("for entry in action.sh service.sh post-fs-data.sh; do")
                    appendLine("  if [ -f \"\$MODDIR/\$entry\" ]; then")
                    appendLine("    echo \"[Mizzx] Menjalankan \$entry...\"")
                    appendLine("    sh \"\$MODDIR/\$entry\"")
                    appendLine("    RAN=1")
                    appendLine("  fi")
                    appendLine("done")
                    appendLine("if [ \"\$RAN\" -eq 0 ]; then")
                    appendLine("  for alt in \"\$MODDIR\"/*.sh \"\$MODDIR\"/scripts/*.sh; do")
                    appendLine("    [ -f \"\$alt\" ] || continue")
                    appendLine("    case \"\$(basename \"\$alt\")\" in customize.sh|uninstall.sh) continue ;; esac")
                    appendLine("    echo \"[Mizzx] Menjalankan \$(basename \"\$alt\") start...\"")
                    appendLine("    sh \"\$alt\" start")
                    appendLine("    RAN=1")
                    appendLine("    break")
                    appendLine("  done")
                    appendLine("fi")
                }

                candidates.add(
                    LoadedShellCandidate(
                        id = "axm:$safeId",
                        name = "$title$previewSuffix",
                        fileName = fileName,
                        sourcePath = "$rawId • $dir",
                        content = content,
                        category = category
                    )
                )
            }

            if (candidates.isEmpty()) {
                _snackbarEvents.tryEmit("Tidak ada plugin valid yang ditemukan di AxManager.")
                return@launch
            }

            _pendingShellLoad.value = ShellLoadResult(
                sourceLabel = "AxManager",
                isZipArchive = false,
                candidates = candidates,
                skippedCount = skipped
            )
        }
    }

    /**
     * Preset bawaan "Mizzx Performance Boost". Hanya ada di memori (tidak disimpan ke database),
     * jadi tidak masuk daftar Module VVIP / Plugin AxManager. Aksi: install (optimasi) & uninstall (restore).
     */
    val builtinPresets: List<ShellScriptEntity> = listOf(
        ShellScriptEntity(
            id = BUILTIN_BOOST_ID,
            name = "MIZZX PERFORMANCE BOOST",
            fileName = "mizzx_performance_boost.sh",
            description = "Fixed Performance Mode, Game Mode FF/FFMAX, Animasi 0.5x, Pointer Speed 7 & RAM Cleaner",
            content = BUILTIN_BOOST_SCRIPT,
            category = ScriptCategory.CUSTOM,
            autoRunOnConnect = false
        )
    )

    /**
     * Membuka WebUI plugin secara cepat menggunakan cache lokal (jika sudah pernah diekstrak)
     * atau mengemas folder webroot/ dalam 1 perintah shell tunggal.
     */
    fun openPluginWebUi(script: ShellScriptEntity, forceRefresh: Boolean = false) {
        viewModelScope.launch {
            if (_isExecuting.value) {
                _snackbarEvents.tryEmit("Perintah lain sedang berjalan. Tunggu hingga selesai.")
                return@launch
            }

            val modDirRegex = Regex("""MODDIR="([^"]+)"""")
            val safeName = script.fileName.removeSuffix(".sh").replace(Regex("[^A-Za-z0-9._-]"), "_")
            val modDir = modDirRegex.find(script.content)?.groupValues?.getOrNull(1)
                ?: "/data/user_de/0/com.android.shell/axeron/plugins/$safeName"

            val outDir = File(getApplication<Application>().cacheDir, "webui/$safeName")
            val cachedIndex = File(outDir, "index.html")
            val cachedMeta = File(outDir, ".mizzx_meta")

            // Buka instan dari cache jika sudah pernah diekstrak sebelumnya
            if (!forceRefresh && cachedIndex.exists() && cachedMeta.exists()) {
                val lines = runCatching { cachedMeta.readLines() }.getOrElse { emptyList() }
                val savedDir = lines.getOrNull(0)?.takeIf { it.isNotBlank() } ?: modDir
                val savedToken = lines.getOrNull(1).orEmpty()
                _activeWebUiSession.value = PluginWebUiSession(
                    title = script.name,
                    modDir = savedDir,
                    indexFile = cachedIndex,
                    bridgeToken = savedToken
                )
                return@launch
            }

            // Gabungkan pengecekan, pembacaan token, dan pengemasan webroot dalam 1 perintah shell
            val singleShotCmd = """
                DIR=""
                if [ -f "$modDir/webroot/index.html" ]; then
                    DIR="$modDir"
                elif [ -f "/data/local/tmp/mizzx_modules/$safeName/webroot/index.html" ]; then
                    DIR="/data/local/tmp/mizzx_modules/$safeName"
                else
                    echo "ERR_NO_WEBROOT"
                    exit 1
                fi
                TOK="${'$'}(cat /data/user_de/0/com.android.shell/axeron/axbridge/token 2>/dev/null || true)"
                echo "@@META|${'$'}DIR|${'$'}TOK"
                cd "${'$'}DIR/webroot" && tar -czf - . 2>/dev/null | base64 | tr -d '\n'
            """.trimIndent()

            val (code, rawOut) = executeSingleCommandString(singleShotCmd)
            if (rawOut.contains("ERR_NO_WEBROOT")) {
                _snackbarEvents.tryEmit("Plugin ${script.name} tidak memiliki antarmuka WebUI (webroot/index.html tidak ditemukan).")
                return@launch
            }
            if (code != 0 || !rawOut.contains("@@META|")) {
                _snackbarEvents.tryEmit("Shizuku / Wireless ADB belum siap atau gagal membaca WebUI.")
                return@launch
            }

            val metaLine = rawOut.lines().firstOrNull { it.startsWith("@@META|") }.orEmpty()
            val metaParts = metaLine.split("|")
            val resolvedModDir = metaParts.getOrNull(1)?.trim().orEmpty().ifEmpty { modDir }
            val bridgeToken = metaParts.getOrNull(2)?.trim().orEmpty()
            val b64Tar = rawOut.substringAfter(metaLine).trim()

            if (b64Tar.isEmpty()) {
                _snackbarEvents.tryEmit("Berkas WebUI kosong di $resolvedModDir/webroot.")
                return@launch
            }

            val indexFile = withContext(Dispatchers.IO) {
                if (outDir.exists()) outDir.deleteRecursively()
                outDir.mkdirs()

                val tarGzFile = File(outDir, "webroot.tar.gz")
                tarGzFile.writeBytes(android.util.Base64.decode(b64Tar, android.util.Base64.DEFAULT))
                ProcessBuilder("tar", "-xzf", tarGzFile.absolutePath, "-C", outDir.absolutePath)
                    .redirectErrorStream(true)
                    .start()
                    .waitFor()
                tarGzFile.delete()
                cachedMeta.writeText("$resolvedModDir\n$bridgeToken")
                File(outDir, "index.html")
            }

            if (!indexFile.exists()) {
                _snackbarEvents.tryEmit("File index.html tidak ditemukan setelah ekstrak WebUI.")
                return@launch
            }

            _activeWebUiSession.value = PluginWebUiSession(
                title = script.name,
                modDir = resolvedModDir,
                indexFile = indexFile,
                bridgeToken = bridgeToken
            )
        }
    }

    /**
     * Menjalankan perintah dari JavaScript Bridge WebUI (axeron / ksu) dan mengembalikan (exitCode, stdout).
     */
    fun executeWebUiCommandBlocking(command: String, modDir: String): Pair<Int, String> {
        return kotlinx.coroutines.runBlocking(Dispatchers.IO) {
            val wrapped = "MODDIR=\"$modDir\"; MODPATH=\"\$MODDIR\"; export MODDIR MODPATH AXERON=true; cd \"\$MODDIR\" 2>/dev/null; $command"
            executeSingleCommandString(wrapped)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearLogs()
            _snackbarEvents.tryEmit("Riwayat eksekusi dibersihkan.")
        }
    }

    fun resetRsaIdentity() {
        viewModelScope.launch(Dispatchers.IO) {
            adbClient.disconnect()
            keyManager.resetIdentity()
            _snackbarEvents.tryEmit("Identitas kunci RSA-2048 diperbarui. Silakan pasangkan ulang perangkat.")
        }
    }

    fun sendPairingNotification(context: Context): Boolean {
        val pairingService = discoveredServices.value.firstOrNull {
            it.serviceType == DiscoveredAdbService.ServiceKind.TLS_PAIRING
        }
        val shown = PairingNotificationHelper.showPairingPromptNotification(
            context = context,
            defaultHost = pairingService?.host ?: "127.0.0.1",
            defaultPort = pairingService?.port ?: 0
        )
        if (shown) {
            pairingNotificationArmed = true
            logWireless(
                if (pairingService != null) "Notifikasi pairing dikirim (port ${pairingService.port} terdeteksi)"
                else "Notifikasi pairing dikirim. Buka dialog 'Pasangkan dengan kode', port terisi otomatis."
            )
        } else {
            logWireless("Notifikasi tidak dapat dikirim (izin notifikasi belum diberikan)")
        }
        return shown
    }

    fun openDeveloperSettings(context: Context) {
        val devIntent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(devIntent) }.onFailure {
            val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    private fun appendOutputChunk(chunk: String, kind: TerminalLine.Kind) {
        val lines = chunk.replace("\r\n", "\n").split('\n')
        val additions = lines.filterIndexed { idx, line ->
            !(idx == lines.lastIndex && line.isEmpty())
        }.map { line ->
            TerminalLine(id = lineIdCounter++, text = line, kind = kind)
        }
        if (additions.isNotEmpty()) {
            _terminalLines.value = (_terminalLines.value + additions).takeLast(600)
        }
    }

    private fun appendTerminalLine(text: String, kind: TerminalLine.Kind) {
        _terminalLines.value = (_terminalLines.value + TerminalLine(
            id = lineIdCounter++,
            text = text,
            kind = kind
        )).takeLast(600)
    }

    override fun onCleared() {
        super.onCleared()
        mdnsDiscovery.stopDiscovery()
        adbClient.disconnect()
        shizukuManager.dispose()
        if (!FpsOverlayService.isOverlayRunning.value) {
            fpsMonitor.stop()
        }
    }
}

private const val BUILTIN_BOOST_ID = -1L

private val BUILTIN_BOOST_SCRIPT = """
#!/system/bin/sh
# Preset Bawaan: Mizzx Performance Boost
ACTION="${'$'}{1:-install}"

if [ "${'$'}ACTION" = "uninstall" ]; then
  echo "[Mizzx Preset] Mengembalikan pengaturan sistem ke default..."
  cmd power set-fixed-performance-mode-enabled false 2>/dev/null
  cmd thermalservice reset 2>/dev/null
  cmd game mode standard com.dts.freefireth 2>/dev/null
  cmd game mode standard com.dts.freefiremax 2>/dev/null
  settings put global window_animation_scale 1.0
  settings put global transition_animation_scale 1.0
  settings put global animator_duration_scale 1.0
  settings put system pointer_speed 0
  device_config delete activity_manager max_cached_processes 2>/dev/null
  echo "[Mizzx Preset] Pengaturan berhasil dipulihkan ke normal."
  exit 0
fi

echo "[Mizzx Preset] Menerapkan Performance Boost..."
cmd power set-fixed-performance-mode-enabled true 2>/dev/null
cmd game mode performance com.dts.freefireth 2>/dev/null
cmd game mode performance com.dts.freefiremax 2>/dev/null

settings put global low_power 0
settings put global window_animation_scale 0.5
settings put global transition_animation_scale 0.5
settings put global animator_duration_scale 0.5
settings put system pointer_speed 7

device_config put activity_manager max_cached_processes 4 2>/dev/null
am kill-all 2>/dev/null
pm trim-caches 2G 2>/dev/null

echo "[Mizzx Preset] Optimasi selesai! Siap bermain."
""".trimIndent()
