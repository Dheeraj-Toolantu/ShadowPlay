package com.glassbreaker.engine

import android.graphics.Canvas
import android.graphics.Path
import com.glassbreaker.ui.Theme
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Pooled particle system (sparkles, bursts, embers, motes). Fixed capacity, no per-frame allocation. */
class Particles(private val cap: Int = 400) {
    enum class Kind { DOT, SPARK, STAR, RING }

    private val x = FloatArray(cap)
    private val y = FloatArray(cap)
    private val vx = FloatArray(cap)
    private val vy = FloatArray(cap)
    private val life = FloatArray(cap)
    private val max = FloatArray(cap)
    private val size = FloatArray(cap)
    private val color = IntArray(cap)
    private val grav = FloatArray(cap)
    private val kind = arrayOfNulls<Kind>(cap)
    private var n = 0
    private val rnd = Random(3)
    private val path = Path()

    fun emit(px: Float, py: Float, pvx: Float, pvy: Float, lifeS: Float, sz: Float, col: Int, k: Kind = Kind.DOT, g: Float = 0f) {
        if (n >= cap) return
        x[n] = px; y[n] = py; vx[n] = pvx; vy[n] = pvy; life[n] = lifeS; max[n] = lifeS; size[n] = sz; color[n] = col; kind[n] = k; grav[n] = g
        n++
    }

    fun burst(px: Float, py: Float, count: Int, speed: Float, col: Int, k: Kind = Kind.SPARK, lifeS: Float = 0.8f, sz: Float = 6f, g: Float = 120f) {
        repeat(count) {
            val a = rnd.nextFloat() * 6.2832f
            val s = speed * (0.35f + rnd.nextFloat() * 0.65f)
            emit(px, py, cos(a) * s, sin(a) * s - speed * 0.2f, lifeS * (0.6f + rnd.nextFloat() * 0.6f), sz * (0.6f + rnd.nextFloat() * 0.7f), col, k, g)
        }
    }

    fun ring(px: Float, py: Float, col: Int, radius: Float, lifeS: Float = 0.6f) = emit(px, py, radius, 0f, lifeS, 4f, col, Kind.RING)

    fun update(dt: Float) {
        var i = 0
        while (i < n) {
            life[i] -= dt
            if (life[i] <= 0f) {
                n--
                x[i] = x[n]; y[i] = y[n]; vx[i] = vx[n]; vy[i] = vy[n]; life[i] = life[n]; max[i] = max[n]
                size[i] = size[n]; color[i] = color[n]; kind[i] = kind[n]; grav[i] = grav[n]
                continue
            }
            if (kind[i] != Kind.RING) {
                x[i] += vx[i] * dt
                y[i] += vy[i] * dt
                vy[i] += grav[i] * dt
                vx[i] *= (1f - dt * 1.2f)
            }
            i++
        }
    }

    fun clear() { n = 0 }

    fun draw(c: Canvas) {
        val f = Theme.fill
        f.shader = null
        for (i in 0 until n) {
            val t = life[i] / max[i]
            val a = if (t > 0.8f) (1f - t) * 5f else t / 0.8f
            when (kind[i]) {
                Kind.DOT -> {
                    f.color = Theme.withAlpha(color[i], a * 0.35f)
                    c.drawCircle(x[i], y[i], size[i] * 1.8f, f)
                    f.color = Theme.withAlpha(color[i], a)
                    c.drawCircle(x[i], y[i], size[i] * 0.6f, f)
                }
                Kind.SPARK -> {
                    f.color = Theme.withAlpha(color[i], a)
                    val s = size[i] * (0.5f + t * 0.5f)
                    path.reset()
                    path.moveTo(x[i], y[i] - s * 1.6f); path.lineTo(x[i] + s * 0.4f, y[i]); path.lineTo(x[i], y[i] + s * 1.6f); path.lineTo(x[i] - s * 0.4f, y[i]); path.close()
                    path.moveTo(x[i] - s * 1.6f, y[i]); path.lineTo(x[i], y[i] + s * 0.4f); path.lineTo(x[i] + s * 1.6f, y[i]); path.lineTo(x[i], y[i] - s * 0.4f); path.close()
                    c.drawPath(path, f)
                    f.color = Theme.withAlpha(0xFFFFFFFF.toInt(), a * 0.8f)
                    c.drawCircle(x[i], y[i], s * 0.35f, f)
                }
                Kind.STAR -> Theme.star(c, x[i], y[i], size[i] * (0.6f + 0.4f * t), true, a)
                Kind.RING -> {
                    val st = Theme.stroke
                    st.shader = null
                    st.strokeWidth = 5f * t + 1f
                    st.color = Theme.withAlpha(color[i], t)
                    c.drawCircle(x[i], y[i], vx[i] * (1.15f - t), st)
                }
                null -> {}
            }
        }
    }
}
