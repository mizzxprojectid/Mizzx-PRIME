package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val CyberBgDarkBase = Color(0xFF0A0F14)
val CyberBgTealGlow = Color(0xFF0D2824)
val CyberNeonEmerald = Color(0xFF18E28C)
val CyberNeonCyan = Color(0xFF2EC4B6)
val CyberNeonCrimson = Color(0xFFFF2A5F)
val CyberCrimsonDeep = Color(0xFF330A16)

/**
 * Latar belakang atmosferik Cyber-Tech (radial teal glow di sudut kiri atas di atas Obsidian).
 */
fun Modifier.cyberBackdrop(darkTheme: Boolean): Modifier {
    if (!darkTheme) return this
    return this.background(
        brush = Brush.radialGradient(
            colors = listOf(CyberBgTealGlow, CyberBgDarkBase),
            center = Offset(180f, 140f),
            radius = 850f
        )
    )
}

/**
 * Bingkai kartu futuristik HUD dengan grid circuit tipis, bracket sudut Cyan,
 * dan garis arsir diagonal sci-fi di kanan atas & kiri bawah.
 */
fun Modifier.cyberHudCard(
    darkTheme: Boolean,
    cornerRadius: Dp = 20.dp
): Modifier {
    if (!darkTheme) return this
    val shape = RoundedCornerShape(cornerRadius)
    return this
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF162229),
                    Color(0xFF121A21).copy(alpha = 0.90f),
                    Color(0xFF0F161C)
                )
            )
        )
        .drawBehind {
            val w = size.width
            val h = size.height
            val corner = cornerRadius.toPx()

            // Grid circuit tipis
            val step = 24.dp.toPx()
            val gridColor = CyberNeonCyan.copy(alpha = 0.045f)
            var x = step
            while (x < w) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                x += step
            }
            var y = step
            while (y < h) {
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                y += step
            }

            // Frame luar tipis
            drawRoundRect(
                color = Color.White.copy(alpha = 0.14f),
                size = size,
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(width = 1.dp.toPx())
            )

            // Bracket sudut Cyan
            val bracketLen = 40.dp.toPx()
            val strokeBracket = 2.dp.toPx()

            // Kiri atas
            drawLine(
                color = CyberNeonCyan.copy(alpha = 0.75f),
                start = Offset(2f, corner),
                end = Offset(2f, corner + bracketLen),
                strokeWidth = strokeBracket
            )
            drawLine(
                color = CyberNeonCyan.copy(alpha = 0.75f),
                start = Offset(corner, 2f),
                end = Offset(corner + bracketLen, 2f),
                strokeWidth = strokeBracket
            )

            // Kanan atas
            drawLine(
                color = CyberNeonCyan.copy(alpha = 0.55f),
                start = Offset(w - corner - bracketLen, 2f),
                end = Offset(w - corner, 2f),
                strokeWidth = strokeBracket
            )
            drawLine(
                color = CyberNeonCyan.copy(alpha = 0.55f),
                start = Offset(w - 2f, corner),
                end = Offset(w - 2f, corner + bracketLen),
                strokeWidth = strokeBracket
            )

            // Kiri bawah
            drawLine(
                color = CyberNeonCyan.copy(alpha = 0.75f),
                start = Offset(2f, h - corner - bracketLen),
                end = Offset(2f, h - corner),
                strokeWidth = strokeBracket
            )
            drawLine(
                color = CyberNeonCyan.copy(alpha = 0.75f),
                start = Offset(corner, h - 2f),
                end = Offset(corner + bracketLen, h - 2f),
                strokeWidth = strokeBracket
            )

            // Garis arsir diagonal sci-fi di kanan atas & kiri bawah
            val hatchCount = 7
            val hatchSpacing = 7.dp.toPx()
            for (i in 0 until hatchCount) {
                val offset = i * hatchSpacing
                // Kanan atas
                drawLine(
                    color = Color.White.copy(alpha = 0.18f),
                    start = Offset(w - 95.dp.toPx() + offset, 4.dp.toPx()),
                    end = Offset(w - 88.dp.toPx() + offset, 11.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx()
                )
                // Kiri bawah
                drawLine(
                    color = Color.White.copy(alpha = 0.18f),
                    start = Offset(48.dp.toPx() + offset, h - 11.dp.toPx()),
                    end = Offset(55.dp.toPx() + offset, h - 4.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx()
                )
            }
        }
}

/**
 * Efek halo neon melingkar di belakang ikon utama.
 */
fun Modifier.neonCircleHalo(
    glowColor: Color = CyberNeonEmerald,
    ringWidth: Dp = 1.5.dp
): Modifier {
    return this
        .drawBehind {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glowColor.copy(alpha = 0.45f),
                        Color.Transparent
                    ),
                    radius = size.minDimension * 0.72f
                ),
                radius = size.minDimension * 0.72f
            )
        }
        .border(
            width = ringWidth,
            color = glowColor.copy(alpha = 0.85f),
            shape = CircleShape
        )
}
