package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tweak.DeviceTweakCompatibility
import com.example.tweak.LightModeScale
import com.example.tweak.SupportStatus
import com.example.tweak.TextureCompatibilityChecker
import com.example.tweak.TextureLevel
import com.example.tweak.TextureTweakManager
import kotlin.math.roundToInt

@Composable
fun TextureFeatureMenuCard(
    activeStatus: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF111822),
        border = BorderStroke(1.dp, Color(0xFF1E2B3C))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF7CC6FE).copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GridView,
                        contentDescription = "Tekstur Game",
                        tint = Color(0xFF7CC6FE)
                    )
                }
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Tekstur & Mode Ringan",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF7CC6FE).copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "PRIME+",
                                color = Color(0xFF7CC6FE),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Ubah tekstur game jadi kotak-kotak ringan (LOD Bias) • $activeStatus",
                        color = Color(0xFF8B9BB0),
                        fontSize = 12.sp
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Color(0xFF8B9BB0)
            )
        }
    }
}

@Composable
fun TextureTweakScreen(
    targetGameName: String,
    targetPackageName: String,
    onBack: () -> Unit,
    onExecuteShellCommands: (commands: List<String>, restartGame: Boolean) -> Unit,
    onRunSingleShellCommand: suspend (String) -> String = { "" }
) {
    val context = LocalContext.current
    var compatInfo by remember { mutableStateOf<DeviceTweakCompatibility?>(null) }

    LaunchedEffect(Unit) {
        compatInfo = TextureCompatibilityChecker.checkCompatibility(
            context = context,
            runShell = { cmd -> onRunSingleShellCommand(cmd) }
        )
    }

    // Tab: 0 = Tekstur, 1 = Mode Ringan
    var selectedTab by remember { mutableIntStateOf(0) }

    // State Tekstur
    var activePreset by remember { mutableStateOf("Kotak Total") }
    var sliderIndex by remember { mutableFloatStateOf(3f) } // Default: Kotak
    var sharpPixel by remember { mutableStateOf(true) }
    var hardMipBoundary by remember { mutableStateOf(true) }
    var enableForTargetGame by remember { mutableStateOf(true) }

    // State Mode Ringan
    var selectedScale by remember { mutableStateOf(LightModeScale.NORMAL) }

    val levels = TextureLevel.entries
    val currentLevel = levels[sliderIndex.roundToInt().coerceIn(0, levels.lastIndex)]

    val bgDark = Color(0xFF0A0F16)
    val cardDark = Color(0xFF111822)
    val accentBlue = Color(0xFF7CC6FE)
    val textMuted = Color(0xFF8B9BB0)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgDark)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Navigasi & Tab (Tekstur | Mode Ringan)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(cardDark)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = Color.White)
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(cardDark)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TabChip(
                    selected = selectedTab == 0,
                    label = "Tekstur",
                    icon = Icons.Rounded.GridView,
                    onClick = { selectedTab = 0 }
                )
                TabChip(
                    selected = selectedTab == 1,
                    label = "Mode Ringan",
                    icon = Icons.Rounded.Bolt,
                    onClick = { selectedTab = 1 }
                )
            }
        }

        // Tampilkan banner peringatan otomatis jika dukungan tidak penuh
        compatInfo?.let { info ->
            if (info.status != SupportStatus.FULL_SUPPORT) {
                val bannerColor = when (info.status) {
                    SupportStatus.PARTIAL_SUPPORT -> Color(0xFFFFB74D)
                    SupportStatus.LIGHT_MODE_ONLY -> Color(0xFF7CC6FE)
                    else -> Color(0xFFEF5350)
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = bannerColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = info.statusTitle,
                            color = bannerColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = info.statusMessage,
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        }

        if (selectedTab == 0) {
            // === TAB 1: PENGATURAN TEKSTUR ===
            InteractiveBeforeAfterPreview(
                levelIndex = sliderIndex.roundToInt(),
                sharpPixel = sharpPixel
            )

            Text("PRESET CEPAT", color = textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Halus", "Retro", "Kotak Total", "Kustom").forEach { preset ->
                    val isSelected = activePreset == preset
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) accentBlue else cardDark)
                            .clickable {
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
                            color = if (isSelected) Color.Black else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // Slider Detail Tekstur
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Detail Tekstur", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(currentLevel.label, color = accentBlue, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            Slider(
                value = sliderIndex,
                onValueChange = {
                    sliderIndex = it
                    activePreset = "Kustom"
                },
                valueRange = 0f..4f,
                steps = 3,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = accentBlue,
                    inactiveTrackColor = Color(0xFF1F2B3D)
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                levels.forEach { lvl ->
                    Text(
                        text = lvl.label,
                        color = if (currentLevel == lvl) accentBlue else textMuted,
                        fontSize = 11.sp,
                        fontWeight = if (currentLevel == lvl) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }

            // Dua Toggle Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TweakSwitchCard(
                    modifier = Modifier.weight(1f),
                    title = "Piksel Tajam",
                    desc = "Tepi tekstur kotak-kotak. Matikan untuk efek buram halus.",
                    checked = sharpPixel,
                    onCheckedChange = { sharpPixel = it; activePreset = "Kustom" }
                )
                TweakSwitchCard(
                    modifier = Modifier.weight(1f),
                    title = "Batas Jarak Tegas",
                    desc = "Perpindahan detail dekat-jauh jadi patah-patah.",
                    checked = hardMipBoundary,
                    onCheckedChange = { hardMipBoundary = it; activePreset = "Kustom" }
                )
            }
        } else {
            // === TAB 2: MODE RINGAN (DOWNSCALE RESOLUSI) ===
            Text("SKALA RESOLUSI RENDER", color = textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            LightModeScale.entries.forEach { scaleOption ->
                val selected = selectedScale == scaleOption
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedScale = scaleOption },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) accentBlue.copy(alpha = 0.16f) else cardDark,
                    border = BorderStroke(1.dp, if (selected) accentBlue else Color(0xFF1F2B3D))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(scaleOption.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(scaleOption.desc, color = textMuted, fontSize = 12.sp)
                        }
                        RadioButton(
                            selected = selected,
                            onClick = { selectedScale = scaleOption },
                            colors = RadioButtonDefaults.colors(selectedColor = accentBlue)
                        )
                    }
                }
            }
        }

        // Info Catatan
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "• Diubah waktu lagi main? Tutup game lalu buka lagi.",
                color = textMuted,
                fontSize = 11.sp
            )
            Text(
                "• Paling kelihatan kalau grafis game di setelan paling rendah.",
                color = textMuted,
                fontSize = 11.sp
            )
        }

        // Kartu Target Game
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = cardDark,
            border = BorderStroke(1.dp, Color(0xFF1F2B3D))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(targetGameName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Aktifkan untuk $targetGameName", color = textMuted, fontSize = 11.sp)
                }
                Switch(
                    checked = enableForTargetGame,
                    onCheckedChange = { enableForTargetGame = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = accentBlue)
                )
            }
        }

        // Tombol Reset ke Asli & Simpan
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    sliderIndex = 0f
                    sharpPixel = false
                    hardMipBoundary = false
                    selectedScale = LightModeScale.NORMAL
                    activePreset = "Kustom"
                    val resetCmds = TextureTweakManager.buildTextureCommands(
                        packageName = targetPackageName,
                        lodBias = 0f,
                        sharpPixel = false,
                        hardMipBoundary = false,
                        renderScale = 1.0f
                    )
                    onExecuteShellCommands(resetCmds, false)
                },
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFF28374D))
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Reset ke Asli", color = Color.White, fontSize = 13.sp)
            }

            Button(
                onClick = {
                    val effectiveLevel = if (enableForTargetGame) currentLevel else TextureLevel.ASLI
                    val cmds = TextureTweakManager.buildTextureCommands(
                        packageName = targetPackageName,
                        lodBias = effectiveLevel.lodBias,
                        sharpPixel = enableForTargetGame && sharpPixel,
                        hardMipBoundary = enableForTargetGame && hardMipBoundary,
                        renderScale = if (enableForTargetGame) selectedScale.scaleFactor else 1.0f
                    )
                    onExecuteShellCommands(cmds, true)
                },
                modifier = Modifier.weight(1.3f).height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accentBlue)
            ) {
                Text("Simpan", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun TabChip(
    selected: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0xFF7CC6FE) else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) Color.Black else Color(0xFF8B9BB0),
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            color = if (selected) Color.Black else Color(0xFF8B9BB0),
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
    }
}

@Composable
private fun TweakSwitchCard(
    modifier: Modifier = Modifier,
    title: String,
    desc: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF111822))
            .border(1.dp, Color(0xFF1F2B3D), RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF7CC6FE))
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(desc, color = Color(0xFF8B9BB0), fontSize = 11.sp, lineHeight = 14.sp)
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
            .border(1.dp, Color(0xFF233042), RoundedCornerShape(16.dp))
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    splitRatio = (change.position.x / size.width).coerceIn(0.08f, 0.92f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val splitX = size.width * effectiveSplit

            // Kiri: SEBELUM (Detail Bata & Rumput)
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

            // Kanan: SESUDAH (Kotak-kotak sesuai levelIndex)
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

            // Garis pemisah & handle tengah
            drawLine(Color.White, Offset(splitX, 0f), Offset(splitX, size.height), strokeWidth = 3f)
            drawCircle(Color.White, radius = 16.dp.toPx(), center = Offset(splitX, size.height / 2f))
        }

        // Badge SEBELUM & SESUDAH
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

        // Tombol Tahan: Sebelum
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
