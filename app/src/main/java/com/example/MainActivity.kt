package com.example

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.adb.AdbConnectionState
import com.example.license.LicenseGate
import com.example.prime.AppOpenSplash
import com.example.ui.ShellBridgeViewModel
import com.example.ui.components.InAppFpsOverlay
import com.example.ui.navigation.ConnectRoute
import com.example.ui.navigation.FeatureRoute
import com.example.ui.navigation.GameSpaceRoute
import com.example.ui.navigation.HistoryRoute
import com.example.ui.navigation.OptimizerRoute
import com.example.ui.navigation.ProductsRoute
import com.example.ui.navigation.ScriptsRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.TerminalRoute
import com.example.ui.navigation.TopLevelDestination
import com.example.ui.navigation.WirelessRoute
import com.example.ui.screens.ConnectScreen
import com.example.ui.screens.FeatureScreen
import com.example.ui.screens.GameSpaceScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.OptimizerScreen
import com.example.ui.screens.DeviceStatusCard
import com.example.ui.screens.PresetSelectionCard
import com.example.ui.screens.ModuleToggleCard
import com.example.ui.screens.TargetGamesCard
import com.example.ui.screens.PreviewAndExecuteCard
import com.example.ui.screens.BackupManagerSection
import com.example.ui.screens.BenchmarkSection
import com.example.optimizer.model.OptimizerModule
import com.example.optimizer.model.OptimizerPreset
import com.example.stats.UserStats
import com.example.ui.screens.ProductsScreen
import com.example.ui.screens.ScriptsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.screens.WirelessDebugScreen
import com.example.ui.theme.ShellBridgeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Hitung pengguna anonim (no-op bila Firebase belum dikonfigurasi).
        lifecycleScope.launch { UserStats.registerIfNeeded(applicationContext) }
        enableEdgeToEdge()
        setContent {
            // Intro hanya tampil sekali saat aplikasi dibuka (tidak diulang saat layar diputar).
            var showIntro by rememberSaveable { mutableStateOf(true) }
            Box(Modifier.fillMaxSize()) {
                LicenseGate { ShellBridgeApp() }
                if (showIntro) {
                    AppOpenSplash(onFinished = { showIntro = false })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShellBridgeApp(
    viewModel: ShellBridgeViewModel = viewModel()
) {
    val context = LocalContext.current
    val navController = rememberNavController()

    // Android 13+: izin notifikasi harus diminta saat runtime. Tanpa ini notifikasi pairing
    // Wireless ADB dan notifikasi layanan Game Turbo/Overlay tidak muncul.
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val snackbarHostState = remember { SnackbarHostState() }

    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val shizukuStatus by viewModel.shizukuStatus.collectAsStateWithLifecycle()
    val isSystemFpsOverlayRunning by viewModel.isSystemFpsOverlayRunning.collectAsStateWithLifecycle()
    val hasOverlayPermission by viewModel.hasOverlayPermission.collectAsStateWithLifecycle()
    val hasUsageStatsPermission by viewModel.hasUsageStatsPermission.collectAsStateWithLifecycle()
    val isGameTurboRunning by viewModel.isGameTurboRunning.collectAsStateWithLifecycle()
    val activeTurboGameName by viewModel.activeTurboGameName.collectAsStateWithLifecycle()
    val isBoostingRam by viewModel.isBoostingRam.collectAsStateWithLifecycle()
    val scripts by viewModel.scripts.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val pendingShellLoad by viewModel.pendingShellLoad.collectAsStateWithLifecycle()
    val isExecuting by viewModel.isExecuting.collectAsStateWithLifecycle()




    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshShizukuStatus()
                viewModel.refreshGameSpaceState()
                viewModel.tryAutoReconnectAdb(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            val isAlreadyConnected = viewModel.connectionState.value is AdbConnectionState.Connected
            if (isAlreadyConnected && message.contains("tidak ditemukan", ignoreCase = true)) {
                return@collect
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val navigateTo: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val isTopLevel = TopLevelDestination.entries.any { destination ->
        currentDestination?.hasRoute(destination.route::class) == true
    }

    ShellBridgeTheme(darkTheme = preferences.darkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Terminal,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Mizzx PRIME+",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "GAME PRIME+SHELL ADB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { viewModel.setDarkTheme(!preferences.darkTheme) },
                            modifier = Modifier.testTag("theme_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (preferences.darkTheme) {
                                    Icons.Filled.LightMode
                                } else {
                                    Icons.Filled.DarkMode
                                },
                                contentDescription = "Ganti tema"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            bottomBar = {
                if (isTopLevel && !isWideScreen) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 3.dp
                    ) {
                        TopLevelDestination.entries.forEach { destination ->
                            val selected = currentDestination?.hasRoute(destination.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(destination.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                                        contentDescription = destination.label
                                    )
                                },
                                label = { Text(destination.label) },
                                modifier = Modifier.testTag(destination.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            ) {
                if (isTopLevel && isWideScreen) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Spacer(Modifier.height(12.dp))
                        TopLevelDestination.entries.forEach { destination ->
                            val selected = currentDestination?.hasRoute(destination.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(destination.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                                        contentDescription = destination.label
                                    )
                                },
                                label = { Text(destination.label) },
                                modifier = Modifier.testTag(destination.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ConnectRoute,
                    modifier = Modifier.weight(1f),
                    enterTransition = { fadeIn(tween(140)) },
                    exitTransition = { ExitTransition.None },
                    popEnterTransition = { fadeIn(tween(140)) },
                    popExitTransition = { ExitTransition.None }
                ) {
                    composable<ConnectRoute> {
                        val isConnecting by viewModel.isConnectingDialog.collectAsStateWithLifecycle()
                        ConnectScreen(
                            shizukuStatus = shizukuStatus,
                            wirelessConnectionState = connectionState,
                            scriptsCount = scripts.size,
                            isExecuting = isExecuting,
                            isConnecting = isConnecting,
                            onRequestShizukuPermission = viewModel::requestShizukuPermission,
                            onRefreshShizuku = viewModel::refreshShizukuStatus,
                            onOpenShizukuApp = viewModel::openShizukuApp,
                            onNavigateToScripts = { navigateTo(ScriptsRoute) },
                            onNavigateToFeature = { navigateTo(FeatureRoute) },
                            onNavigateToWireless = { navController.navigate(WirelessRoute) { launchSingleTop = true } },
                            onStartAdbConnection = viewModel::startAutoAdbConnection
                        )
                    }

                    composable<WirelessRoute> {
                        val discovered by viewModel.discoveredServices.collectAsStateWithLifecycle()
                        val discovering by viewModel.isDiscovering.collectAsStateWithLifecycle()
                        val pairingUiState by viewModel.pairingState.collectAsStateWithLifecycle()
                        val wirelessLog by viewModel.wirelessActivity.collectAsStateWithLifecycle()
                        val isConnecting by viewModel.isConnectingDialog.collectAsStateWithLifecycle()
                        WirelessDebugScreen(
                            connectionState = connectionState,
                            services = discovered,
                            isDiscovering = discovering,
                            pairingState = pairingUiState,
                            activity = wirelessLog,
                            onBack = { navController.popBackStack() },
                            onStartDiscovery = viewModel::startDiscovery,
                            onRestartDiscovery = viewModel::restartDiscovery,
                            onOpenDeveloperSettings = { viewModel.openDeveloperSettings(context) },
                            onSendPairingNotification = { viewModel.sendPairingNotification(context) },
                            onPair = viewModel::pairDevice,
                            onDisconnect = viewModel::disconnectAdb,
                            onClearActivity = viewModel::clearWirelessActivity,
                            onClearPairingState = viewModel::clearPairingState,
                            isConnecting = isConnecting,
                            onStartAdbConnection = viewModel::startAutoAdbConnection
                        )
                    }

                    composable<ScriptsRoute> {
                        val activeWebUiSession by viewModel.activeWebUiSession.collectAsStateWithLifecycle()
                        ScriptsScreen(
                            scripts = scripts,
                            pendingShellLoad = pendingShellLoad,
                            isConnected = (connectionState is AdbConnectionState.Connected) || shizukuStatus.isReady,
                            isExecuting = isExecuting,
                            onRunScript = { script, arg ->
                                viewModel.runScript(script, actionArg = arg)
                                navigateTo(TerminalRoute)
                            },
                            onToggleAutoRun = viewModel::toggleScriptAutoRun,
                            onSaveScript = viewModel::saveScript,
                            onDeleteScript = viewModel::deleteScript,
                            onLoadShellUris = { uris ->
                                viewModel.loadShellFromUris(context.contentResolver, uris)
                            },
                            onToggleLoadedCandidate = viewModel::toggleLoadedCandidate,
                            onSetAllLoadedCandidatesSelected = viewModel::setAllLoadedCandidatesSelected,
                            onConfirmLoadedShell = { autoRun, runNow ->
                                viewModel.confirmPendingShellLoad(autoRun, runNow)
                                if (runNow) navigateTo(TerminalRoute)
                            },
                            onDismissLoadedShell = viewModel::dismissPendingShellLoad,
                            onImportAxManager = { viewModel.importAxManagerPlugins() },
                            builtinPresets = viewModel.builtinPresets,
                            activeWebUiSession = activeWebUiSession,
                            onOpenWebUi = { script -> viewModel.openPluginWebUi(script) },
                            onDismissWebUi = { viewModel.dismissPluginWebUi() },
                            onExecuteWebUiCommand = { cmd, modDir -> viewModel.executeWebUiCommandBlocking(cmd, modDir) },
                            onNavigateToProducts = { navController.navigate(ProductsRoute) { launchSingleTop = true } }
                        )
                    }

                    composable<TerminalRoute> {
                        val terminalLines by viewModel.terminalLines.collectAsStateWithLifecycle()
                        val lastExitCode by viewModel.lastExitCode.collectAsStateWithLifecycle()
                        val lastDurationMs by viewModel.lastDurationMs.collectAsStateWithLifecycle()
                        TerminalScreen(
                            connectionState = connectionState,
                            shizukuStatus = shizukuStatus,
                            executionBackend = preferences.executionBackend,
                            terminalLines = terminalLines,
                            isExecuting = isExecuting,
                            lastExitCode = lastExitCode,
                            lastDurationMs = lastDurationMs,
                            fontSizeSp = preferences.terminalFontSizeSp,
                            onRunCommand = viewModel::runShellCommand,
                            onStopExecution = viewModel::cancelExecution,
                            onClearTerminal = viewModel::clearTerminal
                        )
                    }

                    composable<FeatureRoute> {
                        val fpsMetrics by viewModel.fpsMetrics.collectAsStateWithLifecycle()
                        val gameTelemetry by viewModel.gameTelemetry.collectAsStateWithLifecycle()
                        val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
                        val optimizerPreset by viewModel.optimizerPreset.collectAsStateWithLifecycle()
                        val optimizerSelectedModules by viewModel.optimizerSelectedModules.collectAsStateWithLifecycle()
                        val optimizerTargetPackages by viewModel.optimizerTargetPackages.collectAsStateWithLifecycle()
                        val optimizerPreviewItems by viewModel.optimizerPreviewItems.collectAsStateWithLifecycle()
                        val isOptimizerExecuting by viewModel.isOptimizerExecuting.collectAsStateWithLifecycle()
                        val optimizerProgressEvent by viewModel.optimizerProgressEvent.collectAsStateWithLifecycle()
                        val optimizerRunSummary by viewModel.optimizerRunSummary.collectAsStateWithLifecycle()
                        val optimizerBackups by viewModel.optimizerBackups.collectAsStateWithLifecycle()
                        val optimizerLogs by viewModel.optimizerLogs.collectAsStateWithLifecycle()
                        val optimizerBenchmarks by viewModel.optimizerBenchmarks.collectAsStateWithLifecycle()
                        val isBenchmarking by viewModel.isBenchmarking.collectAsStateWithLifecycle()
                        val benchmarkProgressText by viewModel.benchmarkProgressText.collectAsStateWithLifecycle()
                        FeatureScreen(
                            fpsMetrics = fpsMetrics,
                            gameTelemetry = gameTelemetry,
                            installedApps = installedApps,
                            isBoostingRam = isBoostingRam,
                            preferences = preferences,
                            systemOverlayRunning = isSystemFpsOverlayRunning,
                            hasOverlayPermission = hasOverlayPermission,
                            hasUsageStatsPermission = hasUsageStatsPermission,
                            isGameTurboRunning = isGameTurboRunning,
                            activeTurboGameName = activeTurboGameName,
                            isAdbConnected = connectionState is AdbConnectionState.Connected,
                            isShizukuReady = shizukuStatus.isReady,
                            optimizerPreset = optimizerPreset,
                            optimizerSelectedModules = optimizerSelectedModules,
                            optimizerTargetPackages = optimizerTargetPackages,
                            optimizerPreviewItems = optimizerPreviewItems,
                            isOptimizerExecuting = isOptimizerExecuting,
                            optimizerProgressEvent = optimizerProgressEvent,
                            optimizerRunSummary = optimizerRunSummary,
                            optimizerBackups = optimizerBackups,
                            optimizerLogs = optimizerLogs,
                            optimizerBenchmarks = optimizerBenchmarks,
                            isBenchmarking = isBenchmarking,
                            benchmarkProgressText = benchmarkProgressText,
                            onToggleSystemOverlay = { enable ->
                                viewModel.toggleSystemFpsOverlay(context, enable)
                            },
                            onSelectSourceMode = viewModel::setFpsSourceMode,
                            onOpenOverlaySettings = {
                                viewModel.openOverlayPermissionSettings(context)
                            },
                            onOpenUsageAccessSettings = {
                                viewModel.openUsageAccessSettings(context)
                            },
                            onToggleGameSpace = { enable ->
                                viewModel.setGameSpaceEnabled(context, enable)
                            },
                            onToggleGameTurbo = { enable ->
                                viewModel.setGameTurboMonitorEnabled(context, enable)
                            },
                            onToggleAutoExpandPanel = viewModel::setGamePanelAutoExpand,
                            onShowGamePanelNow = {
                                viewModel.showGameTurboPanelNow(context)
                            },
                            onSelectGameProfile = viewModel::setGameProfile,
                            onSaveGameGraphicsProfile = viewModel::setGameGraphicsProfile,
                            onApplyGamePerformanceProfile = viewModel::applyGamePerformanceProfile,
                            onToggleGameDnd = viewModel::setGameDndEnabled,
                            onOpenDndSettings = viewModel::openDndSettings,
                            onToggleGameKeepScreenOn = viewModel::setGameKeepScreenOn,
                            onToggleGameAutoFpsOverlay = viewModel::setGameAutoFpsOverlay,
                            onToggleGameFastAnimations = viewModel::setGameFastAnimations,
                            onSetMediaVolume = viewModel::setMediaVolume,
                            onBoostGameRam = viewModel::boostGameRam,
                            onTogglePinnedGame = viewModel::togglePinnedGame,
                            onLaunchGame = { game ->
                                viewModel.launchGameInSpace(context, game)
                            },
                            onSelectOptimizerPreset = viewModel::setOptimizerPreset,
                            onToggleOptimizerModule = viewModel::toggleOptimizerModule,
                            onToggleOptimizerTargetPackage = viewModel::toggleOptimizerTargetPackage,
                            onSelectAllOptimizerPackages = viewModel::selectAllOptimizerPackages,
                            onClearOptimizerPackages = viewModel::clearOptimizerPackages,
                            onPrepareOptimizerPreview = viewModel::prepareOptimizerPreview,
                            onStartOptimization = viewModel::startOptimizerRun,
                            onRestoreAllOptimizerBackups = viewModel::restoreAllOptimizerBackups,
                            onRunBenchmark = viewModel::runBenchmarkTest,
                            onExecuteShellCommands = viewModel::executeShellCommands,
                            onRunSingleShellCommand = { cmd -> viewModel.executeSingleCommandString(cmd).second },
                            onSmartSwitchProfileChange = viewModel::setSmartSwitchProfile
                        )
                    }

                    composable<ProductsRoute> {
                        ProductsScreen(onBack = { navController.popBackStack() })
                    }

                    composable<OptimizerRoute> {
                        val gameTelemetry by viewModel.gameTelemetry.collectAsStateWithLifecycle()
                        val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
                        val optimizerPreset by viewModel.optimizerPreset.collectAsStateWithLifecycle()
                        val optimizerSelectedModules by viewModel.optimizerSelectedModules.collectAsStateWithLifecycle()
                        val optimizerTargetPackages by viewModel.optimizerTargetPackages.collectAsStateWithLifecycle()
                        val optimizerPreviewItems by viewModel.optimizerPreviewItems.collectAsStateWithLifecycle()
                        val isOptimizerExecuting by viewModel.isOptimizerExecuting.collectAsStateWithLifecycle()
                        val optimizerProgressEvent by viewModel.optimizerProgressEvent.collectAsStateWithLifecycle()
                        val optimizerRunSummary by viewModel.optimizerRunSummary.collectAsStateWithLifecycle()
                        val optimizerBackups by viewModel.optimizerBackups.collectAsStateWithLifecycle()
                        val optimizerLogs by viewModel.optimizerLogs.collectAsStateWithLifecycle()
                        val optimizerBenchmarks by viewModel.optimizerBenchmarks.collectAsStateWithLifecycle()
                        val isBenchmarking by viewModel.isBenchmarking.collectAsStateWithLifecycle()
                        val benchmarkProgressText by viewModel.benchmarkProgressText.collectAsStateWithLifecycle()
                        val logs by viewModel.logs.collectAsStateWithLifecycle()
                        val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
                        val shizukuStatus by viewModel.shizukuStatus.collectAsStateWithLifecycle()

                        val isBridgeReady = connectionState is AdbConnectionState.Connected || shizukuStatus.isReady
                        val privilegeLabel = when {
                            connectionState is AdbConnectionState.Connected -> "Wireless ADB"
                            shizukuStatus.isReady -> "Shizuku Privileged"
                            else -> "Belum Siap"
                        }

                        var searchQuery by remember { mutableStateOf("") }
                        val filteredGames = remember(installedApps, searchQuery) {
                            if (searchQuery.isBlank()) installedApps
                            else installedApps.filter {
                                it.appName.contains(searchQuery, ignoreCase = true) ||
                                it.packageName.contains(searchQuery, ignoreCase = true)
                            }
                        }

                        OptimizerScreen(
                            backupCount = optimizerBackups.size,
                            optimizerTabContent = {
                                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    DeviceStatusCard(
                                        isBridgeReady = isBridgeReady,
                                        privilegeLabel = privilegeLabel,
                                        telemetry = gameTelemetry
                                    )
                                    PresetSelectionCard(
                                        selectedPreset = optimizerPreset,
                                        onSelectPreset = viewModel::setOptimizerPreset
                                    )
                                    ModuleToggleCard(
                                        selectedModules = optimizerSelectedModules,
                                        onToggleModule = viewModel::toggleOptimizerModule
                                    )
                                    TargetGamesCard(
                                        allGames = installedApps,
                                        filteredGames = filteredGames,
                                        targetPackages = optimizerTargetPackages,
                                        searchQuery = searchQuery,
                                        onSearchChange = { searchQuery = it },
                                        onToggleTargetPackage = viewModel::toggleOptimizerTargetPackage,
                                        onSelectAllPackages = viewModel::selectAllOptimizerPackages,
                                        onClearPackages = viewModel::clearOptimizerPackages
                                    )
                                    PreviewAndExecuteCard(
                                        isBridgeReady = isBridgeReady,
                                        selectedPreset = optimizerPreset,
                                        previewTweaks = optimizerPreviewItems,
                                        isExecuting = isOptimizerExecuting,
                                        progressEvent = optimizerProgressEvent,
                                        runSummary = optimizerRunSummary,
                                        onPreparePreview = viewModel::prepareOptimizerPreview,
                                        onStartClick = viewModel::startOptimizerRun,
                                        onRestoreAllClick = viewModel::restoreAllOptimizerBackups
                                    )
                                }
                            },
                            cadanganTabContent = {
                                BackupManagerSection(
                                    backups = optimizerBackups,
                                    onRestoreAllClick = viewModel::restoreAllOptimizerBackups
                                )
                            },
                            benchmarkTabContent = {
                                BenchmarkSection(
                                    installedGames = installedApps,
                                    benchmarks = optimizerBenchmarks,
                                    isBenchmarking = isBenchmarking,
                                    benchmarkProgressText = benchmarkProgressText,
                                    onRunBenchmark = viewModel::runBenchmarkTest
                                )
                            },
                            riwayatTabContent = {
                                HistoryScreen(
                                    logs = logs,
                                    onClearHistory = viewModel::clearHistory
                                )
                            }
                        )
                    }

                    composable<SettingsRoute> {
                        val logs by viewModel.logs.collectAsStateWithLifecycle()
                        SettingsScreen(
                            preferences = preferences,
                            scriptsCount = scripts.size,
                            logsCount = logs.size,
                            hasOverlayPermission = hasOverlayPermission,
                            onSetDarkTheme = viewModel::setDarkTheme,
                            onSetTerminalFontSize = viewModel::setTerminalFontSizeSp,
                            onOpenShizukuApp = viewModel::openShizukuApp,
                            onOpenDeveloperSettings = { viewModel.openDeveloperSettings(context) },
                            onOpenOverlaySettings = { viewModel.openOverlayPermissionSettings(context) },
                            onOpenDndSettings = viewModel::openDndSettings,
                            onClearHistory = viewModel::clearHistory,
                            onClearTerminal = {
                                viewModel.clearTerminal()
                                navigateTo(TerminalRoute)
                            }
                        )
                    }
                }
            }
        }

        if (preferences.showInAppFpsOverlay) {
            val fpsMetrics by viewModel.fpsMetrics.collectAsStateWithLifecycle()
            InAppFpsOverlay(
                metrics = fpsMetrics,
                onClose = { viewModel.toggleSystemFpsOverlay(context, false) }
            )
        }
      }
    }
}
