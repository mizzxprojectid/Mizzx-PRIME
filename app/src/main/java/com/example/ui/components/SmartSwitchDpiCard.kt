package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.smartdpi.SmartDpiResolutionEngine
import com.example.smartdpi.SmartSwitchProfile

@Composable
fun SmartSwitchDpiCard(
    targetLabel: String,
    isShellConnected: Boolean,
    profile: SmartSwitchProfile,
    onProfileChange: (SmartSwitchProfile) -> Unit,
    onApplyManual: (String) -> Unit,
    onResetDefault: (String) -> Unit,
    modifier: Modifier = Modifier,
    isAutoWatcherReady: Boolean = true,
    readShell: suspend (String) -> String = { "" }
) {
    val context = LocalContext.current

    // Ukuran FISIK dibaca lewat `wm size`/`wm density` agar tidak ikut override yang sedang aktif.
    val fallbackDisplay = remember { SmartDpiResolutionEngine.getPhysicalDisplay(context) }
    var displayInfo by remember { mutableStateOf(fallbackDisplay) }
    LaunchedEffect(isShellConnected) {
        if (isShellConnected) {
            SmartDpiResolutionEngine.readPhysicalDisplayOrNull(readShell)?.let { displayInfo = it }
        }
    }
    val presets = remember(displayInfo) { SmartDpiResolutionEngine.getPresets(displayInfo) }

    var openGameInput by remember(profile.openGameSwDp) {
        mutableStateOf(profile.openGameSwDp.toString())
    }
    var closeGameInput by remember(profile.closeGameSwDp) {
        mutableStateOf(profile.closeGameSwDp?.toString().orEmpty())
    }
    val openInvalid = openGameInput.isNotEmpty() &&
        openGameInput.toIntOrNull()?.let { SmartDpiResolutionEngine.isValidSw(it) } != true
    val closeInvalid = closeGameInput.isNotEmpty() &&
        closeGameInput.toIntOrNull()?.let { SmartDpiResolutionEngine.isValidSw(it) } != true

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("smart_switch_dpi_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header + info resolusi & DPI bawaan HP
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DisplaySettings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Smart Switch DPI",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = targetLabel.ifBlank { "Semua game target" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "${displayInfo.widthPx}x${displayInfo.heightPx} • ${displayInfo.defaultSmallestWidthDp}dp",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            // 1. Resolution Preset
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Resolution Preset",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(presets, key = { it.id }) { preset ->
                        val isSelected = profile.selectedPresetId == preset.id
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onProfileChange(
                                        profile.copy(
                                            selectedPresetId = preset.id,
                                            customWidth = preset.width,
                                            customHeight = preset.height
                                        )
                                    )
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Text(
                                text = preset.label,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                }
                Text(
                    text = "Resolusi di atas bawaan layar bisa membuat tampilan kecil atau game tidak stabil. Tombol Reset Default selalu mengembalikan.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 2. Adaptive Smallest Width (Open Game & Close Game)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Adaptive Smallest Width (${SmartDpiResolutionEngine.SW_MIN} - ${SmartDpiResolutionEngine.SW_MAX} dp)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = openGameInput,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(4)
                            openGameInput = digits
                            val parsed = digits.toIntOrNull()
                            if (parsed != null && SmartDpiResolutionEngine.isValidSw(parsed)) {
                                onProfileChange(profile.copy(openGameSwDp = parsed))
                            }
                        },
                        label = { Text("Open Game") },
                        isError = openInvalid,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("smart_switch_open_input"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = closeGameInput,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(4)
                            closeGameInput = digits
                            if (digits.isEmpty()) {
                                onProfileChange(profile.copy(closeGameSwDp = null))
                            } else {
                                val parsed = digits.toIntOrNull()
                                if (parsed != null && SmartDpiResolutionEngine.isValidSw(parsed)) {
                                    onProfileChange(profile.copy(closeGameSwDp = parsed))
                                }
                            }
                        },
                        label = { Text("Close Game") },
                        placeholder = { Text("Bawaan ${displayInfo.defaultSmallestWidthDp}") },
                        isError = closeInvalid,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("smart_switch_close_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
                Text(
                    text = "Close Game dikosongkan = kembali ke DPI bawaan HP.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 3. Mode Switch: Manual vs Semi Otomatis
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
                    ModeOptionChip(
                        title = "Switch Manual",
                        icon = Icons.Rounded.TouchApp,
                        selected = !profile.isSemiAuto,
                        onClick = { onProfileChange(profile.copy(isSemiAuto = false)) },
                        modifier = Modifier.weight(1f)
                    )
                    ModeOptionChip(
                        title = "Semi Otomatis",
                        icon = Icons.Rounded.AutoMode,
                        selected = profile.isSemiAuto,
                        onClick = { onProfileChange(profile.copy(isSemiAuto = true)) },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (profile.isSemiAuto) {
                    Text(
                        text = if (isAutoWatcherReady) {
                            "Resolusi & DPI berubah otomatis saat game dibuka dan kembali saat keluar."
                        } else {
                            "Aktifkan Game Turbo dan izin Usage Access agar game terdeteksi otomatis."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isAutoWatcherReady) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }
            }

            // 4. Reset Default & Apply
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val defaultSw = displayInfo.defaultSmallestWidthDp
                            .coerceIn(SmartDpiResolutionEngine.SW_MIN, SmartDpiResolutionEngine.SW_MAX)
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
                        .testTag("smart_switch_reset"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Reset Default")
                }

                Button(
                    onClick = {
                        val safeOpen = openGameInput.toIntOrNull()
                            ?.takeIf { SmartDpiResolutionEngine.isValidSw(it) }
                            ?: profile.openGameSwDp.coerceIn(
                                SmartDpiResolutionEngine.SW_MIN,
                                SmartDpiResolutionEngine.SW_MAX
                            )
                        val safeClose = if (closeGameInput.isBlank()) {
                            null
                        } else {
                            closeGameInput.toIntOrNull()
                                ?.takeIf { SmartDpiResolutionEngine.isValidSw(it) }
                                ?: profile.closeGameSwDp
                        }
                        val updated = profile.copy(openGameSwDp = safeOpen, closeGameSwDp = safeClose)
                        onProfileChange(updated)

                        // Semi Otomatis: cukup simpan, perubahan dijalankan saat game dibuka.
                        // Manual: terapkan sekarang.
                        if (!updated.isSemiAuto) {
                            onApplyManual(SmartDpiResolutionEngine.buildOpenGameCommand(displayInfo, updated))
                        }
                    },
                    enabled = profile.isSemiAuto || isShellConnected,
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("smart_switch_apply"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (profile.isSemiAuto) "Simpan & Aktifkan" else "Apply Sekarang")
                }
            }
        }
    }
}

@Composable
private fun ModeOptionChip(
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
            MaterialTheme.colorScheme.surface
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
