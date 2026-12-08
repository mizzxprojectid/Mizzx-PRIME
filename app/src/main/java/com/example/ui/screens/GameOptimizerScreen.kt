package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BenchmarkResultEntity
import com.example.data.OptimizerBackupEntity
import com.example.data.OptimizerLogEntity
import com.example.gamespace.GameHardwareTelemetry
import com.example.gamespace.InstalledGameApp
import com.example.optimizer.engine.GameOptimizerEngine
import com.example.optimizer.model.OptimizationRunSummary
import com.example.optimizer.model.OptimizerModule
import com.example.optimizer.model.OptimizerPreset
import com.example.optimizer.model.TweakExecutionResult
import com.example.optimizer.model.TweakItem
import com.example.optimizer.model.TweakRisk
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameOptimizerScreen(
    isBridgeReady: Boolean,
    privilegeLabel: String,
    telemetry: GameHardwareTelemetry,
    installedGames: List<InstalledGameApp>,
    selectedPreset: OptimizerPreset,
    selectedModules: Set<OptimizerModule>,
    targetPackages: Set<String>,
    previewTweaks: List<Pair<TweakItem, String?>>,
    isExecuting: Boolean,
    progressEvent: GameOptimizerEngine.EngineProgressEvent?,
    runSummary: OptimizationRunSummary?,
    backups: List<OptimizerBackupEntity>,
    logs: List<OptimizerLogEntity>,
    benchmarks: List<BenchmarkResultEntity>,
    isBenchmarking: Boolean,
    benchmarkProgressText: String?,
    onSelectPreset: (OptimizerPreset) -> Unit,
    onToggleModule: (OptimizerModule) -> Unit,
    onToggleTargetPackage: (String) -> Unit,
    onSelectAllPackages: () -> Unit,
    onClearPackages: () -> Unit,
    onPreparePreview: () -> Unit,
    onStartOptimization: () -> Unit,
    onRestoreAllBackups: () -> Unit,
    onRunBenchmark: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSectionTab by rememberSaveable { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showHighRiskConfirmDialog by rememberSaveable { mutableStateOf(false) }

    val filteredGames = remember(installedGames, searchQuery) {
        if (searchQuery.isBlank()) installedGames
        else installedGames.filter {
            it.appName.contains(searchQuery, ignoreCase = true) ||
            it.packageName.contains(searchQuery, ignoreCase = true)
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Navigation Tabs
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            SecondaryTabRow(selectedTabIndex = selectedSectionTab) {
                Tab(
                    selected = selectedSectionTab == 0,
                    onClick = { selectedSectionTab = 0 },
                    text = { Text("Optimizer", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall) },
                    icon = { Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                Tab(
                    selected = selectedSectionTab == 1,
                    onClick = { selectedSectionTab = 1 },
                    text = { Text("Cadangan (${backups.size})", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall) },
                    icon = { Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                Tab(
                    selected = selectedSectionTab == 2,
                    onClick = { selectedSectionTab = 2 },
                    text = { Text("Benchmark", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall) },
                    icon = { Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                Tab(
                    selected = selectedSectionTab == 3,
                    onClick = { selectedSectionTab = 3 },
                    text = { Text("Riwayat", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall) },
                    icon = { Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (selectedSectionTab) {
                0 -> {
                    // === OPTIMIZER MAIN TAB ===
                    item {
                        DeviceStatusCard(
                            isBridgeReady = isBridgeReady,
                            privilegeLabel = privilegeLabel,
                            telemetry = telemetry
                        )
                    }

                    item {
                        PresetSelectionCard(
                            selectedPreset = selectedPreset,
                            onSelectPreset = { preset ->
                                onSelectPreset(preset)
                            }
                        )
                    }

                    item {
                        ModuleToggleCard(
                            selectedModules = selectedModules,
                            onToggleModule = onToggleModule
                        )
                    }

                    item {
                        TargetGamesCard(
                            allGames = installedGames,
                            filteredGames = filteredGames,
                            targetPackages = targetPackages,
                            searchQuery = searchQuery,
                            onSearchChange = { searchQuery = it },
                            onToggleTargetPackage = onToggleTargetPackage,
                            onSelectAllPackages = onSelectAllPackages,
                            onClearPackages = onClearPackages
                        )
                    }

                    item {
                        PreviewAndExecuteCard(
                            isBridgeReady = isBridgeReady,
                            selectedPreset = selectedPreset,
                            previewTweaks = previewTweaks,
                            isExecuting = isExecuting,
                            progressEvent = progressEvent,
                            runSummary = runSummary,
                            onPreparePreview = onPreparePreview,
                            onStartClick = {
                                if (selectedPreset == OptimizerPreset.PERFORMA_MAKSIMAL ||
                                    selectedModules.contains(OptimizerModule.BACKGROUND_CONTROL)
                                ) {
                                    showHighRiskConfirmDialog = true
                                } else {
                                    onStartOptimization()
                                }
                            },
                            onRestoreAllClick = onRestoreAllBackups
                        )
                    }
                }
                1 -> {
                    // === BACKUPS TAB ===
                    item {
                        BackupManagerSection(
                            backups = backups,
                            onRestoreAllClick = onRestoreAllBackups
                        )
                    }
                }
                2 -> {
                    // === BENCHMARK TAB ===
                    item {
                        BenchmarkSection(
                            installedGames = installedGames,
                            benchmarks = benchmarks,
                            isBenchmarking = isBenchmarking,
                            benchmarkProgressText = benchmarkProgressText,
                            onRunBenchmark = onRunBenchmark
                        )
                    }
                }
                3 -> {
                    // === LOGS TAB ===
                    item {
                        OptimizerLogSection(logs = logs)
                    }
                }
            }
        }
    }

    // High risk confirmation dialog for Max Performance / Background Control
    if (showHighRiskConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showHighRiskConfirmDialog = false },
            icon = { Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Peringatan Performa Maksimal") },
            text = {
                Text(
                    "Mode Performa Maksimal membatasi aktivitas latar belakang termasuk beberapa proses Google Play Services (GMS). " +
                    "Hal ini dapat memengaruhi penerimaan notifikasi secara real-time dan lokasi latar belakang selama game berjalan.\n\n" +
                    "Semua perubahan dapat dipulihkan dalam 1-ketukan dari tombol 'Pulihkan Semua'."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showHighRiskConfirmDialog = false
                        onStartOptimization()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Terapkan Sekarang")
                }
            },
            dismissButton = {
                TextButton(onClick = { showHighRiskConfirmDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun DeviceStatusCard(
    isBridgeReady: Boolean,
    privilegeLabel: String,
    telemetry: GameHardwareTelemetry
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isBridgeReady) MaterialTheme.colorScheme.surface
            else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
        ),
        border = BorderStroke(
            1.dp,
            if (isBridgeReady) MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isBridgeReady) Icons.Filled.CheckCircle else Icons.Filled.Error,
                        contentDescription = null,
                        tint = if (isBridgeReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "DETEKSI PERANGKAT",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isBridgeReady) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = if (isBridgeReady) privilegeLabel else "Bridge Belum Siap",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        color = if (isBridgeReady) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Android Version", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
                Column {
                    Text("Model / Chipset", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Build.MODEL, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
                Column {
                    Text("Suhu Baterai", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${telemetry.batteryTempC}°C", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PresetSelectionCard(
    selectedPreset: OptimizerPreset,
    onSelectPreset: (OptimizerPreset) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("PILIH PRESET OPTIMASI", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Pilih tingkat agresivitas pengoptimalan yang paling sesuai dengan kebutuhan Anda.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                OptimizerPreset.entries.forEachIndexed { index, preset ->
                    SegmentedButton(
                        selected = selectedPreset == preset,
                        onClick = { onSelectPreset(preset) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = OptimizerPreset.entries.size)
                    ) {
                        Text(preset.label, maxLines = 1)
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = when (selectedPreset.risk) {
                    TweakRisk.LOW -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                    TweakRisk.MEDIUM -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                    TweakRisk.HIGH -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when (selectedPreset.risk) {
                            TweakRisk.LOW -> Icons.Filled.CheckCircle
                            TweakRisk.MEDIUM -> Icons.Filled.Tune
                            TweakRisk.HIGH -> Icons.Filled.Warning
                        },
                        contentDescription = null,
                        tint = when (selectedPreset.risk) {
                            TweakRisk.LOW -> MaterialTheme.colorScheme.primary
                            TweakRisk.MEDIUM -> MaterialTheme.colorScheme.secondary
                            TweakRisk.HIGH -> MaterialTheme.colorScheme.error
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = selectedPreset.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            RiskBadge(risk = selectedPreset.risk)
                        }
                        Text(
                            text = selectedPreset.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModuleToggleCard(
    selectedModules: Set<OptimizerModule>,
    onToggleModule: (OptimizerModule) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("MODUL FITUR (KUSTOMISASI)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Aktifkan atau nonaktifkan modul spesifik di bawah ini sesuai keinginan Anda.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OptimizerModule.entries.forEach { module ->
                val isChecked = module in selectedModules
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(module.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(module.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = isChecked,
                        onCheckedChange = { onToggleModule(module) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TargetGamesCard(
    allGames: List<InstalledGameApp>,
    filteredGames: List<InstalledGameApp>,
    targetPackages: Set<String>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onToggleTargetPackage: (String) -> Unit,
    onSelectAllPackages: () -> Unit,
    onClearPackages: () -> Unit
) {
    val selectedGames = remember(allGames, targetPackages) {
        allGames.filter { it.packageName in targetPackages }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "TARGET GAME (${targetPackages.size} terpilih)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Pilih game untuk Game Mode, FPS target, & kompilasi Dex",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    TextButton(onClick = onSelectAllPackages) { Text("Semua") }
                    TextButton(onClick = onClearPackages, enabled = targetPackages.isNotEmpty()) {
                        Text("Hapus")
                    }
                }
            }

            // Ringkasan game yang sedang dipilih (tetap terlihat meski kolom pencarian dipakai)
            if (selectedGames.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Belum ada game dipilih. Tweak khusus per-game akan otomatis dilewati (skipped) sampai Anda memilih minimal 1 game.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Daftar Target Aktif:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        selectedGames.forEach { game ->
                            FilterChip(
                                selected = true,
                                onClick = { onToggleTargetPackage(game.packageName) },
                                label = {
                                    Text(
                                        text = "${game.appName} (${game.packageName.substringAfterLast('.')})",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Hapus ${game.appName}",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Cari nama game atau package...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (filteredGames.isEmpty()) {
                Text(
                    "Tidak ada aplikasi game terpasang ditemukan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(filteredGames, key = { it.packageName }) { game ->
                        val isSelected = game.packageName in targetPackages
                        FilterChip(
                            selected = isSelected,
                            onClick = { onToggleTargetPackage(game.packageName) },
                            label = { Text(game.appName) },
                            leadingIcon = {
                                if (isSelected) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewAndExecuteCard(
    isBridgeReady: Boolean,
    selectedPreset: OptimizerPreset,
    previewTweaks: List<Pair<TweakItem, String?>>,
    isExecuting: Boolean,
    progressEvent: GameOptimizerEngine.EngineProgressEvent?,
    runSummary: OptimizationRunSummary?,
    onPreparePreview: () -> Unit,
    onStartClick: () -> Unit,
    onRestoreAllClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("PRATINJAU & EKSEKUSI", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedButton(
                    onClick = onPreparePreview,
                    enabled = isBridgeReady && !isExecuting
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Cek Nilai Asli")
                }
            }

            if (previewTweaks.isNotEmpty()) {
                Text(
                    "Daftar ${previewTweaks.size} tweak yang akan diterapkan (beserta tingkat risiko):",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    previewTweaks.forEach { (tweak, currentVal) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(tweak.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    RiskBadge(risk = tweak.risk)
                                }
                                Text(tweak.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (!currentVal.isNullOrBlank()) {
                                    Text(
                                        "Nilai saat ini: $currentVal",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = MonoFontFamily,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live progress indicator
            if (isExecuting && progressEvent != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (progressEvent) {
                        is GameOptimizerEngine.EngineProgressEvent.ReadingOriginal -> {
                            Text("Membaca nilai asli (${progressEvent.stepIndex}/${progressEvent.totalSteps}): ${progressEvent.tweak.name}...", style = MaterialTheme.typography.bodySmall)
                            LinearProgressIndicator(
                                progress = { progressEvent.stepIndex.toFloat() / progressEvent.totalSteps },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        is GameOptimizerEngine.EngineProgressEvent.ExecutingTweak -> {
                            Text("Menerapkan (${progressEvent.stepIndex}/${progressEvent.totalSteps}): ${progressEvent.tweak.name}...", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            LinearProgressIndicator(
                                progress = { progressEvent.stepIndex.toFloat() / progressEvent.totalSteps },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        is GameOptimizerEngine.EngineProgressEvent.StepCompleted -> {
                            val res = progressEvent.result
                            val (statusIcon, statusTint, statusLabel) = when {
                                res.skipped -> Triple(Icons.Filled.SkipNext, MaterialTheme.colorScheme.tertiary, "Dilewati")
                                res.success -> Triple(Icons.Filled.CheckCircle, MaterialTheme.colorScheme.primary, "Berhasil")
                                else -> Triple(Icons.Filled.Error, MaterialTheme.colorScheme.error, "Gagal (exit=${res.exitCode})")
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = statusIcon,
                                    contentDescription = null,
                                    tint = statusTint,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    "${res.tweakName} -> $statusLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        else -> {}
                    }
                }
            }

            // Optimization summary
            if (runSummary != null && !isExecuting) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("RINGKASAN HASIL OPTIMASI", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(
                                "${runSummary.durationMs}ms",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Tiga kolom metrik: Berhasil, Dilewati, Gagal
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SummaryMetricBadge(
                                label = "Berhasil",
                                count = runSummary.totalSuccess,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryMetricBadge(
                                label = "Dilewati",
                                count = runSummary.totalSkipped,
                                color = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryMetricBadge(
                                label = "Gagal",
                                count = runSummary.totalFailed,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (runSummary.targetPackages.isNotEmpty()) {
                            Text(
                                text = "Target (${runSummary.targetPackages.size}): ${runSummary.targetPackages.joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Rincian status per tweak
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            runSummary.results.forEach { res ->
                                val (icon, tint) = when {
                                    res.skipped -> Icons.Filled.SkipNext to MaterialTheme.colorScheme.tertiary
                                    res.success -> Icons.Filled.CheckCircle to MaterialTheme.colorScheme.primary
                                    else -> Icons.Filled.Error to MaterialTheme.colorScheme.error
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = res.tweakName,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = when {
                                            res.skipped -> "Dilewati"
                                            res.success -> "OK"
                                            else -> "Exit ${res.exitCode}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = MonoFontFamily,
                                        color = tint
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onStartClick,
                    enabled = isBridgeReady && !isExecuting,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isExecuting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Memproses...", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    } else {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Terapkan Optimasi", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }

                OutlinedButton(
                    onClick = onRestoreAllClick,
                    enabled = isBridgeReady && !isExecuting
                ) {
                    Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pulihkan Semua", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricBadge(
    label: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = color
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
private fun BackupManagerSection(
    backups: List<OptimizerBackupEntity>,
    onRestoreAllClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("CADANGAN NILAI ASLI SISTEM", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Setiap setprop/settings disimpan sebelum diubah untuk keamanan penuh.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = onRestoreAllClick, enabled = backups.isNotEmpty()) {
                    Text("Pulihkan (${backups.size})")
                }
            }

            if (backups.isEmpty()) {
                Text(
                    "Belum ada cadangan tersimpan. Jalankan optimasi untuk menyimpan nilai asli sistem.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    backups.forEach { backup ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(backup.key, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                Text("Nilai asli: ${backup.originalValue}", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily)
                                Text("Preset: ${backup.preset}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BenchmarkSection(
    installedGames: List<InstalledGameApp>,
    benchmarks: List<BenchmarkResultEntity>,
    isBenchmarking: Boolean,
    benchmarkProgressText: String?,
    onRunBenchmark: (String, String) -> Unit
) {
    var selectedGamePackage by remember { mutableStateOf(installedGames.firstOrNull()?.packageName ?: "") }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("BENCHMARK SEBELUM / SESUDAH", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Ukur performa FPS rata-rata, frame drop, dan suhu baterai secara langsung untuk membuktikan efektivitas optimasi.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (installedGames.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(installedGames) { game ->
                        FilterChip(
                            selected = game.packageName == selectedGamePackage,
                            onClick = { selectedGamePackage = game.packageName },
                            label = { Text(game.appName) }
                        )
                    }
                }

                val selectedGame = installedGames.firstOrNull { it.packageName == selectedGamePackage }
                if (selectedGame != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onRunBenchmark(selectedGame.packageName, selectedGame.appName) },
                            enabled = !isBenchmarking,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isBenchmarking) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(benchmarkProgressText ?: "Pengujian...")
                            } else {
                                Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Ukur Benchmark (15s)")
                            }
                        }
                    }
                }
            }

            if (benchmarks.isNotEmpty()) {
                Text("Riwayat Pengujian Benchmark:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    benchmarks.forEach { b ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("${b.appName} (${b.stage})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                Text("Avg FPS: ${b.avgFps} • Min: ${b.minFps} • Max: ${b.maxFps}", style = MaterialTheme.typography.bodySmall)
                                Text("Frame Drop: ${b.frameDrops} • Suhu: ${b.avgBatteryTempC}°C", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OptimizerLogSection(logs: List<OptimizerLogEntity>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("RIWAYAT OPTIMASI", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            if (logs.isEmpty()) {
                Text("Belum ada riwayat eksekusi optimasi.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    logs.forEach { log ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Preset: ${log.preset}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                Text("Berhasil: ${log.successCount}/${log.totalTweaks} • Gagal: ${log.failedCount}", style = MaterialTheme.typography.bodySmall)
                                Text("Durasi: ${log.durationMs}ms", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RiskBadge(risk: TweakRisk) {
    val bgColor = when (risk) {
        TweakRisk.LOW -> Color(0xFF1E3A1E)
        TweakRisk.MEDIUM -> Color(0xFF3A2E1E)
        TweakRisk.HIGH -> Color(0xFF3A1E1E)
    }
    val textColor = when (risk) {
        TweakRisk.LOW -> Color(0xFF81C784)
        TweakRisk.MEDIUM -> Color(0xFFFFB74D)
        TweakRisk.HIGH -> Color(0xFFE57373)
    }
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = bgColor
    ) {
        Text(
            text = risk.label,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
