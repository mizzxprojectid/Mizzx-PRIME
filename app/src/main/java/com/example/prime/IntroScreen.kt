package com.example.prime

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

// Semua waktu dalam milidetik, disesuaikan dengan suara "intro" di SoundFx (benturan di 900 ms).
private const val TOTAL_MS = 4550f
private const val IMPACT_MS = 900f

private fun ramp(t: Float, start: Float, dur: Float, e: Easing = LinearEasing): Float =
    e.transform(((t - start) / dur).coerceIn(0f, 1f))

/**
 * Intro ±4,5 dtk. Satu timeline (clock) mengatur semuanya supaya sinkron dan mulus:
 *  0-900   : hexagon digambar dari puncak ke kiri & kanan sekaligus, makin cepat (suara naik),
 *            lalu BERTEMU di titik bawah = benturan.
 *  900     : flash cahaya + logo "menghentak" + gelombang kejut hexagon, huruf M digambar.
 *  1450    : teks MIZZX PRIME naik & muncul.
 *  1900+   : cahaya logo bernapas pelan, kilau di 3000 (sesuai arpeggio suara).
 * Ketuk layar untuk melewati.
 */
@Composable
fun IntroScreen(onDone: () -> Unit) {
    // Jam manual (ms). Sengaja TIDAK memakai Animatable/tween: itu ikut "Skala animasi" sistem,
    // dan kalau skala = 0 (Hapus animasi / opsi pengembang) intro langsung loncat ke akhir lalu hilang.
    val clock = remember { mutableFloatStateOf(0f) }

    val currentOnDone by rememberUpdatedState(onDone)
    var finished by remember { mutableStateOf(false) }
    val finish: () -> Unit = {
        if (!finished) {
            finished = true
            currentOnDone()
        }
    }

    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            val ms = (withFrameNanos { it } - start) / 1_000_000f
            clock.floatValue = ms.coerceAtMost(TOTAL_MS)
            if (ms >= TOTAL_MS) break
        }
        finish()
    }

    Box(
        Modifier.fillMaxSize()
            .background(Brush.radialGradient(listOf(Color(0xFF2C0B12), Color(0xFF030102))))
            .pointerInput(Unit) { detectTapGestures { finish() } },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.graphicsLayer {
                // fade out halus di akhir
                alpha = 1f - ramp(clock.floatValue, TOTAL_MS - 250f, 250f)
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LogoCanvas(clock)
            Spacer(Modifier.height(6.dp))
            Text(
                "MIZZX PRIME",
                modifier = Modifier.graphicsLayer {
                    val a = ramp(clock.floatValue, 1450f, 500f, FastOutSlowInEasing)
                    alpha = a
                    translationY = (1f - a) * 16.dp.toPx()
                },
                style = TextStyle(
                    brush = Brush.linearGradient(listOf(Color.White, Color(0xFFFF6A4D))),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic,
                    letterSpacing = 5.sp,
                )
            )
        }
    }
}

@Composable
private fun LogoCanvas(clock: MutableFloatState) {
    Box(
        Modifier.size(180.dp)
            .graphicsLayer {
                val t = clock.floatValue
                val charge = ramp(t, 0f, IMPACT_MS, FastOutLinearInEasing)
                val p = t - IMPACT_MS
                val punch = when {
                    p < 0f -> 0f
                    p < 60f -> p / 60f
                    else -> exp(-(p - 60f) / 150f)
                }
                val s = .96f + .04f * charge + .08f * punch
                scaleX = s
                scaleY = s
            }
            .drawWithCache {
                val shape = LogoShape(Offset(size.width / 2f, size.height / 2f), size.minDimension / 2f * .92f)
                onDrawBehind {
                    val t = clock.floatValue
                    val outer = ramp(t, 0f, IMPACT_MS, FastOutLinearInEasing)
                    val inner = ramp(t, 200f, 700f, FastOutLinearInEasing)
                    val m = ramp(t, IMPACT_MS, 500f, FastOutSlowInEasing)
                    shape.update(outer, inner, m)

                    // cahaya: mengisi saat charge -> flash saat benturan -> turun -> bernapas -> kilau
                    val decay = 1f - .65f * ramp(t, IMPACT_MS + 110f, 900f, FastOutSlowInEasing)
                    var glow = if (t < IMPACT_MS) outer * .25f
                    else .25f + (decay - .25f) * ramp(t, IMPACT_MS, 60f)   // flash cepat saat benturan
                    if (t > 1900f) glow += .08f * sin((t - 1900f) / 450f)
                    glow += .45f * sin(PI.toFloat() * ramp(t, 3000f, 500f))

                    drawLogoFast(shape, fill = m, glow = glow.coerceIn(0f, 1f))
                    drawShockwave(shape, ramp(t, IMPACT_MS, 650f, FastOutSlowInEasing))
                }
            }
    )
}
