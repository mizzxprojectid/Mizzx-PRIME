package com.example.prime

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Efek suara gaming dibuat (disintesis) langsung lewat kode, tanpa file audio.
 * Bunyi disimpan sebagai WAV di cache lalu dimainkan via SoundPool.
 * Mau pakai suara sendiri? Taruh file .ogg/.mp3 di res/raw dan ganti load(...) dengan pool.load(ctx, R.raw.xxx, 1).
 */
object SoundFx {
    private const val SR = 22050
    private var pool: SoundPool? = null
    private val ids = ConcurrentHashMap<String, Int>()
    private val ready = ConcurrentHashMap.newKeySet<Int>()
    @Volatile var muted = false

    fun init(ctx: Context) {
        if (pool != null) return
        val sp = SoundPool.Builder().setMaxStreams(4)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            ).build()
        sp.setOnLoadCompleteListener { _, id, status -> if (status == 0) ready.add(id) }
        pool = sp
        Thread {
            load(ctx, "intro", buildIntro())
            load(ctx, "tick", buildTick())
            load(ctx, "ready", buildReady())
            load(ctx, "launch", buildLaunch())
            load(ctx, "prime", buildPrime())
        }.start()
    }

    fun play(name: String) {
        if (muted) return
        val id = ids[name] ?: return
        if (id in ready) pool?.play(id, 1f, 1f, 1, 0, 1f)
    }

    // ---------- penulis WAV ----------
    private fun load(ctx: Context, name: String, pcm: ShortArray) {
        val f = File(ctx.cacheDir, "$name.wav")
        FileOutputStream(f).use { o ->
            val data = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            pcm.forEach { data.putShort(it) }
            val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            h.put("RIFF".toByteArray()); h.putInt(36 + pcm.size * 2); h.put("WAVE".toByteArray())
            h.put("fmt ".toByteArray()); h.putInt(16); h.putShort(1); h.putShort(1)
            h.putInt(SR); h.putInt(SR * 2); h.putShort(2); h.putShort(16)
            h.put("data".toByteArray()); h.putInt(pcm.size * 2)
            o.write(h.array()); o.write(data.array())
        }
        ids[name] = pool!!.load(f.path, 1)
    }

    // ---------- mini synthesizer ----------
    private class Mix(seconds: Double) {
        val n = (seconds * SR).toInt()
        val b = FloatArray(n)

        /** type: 0 sine, 1 saw, 2 square. f2 > 0 = geser frekuensi. lp > 0 = low-pass. */
        fun tone(type: Int, f1: Double, f2: Double, at: Double, dur: Double, vol: Double,
                 att: Double = 0.01, lp: Double = 0.0) {
            val s0 = (at * SR).toInt(); val len = (dur * SR).toInt()
            var ph = 0.0; var y = 0.0
            val a = if (lp > 0) 1 - exp(-2 * PI * lp / SR) else 1.0
            val k = ln(1000.0) / max(1e-3, dur - att)
            for (i in 0 until len) {
                val idx = s0 + i; if (idx >= n) break
                val t = i.toDouble() / SR
                val f = if (f2 > 0) f1 * (f2 / f1).pow(t / dur) else f1
                ph += f / SR; val p = ph % 1.0
                var x = when (type) { 0 -> sin(2 * PI * p); 1 -> 2 * p - 1; else -> if (p < .5) 1.0 else -1.0 }
                if (lp > 0) { y += a * (x - y); x = y }
                val env = if (t < att) t / att else exp(-(t - att) * k)
                b[idx] += (x * env * vol).toFloat()
            }
        }

        /** hp = true: high-pass, false: low-pass. c2 > 0 = geser cutoff. */
        fun noise(hp: Boolean, c1: Double, c2: Double, at: Double, dur: Double, vol: Double, att: Double) {
            val s0 = (at * SR).toInt(); val len = (dur * SR).toInt()
            var y = 0.0
            val k = ln(1000.0) / max(1e-3, dur - att)
            for (i in 0 until len) {
                val idx = s0 + i; if (idx >= n) break
                val t = i.toDouble() / SR
                val c = if (c2 > 0) c1 * (c2 / c1).pow(t / dur) else c1
                val a = 1 - exp(-2 * PI * c / SR)
                val x = Random.nextDouble() * 2 - 1
                y += a * (x - y)
                val o = if (hp) x - y else y
                val env = if (t < att) t / att else exp(-(t - att) * k)
                b[idx] += (o * env * vol).toFloat()
            }
        }

        fun pcm() = ShortArray(n) { (tanh(b[it].toDouble()) * 32000).toInt().toShort() }
    }

    private fun buildIntro(): ShortArray {
        val m = Mix(5.2)
        val h = 0.9
        // pengisian energi
        m.tone(1, 60.0, 700.0, 0.0, 0.9, 0.09, 0.85, 1200.0)
        m.tone(2, 200.0, 1800.0, 0.1, 0.8, 0.035, 0.75)
        m.noise(true, 500.0, 6000.0, 0.0, 0.9, 0.25, 0.85)
        // benturan
        m.tone(0, 170.0, 28.0, h, 0.8, 1.1, 0.005)
        m.tone(1, 82.0, 41.0, h, 1.2, 0.3, 0.01, 500.0)
        m.noise(false, 5000.0, 200.0, h, 0.6, 0.9, 0.005)
        m.noise(true, 3000.0, 0.0, h, 0.25, 0.3, 0.005)
        listOf(523.0 to 0.05, 787.0 to 0.04, 1340.0 to 0.03).forEach { (f, v) -> m.tone(2, f, 0.0, h, 0.7, v, 0.005, 3000.0) }
        // power chord
        listOf(110.0, 165.0, 220.0, 330.0).forEach { m.tone(1, it, 0.0, h, 1.1, 0.07, 0.01, 1800.0) }
        // glitch
        listOf(.12, .2, .27, .4, .47, .58).forEach { m.tone(2, 400 + Random.nextDouble() * 2600, 0.0, h + it, 0.04, 0.05, 0.005) }
        // teks GAME PRIME
        m.noise(true, 800.0, 5000.0, 1.45, 0.3, 0.35, 0.1)
        m.tone(1, 130.0, 65.0, 1.5, 0.4, 0.2, 0.01, 900.0)
        // arpeggio 8-bit + kilau
        listOf(1047.0, 1319.0, 1568.0, 2093.0).forEachIndexed { i, f -> m.tone(2, f, 0.0, 3.0 + i * 0.07, 0.18, 0.03, 0.005, 5000.0) }
        m.noise(true, 7000.0, 0.0, 3.0, 1.0, 0.05, 0.4)
        m.tone(0, 55.0, 0.0, h + 0.2, 3.5, 0.12, 0.4)
        return m.pcm()
    }

    private fun buildTick() = Mix(0.08).also { it.tone(2, 1500.0, 0.0, 0.0, 0.04, 0.3, 0.002) }.pcm()
    private fun buildLaunch() = Mix(0.7).also { it.tone(1, 200.0, 1200.0, 0.0, 0.5, 0.3, 0.4, 3000.0) }.pcm()
    private fun buildPrime() = Mix(0.7).also { it.tone(1, 80.0, 40.0, 0.0, 0.5, 0.5, 0.01, 500.0) }.pcm()
    private fun buildReady() = Mix(1.1).also { m ->
        listOf(523.0, 659.0, 784.0, 1047.0).forEachIndexed { i, f -> m.tone(2, f, 0.0, i * 0.07, 0.12, 0.25, 0.005, 4000.0) }
        m.tone(0, 110.0, 0.0, 0.0, 0.8, 0.5, 0.01)
    }.pcm()
}
