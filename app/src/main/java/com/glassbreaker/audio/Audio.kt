package com.glassbreaker.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class Sfx {
    BUTTON, INVALID, THROW, CRACK, SHATTER, SHATTER_HEAVY, SHATTER_CRYSTAL, SHATTER_NEON, ARMOR_HIT, COIN, JUMP, LAND, SLIDE, LANE,
    NEAR_MISS, PERFECT, COMBO, SLOWMO, POWERUP, SHIELD_BREAK, CRASH, GAMEOVER, BEST, TIER, PURCHASE, MYSTERY, COUNT, GO,
}

enum class Track { MENU, RUN, RUN_HIGH }

/**
 * Central audio: every sound is synthesised on first launch into small WAV files in the cache
 * (no audio assets, fully offline) and played through a SoundPool with a voice limit, so
 * overlapping shatters never clip. Music loops play through MediaPlayer.
 */
class AudioManager(private val ctx: Context) {
    private val pool: SoundPool = SoundPool.Builder().setMaxStreams(10)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .build()
    private val ids = HashMap<Sfx, Int>()
    private val lastPlay = HashMap<Sfx, Long>()
    private var player: MediaPlayer? = null
    private var currentTrack: Track? = null
    private var wantedTrack: Track? = null
    @Volatile var ready = false
        private set
    var musicOn = true
        set(v) { field = v; if (v) wantedTrack?.let { startTrack(it, true) } else stopMusic(keepWanted = true) }
    var sfxOn = true
    var hapticsOn = true
    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= 31) (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        else @Suppress("DEPRECATION") (ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
    } catch (e: Exception) { null }

    private val dir get() = File(ctx.cacheDir, "gb_audio_v1")

    /** Synthesises everything; call from a background thread. [progress] reports 0..1. */
    fun prepare(progress: (Float) -> Unit) {
        dir.mkdirs()
        val all = Sfx.values()
        all.forEachIndexed { i, s ->
            val f = File(dir, "${s.name.lowercase()}.wav")
            if (!f.exists()) writeWav(f, Synth.sfx(s))
            ids[s] = pool.load(f.path, 1)
            progress(0.05f + 0.45f * (i + 1) / all.size)
        }
        Track.values().forEachIndexed { i, t ->
            val f = File(dir, "music_${t.name.lowercase()}.wav")
            if (!f.exists()) writeWav(f, Synth.music(t))
            progress(0.5f + 0.5f * (i + 1) / Track.values().size)
        }
        ready = true
        wantedTrack?.let { t -> android.os.Handler(ctx.mainLooper).post { startTrack(t, true) } }
    }

    /** Plays a one-shot; rapid repeats of the same sound are rate-limited (voice limiting). */
    fun play(s: Sfx, volume: Float = 1f, rate: Float = 1f) {
        if (!sfxOn || !ready) return
        val id = ids[s] ?: return
        val now = System.nanoTime()
        val last = lastPlay[s] ?: 0L
        if (now - last < 35_000_000L) return
        lastPlay[s] = now
        pool.play(id, volume, volume, 1, 0, rate.coerceIn(0.5f, 2f))
    }

    fun haptic(ms: Long, strong: Boolean = false) {
        if (!hapticsOn) return
        val v = vibrator ?: return
        try {
            if (!v.hasVibrator()) return
            v.vibrate(VibrationEffect.createOneShot(ms, if (strong) 220 else 80))
        } catch (_: Exception) {}
    }

    fun hapticPattern(vararg timings: Long) {
        if (!hapticsOn) return
        try { vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0) + timings, -1)) } catch (_: Exception) {}
    }

    fun music(t: Track) {
        wantedTrack = t
        if (currentTrack == t && player != null) return
        startTrack(t, false)
    }

    private fun startTrack(t: Track, force: Boolean) {
        if (!musicOn || !ready) return
        if (!force && currentTrack == t && player != null) return
        stopMusic(keepWanted = true)
        val f = File(dir, "music_${t.name.lowercase()}.wav")
        if (!f.exists()) return
        try {
            player = MediaPlayer().apply {
                setDataSource(f.path)
                isLooping = true
                setVolume(0.5f, 0.5f)
                prepare()
                start()
            }
            currentTrack = t
        } catch (_: Exception) { player = null }
    }

    private fun stopMusic(keepWanted: Boolean) {
        try { player?.stop(); player?.release() } catch (_: Exception) {}
        player = null
        currentTrack = null
        if (!keepWanted) wantedTrack = null
    }

    fun duck(v: Float) { try { player?.setVolume(0.5f * v, 0.5f * v) } catch (_: Exception) {} }
    fun pause() { try { player?.pause() } catch (_: Exception) {} }
    fun resume() { if (musicOn) try { player?.start() ?: wantedTrack?.let { startTrack(it, true) } } catch (_: Exception) {} }

    private fun writeWav(file: File, samples: FloatArray) {
        val rate = Synth.RATE
        val data = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) data.putShort((s.coerceIn(-1f, 1f) * 32000f).toInt().toShort())
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray()); header.putInt(36 + samples.size * 2); header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray()); header.putInt(16); header.putShort(1); header.putShort(1)
        header.putInt(rate); header.putInt(rate * 2); header.putShort(2); header.putShort(16)
        header.put("data".toByteArray()); header.putInt(samples.size * 2)
        val tmp = File(file.path + ".tmp")
        FileOutputStream(tmp).use { it.write(header.array()); it.write(data.array()) }
        tmp.renameTo(file)
    }
}

/** Small additive / subtractive synthesiser for SFX and synthwave loops. */
object Synth {
    const val RATE = 22050
    private val rnd = Random(7)

    private fun buf(sec: Float) = FloatArray((sec * RATE).toInt())
    fun freq(midi: Float) = 440f * Math.pow(2.0, ((midi - 69f) / 12f).toDouble()).toFloat()

    private fun tone(out: FloatArray, start: Float, midi: Float, dur: Float, vol: Float, decay: Float = 6f, harmonics: FloatArray = floatArrayOf(1f, 0.35f, 0.12f), attack: Float = 0.004f, bend: Float = 0f, hz: Float = 0f) {
        val s0 = (start * RATE).toInt()
        val n = (dur * RATE).toInt()
        val f0 = if (hz > 0f) hz else freq(midi)
        val phase = DoubleArray(harmonics.size)
        for (i in 0 until n) {
            val idx = s0 + i
            if (idx >= out.size) break
            if (idx < 0) continue
            val t = i / RATE.toFloat()
            val env = (if (t < attack) t / attack else 1f) * exp(-decay * t)
            val f = f0 * (1f + bend * t)
            var v = 0f
            for (h in harmonics.indices) {
                phase[h] += 2 * PI * f * (h + 1) / RATE
                v += harmonics[h] * sin(phase[h]).toFloat()
            }
            out[idx] += v * env * vol
        }
    }

    /** Inharmonic partials (metal). */
    private fun metal(out: FloatArray, start: Float, hz: Float, dur: Float, vol: Float, decay: Float) {
        val ratios = floatArrayOf(1f, 2.76f, 5.40f, 8.93f)
        val amps = floatArrayOf(1f, 0.6f, 0.35f, 0.2f)
        for (k in ratios.indices) tone(out, start, 0f, dur, vol * amps[k], decay * (1f + k * 0.5f), floatArrayOf(1f), hz = hz * ratios[k])
    }

    private fun noise(out: FloatArray, start: Float, dur: Float, vol: Float, decay: Float, lowpass: Float = 0.2f, attack: Float = 0.001f, highpass: Boolean = false) {
        val s0 = (start * RATE).toInt()
        val n = (dur * RATE).toInt()
        var lp = 0f
        for (i in 0 until n) {
            val idx = s0 + i
            if (idx >= out.size) break
            if (idx < 0) continue
            val t = i / RATE.toFloat()
            val env = (if (t < attack) t / attack else 1f) * exp(-decay * t)
            val w = rnd.nextFloat() * 2 - 1
            lp += (w - lp) * lowpass
            out[idx] += (if (highpass) w - lp else lp) * env * vol
        }
    }

    private fun sweep(out: FloatArray, start: Float, dur: Float, vol: Float, from: Float, to: Float, highpass: Boolean = false) {
        var lp = 0f
        val s0 = (start * RATE).toInt()
        val n = (dur * RATE).toInt()
        for (i in 0 until n) {
            val idx = s0 + i
            if (idx >= out.size) break
            val t = i / n.toFloat()
            val env = sin(PI * t).toFloat()
            val k = from + (to - from) * t
            val w = rnd.nextFloat() * 2 - 1
            lp += (w - lp) * k
            out[idx] += (if (highpass) w - lp else lp) * env * vol
        }
    }

    /** Glass: sharp transient, crack, a cloud of high tinkles and falling shards. */
    private fun shatter(out: FloatArray, vol: Float, low: Float, tinkles: Int, musical: Boolean, spread: Float) {
        noise(out, 0f, 0.08f, 0.9f * vol, 55f, 0.5f, highpass = true)
        noise(out, 0f, 0.25f, 0.35f * vol, 14f, 0.25f)
        tone(out, 0f, 0f, 0.18f, 0.45f * vol * low, 24f, floatArrayOf(1f, 0.4f), hz = 95f, bend = -1.5f)
        val scale = floatArrayOf(84f, 86f, 88f, 91f, 93f, 96f, 98f, 100f, 103f)
        for (k in 0 until tinkles) {
            val st = 0.01f + rnd.nextFloat() * spread * (0.3f + 0.7f * (k / tinkles.toFloat()))
            if (musical) tone(out, st, scale[rnd.nextInt(scale.size)], 0.35f, 0.07f * vol, 14f, floatArrayOf(1f, 0.15f))
            else tone(out, st, 0f, 0.12f, 0.06f * vol, 30f + rnd.nextFloat() * 30f, floatArrayOf(1f, 0.3f), hz = 2400f + rnd.nextFloat() * 4200f)
        }
        // falling shards hitting the road
        for (k in 0 until tinkles / 3) noise(out, spread * 0.6f + rnd.nextFloat() * 0.35f, 0.03f, 0.18f * vol, 120f, 0.7f, highpass = true)
    }

    fun sfx(s: Sfx): FloatArray = when (s) {
        Sfx.BUTTON -> buf(0.12f).also { tone(it, 0f, 86f, 0.1f, 0.3f, 40f, floatArrayOf(1f, 0.2f)); noise(it, 0f, 0.02f, 0.1f, 200f, 0.8f, highpass = true) }
        Sfx.INVALID -> buf(0.3f).also { tone(it, 0f, 48f, 0.14f, 0.3f, 14f, floatArrayOf(1f, 0.5f, 0.3f)); tone(it, 0.12f, 45f, 0.18f, 0.3f, 14f, floatArrayOf(1f, 0.5f, 0.3f)) }
        Sfx.THROW -> buf(0.3f).also { sweep(it, 0f, 0.22f, 0.5f, 0.05f, 0.6f, highpass = true); tone(it, 0f, 0f, 0.08f, 0.2f, 40f, floatArrayOf(1f), hz = 300f, bend = 3f) }
        Sfx.CRACK -> buf(0.45f).also {
            noise(it, 0f, 0.05f, 0.8f, 70f, 0.6f, highpass = true)
            metal(it, 0f, 620f, 0.3f, 0.12f, 18f)
            for (k in 0 until 6) noise(it, 0.02f + k * 0.03f, 0.02f, 0.25f, 160f, 0.8f, highpass = true)
        }
        Sfx.SHATTER -> buf(1.0f).also { shatter(it, 1f, 1f, 18, false, 0.35f) }
        Sfx.SHATTER_HEAVY -> buf(1.2f).also { shatter(it, 1.1f, 1.8f, 24, false, 0.45f); tone(it, 0f, 0f, 0.3f, 0.4f, 10f, floatArrayOf(1f, 0.5f), hz = 70f, bend = -0.8f) }
        Sfx.SHATTER_CRYSTAL -> buf(1.3f).also { shatter(it, 0.8f, 0.6f, 22, true, 0.6f) }
        Sfx.SHATTER_NEON -> buf(1.1f).also {
            shatter(it, 0.9f, 1f, 14, false, 0.3f)
            tone(it, 0f, 0f, 0.4f, 0.22f, 7f, floatArrayOf(1f, 0.5f, 0.33f, 0.25f, 0.2f), hz = 880f, bend = -1.8f)
        }
        Sfx.ARMOR_HIT -> buf(0.8f).also { metal(it, 0f, 210f, 0.7f, 0.35f, 6f); noise(it, 0f, 0.05f, 0.6f, 60f, 0.6f, highpass = true) }
        Sfx.COIN -> buf(0.35f).also { tone(it, 0f, 88f, 0.1f, 0.2f, 22f, floatArrayOf(1f, 0.3f)); tone(it, 0.06f, 95f, 0.28f, 0.2f, 10f, floatArrayOf(1f, 0.3f)) }
        Sfx.JUMP -> buf(0.3f).also { tone(it, 0f, 60f, 0.25f, 0.25f, 10f, floatArrayOf(1f, 0.3f), bend = 1.6f); sweep(it, 0f, 0.2f, 0.18f, 0.05f, 0.4f, highpass = true) }
        Sfx.LAND -> buf(0.2f).also { noise(it, 0f, 0.15f, 0.5f, 30f, 0.08f); tone(it, 0f, 0f, 0.12f, 0.3f, 30f, floatArrayOf(1f), hz = 80f) }
        Sfx.SLIDE -> buf(0.5f).also { sweep(it, 0f, 0.45f, 0.35f, 0.3f, 0.08f) }
        Sfx.LANE -> buf(0.2f).also { sweep(it, 0f, 0.16f, 0.3f, 0.1f, 0.5f, highpass = true) }
        Sfx.NEAR_MISS -> buf(0.55f).also { sweep(it, 0f, 0.35f, 0.4f, 0.02f, 0.7f, highpass = true); tone(it, 0.05f, 79f, 0.4f, 0.12f, 8f, bend = 0.5f) }
        Sfx.PERFECT -> buf(0.6f).also { tone(it, 0f, 84f, 0.4f, 0.18f, 8f); tone(it, 0.07f, 91f, 0.45f, 0.18f, 8f); tone(it, 0.14f, 96f, 0.4f, 0.14f, 8f) }
        Sfx.COMBO -> buf(0.7f).also { for ((i, m) in floatArrayOf(76f, 83f, 88f, 95f).withIndex()) tone(it, i * 0.05f, m, 0.45f, 0.16f, 7f, floatArrayOf(1f, 0.4f, 0.2f)) }
        Sfx.SLOWMO -> buf(1.4f).also {
            tone(it, 0f, 0f, 1.3f, 0.3f, 2.2f, floatArrayOf(1f, 0.5f, 0.25f), hz = 220f, bend = -0.45f)
            sweep(it, 0f, 1.2f, 0.25f, 0.4f, 0.02f)
            noise(it, 0f, 0.4f, 0.3f, 6f, 0.03f)
        }
        Sfx.POWERUP -> buf(0.8f).also { for ((i, m) in floatArrayOf(72f, 76f, 79f, 84f, 88f).withIndex()) tone(it, i * 0.06f, m, 0.5f, 0.15f, 6f, floatArrayOf(1f, 0.5f, 0.2f)) }
        Sfx.SHIELD_BREAK -> buf(0.9f).also { metal(it, 0f, 520f, 0.8f, 0.2f, 5f); shatter(it, 0.6f, 0.8f, 10, true, 0.3f) }
        Sfx.CRASH -> buf(1.3f).also {
            noise(it, 0f, 0.9f, 0.9f, 5f, 0.08f)
            noise(it, 0f, 0.1f, 0.8f, 40f, 0.6f, highpass = true)
            tone(it, 0f, 0f, 0.6f, 0.6f, 6f, floatArrayOf(1f, 0.5f, 0.3f), hz = 70f, bend = -0.7f)
            metal(it, 0.02f, 160f, 0.9f, 0.18f, 5f)
        }
        Sfx.GAMEOVER -> buf(1.6f).also { for ((i, m) in floatArrayOf(67f, 63f, 60f, 55f).withIndex()) tone(it, i * 0.18f, m, 0.7f, 0.17f, 4f, floatArrayOf(1f, 0.5f, 0.3f)) }
        Sfx.BEST -> buf(2.0f).also {
            for ((i, m) in floatArrayOf(72f, 76f, 79f, 84f).withIndex()) tone(it, i * 0.1f, m, 0.5f, 0.18f, 5f, floatArrayOf(1f, 0.5f, 0.25f))
            for (m in floatArrayOf(72f, 76f, 79f, 84f, 88f)) tone(it, 0.45f, m, 1.4f, 0.1f, 2.2f, floatArrayOf(1f, 0.4f, 0.1f))
            sweep(it, 0.3f, 1.4f, 0.06f, 0.2f, 0.8f, highpass = true)
        }
        Sfx.TIER -> buf(1.0f).also { sweep(it, 0f, 0.7f, 0.35f, 0.02f, 0.8f, highpass = true); tone(it, 0.3f, 79f, 0.6f, 0.15f, 5f, floatArrayOf(1f, 0.6f, 0.3f)); tone(it, 0.3f, 86f, 0.6f, 0.12f, 5f) }
        Sfx.PURCHASE -> buf(0.7f).also { tone(it, 0f, 84f, 0.15f, 0.2f, 14f); tone(it, 0.08f, 91f, 0.5f, 0.2f, 6f); noise(it, 0f, 0.3f, 0.06f, 10f, 0.9f, highpass = true) }
        Sfx.MYSTERY -> buf(0.9f).also { for (k in 0 until 6) tone(it, k * 0.05f, 84f + k * 2f, 0.4f, 0.1f, 8f); tone(it, 0.35f, 96f, 0.5f, 0.18f, 5f, floatArrayOf(1f, 0.5f)) }
        Sfx.COUNT -> buf(0.25f).also { tone(it, 0f, 76f, 0.22f, 0.25f, 12f, floatArrayOf(1f, 0.4f)) }
        Sfx.GO -> buf(0.5f).also { tone(it, 0f, 88f, 0.45f, 0.25f, 6f, floatArrayOf(1f, 0.5f, 0.25f)); sweep(it, 0f, 0.3f, 0.12f, 0.1f, 0.7f, highpass = true) }
    }

    // ------------------------------------------------------------------ music
    private fun kick(out: FloatArray, at: Float, vol: Float) {
        val s0 = (at * RATE).toInt()
        val n = (0.32f * RATE).toInt()
        var ph = 0.0
        for (i in 0 until n) {
            val idx = (s0 + i) % out.size
            val t = i / RATE.toFloat()
            val f = 45f + 110f * exp(-t * 28f)
            ph += 2 * PI * f / RATE
            out[idx] += sin(ph).toFloat() * exp(-t * 9f) * vol
        }
    }

    private fun hat(out: FloatArray, at: Float, vol: Float, len: Float) {
        val s0 = (at * RATE).toInt()
        val n = (len * RATE).toInt()
        var lp = 0f
        for (i in 0 until n) {
            val idx = (s0 + i) % out.size
            val w = rnd.nextFloat() * 2 - 1
            lp += (w - lp) * 0.6f
            out[idx] += (w - lp) * exp(-i / RATE.toFloat() * (6f / len)) * vol
        }
    }

    private fun snare(out: FloatArray, at: Float, vol: Float) {
        val s0 = (at * RATE).toInt()
        val n = (0.22f * RATE).toInt()
        var lp = 0f
        var ph = 0.0
        for (i in 0 until n) {
            val idx = (s0 + i) % out.size
            val t = i / RATE.toFloat()
            val w = rnd.nextFloat() * 2 - 1
            lp += (w - lp) * 0.45f
            ph += 2 * PI * 190 / RATE
            out[idx] += (lp * 0.9f + sin(ph).toFloat() * 0.4f * exp(-t * 30f)) * exp(-t * 16f) * vol
        }
    }

    /** Detuned saw-like voice with a simple low-pass, wrapping around the loop end. */
    private fun saw(out: FloatArray, at: Float, midi: Float, dur: Float, vol: Float, cutoff: Float, decay: Float = 0f, detune: Float = 0.006f) {
        val s0 = (at * RATE).toInt()
        val n = (dur * RATE).toInt()
        val f = freq(midi)
        var p1 = rnd.nextFloat()
        var p2 = rnd.nextFloat()
        var lp = 0f
        for (i in 0 until n) {
            val idx = (s0 + i) % out.size
            val t = i / RATE.toFloat()
            p1 += f / RATE; if (p1 >= 1f) p1 -= 1f
            p2 += f * (1f + detune) / RATE; if (p2 >= 1f) p2 -= 1f
            val raw = (p1 * 2 - 1) + (p2 * 2 - 1)
            lp += (raw - lp) * cutoff
            val rel = minOf(1f, (n - i) / (RATE * 0.01f))
            val env = minOf(1f, t / 0.006f) * rel * (if (decay > 0f) exp(-decay * t) else 1f)
            out[idx] += lp * env * vol * 0.5f
        }
    }

    fun music(t: Track): FloatArray {
        val bpm = when (t) { Track.MENU -> 104f; Track.RUN -> 124f; Track.RUN_HIGH -> 132f }
        val beat = 60f / bpm
        val bars = 8
        val len = beat * 4 * bars
        val out = buf(len)
        val r = Random(when (t) { Track.MENU -> 3; Track.RUN -> 5; Track.RUN_HIGH -> 9 })
        // A minor synthwave progression: Am F C G
        val roots = floatArrayOf(45f, 41f, 48f, 43f)
        val chords = arrayOf(floatArrayOf(57f, 60f, 64f), floatArrayOf(53f, 57f, 60f), floatArrayOf(55f, 60f, 64f), floatArrayOf(55f, 59f, 62f))
        val high = t == Track.RUN_HIGH
        val run = t != Track.MENU
        for (bar in 0 until bars) {
            val ci = (bar / 2) % 4
            val b0 = bar * 4 * beat
            // pads
            if (bar % 2 == 0) for (m in chords[ci]) saw(out, b0, m, beat * 8, if (run) 0.05f else 0.07f, 0.05f, detune = 0.008f)
            for (q in 0 until 4) {
                val at = b0 + q * beat
                // drums
                if (run || q % 2 == 0) kick(out, at, if (run) 0.75f else 0.45f)
                if (run && (q == 1 || q == 3)) snare(out, at, 0.35f)
                if (run) {
                    hat(out, at + beat / 2, 0.16f, 0.05f)
                    if (high) { hat(out, at + beat / 4, 0.08f, 0.03f); hat(out, at + beat * 3 / 4, 0.08f, 0.03f) }
                } else hat(out, at + beat / 2, 0.07f, 0.04f)
                // bass: driving 8ths (run) or quarters (menu)
                val steps = if (run) 2 else 1
                for (e in 0 until steps) {
                    val oct = if (run && e == 1 && q % 2 == 1) 12f else 0f
                    saw(out, at + e * beat / steps, roots[ci] + oct, beat / steps * 0.85f, if (run) 0.22f else 0.18f, 0.12f, decay = 3f)
                }
            }
            // arpeggio
            val arpSteps = if (high) 16 else 8
            for (k in 0 until arpSteps) {
                if (!run && r.nextFloat() < 0.35f) continue
                val notes = chords[ci]
                val m = notes[k % notes.size] + 12f + (if (high && k % 4 == 3) 12f else 0f)
                val at = b0 + k * (4 * beat / arpSteps)
                saw(out, at, m, 4 * beat / arpSteps * 0.8f, if (run) 0.07f else 0.06f, 0.3f, decay = 9f)
            }
        }
        // gentle lead hook on the second half of the run tracks
        if (run) {
            val hook = floatArrayOf(76f, 74f, 72f, 69f, 72f, 74f, 76f, 79f)
            for (k in hook.indices) saw(out, len / 2 + k * beat * 2, hook[k], beat * 1.6f, 0.06f, 0.15f, decay = 1.2f, detune = 0.004f)
        }
        var peak = 0.001f
        for (v in out) peak = maxOf(peak, kotlin.math.abs(v))
        val g = 0.9f / peak
        for (i in out.indices) out[i] *= g
        return out
    }
}
