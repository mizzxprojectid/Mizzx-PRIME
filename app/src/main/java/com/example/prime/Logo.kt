package com.example.prime

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val Red = Color(0xFFFF3D5A)
val Orange = Color(0xFFFF9A3D)

/** Hexagon (ujung atas runcing), r = jari-jari. */
fun hexPath(c: Offset, r: Float): Path = Path().apply {
    for (i in 0 until 6) {
        val a = (-90.0 + 60.0 * i) * PI / 180.0
        val x = c.x + r * cos(a).toFloat()
        val y = c.y + r * sin(a).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** Huruf M bersudut, skala mengikuti jari-jari hexagon. */
fun mPath(c: Offset, r: Float): Path {
    val u = r / 9f
    return Path().apply {
        moveTo(c.x - 4f * u, c.y + 3.6f * u)
        lineTo(c.x - 4f * u, c.y - 3.6f * u)
        lineTo(c.x, c.y + 0.8f * u)
        lineTo(c.x + 4f * u, c.y - 3.6f * u)
        lineTo(c.x + 4f * u, c.y + 3.6f * u)
    }
}

/** Ambil sebagian path (0..1) supaya bisa dianimasikan seperti "digambar". */
fun Path.part(p: Float): Path {
    val pm = PathMeasure()
    pm.setPath(this, false)
    val out = Path()
    pm.getSegment(0f, pm.length * p.coerceIn(0f, 1f), out, true)
    return out
}

/**
 * Gambar logo hexagon + M.
 * outer/inner/m = progres gambar 0..1, fill = isi, glow = kekuatan cahaya.
 * tint != null dipakai untuk efek glitch (satu warna).
 */
fun DrawScope.drawLogo(
    c: Offset, r: Float,
    outer: Float = 1f, inner: Float = 1f, m: Float = 1f,
    fill: Float = 1f, glow: Float = 0f,
    tint: Color? = null, alpha: Float = 1f,
) {
    val hex = hexPath(c, r)
    val mp = mPath(c, r)
    val brOuter: Brush = if (tint != null) SolidColor(tint) else Brush.linearGradient(
        listOf(Orange, Red), Offset(c.x - r * .9f, c.y - r), Offset(c.x + r * .9f, c.y + r)
    )
    val brM: Brush = if (tint != null) SolidColor(tint) else Brush.verticalGradient(
        listOf(Color(0xFFFFF2EC), Color(0xFFFF6A4D), Color(0xFFFF2E4D)), c.y - r * .45f, c.y + r * .45f
    )
    if (tint == null && fill > 0f) drawPath(hex, Red.copy(alpha = .13f * fill * alpha))
    if (tint == null && glow > 0f) {
        drawPath(hex.part(outer), Red.copy(alpha = glow * .12f), style = Stroke(r * .38f))
        drawPath(hex.part(outer), Red.copy(alpha = glow * .25f), style = Stroke(r * .22f))
        drawPath(mp.part(m), Red.copy(alpha = glow * .12f), style = Stroke(r * .45f))
        drawPath(mp.part(m), Red.copy(alpha = glow * .25f), style = Stroke(r * .3f))
    }
    drawPath(hex.part(outer), brOuter, alpha = alpha, style = Stroke(r * .1f, join = StrokeJoin.Miter))
    drawPath(
        hexPath(c, r * .82f).part(inner), Color(0xFFFF785A).copy(alpha = .55f * alpha),
        style = Stroke(r * .028f)
    )
    drawPath(
        mp.part(m), brM, alpha = alpha,
        style = Stroke(r * .21f, cap = StrokeCap.Butt, join = StrokeJoin.Miter)
    )
}


/**
 * Geometri logo yang dihitung SEKALI (path, PathMeasure, brush) lalu dipakai ulang tiap frame.
 * Cara lama membuat Path/PathMeasure/Brush baru di setiap frame -> banyak alokasi -> animasi patah-patah.
 */
class LogoShape(val c: Offset, val r: Float) {
    val hex: Path = hexPath(c, r)
    private val hexInner: Path = hexPath(c, r * .82f)
    private val mShape: Path = mPath(c, r)

    private val hexPm = PathMeasure().apply { setPath(hex, false) }
    private val innerPm = PathMeasure().apply { setPath(hexInner, false) }
    private val mPm = PathMeasure().apply { setPath(mShape, false) }
    private val hexLen = hexPm.length
    private val innerLen = innerPm.length
    private val mLen = mPm.length

    val outerPart = Path()
    val innerPart = Path()
    val mPart = Path()

    val brOuter: Brush = Brush.linearGradient(
        listOf(Orange, Red), Offset(c.x - r * .9f, c.y - r), Offset(c.x + r * .9f, c.y + r)
    )
    val brM: Brush = Brush.verticalGradient(
        listOf(Color(0xFFFFF2EC), Color(0xFFFF6A4D), Color(0xFFFF2E4D)), c.y - r * .45f, c.y + r * .45f
    )

    /**
     * Hexagon digambar dari puncak ke DUA arah sekaligus (kiri & kanan) dan bertemu
     * di titik paling bawah -> itulah titik "benturan". M digambar mengikuti goresan hurufnya.
     */
    fun update(outer: Float, inner: Float, m: Float) {
        sym(hexPm, hexLen, outer, hex, outerPart)
        sym(innerPm, innerLen, inner, hexInner, innerPart)
        mPart.rewind()
        val q = m.coerceIn(0f, 1f)
        if (q > 0f) mPm.getSegment(0f, mLen * q, mPart, true)
    }

    private fun sym(pm: PathMeasure, len: Float, p: Float, full: Path, out: Path) {
        out.rewind()
        val q = p.coerceIn(0f, 1f)
        if (q <= 0f) return
        if (q >= .999f) { out.addPath(full); return }   // tertutup -> sudut atas rapi, tanpa celah
        val half = len * q / 2f
        pm.getSegment(0f, half, out, true)
        pm.getSegment(len - half, len, out, true)
    }
}

/** Versi cepat dari [drawLogo]: panggil shape.update(...) dulu, lalu ini. */
fun DrawScope.drawLogoFast(
    shape: LogoShape, fill: Float = 1f, glow: Float = 0f, alpha: Float = 1f,
) {
    val r = shape.r
    if (fill > 0f) drawPath(shape.hex, Red.copy(alpha = .13f * fill * alpha))
    if (glow > 0f) {
        drawPath(shape.outerPart, Red.copy(alpha = glow * .12f), style = Stroke(r * .38f))
        drawPath(shape.outerPart, Red.copy(alpha = glow * .25f), style = Stroke(r * .22f))
        drawPath(shape.mPart, Red.copy(alpha = glow * .12f), style = Stroke(r * .45f))
        drawPath(shape.mPart, Red.copy(alpha = glow * .25f), style = Stroke(r * .3f))
    }
    drawPath(shape.outerPart, shape.brOuter, alpha = alpha, style = Stroke(r * .1f, join = StrokeJoin.Miter))
    drawPath(
        shape.innerPart, Color(0xFFFF785A).copy(alpha = .55f * alpha),
        style = Stroke(r * .028f)
    )
    drawPath(
        shape.mPart, shape.brM, alpha = alpha,
        style = Stroke(r * .21f, cap = StrokeCap.Butt, join = StrokeJoin.Miter)
    )
}

/** Gelombang kejut berbentuk hexagon yang membesar dari pusat logo. */
fun DrawScope.drawShockwave(shape: LogoShape, progress: Float) {
    if (progress <= 0f || progress >= 1f) return
    val s = 1f + .9f * progress
    scale(s, s, shape.c) {
        drawPath(
            shape.hex, Red.copy(alpha = .6f * (1f - progress)),
            style = Stroke(shape.r * .05f * (1f - progress) + 1f, join = StrokeJoin.Miter)
        )
    }
}
