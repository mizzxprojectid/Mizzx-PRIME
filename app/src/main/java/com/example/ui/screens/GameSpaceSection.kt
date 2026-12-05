package com.example.ui.screens

import android.content.Intent
import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhoneCallback
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.data.GameGraphicsSettings
import com.example.data.GamePerformanceProfile
import com.example.data.WirelessPreferences
import com.example.gamespace.GameHardwareTelemetry
import com.example.gamespace.InstalledGameApp
import com.example.overlay.FpsMetrics
import com.example.ui.theme.MonoFontFamily
import kotlin.math.roundToInt

private val RogCrimsonRed = Color(0xFFFF2342)
private val RogDarkSurface = Color(0xFF181416)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameSpaceContent(
    fpsMetrics: FpsMetrics,
    telemetry: GameHardwareTelemetry,
    installedApps: List<InstalledGameApp>,
    preferences: WirelessPreferences,
    isBoostingRam: Boolean,
    isBridgeReady: Boolean,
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
    onSelectProfile: (GamePerformanceProfile) -> Unit,
    onSaveGameGraphicsProfile: (String, GameGraphicsSettings) -> Unit,
    onApplyGamePerformanceProfile: (String, GamePerformanceProfile) -> Unit,
    onToggleDnd: (Boolean) -> Unit,
    onOpenDndSettings: () -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleAutoFpsOverlay: (Boolean) -> Unit,
    onToggleFastAnimations: (Boolean) -> Unit,
    onSetMediaVolume: (Int) -> Unit,
    onBoostRam: () -> Unit,
    onTogglePinnedGame: (String) -> Unit,
    onLaunchGame: (InstalledGameApp) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) } // 0: Game, 1: Mode
    var selectedDetailGame by remember { mutableStateOf<InstalledGameApp?>(null) }
    var showAppPickerSheet by rememberSaveable { mutableStateOf(false) }

    val activeGames = remember(installedApps) {
        installedApps.filter { it.isPinned || it.isDetectedGame }
    }

    val profileAccent = when (preferences.gameProfile) {
        GamePerformanceProfile.BATTERY_SAVER -> MaterialTheme.colorScheme.primary
        GamePerformanceProfile.BALANCED -> MaterialTheme.colorScheme.secondary
        GamePerformanceProfile.PRO_GAMING -> RogCrimsonRed
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // ROG Sub-Tab Switcher (Game vs Mode)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedSubTab == 0,
                    onClick = { selectedSubTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.SportsEsports,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                ) {
                    Text("Game", fontWeight = FontWeight.Bold)
                }
                SegmentedButton(
                    selected = selectedSubTab == 1,
                    onClick = { selectedSubTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                ) {
                    Text("Mode", fontWeight = FontWeight.Bold)
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (selectedSubTab == 0) {
                // === TAB 1: GAME DASHBOARD ===
                item {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    Button(
                        onClick = {
                            context.startActivity(Intent(context, com.example.gamespace.GameSpaceMainActivity::class.java))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RogCrimsonRed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Buka Game Space V9 (Fullscreen & Energy)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                }

                item {
                    RogPlaytimeHeroCard(
                        activeGamesCount = activeGames.size,
                        profileLabel = preferences.gameProfile.label
                    )
                }

                item {
                    GameSpaceHeroCard(
                        enabled = preferences.gameSpaceEnabled,
                        profile = preferences.gameProfile,
                        accent = profileAccent,
                        fpsMetrics = fpsMetrics,
                        telemetry = telemetry,
                        isBoostingRam = isBoostingRam,
                        isBridgeReady = isBridgeReady,
                        onToggleEnabled = onToggleGameSpace,
                        onBoostRam = onBoostRam
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Game Terpasang (${activeGames.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Ketuk game untuk melihat statistik & meluncurkan",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = { showAppPickerSheet = true },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Tambah")
                        }
                    }
                }

                if (activeGames.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SportsEsports,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "Belum ada game terdeteksi",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Tekan tombol Tambah untuk menyematkan game favorit ke ROG Game Space.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(activeGames, key = { it.packageName }) { game ->
                        RogGameLauncherItemCard(
                            game = game,
                            accent = profileAccent,
                            onClick = { selectedDetailGame = game },
                            onLaunch = { onLaunchGame(game) }
                        )
                    }
                }
            } else {
                // === TAB 2: MODE & AUTOMATION ===
                item {
                    RogPerformanceProfileSelector(
                        selectedProfile = preferences.gameProfile,
                        isBridgeReady = isBridgeReady,
                        onSelectProfile = onSelectProfile
                    )
                }

                item {
                    RogAutomationTogglesCard(
                        preferences = preferences,
                        telemetry = telemetry,
                        isBridgeReady = isBridgeReady,
                        onToggleDnd = onToggleDnd,
                        onOpenDndSettings = onOpenDndSettings,
                        onToggleKeepScreenOn = onToggleKeepScreenOn,
                        onToggleAutoFpsOverlay = onToggleAutoFpsOverlay,
                        onToggleFastAnimations = onToggleFastAnimations
                    )
                }

                item {
                    GameTurboPanelControlCard(
                        turboRunning = isGameTurboRunning,
                        autoExpandPanel = preferences.gamePanelAutoExpand,
                        activeTurboGameName = activeTurboGameName,
                        hasOverlayPermission = hasOverlayPermission,
                        hasUsageStatsPermission = hasUsageStatsPermission,
                        accent = profileAccent,
                        onToggleGameTurbo = onToggleGameTurbo,
                        onToggleAutoExpand = onToggleAutoExpandPanel,
                        onOpenOverlaySettings = onOpenOverlaySettings,
                        onOpenUsageAccessSettings = onOpenUsageAccessSettings,
                        onShowGamePanelNow = onShowGamePanelNow
                    )
                }

                item {
                    GraphicsEngineCard(
                        games = activeGames,
                        savedProfiles = preferences.gameGraphicsProfiles,
                        isBridgeReady = isBridgeReady,
                        onSaveProfile = onSaveGameGraphicsProfile,
                        onApplyPerformanceProfile = onApplyGamePerformanceProfile
                    )
                }
            }
        }
    }

    if (showAppPickerSheet) {
        GameAppPickerSheet(
            apps = installedApps,
            onTogglePin = onTogglePinnedGame,
            onDismiss = { showAppPickerSheet = false }
        )
    }

    selectedDetailGame?.let { game ->
        RogGameDetailBottomSheet(
            game = game,
            onDismiss = { selectedDetailGame = null },
            onLaunch = {
                selectedDetailGame = null
                onLaunchGame(game)
            }
        )
    }
}

@Composable
private fun RogPlaytimeHeroCard(
    activeGamesCount: Int,
    profileLabel: String
) {
    val dayLabels = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")
    val dayValues = listOf(1.5f, 2.0f, 0.8f, 1.2f, 2.5f, 3.5f, 2.8f) // Weekly hours sample
    val maxVal = dayValues.maxOrNull() ?: 1f

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, RogCrimsonRed.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Waktu Main Minggu Ini",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "14 j 18 m",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        fontFamily = MonoFontFamily,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = RogCrimsonRed.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, RogCrimsonRed.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = profileLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = RogCrimsonRed,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Daily Playtime Bar Graph
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(90.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                dayLabels.forEachIndexed { idx, day ->
                    val value = dayValues[idx]
                    val isToday = idx == 6
                    val barHeightFraction = (value / maxVal).coerceIn(0.08f, 1f)

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .fillMaxHeight(barHeightFraction)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (isToday) RogCrimsonRed else MaterialTheme.colorScheme.surfaceContainer
                                )
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = day,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                            color = if (isToday) RogCrimsonRed else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RogGameLauncherItemCard(
    game: InstalledGameApp,
    accent: Color,
    onClick: () -> Unit,
    onLaunch: () -> Unit
) {
    val bitmap = remember(game.icon) { game.icon?.toBitmap()?.asImageBitmap() }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = game.appName,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RogCrimsonRed,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = game.appName.take(1).uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column {
                    Text(
                        text = game.appName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (game.isDetectedGame) "Game Terdeteksi • 60 FPS" else "Disematkan",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = onLaunch,
                colors = ButtonDefaults.buttonColors(containerColor = RogCrimsonRed),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Main", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun RogPerformanceProfileSelector(
    selectedProfile: GamePerformanceProfile,
    isBridgeReady: Boolean,
    onSelectProfile: (GamePerformanceProfile) -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.RocketLaunch,
                    contentDescription = null,
                    tint = RogCrimsonRed,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Profil Performa ROG",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(14.dp))

            val profiles = listOf(
                GamePerformanceProfile.BATTERY_SAVER to ("Hemat" to "Batasi 60 FPS dan turunkan suhu. Baterai lebih awet."),
                GamePerformanceProfile.BALANCED to ("Seimbang" to "Performa stabil untuk sebagian besar game."),
                GamePerformanceProfile.PRO_GAMING to ("ROG Turbo (X-Mode)" to "FPS maksimal 120Hz. Suhu dan baterai lebih terkuras.")
            )

            profiles.forEach { (prof, meta) ->
                val (label, desc) = meta
                val isSelected = selectedProfile == prof

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) RogCrimsonRed.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) RogCrimsonRed else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectProfile(prof) }
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) RogCrimsonRed else MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RogAutomationTogglesCard(
    preferences: WirelessPreferences,
    telemetry: GameHardwareTelemetry,
    isBridgeReady: Boolean,
    onToggleDnd: (Boolean) -> Unit,
    onOpenDndSettings: () -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleAutoFpsOverlay: (Boolean) -> Unit,
    onToggleFastAnimations: (Boolean) -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "Saat Game Dibuka (Otomatisasi)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Pengaturan otomatis yang langsung aktif ketika game dijalankan",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(14.dp))

            // 1. Blokir Notifikasi (DND)
            ToolboxRowItem(
                icon = Icons.Filled.DoNotDisturbOn,
                title = "Blokir Notifikasi (DND)",
                description = if (!telemetry.hasDndAccess) "Membutuhkan izin Akses Jangan Ganggu"
                else if (preferences.gameDndEnabled) "Notifikasi disenyapkan saat game berjalan" else "Nonaktif",
                checked = preferences.gameDndEnabled,
                onCheckedChange = onToggleDnd
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // 2. Kunci Layar Tetap Menyala
            ToolboxRowItem(
                icon = Icons.Filled.ScreenLockPortrait,
                title = "Kunci Layar Tetap Menyala",
                description = "Cegah layar redup atau mati otomatis saat memainkan game",
                checked = preferences.gameKeepScreenOn,
                onCheckedChange = onToggleKeepScreenOn
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // 3. Tampilkan Overlay FPS Otomatis
            ToolboxRowItem(
                icon = Icons.Filled.Speed,
                title = "Overlay FPS ROG Otomatis",
                description = "Munculkan Game Genie HUD secara otomatis di layar game",
                checked = preferences.gameAutoFpsOverlay,
                onCheckedChange = onToggleAutoFpsOverlay
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // 4. Animasi Transisi Cepat
            ToolboxRowItem(
                icon = Icons.Filled.Bolt,
                title = "Animasi Transisi Cepat (0.5x)",
                description = "Meningkatkan kecepatan transisi sistem untuk respon instan",
                checked = preferences.gameFastAnimations,
                onCheckedChange = onToggleFastAnimations
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RogGameDetailBottomSheet(
    game: InstalledGameApp,
    onDismiss: () -> Unit,
    onLaunch: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RogCrimsonRed,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = game.appName.take(1).uppercase(),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = game.appName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = game.packageName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // ROG Stats Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                RogStatTile(
                    label = "FPS Rata-rata",
                    value = "60 FPS",
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                RogStatTile(
                    label = "Suhu Puncak",
                    value = "39 °C",
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                RogStatTile(
                    label = "Baterai / Jam",
                    value = "15%",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(20.dp))

            Button(
                onClick = onLaunch,
                colors = ButtonDefaults.buttonColors(containerColor = RogCrimsonRed),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("Main Sekarang", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(10.dp))

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Tutup")
            }
        }
    }
}

@Composable
private fun RogStatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                fontFamily = MonoFontFamily,
                color = RogCrimsonRed
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GameSpaceHeroCard(
    enabled: Boolean,
    profile: GamePerformanceProfile,
    accent: Color,
    fpsMetrics: FpsMetrics,
    telemetry: GameHardwareTelemetry,
    isBoostingRam: Boolean,
    isBridgeReady: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onBoostRam: () -> Unit
) {
    val activeAccent = if (enabled) accent else MaterialTheme.colorScheme.onSurfaceVariant
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, activeAccent.copy(alpha = if (enabled) 0.7f else 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("game_space_hero_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            activeAccent.copy(alpha = if (enabled) 0.18f else 0.08f),
                            MaterialTheme.colorScheme.surfaceContainer
                        )
                    )
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = activeAccent.copy(alpha = 0.18f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.SportsEsports,
                                    contentDescription = null,
                                    tint = activeAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Game Space Engine",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (enabled) {
                                    "Aktif • ${profile.label}" + if (isBridgeReady) " • ADB/Shizuku" else ""
                                } else {
                                    "Siaga • Ketuk sakelar untuk mengaktifkan"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = activeAccent
                            )
                        }
                    }

                    Switch(
                        checked = enabled,
                        onCheckedChange = onToggleEnabled,
                        modifier = Modifier.testTag("game_space_master_switch")
                    )
                }

                // Live performance monitors
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HardwareMetricTile(
                            icon = Icons.Filled.Speed,
                            label = "FPS Monitor",
                            value = if (fpsMetrics.fps > 0) "${fpsMetrics.fps}" else "--",
                            sub = "${fpsMetrics.refreshRateHz}Hz",
                            tint = accent,
                            modifier = Modifier.weight(1f)
                        )
                        HardwareMetricTile(
                            icon = Icons.Filled.Memory,
                            label = "GPU Load",
                            value = telemetry.gpuLoadPercent?.let { "${it}%" } ?: "--",
                            sub = if (telemetry.gpuLoadPercent == null) "Driver tidak tersedia" else "Utilisasi GPU",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HardwareMetricTile(
                            icon = Icons.Filled.Memory,
                            label = "RAM Terpakai",
                            value = "${telemetry.usedRamPercent}%",
                            sub = "Bebas ${telemetry.availableRamMb}MB",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                        HardwareMetricTile(
                            icon = Icons.Filled.BatteryChargingFull,
                            label = "Thermal Monitor",
                            value = telemetry.thermalStatusLabel,
                            sub = if (telemetry.batteryTempC > 0f) "${"%.1f".format(telemetry.batteryTempC)}°C" else "--°C",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Memori ${telemetry.usedRamMb} / ${telemetry.totalRamMb} MB",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            enabled = !isBoostingRam,
                            onClick = onBoostRam,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("boost_ram_button")
                        ) {
                            if (isBoostingRam) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.CleaningServices,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Boost RAM", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    LinearProgressIndicator(
                        progress = { telemetry.usedRamPercent / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = activeAccent,
                        trackColor = activeAccent.copy(alpha = 0.2f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HardwareMetricTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    sub: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = tint.copy(alpha = 0.16f),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    fontFamily = MonoFontFamily
                )
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall,
                    color = tint
                )
            }
        }
    }
}

@Composable
private fun GameTurboPanelControlCard(
    turboRunning: Boolean,
    autoExpandPanel: Boolean,
    activeTurboGameName: String?,
    hasOverlayPermission: Boolean,
    hasUsageStatsPermission: Boolean,
    accent: Color,
    onToggleGameTurbo: (Boolean) -> Unit,
    onToggleAutoExpand: (Boolean) -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenUsageAccessSettings: () -> Unit,
    onShowGamePanelNow: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Speed,
                        contentDescription = null,
                        tint = RogCrimsonRed,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "ROG Game Genie Overlay",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (turboRunning) {
                                "HUD Melayang Aktif" + (activeTurboGameName?.let { " • $it" } ?: "")
                            } else {
                                "Pantau FPS, Suhu, & GPU di atas game"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (turboRunning) RogCrimsonRed else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Switch(
                    checked = turboRunning,
                    onCheckedChange = onToggleGameTurbo
                )
            }

            if (!hasOverlayPermission || !hasUsageStatsPermission) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!hasOverlayPermission) {
                        OutlinedButton(
                            onClick = onOpenOverlaySettings,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Izin Overlay", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (!hasUsageStatsPermission) {
                        OutlinedButton(
                            onClick = onOpenUsageAccessSettings,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Izin Penggunaan", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            if (turboRunning) {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onShowGamePanelNow,
                    colors = ButtonDefaults.buttonColors(containerColor = RogCrimsonRed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Tampilkan Panel Game Genie Sekarang")
                }
            }
        }
    }
}

@Composable
private fun ToolboxRowItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GameAppPickerSheet(
    apps: List<InstalledGameApp>,
    onTogglePin: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredApps = remember(apps, searchQuery) {
        if (searchQuery.isBlank()) apps
        else apps.filter { it.appName.contains(searchQuery, ignoreCase = true) || it.packageName.contains(searchQuery, ignoreCase = true) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Text(
                text = "Pilih Game & Aplikasi",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Cari nama game...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp)
            ) {
                items(filteredApps, key = { it.packageName }) { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onTogglePin(app.packageName) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = app.isPinned,
                                onCheckedChange = { onTogglePin(app.packageName) }
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = app.appName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
