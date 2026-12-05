package com.example.ffsensi.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ffsensi.model.SensitivityRecommendation
import com.example.ui.theme.MonoFontFamily
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.random.Random

@Composable
fun SensiCalibratorDialog(
    onDismiss: () -> Unit,
    onSaveRecommendation: (SensitivityRecommendation) -> Unit
) {
    val context = LocalContext.current
    var currentStep by remember { mutableIntStateOf(0) } // 0: intro, 1..5: testing, 6: results
    val totalSteps = 5

    var targetXRatio by remember { mutableFloatStateOf(0.5f) }
    var targetYRatio by remember { mutableFloatStateOf(0.5f) }
    var targetSpawnTimeMs by remember { mutableLongStateOf(0L) }

    val tapLatencies = remember { mutableStateListOf<Float>() }
    val tapPrecisionOffsets = remember { mutableStateListOf<Float>() }

    var finalResult by remember { mutableStateOf<SensitivityRecommendation?>(null) }

    fun spawnNextTarget() {
        if (currentStep >= totalSteps) {
            // Compute average latency & precision score
            val avgLatency = if (tapLatencies.isNotEmpty()) tapLatencies.average().toFloat() else 35f
            val avgOffsetPx = if (tapPrecisionOffsets.isNotEmpty()) tapPrecisionOffsets.average().toFloat() else 15f

            val precisionScore = (100f - (avgOffsetPx * 0.8f)).coerceIn(75f, 99f)

            // Calculate FF sensitivity recommendations based on measured touch reaction
            val general = (100 - (avgLatency * 0.15f)).roundToInt().coerceIn(90, 100)
            val redDot = (general - 4).coerceIn(85, 98)
            val scope2x = (general - 8).coerceIn(80, 95)
            val scope4x = (general - 14).coerceIn(75, 90)
            val awm = (general - 34).coerceIn(45, 70)
            val freeLook = (general - 18).coerceIn(65, 85)
            val dpi = if (avgLatency < 30) 440 else if (avgLatency < 45) 420 else 400

            val rec = SensitivityRecommendation(
                generalSensi = general,
                redDotSensi = redDot,
                scope2xSensi = scope2x,
                scope4xSensi = scope4x,
                awmSensi = awm,
                freeLookSensi = freeLook,
                dpiRecommendation = dpi,
                measuredTouchLatencyMs = avgLatency,
                touchPrecisionPercent = precisionScore
            )
            finalResult = rec
            currentStep = 6
        } else {
            // Pick next random position (away from edges)
            targetXRatio = Random.nextFloat() * 0.7f + 0.15f
            targetYRatio = Random.nextFloat() * 0.6f + 0.20f
            targetSpawnTimeMs = System.currentTimeMillis()
            currentStep += 1
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.85f)
                .clip(RoundedCornerShape(24.dp)),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.TouchApp,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Sensi Calibrator FF",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Uji respon sentuh & ukur sensitivitas ideal",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (currentStep in 1..5) {
                        Text(
                            text = "$currentStep / $totalSteps",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            fontFamily = MonoFontFamily
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                when (currentStep) {
                    0 -> {
                        // Intro instructions
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SportsEsports,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(64.dp)
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = "Uji Latensi Sentuh & Bidikan",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Ketuk target bundar merah secepat dan seakurat mungkin saat muncul di layar. Sistem akan mengukur latensi sentuh (ms) & presisi untuk menghasilkan rekomendasi sensitivitas Free Fire yang paling pas.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            OutlinedButton(onClick = onDismiss) {
                                Text("Batal")
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = {
                                tapLatencies.clear()
                                tapPrecisionOffsets.clear()
                                currentStep = 0
                                spawnNextTarget()
                            }) {
                                Text("Mulai Kalibrasi")
                            }
                        }
                    }

                    in 1..5 -> {
                        // Interactive Target Area
                        Column(modifier = Modifier.weight(1f)) {
                            LinearProgressIndicator(
                                progress = { currentStep.toFloat() / totalSteps.toFloat() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.primaryContainer
                            )

                            Spacer(Modifier.height(12.dp))

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                        RoundedCornerShape(16.dp)
                                    )
                                    .pointerInput(currentStep) {
                                        detectTapGestures { tapOffset ->
                                            val now = System.currentTimeMillis()
                                            val latency = (now - targetSpawnTimeMs).coerceAtLeast(10L).toFloat()

                                            val targetPxX = size.width * targetXRatio
                                            val targetPxY = size.height * targetYRatio
                                            val dist = hypot(
                                                (tapOffset.x - targetPxX).toDouble(),
                                                (tapOffset.y - targetPxY).toDouble()
                                            ).toFloat()

                                            tapLatencies.add(latency)
                                            tapPrecisionOffsets.add(dist)
                                            spawnNextTarget()
                                        }
                                    }
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val targetCenter = Offset(
                                        x = size.width * targetXRatio,
                                        y = size.height * targetYRatio
                                    )

                                    // Draw Outer Pulsing Ring
                                    drawCircle(
                                        color = Color(0xFFFF5252).copy(alpha = 0.35f),
                                        radius = 42.dp.toPx(),
                                        center = targetCenter
                                    )
                                    drawCircle(
                                        color = Color(0xFFFF5252),
                                        radius = 32.dp.toPx(),
                                        center = targetCenter,
                                        style = Stroke(width = 3.dp.toPx())
                                    )
                                    // Center Dot
                                    drawCircle(
                                        color = Color(0xFFFF1744),
                                        radius = 12.dp.toPx(),
                                        center = targetCenter
                                    )
                                }

                                Text(
                                    text = "Ketuk Target Merah!",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 16.dp)
                                )
                            }
                        }
                    }

                    6 -> {
                        // Results & Sensitivity Recommendation
                        finalResult?.let { rec ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        horizontalArrangement = Arrangement.SpaceAround,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = "${rec.measuredTouchLatencyMs.roundToInt()} ms",
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontFamily = MonoFontFamily
                                            )
                                            Text(
                                                text = "Latensi Sentuh",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        VerticalDivider(
                                            modifier = Modifier
                                                .height(30.dp)
                                                .width(1.dp)
                                        )

                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = "${rec.touchPrecisionPercent.roundToInt()}%",
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontFamily = MonoFontFamily
                                            )
                                            Text(
                                                text = "Presisi Sentuh",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        VerticalDivider(
                                            modifier = Modifier
                                                .height(30.dp)
                                                .width(1.dp)
                                        )

                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = "${rec.dpiRecommendation} DPI",
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontFamily = MonoFontFamily
                                            )
                                            Text(
                                                text = "Rekomendasi DPI",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                Spacer(Modifier.height(14.dp))

                                Text(
                                    text = "Rekomendasi Sensitivitas In-Game Free Fire:",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )

                                Spacer(Modifier.height(8.dp))

                                SensiSliderRow("Lihat Sekitar (General)", rec.generalSensi)
                                SensiSliderRow("Red Dot Sight", rec.redDotSensi)
                                SensiSliderRow("2x Scope", rec.scope2xSensi)
                                SensiSliderRow("4x Scope", rec.scope4xSensi)
                                SensiSliderRow("AWM Scope", rec.awmSensi)
                                SensiSliderRow("Lihat Bebas (Free Look)", rec.freeLookSensi)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = {
                                    tapLatencies.clear()
                                    tapPrecisionOffsets.clear()
                                    currentStep = 0
                                }) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = "Ulangi Kalibrasi"
                                    )
                                }

                                Row {
                                    OutlinedButton(onClick = {
                                        val summaryText = """
                                            === Rekomendasi Sensi Free Fire ===
                                            • Lihat Sekitar: ${rec.generalSensi}
                                            • Red Dot: ${rec.redDotSensi}
                                            • 2x Scope: ${rec.scope2xSensi}
                                            • 4x Scope: ${rec.scope4xSensi}
                                            • AWM Scope: ${rec.awmSensi}
                                            • Lihat Bebas: ${rec.freeLookSensi}
                                            • DPI Rekomendasi: ${rec.dpiRecommendation} DPI
                                        """.trimIndent()
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("FF Sensi", summaryText))
                                        Toast.makeText(context, "Nilai sensitivitas berhasil disalin!", Toast.LENGTH_SHORT).show()
                                    }) {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Salin Nilai")
                                    }

                                    Spacer(Modifier.width(8.dp))

                                    Button(onClick = {
                                        onSaveRecommendation(rec)
                                        onDismiss()
                                    }) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Simpan Profil")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SensiSliderRow(label: String, value: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(120.dp)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(value / 100f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = "$value",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                fontFamily = MonoFontFamily,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(28.dp)
            )
        }
    }
}
