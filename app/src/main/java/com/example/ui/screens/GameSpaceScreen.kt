package com.example.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.GameGraphicsSettings
import com.example.data.GamePerformanceProfile
import com.example.data.WirelessPreferences
import com.example.gamespace.GameHardwareTelemetry
import com.example.gamespace.InstalledGameApp
import com.example.overlay.FpsMetrics

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameSpaceScreen(
    fpsMetrics: FpsMetrics,
    gameTelemetry: GameHardwareTelemetry,
    installedApps: List<InstalledGameApp>,
    preferences: WirelessPreferences,
    isBoostingRam: Boolean,
    isAdbConnected: Boolean,
    isShizukuReady: Boolean,
    isGameTurboRunning: Boolean,
    activeTurboGameName: String?,
    hasOverlayPermission: Boolean,
    hasUsageStatsPermission: Boolean,
    onToggleGameSpace: (Boolean) -> Unit,
    onToggleGameTurbo: (Boolean) -> Unit,
    onToggleAutoExpandPanel: (Boolean) -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onShowGamePanelNow: () -> Unit,
    onSelectGameProfile: (GamePerformanceProfile) -> Unit,
    onSaveGameGraphicsProfile: (String, GameGraphicsSettings) -> Unit,
    onApplyGamePerformanceProfile: (String, GamePerformanceProfile) -> Unit,
    onToggleGameDnd: (Boolean) -> Unit,
    onOpenDndSettings: () -> Unit,
    onToggleGameKeepScreenOn: (Boolean) -> Unit,
    onToggleGameAutoFpsOverlay: (Boolean) -> Unit,
    onToggleGameFastAnimations: (Boolean) -> Unit,
    onSetMediaVolume: (Int) -> Unit,
    onBoostGameRam: () -> Unit,
    onTogglePinnedGame: (String) -> Unit,
    onLaunchGame: (InstalledGameApp) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isBridgeReady = isAdbConnected || isShizukuReady

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Game Space V9") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            GameSpaceContent(
                fpsMetrics = fpsMetrics,
                telemetry = gameTelemetry,
                installedApps = installedApps,
                preferences = preferences,
                isBoostingRam = isBoostingRam,
                isBridgeReady = isBridgeReady,
                isGameTurboRunning = isGameTurboRunning,
                activeTurboGameName = activeTurboGameName,
                hasOverlayPermission = hasOverlayPermission,
                hasUsageStatsPermission = hasUsageStatsPermission,
                onToggleGameSpace = onToggleGameSpace,
                onToggleGameTurbo = onToggleGameTurbo,
                onToggleAutoExpandPanel = onToggleAutoExpandPanel,
                onOpenOverlaySettings = onOpenOverlaySettings,
                onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                onShowGamePanelNow = onShowGamePanelNow,
                onSelectProfile = onSelectGameProfile,
                onSaveGameGraphicsProfile = onSaveGameGraphicsProfile,
                onApplyGamePerformanceProfile = onApplyGamePerformanceProfile,
                onToggleDnd = onToggleGameDnd,
                onOpenDndSettings = onOpenDndSettings,
                onToggleKeepScreenOn = onToggleGameKeepScreenOn,
                onToggleAutoFpsOverlay = onToggleGameAutoFpsOverlay,
                onToggleFastAnimations = onToggleGameFastAnimations,
                onSetMediaVolume = onSetMediaVolume,
                onBoostRam = onBoostGameRam,
                onTogglePinnedGame = onTogglePinnedGame,
                onLaunchGame = onLaunchGame,
                modifier = Modifier.widthIn(max = 720.dp)
            )
        }
    }
}
