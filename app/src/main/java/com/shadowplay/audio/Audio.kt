package com.shadowplay.audio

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

enum class Sfx { BUTTON, LIGHT_GRAB, LIGHT_DROP, BRIDGE, STEP, STAR, INVALID, PORTAL, VICTORY, FALL, ROTATE, BLOCK, COIN, STAR_REVEAL, WHOOSH }

enum class Track { MENU, GAME }

/**
 * Centralised music, SFX and haptics. Every sound is synthesised on first launch into small WAV
 * files in the cache directory (no audio assets, works offline), then played via SoundPool /
 * MediaPlayer.
 */
class AudioManager(private val ctx: Context) {
    private val pool: SoundPool = SoundPool.Builder().setMaxStreams(8)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .build()
    private val ids = HashMap<Sfx, Int>()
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

    /** Synthesises everything; call from a background thread. [progress] reports 0..1. */
    fun prepare(progress: (Float) -> Unit) {
        val dir = File(ctx.cacheDir, "audio_v2").apply { mkdirs() }
        val all = Sfx.values()
        all.forEachIndexed { i, s ->
            val f = File(dir, "${s.name.lowercase()}.wav")
            if (!f.exists()) writeWav(f, Synth.sfx(s))
            ids[s] = pool.load(f.path, 1)
            progress(0.1f + 0.4f * (i + 1) / all.size)
        }
        Track.values().forEachIndexed { i, t ->
            val f = File(dir, "music_${t.name.lowercase()}.wav")
            if (!f.exists()) writeWav(f, Synth.music(t))
            progress(0.5f + 0.5f * (i + 1) / Track.values().size)
        }
        ready = true
        wantedTrack?.let { t -> android.os.Handler(ctx.mainLooper).post { startTrack(t, true) } }
    }

    fun play(s: Sfx, volume: Float = 1f, rate: Float = 1f) {
        if (!sfxOn || !ready) return
        val id = ids[s] ?: return
        pool.play(id, volume, volume, 1, 0, rate.coerceIn(0.5f, 2f))
    }

    fun haptic(ms: Long, strong: Boolean = false) {
        if (!hapticsOn) return
        val v = vibrator ?: return
        try {
            if (!v.hasVibrator()) return
            v.vibrate(VibrationEffect.createOneShot(ms, if (strong) 200 else 90))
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
        val f = File(File(ctx.cacheDir, "audio_v2"), "music_${t.name.lowercase()}.wav")
        if (!f.exists()) return
        try {
            player = MediaPlayer().apply {
                setDataSource(f.path)
                isLooping = true
                setVolume(0.55f, 0.55f)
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

/** Tiny additive / subtractive synthesiser. */
object Synth {
    const val RATE = 22050
    private val rnd = Random(7)

    private fun buf(sec: Float) = FloatArray((sec * RATE).toInt())
    private fun freq(midi: Float) = 440f * Math.pow(2.0, ((midi - 69f) / 12f).toDouble()).toFloat()

    /** Bell / pluck tone with exponential decay and a soft attack. */
    private fun tone(out: FloatArray, start: Float, midi: Float, dur: Float, vol: Float, decay: Float = 6f, harmonics: FloatArray = floatArrayOf(1f, 0.35f, 0.12f), attack: Float = 0.005f, bend: Float = 0f) {
        val s0 = (start * RATE).toInt()
        val n = (dur * RATE).toInt()
        val f0 = freq(midi)
        var phase = DoubleArray(harmonics.size)
        for (i in 0 until n) {
            val idx = s0 + i
            if (idx >= out.size) break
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

    private fun noise(out: FloatArray, start: Float, dur: Float, vol: Float, decay: Float, lowpass: Float = 0.2f, attack: Float = 0.002f) {
        val s0 = (start * RATE).toInt()
        val n = (dur * RATE).toInt()
        var lp = 0f
        for (i in 0 until n) {
            val idx = s0 + i
            if (idx >= out.size) break
            val t = i / RATE.toFloat()
            val env = (if (t < attack) t / attack else 1f) * exp(-decay * t)
            lp += (rnd.nextFloat() * 2 - 1 - lp) * lowpass
            out[idx] += lp * env * vol
        }
    }

    private fun sweepNoise(out: FloatArray, dur: Float, vol: Float, from: Float, to: Float) {
        var lp = 0f
        val n = (dur * RATE).toInt().coerceAtMost(out.size)
        for (i in 0 until n) {
            val t = i / n.toFloat()
            val env = sin(PI * t).toFloat()
            val k = from + (to - from) * t
            lp += (rnd.nextFloat() * 2 - 1 - lp) * k
            out[i] += lp * env * vol
        }
    }

    fun sfx(s: Sfx): FloatArray = when (s) {
        Sfx.BUTTON -> buf(0.12f).also { tone(it, 0f, 84f, 0.12f, 0.35f, 40f, floatArrayOf(1f, 0.2f)) }
        Sfx.LIGHT_GRAB -> buf(0.35f).also { tone(it, 0f, 79f, 0.3f, 0.25f, 9f); tone(it, 0.05f, 86f, 0.3f, 0.2f, 9f) }
        Sfx.LIGHT_DROP -> buf(0.45f).also { tone(it, 0f, 86f, 0.4f, 0.22f, 8f); tone(it, 0.06f, 81f, 0.4f, 0.22f, 7f); noise(it, 0f, 0.2f, 0.05f, 20f, 0.6f) }
        Sfx.BRIDGE -> buf(1.1f).also {
            val notes = floatArrayOf(72f, 76f, 79f, 84f, 88f)
            notes.forEachIndexed { i, m -> tone(it, i * 0.06f, m, 0.9f, 0.18f, 4.5f, floatArrayOf(1f, 0.4f, 0.2f, 0.1f)) }
            sweepNoise(it, 0.8f, 0.05f, 0.05f, 0.5f)
        }
        Sfx.STEP -> buf(0.12f).also { noise(it, 0f, 0.12f, 0.35f, 45f, 0.12f); tone(it, 0f, 40f, 0.1f, 0.25f, 40f, floatArrayOf(1f)) }
        Sfx.STAR -> buf(0.7f).also { tone(it, 0f, 88f, 0.6f, 0.22f, 6f); tone(it, 0.08f, 93f, 0.6f, 0.22f, 6f); tone(it, 0.16f, 100f, 0.5f, 0.12f, 7f) }
        Sfx.INVALID -> buf(0.35f).also { tone(it, 0f, 50f, 0.15f, 0.3f, 12f, floatArrayOf(1f, 0.5f, 0.3f)); tone(it, 0.13f, 47f, 0.2f, 0.3f, 12f, floatArrayOf(1f, 0.5f, 0.3f)) }
        Sfx.PORTAL -> buf(1.4f).also {
            sweepNoise(it, 1.2f, 0.12f, 0.02f, 0.6f)
            tone(it, 0.1f, 60f, 1.2f, 0.18f, 2.5f, bend = 0.4f)
            tone(it, 0.3f, 72f, 1.0f, 0.14f, 3f)
            tone(it, 0.45f, 76f, 0.9f, 0.14f, 3f)
            tone(it, 0.6f, 79f, 0.8f, 0.14f, 3f)
        }
        Sfx.VICTORY -> buf(2.2f).also {
            val seq = floatArrayOf(72f, 76f, 79f, 84f)
            seq.forEachIndexed { i, m -> tone(it, i * 0.12f, m, 0.5f, 0.2f, 5f, floatArrayOf(1f, 0.5f, 0.25f)) }
            for (m in floatArrayOf(72f, 76f, 79f, 84f, 88f)) tone(it, 0.55f, m, 1.6f, 0.11f, 2.2f, floatArrayOf(1f, 0.3f, 0.1f))
            sweepNoise(it, 1.5f, 0.03f, 0.1f, 0.6f)
        }
        Sfx.FALL -> buf(0.9f).also { tone(it, 0f, 76f, 0.8f, 0.25f, 3f, floatArrayOf(1f, 0.3f), bend = -0.8f) }
        Sfx.ROTATE -> buf(0.4f).also { noise(it, 0f, 0.35f, 0.4f, 8f, 0.06f); tone(it, 0.2f, 67f, 0.2f, 0.15f, 15f) }
        Sfx.BLOCK -> buf(0.3f).also { noise(it, 0f, 0.3f, 0.5f, 18f, 0.05f); tone(it, 0f, 36f, 0.25f, 0.35f, 18f, floatArrayOf(1f, 0.3f)) }
        Sfx.COIN -> buf(0.4f).also { tone(it, 0f, 88f, 0.12f, 0.2f, 20f, floatArrayOf(1f, 0.3f)); tone(it, 0.07f, 95f, 0.33f, 0.2f, 9f, floatArrayOf(1f, 0.3f)) }
        Sfx.STAR_REVEAL -> buf(0.6f).also { tone(it, 0f, 84f, 0.5f, 0.22f, 6f, floatArrayOf(1f, 0.5f, 0.3f, 0.2f)); noise(it, 0f, 0.15f, 0.08f, 25f, 0.7f) }
        Sfx.WHOOSH -> buf(0.5f).also { sweepNoise(it, 0.5f, 0.25f, 0.03f, 0.35f) }
    }

    /** Soft magical ambient loop: pad chords + pentatonic bells with echo. Loops seamlessly. */
    fun music(t: Track): FloatArray {
        val bpm = if (t == Track.MENU) 76f else 66f
        val beat = 60f / bpm
        val bars = 8
        val len = beat * 4 * bars
        val out = buf(len)
        val chords = if (t == Track.MENU)
            arrayOf(floatArrayOf(57f, 64f, 69f, 72f), floatArrayOf(53f, 60f, 65f, 69f), floatArrayOf(48f, 55f, 64f, 67f), floatArrayOf(55f, 62f, 67f, 71f))
        else
            arrayOf(floatArrayOf(50f, 57f, 62f, 65f), floatArrayOf(46f, 53f, 58f, 62f), floatArrayOf(48f, 55f, 60f, 64f), floatArrayOf(45f, 52f, 57f, 64f))
        val scale = if (t == Track.MENU) floatArrayOf(69f, 72f, 74f, 76f, 79f, 81f, 84f) else floatArrayOf(62f, 65f, 67f, 69f, 72f, 74f, 77f)
        val r = Random(if (t == Track.MENU) 11 else 23)
        // Pads: each chord lasts two bars, slow attack/release so the loop crossfades into itself.
        for (b in 0 until bars) {
            val ch = chords[(b / 2) % chords.size]
            if (b % 2 == 0) for (m in ch) padNote(out, b * 4 * beat, m, 8 * beat, 0.055f)
        }
        // Bells: gentle pentatonic arpeggio, sparse.
        var step = 0f
        while (step < len - beat) {
            if (r.nextFloat() < 0.62f) {
                val m = scale[r.nextInt(scale.size)]
                tone(out, step, m, 1.6f, 0.06f, 2.8f, floatArrayOf(1f, 0.25f, 0.1f))
                tone(out, step + beat * 0.75f, m, 1.4f, 0.025f, 3f, floatArrayOf(1f, 0.2f)) // echo
            }
            step += beat / 2
        }
        // Low drone.
        for (b in 0 until bars / 2) padNote(out, b * 8 * beat, chords[b % chords.size][0] - 12f, 8 * beat, 0.05f)
        // Pads wrap around the buffer end (see padNote), so the loop is seamless. Normalise.
        var peak = 0.001f
        for (v in out) peak = maxOf(peak, kotlin.math.abs(v))
        val g = 0.85f / peak
        for (i in out.indices) out[i] *= g
        return out
    }

    private fun padNote(out: FloatArray, start: Float, midi: Float, dur: Float, vol: Float) {
        val s0 = (start * RATE).toInt()
        val n = (dur * RATE).toInt()
        val f = freq(midi)
        var p1 = 0.0
        var p2 = 0.0
        var p3 = 0.0
        for (i in 0 until n) {
            val t = i / n.toFloat()
            val env = sin(PI * t).toFloat().let { it * it }
            p1 += 2 * PI * f / RATE
            p2 += 2 * PI * f * 1.004 / RATE
            p3 += 2 * PI * f * 2.0 / RATE
            val v = (sin(p1) + sin(p2) * 0.8 + sin(p3) * 0.15).toFloat()
            val idx = (s0 + i) % out.size
            out[idx] += v * env * vol
        }
    }
}
