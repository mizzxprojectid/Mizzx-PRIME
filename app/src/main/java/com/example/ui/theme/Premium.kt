package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// ─────────────────────────────────────────────────────────────
// Lapisan "premium": kedalaman halus, garis tepi tipis bergradien,
// dan emas champagne untuk status berbayar. Prinsip: sedikit tapi mewah.
// ─────────────────────────────────────────────────────────────

val PrimeGold = Color(0xFFE8C77A)
val PrimeGoldDeep = Color(0xFFB8924A)
val PrimeOnGold = Color(0xFF2A1C00)

val PrimeRedLight = Color(0xFFFF5A72)
val PrimeRedDeep = Color(0xFFE0203F)
val PrimeRedDark = Color(0xFF8A1428)

val PrimeRedGradient = Brush.linearGradient(listOf(PrimeRedLight, PrimeRedDeep))
val PrimeGoldGradient = Brush.linearGradient(listOf(PrimeGold, PrimeGoldDeep))

/**
 * Permukaan "kaca gelap": gradasi atas→bawah, kilau aksen lembut di pojok
 * kiri-atas, dan garis tepi 1dp yang memudar ke bawah.
 */
fun Modifier.primeSurface(
    shape: Shape,
    top: Color,
    bottom: Color,
    edge: Color,
    accent: Color = Color.Transparent
): Modifier = this
    .clip(shape)
    .background(Brush.verticalGradient(listOf(top, bottom)))
    .drawBehind {
        if (accent != Color.Transparent) {
            drawRect(
                Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset.Zero,
                    radius = size.maxDimension * 0.85f
                )
            )
        }
    }
    .border(
        width = 1.dp,
        brush = Brush.verticalGradient(
            listOf(edge.copy(alpha = 0.14f), edge.copy(alpha = 0.04f))
        ),
        shape = shape
    )

/** Pengganti `Card` — ikut warna tema (aman untuk tema gelap maupun terang). */
@Composable
fun PrimeCard(
    modifier: Modifier = Modifier,
    accent: Color = NeonRed,
    shape: Shape = MaterialTheme.shapes.large,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .primeSurface(
                shape = shape,
                top = cs.surfaceContainerHigh,
                bottom = cs.surface,
                edge = cs.onSurface,
                accent = accent
            )
            // clickable dipasang SETELAH clip agar ripple mengikuti sudut kartu
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        content = content
    )
}

/** Lencana emas untuk paket berbayar, mis. PRO / VIP. */
@Composable
fun PrimeBadge(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(PrimeGoldGradient)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text.uppercase(),
            color = PrimeOnGold,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelSmall
        )
    }
}
