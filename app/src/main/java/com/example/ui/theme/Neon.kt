package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Cahaya neon di sekeliling komponen. Pakai HEMAT (1–2 elemen per layar,
 * mis. tombol PRIME & kartu yang aktif) supaya tetap bersih.
 *
 * Contoh:
 *   Box(Modifier.neonGlow(NeonRed, shape = CircleShape)) { ... }
 *
 * Catatan: jangan taruh di dalam parent yang memakai clip / clipToBounds,
 * karena glow digambar di luar batas komponen.
 */
fun Modifier.neonGlow(
    color: Color = NeonRed,
    radius: Dp = 14.dp,
    alpha: Float = 0.45f,
    shape: Shape = RoundedCornerShape(14.dp)
): Modifier = this.drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    drawIntoCanvas { canvas ->
        val paint = Paint()
        paint.asFrameworkPaint().apply {
            isAntiAlias = true
            this.color = color.copy(alpha = 0f).toArgb()
            setShadowLayer(radius.toPx(), 0f, 0f, color.copy(alpha = alpha).toArgb())
        }
        canvas.drawOutline(outline, paint)
    }
}
