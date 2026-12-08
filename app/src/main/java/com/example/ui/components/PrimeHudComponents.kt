package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily

object PrimeHudStyle {
    val BgObsidian = Color(0xFF070C10)
    val BgTeal = Color(0xFF0D2124)
    val SurfaceDark = Color(0xFF0E161C)
    val SurfaceElevated = Color(0xFF15232B)
    val BorderLine = Color(0xFF1F3842)
    val Mint = Color(0xFF2EE59D)
    val MintDark = Color(0xFF0A2E24)
    val Cyan = Color(0xFF38BDF8)
    val Red = Color(0xFFFF2E4D)
    val RedDark = Color(0xFF2B1118)
    val Amber = Color(0xFFF59E0B)
    val TextPrimary = Color(0xFFEBF4F6)
    val TextMuted = Color(0xFF88A0A8)
}

fun Modifier.primeHudPanel(
    accent: Color = PrimeHudStyle.Mint,
    cornerDp: Float = 11f,
    fill: Color = PrimeHudStyle.SurfaceDark.copy(alpha = 0.9f),
    line: Color = PrimeHudStyle.BorderLine,
    showCircuit: Boolean = false
): Modifier = this.drawBehind {
    val w = size.width
    val h = size.height
    val c = cornerDp.dp.toPx().coerceAtMost(minOf(w, h) * 0.36f)
    val bracket = (c * 1.65f).coerceAtMost(minOf(w, h) * 0.44f)

    val poly = Path().apply {
        moveTo(c, 0f)
        lineTo(w - c, 0f)
        lineTo(w, c)
        lineTo(w, h - c)
        lineTo(w - c, h)
        lineTo(c, h)
        lineTo(0f, h - c)
        lineTo(0f, c)
        close()
    }

    drawPath(poly, color = fill)

    if (showCircuit && w > 160.dp.toPx()) {
        val trace = accent.copy(alpha = 0.12f)
        val sw = 1.dp.toPx()
        val rx = w - 22.dp.toPx()
        drawLine(trace, Offset(rx - 64.dp.toPx(), h * 0.25f), Offset(rx - 20.dp.toPx(), h * 0.25f), sw)
        drawLine(trace, Offset(rx - 20.dp.toPx(), h * 0.25f), Offset(rx - 8.dp.toPx(), h * 0.44f), sw)
        drawLine(trace, Offset(rx - 8.dp.toPx(), h * 0.44f), Offset(rx + 8.dp.toPx(), h * 0.44f), sw)
        drawLine(trace, Offset(rx - 48.dp.toPx(), h * 0.75f), Offset(rx - 14.dp.toPx(), h * 0.75f), sw)
        drawLine(trace, Offset(rx - 14.dp.toPx(), h * 0.75f), Offset(rx - 4.dp.toPx(), h * 0.56f), sw)
        drawCircle(accent.copy(alpha = 0.25f), 2.dp.toPx(), Offset(rx - 64.dp.toPx(), h * 0.25f))
        drawCircle(accent.copy(alpha = 0.25f), 2.dp.toPx(), Offset(rx - 48.dp.toPx(), h * 0.75f))
    }

    drawPath(poly, color = line, style = Stroke(width = 1.dp.toPx()))

    val glowStroke = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Miter)
    val coreStroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Miter)

    val corners = listOf(
        Path().apply {
            moveTo(0f, bracket); lineTo(0f, c); lineTo(c, 0f); lineTo(bracket, 0f)
        },
        Path().apply {
            moveTo(w - bracket, 0f); lineTo(w - c, 0f); lineTo(w, c); lineTo(w, bracket)
        },
        Path().apply {
            moveTo(0f, h - bracket); lineTo(0f, h - c); lineTo(c, h); lineTo(bracket, h)
        },
        Path().apply {
            moveTo(w - bracket, h); lineTo(w - c, h); lineTo(w, h - c); lineTo(w, h - bracket)
        }
    )

    corners.forEach { cp ->
        drawPath(cp, color = accent.copy(alpha = 0.24f), style = glowStroke)
        drawPath(cp, color = accent.copy(alpha = 0.88f), style = coreStroke)
    }
}

@Composable
fun PrimeHudCard(
    modifier: Modifier = Modifier,
    accent: Color = PrimeHudStyle.Mint,
    cornerDp: Float = 12f,
    showCircuit: Boolean = true,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .primeHudPanel(accent = accent, cornerDp = cornerDp, showCircuit = showCircuit)
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
fun PrimeHudBadge(
    text: String,
    accent: Color = PrimeHudStyle.Mint,
    container: Color = PrimeHudStyle.MintDark,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(container, RoundedCornerShape(6.dp))
            .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = accent,
            fontFamily = MonoFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun PrimeHudActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isPrimaryRed: Boolean = false,
    icon: ImageVector? = null
) {
    val accent = if (isPrimaryRed) PrimeHudStyle.Red else PrimeHudStyle.Mint
    val bg = if (isPrimaryRed) PrimeHudStyle.RedDark else PrimeHudStyle.MintDark
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (enabled) bg else PrimeHudStyle.SurfaceElevated.copy(alpha = 0.5f))
            .border(
                1.dp,
                if (enabled) accent.copy(alpha = 0.8f) else PrimeHudStyle.BorderLine,
                shape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) accent else PrimeHudStyle.TextMuted,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            fontFamily = DisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = if (enabled) PrimeHudStyle.TextPrimary else PrimeHudStyle.TextMuted
        )
    }
}
