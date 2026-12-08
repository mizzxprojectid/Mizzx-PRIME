package com.example.ui.components

import com.example.ui.theme.PrimeCard
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.smartdpi.SmartDpiResolutionEngine
import com.example.smartdpi.SmartSwitchProfile

@Composable
fun SmartSwitchDpiSection(
    targetGameName: String,
    isShellConnected: Boolean,
    profile: SmartSwitchProfile,
    onProfileChange: (SmartSwitchProfile) -> Unit,
    onApplyManual: (String) -> Unit,
    onResetDefault: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val displayInfo = remember { SmartDpiResolutionEngine.getPhysicalDisplay(context) }
    var showSheet by remember { mutableStateOf(false) }

    // 1. KARTU RINGKAS (Persis gaya kartu "Tekstur & Mode Ringan" dengan panah >)
    PrimeCard(
        modifier = modifier.fillMaxWidth(),
        accent = MaterialTheme.colorScheme.primary,
        onClick = { showSheet = true }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.DisplaySettings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Smart Switch DPI",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "${profile.openGameSwDp}dp",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    val modeText = if (profile.isSemiAuto) "Semi Otomatis" else "Switch Manual"
                    val resText = if (profile.customWidth != null) {
                        "${profile.customWidth}x${profile.customHeight}"
                    } else {
                        "${displayInfo.widthPx}x${displayInfo.heightPx}"
                    }

                    Text(
                        text = "$resText • $modeText • ${if (isShellConnected) "Siap Digunakan" else "Shell Offline"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Buka Smart Switch DPI",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    // 2. POP-UP BOTTOM PANEL / CENTER DIALOG (Muncul hanya saat kartu diklik)
    if (showSheet) {
        SmartSwitchDpiSheetDialog(
            targetGameName = targetGameName,
            isShellConnected = isShellConnected,
            profile = profile,
            onProfileChange = onProfileChange,
            onApplyManual = { cmd ->
                onApplyManual(cmd)
                showSheet = false
            },
            onResetDefault = { cmd ->
                onResetDefault(cmd)
                showSheet = false
            },
            onDismiss = { showSheet = false }
        )
    }
}

@Composable
private fun SmartSwitchDpiSheetDialog(
    targetGameName: String,
    isShellConnected: Boolean,
    profile: SmartSwitchProfile,
    onProfileChange: (SmartSwitchProfile) -> Unit,
    onApplyManual: (String) -> Unit,
    onResetDefault: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val displayInfo = remember { SmartDpiResolutionEngine.getPhysicalDisplay(context) }
    val presets = remember(displayInfo) { SmartDpiResolutionEngine.getPresets(displayInfo) }

    var openGameInput by remember(profile.openGameSwDp) {
        mutableStateOf(profile.openGameSwDp.toString())
    }
    var closeGameInput by remember(profile.closeGameSwDp) {
        mutableStateOf(profile.closeGameSwDp?.toString() ?: "")
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center // Mengambang di tengah layar, tidak terpotong navbar bawah
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = false) {},
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Smart Switch DPI",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${targetGameName.ifBlank { "Semua Game" }} • Bawaan: ${displayInfo.widthPx}x${displayInfo.heightPx} (${displayInfo.defaultSmallestWidthDp}dp)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Tutup",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Resolution Preset
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Resolution Preset",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(presets) { preset ->
                                val isSelected = profile.selectedPresetId == preset.id
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            onProfileChange(
                                                profile.copy(
                                                    selectedPresetId = preset.id,
                                                    customWidth = preset.width,
                                                    customHeight = preset.height
                                                )
                                            )
                                        },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant
                                    )
                                ) {
                                    Text(
                                        text = preset.label,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Adaptive Smallest Width
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Adaptive Smallest Width (400 - 1100 dp)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = openGameInput,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(4)
                                    openGameInput = digits
                                    val parsed = digits.toIntOrNull()
                                    if (parsed != null && parsed in 320..1200) {
                                        onProfileChange(profile.copy(openGameSwDp = parsed))
                                    }
                                },
                                label = { Text("Open Game", style = MaterialTheme.typography.labelSmall) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            )

                            OutlinedTextField(
                                value = closeGameInput,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(4)
                                    closeGameInput = digits
                                    val parsed = digits.toIntOrNull()
                                    onProfileChange(
                                        profile.copy(
                                            closeGameSwDp = if (parsed != null && parsed in 320..1200) parsed else null
                                        )
                                    )
                                },
                                label = { Text("Close Game", style = MaterialTheme.typography.labelSmall) },
                                placeholder = { Text("${displayInfo.defaultSmallestWidthDp}") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            )
                        }
                    }

                    // Select Mode Switch
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Select Mode Switch",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SheetModeChip(
                                title = "Switch Manual",
                                icon = Icons.Rounded.TouchApp,
                                selected = !profile.isSemiAuto,
                                onClick = { onProfileChange(profile.copy(isSemiAuto = false)) },
                                modifier = Modifier.weight(1f)
                            )
                            SheetModeChip(
                                title = "Semi Otomatis",
                                icon = Icons.Rounded.AutoMode,
                                selected = profile.isSemiAuto,
                                onClick = { onProfileChange(profile.copy(isSemiAuto = true)) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Tombol Aksi
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val defaultSw = displayInfo.defaultSmallestWidthDp
                                openGameInput = defaultSw.toString()
                                closeGameInput = ""
                                onProfileChange(
                                    profile.copy(
                                        selectedPresetId = "default",
                                        customWidth = null,
                                        customHeight = null,
                                        openGameSwDp = defaultSw,
                                        closeGameSwDp = null
                                    )
                                )
                                onResetDefault(SmartDpiResolutionEngine.buildFullResetCommand())
                            },
                            enabled = isShellConnected,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Reset Default", style = MaterialTheme.typography.labelMedium)
                        }

                        Button(
                            onClick = {
                                val safeOpen = (openGameInput.toIntOrNull() ?: profile.openGameSwDp).coerceIn(400, 1100)
                                val safeClose = closeGameInput.toIntOrNull()?.coerceIn(400, 1100)
                                val updated = profile.copy(openGameSwDp = safeOpen, closeGameSwDp = safeClose)
                                onProfileChange(updated)

                                val cmd = SmartDpiResolutionEngine.buildOpenGameCommand(displayInfo, updated)
                                onApplyManual(cmd)
                            },
                            enabled = isShellConnected,
                            modifier = Modifier
                                .weight(1.2f)
                                .height(44.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = if (profile.isSemiAuto) "Simpan & Aktifkan" else "Apply Sekarang",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetModeChip(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}
