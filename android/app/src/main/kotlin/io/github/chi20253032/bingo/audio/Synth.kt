package io.github.chi20253032.bingo.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Built-in generative BGM tracks; same definitions as the web version. */
data class SynthTrack(
    val id: String, val name: String, val desc: String, val descEn: String, val bpm: Int,
    val prog: List<IntArray>, val lead: Wave, val pattern: IntArray,
)

enum class Wave { SINE, SQUARE, SAW, TRIANGLE, NOISE }

val BUILTIN_TRACKS = listOf(
    SynthTrack("pop", "Party Pop", "明るいパーティー", "Bright and cheerful", 124,
        listOf(intArrayOf(60, 64, 67), intArrayOf(57, 60, 64), intArrayOf(53, 57, 60), intArrayOf(55, 59, 62)), Wave.SQUARE, intArrayOf(0, 1, 2, 1, 0, 2, 1, 2)),
    SynthTrack("chill", "Lo-fi Chill", "ゆったり雑談向け", "Relaxed, good for chatting", 84,
        listOf(intArrayOf(62, 65, 69, 72), intArrayOf(67, 71, 74, 77), intArrayOf(60, 64, 67, 71), intArrayOf(57, 60, 64, 67)), Wave.SINE, intArrayOf(0, 2, 1, 3, 2, 1, 3, 2)),
    SynthTrack("game", "Game Show", "テンション高め", "High energy", 148,
        listOf(intArrayOf(57, 60, 64), intArrayOf(53, 57, 60), intArrayOf(60, 64, 67), intArrayOf(55, 59, 62)), Wave.SAW, intArrayOf(0, 1, 2, 0, 1, 2, 1, 0)),
    SynthTrack("jazz", "Night Lounge", "大人っぽいラウンジ", "Smooth evening lounge", 96,
        listOf(intArrayOf(62, 65, 69, 72), intArrayOf(55, 59, 65, 69), intArrayOf(60, 64, 67, 71), intArrayOf(57, 61, 64, 67)), Wave.TRIANGLE, intArrayOf(0, 2, 3, 1, 2, 3, 1, 2)),
    SynthTrack("snow", "Snow Bells", "冬の集まりに", "For winter parties", 112,
        listOf(intArrayOf(65, 69, 72), intArrayOf(60, 64, 67), intArrayOf(62, 65, 69), intArrayOf(58, 62, 65)), Wave.SINE, intArrayOf(2, 1, 0, 1, 2, 2, 1, 2)),
    SynthTrack("final", "Final Round", "終盤の追い込み", "For the last few numbers", 160,
        listOf(intArrayOf(52, 55, 59), intArrayOf(48, 52, 55), intArrayOf(50, 54, 57), intArrayOf(47, 51, 54)), Wave.SQUARE, intArrayOf(0, 0, 2, 1, 0, 0, 1, 2)),
)

/**
 * Small software mixer on its own thread (port of the WebAudio graph in index.html):
 * two buses (BGM, SFX), enveloped oscillators/noise, and a step sequencer for [SynthTrack]s.
 * The thread stops by itself after a few idle seconds.
 */
class Synth {
    private val rate = 44_100
    private class Voice(
        val wave: Wave, val f0: Double, val f1: Double, val start: Long, val len: Long,
        val vol: Float, val bgm: Boolean, val attack: Long, val highpass: Boolean,
    ) { var phase = 0.0; var hpPrev = 0f; var hpOut = 0f }

    private val voices = ArrayList<Voice>()
    private val lock = Object()
    @Volatile private var thread: Thread? = null
    @Volatile private var frame = 0L

    @Volatile var bgmGain = 0.25f
    @Volatile var sfxGain = 0.6f
    private var bgmGainNow = 0f

    @Volatile private var track: SynthTrack? = null
    private var step = 0
    private var nextStepFrame = 0L

    val isPlayingBgm get() = track != null

    fun playTrack(t: SynthTrack) {
        synchronized(lock) { voices.removeAll { it.bgm }; track = t; step = 0; nextStepFrame = frame + rate / 10 }
        ensureThread()
    }

    fun stopTrack() = synchronized(lock) { track = null; voices.removeAll { it.bgm } }

    // ---------------- SFX (same recipes as the web) ----------------

    fun sfxRoll(seconds: Double) = burst { t0 ->
        var t = 0.0
        while (t < seconds) { noise(t0 + sec(t), 0.04, (0.12 + 0.2 * (t / seconds)).toFloat(), false, bandish = true); t += 0.045 }
    }
    fun sfxHit() = burst { t0 ->
        noise(t0, 0.25, 0.5f, false, bandish = true)
        listOf(523.25, 659.25, 783.99, 1046.5).forEachIndexed { i, f -> tone(f, t0 + sec(i * 0.06), 0.5, Wave.TRIANGLE, 0.22f, false) }
    }
    fun sfxOpen() = burst { t0 -> tone(880.0, t0, 0.15, Wave.SINE, 0.2f, false); tone(1318.5, t0 + sec(0.07), 0.25, Wave.SINE, 0.18f, false) }
    fun sfxReach() = burst { t0 -> tone(659.25, t0, 0.15, Wave.TRIANGLE, 0.2f, false); tone(987.77, t0 + sec(0.12), 0.3, Wave.TRIANGLE, 0.2f, false) }
    fun sfxBingo() = burst { t0 ->
        listOf(523.25, 659.25, 783.99, 1046.5, 783.99, 1046.5, 1318.5).forEachIndexed { i, f -> tone(f, t0 + sec(i * 0.11), 0.4, Wave.SQUARE, 0.08f, false) }
    }

    private inline fun burst(block: (Long) -> Unit) {
        ensureThread()
        synchronized(lock) { block(frame + rate / 50) }
    }

    // ---------------- voice helpers (call with lock held) ----------------

    private fun sec(s: Double) = (s * rate).toLong()
    private fun tone(f: Double, start: Long, dur: Double, wave: Wave, vol: Float, bgm: Boolean, fEnd: Double = f) {
        voices += Voice(wave, f, fEnd, start, sec(dur), vol, bgm, sec(0.01), false)
    }
    private fun noise(start: Long, dur: Double, vol: Float, bgm: Boolean, bandish: Boolean = false) {
        voices += Voice(Wave.NOISE, 0.0, 0.0, start, sec(dur), vol, bgm, 1, highpass = !bandish)
    }
    private fun midi(m: Int) = 440.0 * 2.0.pow((m - 69) / 12.0)

    private fun sequence(upTo: Long) {
        val tr = track ?: return
        val spb = 60.0 / tr.bpm / 2
        while (nextStepFrame < upTo) {
            val s = step
            val chord = tr.prog[(s / 8) % tr.prog.size]
            val idx = s % 8
            val t = nextStepFrame
            if (idx % 4 == 0) tone(midi(chord[0] - 24), t, spb * 3.5, Wave.TRIANGLE, 0.32f, true)
            if (idx % 4 == 2 && tr.bpm > 100) tone(midi(chord[0] - 12), t, spb * 1.5, Wave.TRIANGLE, 0.18f, true)
            val note = chord[tr.pattern[idx] % chord.size] + 12
            tone(midi(note), t, spb * 1.6, tr.lead, if (tr.lead == Wave.SINE) 0.14f else 0.05f, true)
            if (idx == 0) chord.forEach { tone(midi(it), t, spb * 8, Wave.SINE, 0.045f, true) }
            noise(t, 0.03, if (idx % 2 == 1) 0.05f else 0.09f, true) // hat (high-passed)
            if (idx % 4 == 0) tone(140.0, t, 0.2, Wave.SINE, 0.5f, true, fEnd = 40.0) // kick
            nextStepFrame += sec(spb); step++
        }
    }

    // ---------------- render thread ----------------

    private fun ensureThread() {
        if (thread?.isAlive == true) return
        thread = Thread({ run() }, "bingo-synth").apply { priority = Thread.MAX_PRIORITY; start() }
    }

    private fun run() {
        val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val out = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(minBuf, 4096))
            .setTransferMode(AudioTrack.MODE_STREAM).build()
        out.play()
        val n = 1024
        val mix = FloatArray(n)
        val pcm = ShortArray(n)
        var idle = 0
        val ln1e4 = ln(0.0001)
        try {
            while (true) {
                java.util.Arrays.fill(mix, 0f)
                val active: List<Voice>
                synchronized(lock) {
                    sequence(frame + n + rate / 5)
                    voices.removeAll { frame > it.start + it.len + rate / 20 }
                    active = voices.toList()
                }
                for (v in active) {
                    val bus = if (v.bgm) 1 else 0
                    for (i in 0 until n) {
                        val f = frame + i
                        if (f < v.start) continue
                        val t = f - v.start
                        if (t > v.len) break
                        val env = if (t < v.attack) t.toDouble() / v.attack
                        else exp(ln1e4 * (t - v.attack).toDouble() / (v.len - v.attack).coerceAtLeast(1))
                        val freq = if (v.f1 != v.f0) v.f0 * (v.f1 / v.f0).pow(t.toDouble() / v.len) else v.f0
                        v.phase += freq / rate
                        if (v.phase >= 1) v.phase -= 1.0
                        var s = when (v.wave) {
                            Wave.SINE -> sin(2 * PI * v.phase).toFloat()
                            Wave.SQUARE -> if (v.phase < 0.5) 1f else -1f
                            Wave.SAW -> (2 * v.phase - 1).toFloat()
                            Wave.TRIANGLE -> (4 * abs(v.phase - 0.5) - 1).toFloat()
                            Wave.NOISE -> Random.nextFloat() * 2 - 1
                        }
                        if (v.highpass) { val y = 0.6f * (v.hpOut + s - v.hpPrev); v.hpPrev = s; v.hpOut = y; s = y }
                        mix[i] += s * v.vol * env.toFloat() * (if (bus == 1) bgmGainNow else sfxGain)
                    }
                }
                bgmGainNow += (bgmGain - bgmGainNow) * 0.2f
                for (i in 0 until n) pcm[i] = (mix[i].coerceIn(-1f, 1f) * 30000).toInt().toShort()
                out.write(pcm, 0, n)
                frame += n
                idle = if (active.isEmpty() && track == null) idle + n else 0
                if (idle > rate * 3) break
            }
        } finally {
            out.stop(); out.release()
            thread = null
        }
    }
}
