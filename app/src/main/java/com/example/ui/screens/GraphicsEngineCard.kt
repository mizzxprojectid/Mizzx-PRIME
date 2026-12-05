package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.GameGraphicsSettings
import com.example.data.GamePerformanceProfile
import com.example.data.GraphicsPreset
import com.example.data.GraphicsQuality
import com.example.gamespace.InstalledGameApp

private val graphicsQualityOptions = GraphicsQuality.entries.filter { it != GraphicsQuality.OFF }

@Composable
fun GraphicsEngineCard(
    games: List<InstalledGameApp>,
    savedProfiles: Map<String, GameGraphicsSettings>,
    isBridgeReady: Boolean,
    onSaveProfile: (String, GameGraphicsSettings) -> Unit,
    onApplyPerformanceProfile: (String, GamePerformanceProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedPackage by rememberSaveable { mutableStateOf("") }
    val selectedGame = games.firstOrNull { it.packageName == selectedPackage } ?: games.firstOrNull()

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth().testTag("graphics_engine_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "GRAPHICS ENGINE",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Preset dan pengaturan tersimpan otomatis untuk game yang dipilih.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (selectedGame == null) {
                Text(
                    text = "Tambahkan game ke Game Space untuk membuat profil grafis per game.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val settings = savedProfiles[selectedGame.packageName] ?: GameGraphicsSettings()

                Text(
                    text = "Game Profile",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 4.dp)
                ) {
                    items(games, key = { it.packageName }) { game ->
                        FilterChip(
                            selected = game.packageName == selectedGame.packageName,
                            onClick = { selectedPackage = game.packageName },
                            label = {
                                Text(
                                    text = game.appName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag("graphics_game_${game.packageName}")
                        )
                    }
                }

                Text(
                    text = "Graphics Preset",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(GraphicsPreset.entries, key = { it.name }) { preset ->
                        FilterChip(
                            selected = !settings.isCustom && settings.graphicsPreset == preset,
                            onClick = {
                                onSaveProfile(
                                    selectedGame.packageName,
                                    settingsForPreset(settings, preset)
                                )
                            },
                            label = { Text(preset.label) },
                            modifier = Modifier.testTag("graphics_preset_${preset.name.lowercase()}")
                        )
                    }
                }
                if (settings.isCustom) {
                    Text(
                        text = "Kustom",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                HorizontalDivider()

                Text(
                    text = "Visual Enhancement",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                GraphicsQualityRow("Texture Quality", settings.textureQuality, graphicsQualityOptions) { value ->
                    onSaveProfile(selectedGame.packageName, settings.copy(textureQuality = value, isCustom = true))
                }
                GraphicsQualityRow("Render Resolution", settings.renderResolution, graphicsQualityOptions) { value ->
                    onSaveProfile(selectedGame.packageName, settings.copy(renderResolution = value, isCustom = true))
                }
                GraphicsQualityRow("Anti-Aliasing", settings.antiAliasing) { value ->
                    onSaveProfile(selectedGame.packageName, settings.copy(antiAliasing = value, isCustom = true))
                }
                GraphicsQualityRow("Shadow Quality", settings.shadowQuality) { value ->
                    onSaveProfile(selectedGame.packageName, settings.copy(shadowQuality = value, isCustom = true))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Color Enhancement", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = if (settings.colorEnhancement) "Aktif" else "Nonaktif",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.colorEnhancement,
                        onCheckedChange = { enabled ->
                            onSaveProfile(
                                selectedGame.packageName,
                                settings.copy(colorEnhancement = enabled, isCustom = true)
                            )
                        },
                        modifier = Modifier.testTag("graphics_color_enhancement")
                    )
                }

                HorizontalDivider()

                Text(
                    text = "Performance Profile",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(GamePerformanceProfile.entries, key = { it.name }) { profile ->
                        FilterChip(
                            selected = settings.performanceProfile == profile,
                            onClick = {
                                onSaveProfile(
                                    selectedGame.packageName,
                                    settings.copy(performanceProfile = profile)
                                )
                            },
                            label = { Text(profile.label) },
                            modifier = Modifier.testTag("graphics_performance_${profile.name.lowercase()}")
                        )
                    }
                }
                FilledTonalButton(
                    onClick = {
                        onApplyPerformanceProfile(
                            selectedGame.packageName,
                            settings.performanceProfile
                        )
                    },
                    enabled = isBridgeReady,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("apply_game_performance_profile")
                ) {
                    Text("Terapkan Profil Performa")
                }
                Text(
                    text = if (isBridgeReady) {
                        "FPS, RAM, dan suhu dipantau di panel Game Space. Beban GPU ditampilkan jika driver perangkat menyediakan datanya."
                    } else {
                        "Aktifkan Shizuku atau ADB untuk menerapkan profil performa. Monitor GPU bergantung dukungan driver."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "Opsi grafis disimpan per game. Launcher Android tidak dapat memaksa semua pengaturan visual; dukungan bergantung pada game dan integrasinya.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GraphicsQualityRow(
    label: String,
    quality: GraphicsQuality,
    options: List<GraphicsQuality> = GraphicsQuality.entries,
    onSelect: (GraphicsQuality) -> Unit
) {
    var expanded by rememberSaveable(label) { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Box {
            OutlinedButton(onClick = { expanded = true }) {
                Text(quality.label)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        }
                    )
                }
            }
        }
    }
}

private fun settingsForPreset(
    current: GameGraphicsSettings,
    preset: GraphicsPreset
): GameGraphicsSettings {
    val values = when (preset) {
        GraphicsPreset.SMOOTH -> PresetValues(
            texture = GraphicsQuality.LOW,
            resolution = GraphicsQuality.LOW,
            antiAliasing = GraphicsQuality.OFF,
            shadows = GraphicsQuality.OFF,
            colorEnhancement = false
        )
        GraphicsPreset.BALANCED -> PresetValues(
            texture = GraphicsQuality.MEDIUM,
            resolution = GraphicsQuality.MEDIUM,
            antiAliasing = GraphicsQuality.LOW,
            shadows = GraphicsQuality.LOW,
            colorEnhancement = false
        )
        GraphicsPreset.HD -> PresetValues(
            texture = GraphicsQuality.HIGH,
            resolution = GraphicsQuality.HIGH,
            antiAliasing = GraphicsQuality.MEDIUM,
            shadows = GraphicsQuality.MEDIUM,
            colorEnhancement = false
        )
        GraphicsPreset.ULTRA_HD -> PresetValues(
            texture = GraphicsQuality.ULTRA,
            resolution = GraphicsQuality.HIGH,
            antiAliasing = GraphicsQuality.HIGH,
            shadows = GraphicsQuality.HIGH,
            colorEnhancement = true
        )
        GraphicsPreset.EXTREME -> PresetValues(
            texture = GraphicsQuality.ULTRA,
            resolution = GraphicsQuality.ULTRA,
            antiAliasing = GraphicsQuality.ULTRA,
            shadows = GraphicsQuality.ULTRA,
            colorEnhancement = true
        )
    }

    return current.copy(
        graphicsPreset = preset,
        isCustom = false,
        textureQuality = values.texture,
        renderResolution = values.resolution,
        antiAliasing = values.antiAliasing,
        shadowQuality = values.shadows,
        colorEnhancement = values.colorEnhancement
    )
}

private data class PresetValues(
    val texture: GraphicsQuality,
    val resolution: GraphicsQuality,
    val antiAliasing: GraphicsQuality,
    val shadows: GraphicsQuality,
    val colorEnhancement: Boolean
)
