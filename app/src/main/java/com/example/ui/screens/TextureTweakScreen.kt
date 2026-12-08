package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tweak.DeviceTweakCompatibility
import com.example.tweak.LightModeScale
import com.example.tweak.SupportStatus
import com.example.tweak.TextureCompatibilityChecker
import com.example.tweak.TextureLevel
import com.example.tweak.TextureTarget
import com.example.tweak.TextureTweakManager
import com.example.ui.theme.PrimeBadge
import com.example.ui.theme.PrimeCard
import kotlin.math.roundToInt

// ─────────────────────────────────────────────────────────────
// Kartu menu di layar Feature
// ─────────────────────────────────────────────────────────────
@Composable
fun TextureFeatureMenuCard(
    activeStatus: String,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    PrimeCard(
        modifier = Modifier.fillMaxWidth(),
        accent = cs.primary,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(cs.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.GridView,
                    contentDescription = "Tekstur Game",
                    tint = cs.primary
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Tekstur & Mode Ringan",
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    PrimeBadge("PRIME+")
                }
                Text(
                    text = "Ubah tekstur game jadi kotak-kotak ringan (LOD Bias) • $activeStatus",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = cs.onSurfaceVariant
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────
// Layar utama Tekstur & Mode Ringan
// Struktur: Header → Tab → (konten scroll) → Bar aksi tetap di bawah
// ─────────────────────────────────────────────────────────────
@Composable
fun TextureTweakScreen(
    targetGameName: String,
    targetPackageName: String,
    onBack: () -> Unit,
    availableTargets: List<TextureTarget> = emptyList(),
    executeShellAndGetOutput: suspend (String) -> String = { "" },
    onExecuteShellCommands: (commands: List<String>, restartGame: Boolean) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme

    // State Kompatibilitas Perangkat
    var compatInfo by remember { mutableStateOf<DeviceTweakCompatibility?>(null) }

    // Tab: 0 = Tekstur, 1 = Mode Ringan
    var selectedTab by remember { mutableIntStateOf(0) }

    // State Tekstur
    var activePreset by remember { mutableStateOf("Kotak Total") }
    var sliderIndex by remember { mutableFloatStateOf(3f) }
    var sharpPixel by remember { mutableStateOf(true) }
    var hardMipBoundary by remember { mutableStateOf(true) }
    var enableForTargetGame by remember { mutableStateOf(true) }

    // Target game: bisa satu game (FF ori / FF MAX / lainnya) atau FF ori + FF MAX sekaligus
    val targetOptions = remember(availableTargets, targetPackageName, targetGameName) {
        val base = availableTargets.toMutableList()
        if (base.none { it.packageName == targetPackageName }) {
            base.add(0, TextureTarget(targetPackageName, targetGameName))
        }
        // Game Free Fire ditaruh paling depan agar mudah dipilih
        base.sortedBy { if (it.packageName in TextureTweakManager.FREE_FIRE_PACKAGES) 0 else 1 }
    }
    val hasBothFreeFire = TextureTweakManager.FREE_FIRE_PACKAGES.all { ff ->
        targetOptions.any { it.packageName == ff }
    }
    var selectedPackages by remember { mutableStateOf(listOf(targetPackageName)) }
    val selectedGameLabel = if (selectedPackages.size > 1) {
        "Free Fire + Free Fire MAX"
    } else {
        targetOptions.firstOrNull { it.packageName == selectedPackages.first() }?.appName
            ?: targetGameName
    }

    // State Mode Ringan
    var selectedScale by remember { mutableStateOf(LightModeScale.HEMAT) }

    // Jalankan deteksi GPU/ANGLE saat layar dibuka & otomatis pindah tab jika Mali/Non-Adreno
    LaunchedEffect(Unit) {
        val result = TextureCompatibilityChecker.checkCompatibility(
            context = context,
            runShell = executeShellAndGetOutput
        )
        compatInfo = result
        if (!result.canUseTextureTweak && result.canUseLightMode) {
            selectedTab = 1 // Otomatis masuk ke Mode Ringan pada GPU Mali
        }
    }

    val canUseTexture = compatInfo?.canUseTextureTweak ?: true
    val canUseLight = compatInfo?.canUseLightMode ?: true
    val isCurrentTabAllowed = if (selectedTab == 0) canUseTexture else canUseLight

    val levels = TextureLevel.entries
    val currentLevel = levels[sliderIndex.roundToInt().coerceIn(0, levels.lastIndex)]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
    ) {
        // ── Header ──────────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(cs.surfaceContainerHigh)
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Kembali",
                    tint = cs.onSurface
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tekstur & Mode Ringan",
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface
                )
                Text(
                    text = selectedGameLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // ── Tab (selebar layar) ─────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(cs.surfaceContainerHigh)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TabChip(
                modifier = Modifier.weight(1f),
                selected = selectedTab == 0,
                label = if (canUseTexture) "Tekstur" else "Tekstur (Terkunci)",
                icon = if (canUseTexture) Icons.Rounded.GridView else Icons.Rounded.Lock,
                onClick = { selectedTab = 0 }
            )
            TabChip(
                modifier = Modifier.weight(1f),
                selected = selectedTab == 1,
                label = "Mode Ringan",
                icon = Icons.Rounded.Bolt,
                onClick = { selectedTab = 1 }
            )
        }

        // ── Konten (scroll) ─────────────────────────────────
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Banner Status GPU / Kompatibilitas
            compatInfo?.let { info ->
                if (info.status != SupportStatus.FULL_SUPPORT) {
                    val bannerColor = if (info.status == SupportStatus.LIGHT_MODE_ONLY) {
                        cs.secondary
                    } else {
                        cs.error
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = bannerColor.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = info.statusTitle,
                                color = bannerColor,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = info.statusMessage,
                                color = cs.onSurface.copy(alpha = 0.85f),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            if (selectedTab == 0) {
                // === TAB 1: PENGATURAN TEKSTUR (TERKUNCI OTOMATIS DI GPU MALI) ===
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (canUseTexture) 1f else 0.45f),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    InteractiveBeforeAfterPreview(
                        levelIndex = sliderIndex.roundToInt(),
                        sharpPixel = sharpPixel
                    )

                    // Preset cepat
                    PrimeCard(modifier = Modifier.fillMaxWidth(), accent = cs.primary) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SectionLabel("Preset cepat")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("Halus", "Retro", "Kotak Total", "Kustom").forEach { preset ->
                                    val isSelected = activePreset == preset
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                if (isSelected) cs.primary
                                                else cs.surfaceContainerHighest
                                            )
                                            .clickable(enabled = canUseTexture) {
                                                activePreset = preset
                                                when (preset) {
                                                    "Halus" -> { sliderIndex = 1f; sharpPixel = false; hardMipBoundary = false }
                                                    "Retro" -> { sliderIndex = 2f; sharpPixel = true; hardMipBoundary = false }
                                                    "Kotak Total" -> { sliderIndex = 3f; sharpPixel = true; hardMipBoundary = true }
                                                }
                                            }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = preset,
                                            color = if (isSelected) cs.onPrimary else cs.onSurface,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Detail tekstur + opsi
                    PrimeCard(modifier = Modifier.fillMaxWidth(), accent = cs.primary) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Detail Tekstur",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = cs.onSurface
                                )
                                Text(
                                    currentLevel.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = cs.primary
                                )
                            }

                            Slider(
                                value = sliderIndex,
                                onValueChange = {
                                    sliderIndex = it
                                    activePreset = "Kustom"
                                },
                                enabled = canUseTexture,
                                valueRange = 0f..4f,
                                steps = 3,
                                colors = SliderDefaults.colors(
                                    thumbColor = cs.primary,
                                    activeTrackColor = cs.primary,
                                    inactiveTrackColor = cs.surfaceContainerHighest
                                )
                            )

                            HorizontalDivider(
                                color = cs.outline.copy(alpha = 0.35f),
                                modifier = Modifier.padding(vertical = 6.dp)
                            )

                            TweakSwitchRow(
                                title = "Piksel Tajam",
                                desc = "Tepi tekstur kotak-kotak. Matikan untuk efek buram halus.",
                                checked = sharpPixel,
                                enabled = canUseTexture,
                                onCheckedChange = { sharpPixel = it; activePreset = "Kustom" }
                            )
                            TweakSwitchRow(
                                title = "Batas Jarak Tegas",
                                desc = "Perpindahan detail dekat-jauh jadi patah-patah.",
                                checked = hardMipBoundary,
                                enabled = canUseTexture,
                                onCheckedChange = { hardMipBoundary = it; activePreset = "Kustom" }
                            )
                        }
                    }
                }
            } else {
                // === TAB 2: MODE RINGAN (AKTIF OTOMATIS UNTUK GPU MALI & ADRENO) ===
                SectionLabel("Skala resolusi render")
                LightModeScale.entries.forEach { scaleOption ->
                    val selected = selectedScale == scaleOption
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = canUseLight) { selectedScale = scaleOption },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) cs.primary.copy(alpha = 0.10f) else cs.surfaceContainerHigh,
                        border = BorderStroke(
                            if (selected) 1.5.dp else 1.dp,
                            if (selected) cs.primary else cs.outline.copy(alpha = 0.5f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    scaleOption.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = cs.onSurface
                                )
                                Text(
                                    scaleOption.desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                            RadioButton(
                                selected = selected,
                                enabled = canUseLight,
                                onClick = { selectedScale = scaleOption },
                                colors = RadioButtonDefaults.colors(selectedColor = cs.primary)
                            )
                        }
                    }
                }
            }

            // ── Target game (satu kartu: pilih + aktifkan) ──
            PrimeCard(modifier = Modifier.fillMaxWidth(), accent = cs.secondary) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionLabel("Target game")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (hasBothFreeFire) {
                            val bothSelected =
                                selectedPackages.toSet() == TextureTweakManager.FREE_FIRE_PACKAGES.toSet()
                            TargetChip(
                                label = "FF + FF MAX",
                                selected = bothSelected,
                                onClick = { selectedPackages = TextureTweakManager.FREE_FIRE_PACKAGES }
                            )
                        }
                        targetOptions.forEach { option ->
                            TargetChip(
                                label = option.appName,
                                selected = selectedPackages.size == 1 &&
                                    selectedPackages.first() == option.packageName,
                                onClick = { selectedPackages = listOf(option.packageName) }
                            )
                        }
                    }

                    HorizontalDivider(color = cs.outline.copy(alpha = 0.35f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                selectedGameLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = cs.onSurface
                            )
                            Text(
                                "Aktifkan untuk $selectedGameLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = enableForTargetGame,
                            enabled = isCurrentTabAllowed,
                            onCheckedChange = { enableForTargetGame = it },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = cs.primary,
                                checkedThumbColor = cs.onPrimary
                            )
                        )
                    }
                }
            }

            // Info catatan
            Column(
                modifier = Modifier.padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    "• Diubah waktu lagi main? Tutup game lalu buka lagi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
                Text(
                    "• Paling kelihatan kalau grafis game di setelan paling rendah.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
        }

        // ── Bar aksi tetap di bawah (tidak ikut ter-scroll) ──
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = cs.surfaceContainerLow,
            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.6f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        sliderIndex = 0f
                        sharpPixel = false
                        hardMipBoundary = false
                        selectedScale = LightModeScale.NORMAL
                        activePreset = "Kustom"
                        val resetCmds = if (canUseTexture) {
                            TextureTweakManager.buildTextureCommands(selectedPackages, 0f, false, false, 1.0f)
                        } else {
                            TextureTweakManager.buildLightModeCommands(selectedPackages, 1.0f)
                        }
                        onExecuteShellCommands(resetCmds, false)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, cs.outline)
                ) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = cs.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reset ke Asli", color = cs.onSurface, fontSize = 13.sp, maxLines = 1)
                }

                Button(
                    onClick = {
                        val cmds = if (!canUseTexture || selectedTab == 1) {
                            // Khusus GPU Mali / Mode Ringan: hanya jalankan downscale resolusi game
                            val scale = if (enableForTargetGame) selectedScale.scaleFactor else 1.0f
                            TextureTweakManager.buildLightModeCommands(selectedPackages, scale)
                        } else {
                            val effectiveLevel = if (enableForTargetGame) currentLevel else TextureLevel.ASLI
                            TextureTweakManager.buildTextureCommands(
                                packageNames = selectedPackages,
                                lodBias = effectiveLevel.lodBias,
                                sharpPixel = enableForTargetGame && sharpPixel,
                                hardMipBoundary = enableForTargetGame && hardMipBoundary,
                                renderScale = if (enableForTargetGame) selectedScale.scaleFactor else 1.0f
                            )
                        }
                        onExecuteShellCommands(cmds, true)
                    },
                    enabled = isCurrentTabAllowed,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.primary,
                        contentColor = cs.onPrimary
                    )
                ) {
                    Text(
                        text = if (isCurrentTabAllowed) "Simpan" else "Gunakan Mode Ringan",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// Komponen kecil
// ─────────────────────────────────────────────────────────────
@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun TargetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) cs.primary else cs.surfaceContainerHighest,
        border = BorderStroke(1.dp, if (selected) cs.primary else cs.outline.copy(alpha = 0.5f))
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            color = if (selected) cs.onPrimary else cs.onSurface,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun TabChip(
    modifier: Modifier = Modifier,
    selected: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val contentColor = if (selected) cs.onPrimary else cs.onSurfaceVariant
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) cs.primary else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            color = contentColor,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TweakSwitchRow(
    title: String,
    desc: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = cs.primary,
                checkedThumbColor = cs.onPrimary
            )
        )
    }
}

@Composable
private fun InteractiveBeforeAfterPreview(
    levelIndex: Int,
    sharpPixel: Boolean
) {
    var splitRatio by remember { mutableFloatStateOf(0.5f) }
    var holdOriginal by remember { mutableStateOf(false) }
    val effectiveSplit = if (holdOriginal) 1f else splitRatio

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(155.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    splitRatio = (change.position.x / size.width).coerceIn(0.08f, 0.92f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val splitX = size.width * effectiveSplit

            val fineCell = 10f
            for (r in 0..(size.height / fineCell).toInt()) {
                for (c in 0..(splitX / fineCell).toInt()) {
                    val isBrick = r < (size.height * 0.45f) / fineCell
                    val color = if (isBrick) {
                        if ((r + c) % 2 == 0) Color(0xFF7A6855) else Color(0xFF635343)
                    } else {
                        if ((r + c) % 2 == 0) Color(0xFF4F6B3C) else Color(0xFF3E572E)
                    }
                    drawRect(color, Offset(c * fineCell, r * fineCell), Size(fineCell, fineCell))
                }
            }

            val blockSize = ((levelIndex + 1) * 9f).coerceAtLeast(10f)
            val startCol = (splitX / blockSize).toInt()
            for (r in 0..(size.height / blockSize).toInt()) {
                for (c in startCol..(size.width / blockSize).toInt()) {
                    val isBrick = r < (size.height * 0.45f) / blockSize
                    val color = if (isBrick) {
                        if ((r + c) % 2 == 0) Color(0xFF756556) else Color(0xFF5D4F42)
                    } else {
                        if ((r * 2 + c) % 2 == 0) Color(0xFF4A613B) else Color(0xFF394D2C)
                    }
                    drawRect(
                        color = color,
                        topLeft = Offset(c * blockSize, r * blockSize),
                        size = Size(blockSize, blockSize),
                        alpha = if (sharpPixel) 1f else 0.7f
                    )
                }
            }

            drawLine(Color.White, Offset(splitX, 0f), Offset(splitX, size.height), strokeWidth = 3f)
            drawCircle(Color.White, radius = 16.dp.toPx(), center = Offset(splitX, size.height / 2f))
        }

        Surface(
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
            shape = RoundedCornerShape(8.dp),
            color = Color.Black.copy(alpha = 0.55f)
        ) {
            Text("SEBELUM", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
        }

        Surface(
            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
            shape = RoundedCornerShape(8.dp),
            color = Color.Black.copy(alpha = 0.55f)
        ) {
            Text("SESUDAH", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
        }

        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            holdOriginal = true
                            tryAwaitRelease()
                            holdOriginal = false
                        }
                    )
                },
            shape = RoundedCornerShape(10.dp),
            color = Color.Black.copy(alpha = 0.65f)
        ) {
            Text(
                text = "Tahan: Sebelum",
                color = Color.White,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}
