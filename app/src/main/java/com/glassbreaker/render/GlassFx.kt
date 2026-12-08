package com.glassbreaker.render

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.glassbreaker.core.GlassType
import com.glassbreaker.core.Obstacle
import com.glassbreaker.core.WorldDef
import com.glassbreaker.ui.Theme
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Glass panels (per-class materials, crack stages, impact flash, target reticles) and a pooled
 * pre-fractured shard system. Shards are purely visual and never collide with the runner.
 */
class GlassFx(private val d: Draw3D) {
    private val cam get() = d.cam
    private val crackCache = HashMap<Long, FloatArray>()

    // ---------------------------------------------------------------- shard pool
    private val cap = 260
    private val sx = FloatArray(cap); private val sy = FloatArray(cap); private val sz = FloatArray(cap)
    private val vx = FloatArray(cap); private val vy = FloatArray(cap); private val vz = FloatArray(cap)
    private val ang = FloatArray(cap); private val spin = FloatArray(cap)
    private val tum = FloatArray(cap); private val tumS = FloatArray(cap)
    private val life = FloatArray(cap); private val maxLife = FloatArray(cap)
    private val col = IntArray(cap)
    private val nv = IntArray(cap)
    private val vtx = FloatArray(cap * 8)
    var count = 0; private set
    private val rnd = Random(11)

    fun clear() { count = 0 }

    fun colorOf(g: GlassType?, w: WorldDef): Int = when (g) {
        GlassType.REINFORCED -> 0xFF5A9BFF.toInt()
        GlassType.CRYSTAL -> 0xFFE08CFF.toInt()
        GlassType.NEON -> w.neonB
        GlassType.ARMOURED -> 0xFFFFB347.toInt()
        GlassType.MYSTERY -> 0xFFFFC531.toInt()
        GlassType.BOSS -> 0xFFB46BFF.toInt()
        else -> w.glass
    }

    /** Pre-fractured radial pattern around the impact point; [reduced] halves the shard count. */
    fun shatter(o: Obstacle, w: WorldDef, reduced: Boolean, forward: Float) {
        val color = colorOf(o.glass, w)
        val pu = o.hitU.coerceIn(0.15f, 0.85f)
        val pv = o.hitV.coerceIn(0.15f, 0.85f)
        val n = if (reduced) 6 else 11
        val angles = FloatArray(n) { (it + rnd.nextFloat() * 0.7f) / n * 6.2832f }
        val ax = FloatArray(n); val ay = FloatArray(n); val mx = FloatArray(n); val my = FloatArray(n)
        for (i in 0 until n) {
            val dx = cos(angles[i]); val dy = sin(angles[i])
            // distance from impact to the panel border along the ray (uv space, panel aspect folded in)
            val tx = if (dx > 0) (1f - pu) / dx else if (dx < 0) -pu / dx else 9f
            val ty = if (dy > 0) (1f - pv) / dy else if (dy < 0) -pv / dy else 9f
            val rb = min(tx, ty)
            ax[i] = pu + dx * rb; ay[i] = pv + dy * rb
            val fr = 0.3f + rnd.nextFloat() * 0.3f
            mx[i] = pu + dx * rb * fr; my[i] = pv + dy * rb * fr
        }
        val wdt = o.kind.hx * 2f
        val hgt = o.kind.y1
        val x0 = o.x - o.kind.hx
        for (i in 0 until n) {
            val j = (i + 1) % n
            addShard(floatArrayOf(pu, pv, mx[i], my[i], mx[j], my[j]), x0, o.z, wdt, hgt, pu, pv, color, forward)
            addShard(floatArrayOf(mx[i], my[i], ax[i], ay[i], ax[j], ay[j], mx[j], my[j]), x0, o.z, wdt, hgt, pu, pv, color, forward)
        }
    }

    private fun addShard(uv: FloatArray, x0: Float, z: Float, wdt: Float, hgt: Float, pu: Float, pv: Float, color: Int, forward: Float) {
        if (count >= cap) return
        val i = count++
        val k = uv.size / 2
        var cu = 0f; var cv = 0f
        for (q in 0 until k) { cu += uv[q * 2]; cv += uv[q * 2 + 1] }
        cu /= k; cv /= k
        nv[i] = k
        for (q in 0 until k) {
            vtx[i * 8 + q * 2] = (uv[q * 2] - cu) * wdt
            vtx[i * 8 + q * 2 + 1] = -(uv[q * 2 + 1] - cv) * hgt
        }
        sx[i] = x0 + cu * wdt; sy[i] = (1f - cv) * hgt; sz[i] = z
        val dx = cu - pu; val dy = pv - cv
        val len = sqrt(dx * dx + dy * dy).coerceAtLeast(0.05f)
        val pow = 2.5f + rnd.nextFloat() * 4f
        vx[i] = dx / len * pow + (rnd.nextFloat() - 0.5f) * 1.5f
        vy[i] = dy / len * pow + 1.5f + rnd.nextFloat() * 2.5f
        vz[i] = forward * (0.35f + rnd.nextFloat() * 0.5f) + 3f
        ang[i] = 0f; spin[i] = (rnd.nextFloat() - 0.5f) * 14f
        tum[i] = rnd.nextFloat() * 6f; tumS[i] = (rnd.nextFloat() - 0.5f) * 16f
        life[i] = 1.3f + rnd.nextFloat() * 0.6f; maxLife[i] = life[i]
        col[i] = color
    }

    fun update(dt: Float) {
        var i = 0
        while (i < count) {
            life[i] -= dt
            if (life[i] <= 0f) { swapRemove(i); continue }
            vy[i] -= 17f * dt
            sx[i] += vx[i] * dt; sy[i] += vy[i] * dt; sz[i] += vz[i] * dt
            if (sy[i] < 0.03f) { sy[i] = 0.03f; vy[i] = -vy[i] * 0.28f; vx[i] *= 0.55f; vz[i] *= 0.55f; spin[i] *= 0.5f; tumS[i] *= 0.4f }
            ang[i] += spin[i] * dt; tum[i] += tumS[i] * dt
            i++
        }
    }

    private fun swapRemove(i: Int) {
        val l = --count
        sx[i] = sx[l]; sy[i] = sy[l]; sz[i] = sz[l]; vx[i] = vx[l]; vy[i] = vy[l]; vz[i] = vz[l]
        ang[i] = ang[l]; spin[i] = spin[l]; tum[i] = tum[l]; tumS[i] = tumS[l]; life[i] = life[l]; maxLife[i] = maxLife[l]
        col[i] = col[l]; nv[i] = nv[l]
        for (q in 0 until 8) vtx[i * 8 + q] = vtx[l * 8 + q]
    }

    /** Draws shards farther than [splitZ] (far = true) or nearer (far = false). */
    fun drawShards(c: Canvas, splitZ: Float, far: Boolean) {
        val fp = d.fill
        val sp = d.stroke
        for (i in 0 until count) {
            if ((sz[i] > splitZ) != far) continue
            if (!cam.visible(sz[i])) continue
            val sc = cam.scale(sz[i])
            val px = cam.sx(sx[i], sz[i]); val py = cam.sy(sy[i], sz[i])
            val a = min(1f, life[i] / 0.45f)
            val ca = cos(ang[i]); val sa = sin(ang[i])
            val tx = cos(tum[i]).let { if (abs(it) < 0.18f) 0.18f else it }
            d.path.reset()
            for (q in 0 until nv[i]) {
                val lx = vtx[i * 8 + q * 2]; val ly = vtx[i * 8 + q * 2 + 1]
                val rx = (lx * ca - ly * sa) * tx
                val ry = lx * sa + ly * ca
                val qx = px + rx * sc; val qy = py - ry * sc
                if (q == 0) d.path.moveTo(qx, qy) else d.path.lineTo(qx, qy)
            }
            d.path.close()
            val glint = sin(tum[i] * 2f) > 0.85f
            fp.shader = null
            fp.color = Theme.withAlpha(if (glint) 0xFFFFFFFF.toInt() else Theme.lerpColor(col[i], 0xFFFFFFFF.toInt(), 0.35f), a * (if (glint) 0.85f else 0.5f))
            c.drawPath(d.path, fp)
            sp.shader = null
            sp.strokeWidth = 1.4f
            sp.color = Theme.withAlpha(0xFFFFFFFF.toInt(), a * 0.75f)
            c.drawPath(d.path, sp)
        }
    }

    // ---------------------------------------------------------------- panels
    /**
     * [inRange]: targetable (draw reticle); [targeted]: a ball is on its way.
     */
    fun drawPanel(c: Canvas, o: Obstacle, w: WorldDef, t: Float, inRange: Boolean, targeted: Boolean, fade: Float) {
        val hx = o.kind.hx
        val x0 = o.x - hx; val x1 = o.x + hx
        val z = o.z
        if (!cam.visible(z)) return
        val color = colorOf(o.glass, w)
        val a = fade
        // frame posts and bars (metal)
        val metalTop = if (o.glass == GlassType.ARMOURED) 0xFF8A93A8.toInt() else 0xFF4A5470.toInt()
        val metalBot = 0xFF1C2236.toInt()
        d.box(c, x0 - 0.1f, x0, 0f, 3.12f, z - 0.05f, z + 0.3f, metalTop, metalBot, 0xFF2A3048.toInt(), 0xFF6A7490.toInt(), a)
        d.box(c, x1, x1 + 0.1f, 0f, 3.12f, z - 0.05f, z + 0.3f, metalTop, metalBot, 0xFF2A3048.toInt(), 0xFF6A7490.toInt(), a)
        d.box(c, x0 - 0.1f, x1 + 0.1f, 3.0f, 3.12f, z - 0.05f, z + 0.3f, metalTop, metalBot, 0xFF2A3048.toInt(), 0xFF8A93B0.toInt(), a)
        val r = d.faceRect(x0, 0f, x1, 3.0f, z)
        val l = r.left; val tp = r.top; val rt = r.right; val b = r.bottom
        val wpx = rt - l; val hpx = b - tp
        if (o.state == 0) {
            if (o.glass == GlassType.BOSS) bossBehind(c, o, l, tp, rt, b, t, a)
            // glass body: bright blue pane with an inner glow
            val pulse = if (o.glass == GlassType.NEON) 0.12f * sin(t * 6f) else 0f
            d.fill.shader = LinearGradient(l, tp, rt, b, Theme.withAlpha(Theme.lerpColor(color, 0xFFFFFFFF.toInt(), 0.3f), a * (0.62f + pulse)), Theme.withAlpha(Theme.shade(color, 0.7f), a * 0.38f), Shader.TileMode.CLAMP)
            c.drawRect(r, d.fill)
            d.fill.shader = null
            Textures.drawGlow(c, (l + rt) / 2, (tp + b) / 2, wpx * 0.55f, color, 0.28f * a)
            // reflections
            reflect(c, l, tp, wpx, hpx, 0.12f, 0.22f, 0.3f * a)
            reflect(c, l, tp, wpx, hpx, 0.42f, 0.08f, 0.16f * a)
            when (o.glass) {
                GlassType.REINFORCED -> grid(c, l, tp, rt, b, wpx, a)
                GlassType.CRYSTAL -> facets(c, o, l, tp, wpx, hpx, a, t)
                GlassType.ARMOURED -> bars(c, l, tp, rt, b, wpx, hpx, a)
                GlassType.MYSTERY -> {
                    Textures.drawGlow(c, (l + rt) / 2, (tp + b) / 2, wpx * 0.7f, 0xFFFFC531.toInt(), 0.5f * a)
                    Theme.drawPunch(c, "?", (l + rt) / 2, tp + hpx * 0.68f, hpx * 0.55f, 0xFFFFF6C0.toInt(), 0xFFFFA000.toInt(), alpha = a, skew = 0f)
                }
                else -> {}
            }
            // glowing frame: soft halo + bright core line
            d.stroke.shader = null
            d.stroke.strokeWidth = wpx * 0.09f + 3f
            d.stroke.color = Theme.withAlpha(color, a * 0.3f)
            c.drawRect(r, d.stroke)
            d.stroke.strokeWidth = (if (o.glass == GlassType.NEON) 0.09f else 0.05f) * wpx / 2.2f + 1.5f
            d.stroke.color = Theme.withAlpha(Theme.lerpColor(color, 0xFFFFFFFF.toInt(), 0.55f), a)
            c.drawRect(r, d.stroke)
            if (o.glass == GlassType.BOSS || o.maxHp > 1f && o.hp < o.maxHp) hpBar(c, o, l, tp, wpx, hpx, color, a)
            if (o.glass == GlassType.NEON) Textures.drawGlow(c, (l + rt) / 2, (tp + b) / 2, wpx * 0.9f, color, (0.35f + pulse) * a)
            if (o.group >= 0) { // linked wall: chain links between panels
                d.stroke.color = Theme.withAlpha(0xFFFFC531.toInt(), a * 0.9f); d.stroke.strokeWidth = 2f
                c.drawLine(rt, tp + hpx * 0.5f, rt + wpx * 0.05f, tp + hpx * 0.5f, d.stroke)
                Textures.drawGlow(c, rt, tp + hpx * 0.5f, wpx * 0.08f, 0xFFFFC531.toInt(), a)
            }
            // cracks
            val stage = o.damageStage
            if (stage > 0) cracks(c, o, stage, l, tp, wpx, hpx, a)
            if (o.hitFlash > 0f) Textures.drawGlow(c, l + o.hitU * wpx, tp + o.hitV * hpx, wpx * 0.45f, 0xFFFFFFFF.toInt(), o.hitFlash / 0.18f * a)
            if (o.moving) chevrons(c, (l + rt) / 2, tp - hpx * 0.1f, wpx, t, a)
            if (inRange) reticle(c, l, tp, rt, b, wpx, t, targeted, a)
        } else {
            remnants(c, o, color, l, tp, wpx, hpx, a)
        }
    }

    /** Giant robot silhouette seen through boss glass, clipped to this panel (the wall spans all lanes). */
    private fun bossBehind(c: Canvas, o: Obstacle, l: Float, tp: Float, rt: Float, b: Float, t: Float, a: Float) {
        c.save()
        c.clipRect(l, tp, rt, b)
        val u = cam.scale(o.z + 1.5f)
        val cx = cam.sx(0f, o.z + 1.5f); val by = cam.sy(0f, o.z + 1.5f)
        d.fill.shader = null
        d.fill.color = Theme.withAlpha(0xFF14081E.toInt(), a)
        c.drawRect(l, tp, rt, b, d.fill)
        Textures.drawGlow(c, cx, by - u * 1.6f, u * 3.2f, 0xFF8A2AFF.toInt(), 0.5f * a)
        // torso, shoulders and arms
        d.path.reset()
        d.path.moveTo(cx - u * 1.9f, by); d.path.lineTo(cx - u * 2.2f, by - u * 2.1f); d.path.lineTo(cx - u * 1.0f, by - u * 2.5f)
        d.path.lineTo(cx + u * 1.0f, by - u * 2.5f); d.path.lineTo(cx + u * 2.2f, by - u * 2.1f); d.path.lineTo(cx + u * 1.9f, by); d.path.close()
        d.fill.shader = LinearGradient(0f, by - u * 2.5f, 0f, by, Theme.withAlpha(0xFF4A3A6A.toInt(), a), Theme.withAlpha(0xFF1A1028.toInt(), a), Shader.TileMode.CLAMP)
        c.drawPath(d.path, d.fill)
        d.fill.shader = null
        // reactor core
        val pulse = 0.7f + 0.3f * sin(t * 6f)
        Textures.drawGlow(c, cx, by - u * 1.5f, u * 0.9f, 0xFFFF6A1A.toInt(), pulse * a)
        d.fill.color = Theme.withAlpha(0xFFFFD080.toInt(), a); c.drawCircle(cx, by - u * 1.5f, u * 0.2f, d.fill)
        // head + eyes
        d.fill.color = Theme.withAlpha(0xFF3A2C56.toInt(), a)
        c.drawRect(cx - u * 0.55f, by - u * 3.2f, cx + u * 0.55f, by - u * 2.45f, d.fill)
        for (sx in floatArrayOf(-0.25f, 0.25f)) {
            Textures.drawGlow(c, cx + sx * u, by - u * 2.85f, u * 0.35f, 0xFFFF2A3A.toInt(), pulse * a)
            d.fill.color = Theme.withAlpha(0xFFFFB0B0.toInt(), a); c.drawCircle(cx + sx * u, by - u * 2.85f, u * 0.07f, d.fill)
        }
        c.restore()
    }

    private fun hpBar(c: Canvas, o: Obstacle, l: Float, tp: Float, w: Float, h: Float, color: Int, a: Float) {
        val bw = w * 0.8f; val bh = (h * 0.035f).coerceIn(3f, 12f)
        val x = l + (w - bw) / 2; val y = tp - bh * 2.2f
        d.fill.shader = null
        d.fill.color = Theme.withAlpha(0xCC000000.toInt(), a)
        c.drawRect(x - 1f, y - 1f, x + bw + 1f, y + bh + 1f, d.fill)
        d.fill.color = Theme.withAlpha(if (o.glass == GlassType.BOSS) 0xFFFF3A5A.toInt() else color, a)
        c.drawRect(x, y, x + bw * (o.hp / o.maxHp).coerceIn(0f, 1f), y + bh, d.fill)
        if (o.glass == GlassType.BOSS && o.lane == 1 && w > 40f)
            Theme.drawPunch(c, "BOSS GLASS", l + w / 2, y - bh * 1.5f, (w * 0.16f).coerceIn(12f, 44f), 0xFFFFE0F0.toInt(), 0xFFB46BFF.toInt(), glow = 0xFFB46BFF.toInt(), alpha = a)
    }

    private fun reflect(c: Canvas, l: Float, t: Float, w: Float, h: Float, at: Float, width: Float, alpha: Float) {
        d.path.reset()
        d.path.moveTo(l + w * at, t); d.path.lineTo(l + w * (at + width), t)
        d.path.lineTo(l + w * (at + width - 0.35f).coerceAtLeast(0f), t + h); d.path.lineTo(l + w * (at - 0.35f).coerceAtLeast(0f), t + h)
        d.path.close()
        c.save(); c.clipRect(l, t, l + w, t + h)
        d.fill.shader = LinearGradient(l, t, l, t + h, Theme.withAlpha(0xFFFFFFFF.toInt(), alpha), Theme.withAlpha(0xFFFFFFFF.toInt(), alpha * 0.15f), Shader.TileMode.CLAMP)
        c.drawPath(d.path, d.fill)
        d.fill.shader = null
        c.restore()
    }

    private fun grid(c: Canvas, l: Float, t: Float, r: Float, b: Float, w: Float, a: Float) {
        d.stroke.shader = null
        d.stroke.strokeWidth = 1f
        d.stroke.color = Theme.withAlpha(0xFFDDEBFF.toInt(), 0.35f * a)
        val step = w / 7f
        var x = l + step
        while (x < r) { c.drawLine(x, t, x, b, d.stroke); x += step }
        var y = t + step
        while (y < b) { c.drawLine(l, y, r, y, d.stroke); y += step }
    }

    private fun facets(c: Canvas, o: Obstacle, l: Float, t: Float, w: Float, h: Float, a: Float, time: Float) {
        val rr = Random(o.crackSeed)
        d.stroke.shader = null
        d.stroke.strokeWidth = 1.2f
        d.stroke.color = Theme.withAlpha(0xFFFFE6FF.toInt(), 0.45f * a)
        val pts = FloatArray(12) { rr.nextFloat() }
        for (i in 0 until 5) c.drawLine(l + pts[i] * w, t + pts[i + 1] * h, l + pts[i + 2] * w, t + pts[i + 3] * h, d.stroke)
        for (i in 0 until 3) {
            val px = l + pts[i * 3] * w; val py = t + pts[i * 3 + 1] * h
            val tw = (sin(time * 4f + i * 2f) * 0.5f + 0.5f)
            Textures.drawGlow(c, px, py, w * 0.08f * (0.5f + tw), 0xFFFFFFFF.toInt(), tw * a)
        }
    }

    private fun bars(c: Canvas, l: Float, t: Float, r: Float, b: Float, w: Float, h: Float, a: Float) {
        for (k in 0 until 3) {
            val y = t + h * (0.22f + k * 0.28f)
            Theme.gradientRect(c, l, y - h * 0.035f, r, y + h * 0.035f, 2f, Theme.withAlpha(0xFFD0D8E8.toInt(), a), Theme.withAlpha(0xFF5A6480.toInt(), a))
            d.fill.color = Theme.withAlpha(0xFF2A3048.toInt(), a)
            c.drawCircle(l + w * 0.08f, y, h * 0.015f, d.fill); c.drawCircle(r - w * 0.08f, y, h * 0.015f, d.fill)
        }
    }

    private fun chevrons(c: Canvas, cx: Float, y: Float, w: Float, t: Float, a: Float) {
        d.stroke.shader = null
        d.stroke.strokeWidth = (w * 0.025f).coerceAtLeast(1.5f)
        for (k in -1..1) {
            val ph = (t * 3f + k * 0.33f) % 1f
            d.stroke.color = Theme.withAlpha(0xFFFFC531.toInt(), a * (1f - abs(ph - 0.5f)))
            val ox = k * w * 0.12f
            c.drawLine(cx + ox - w * 0.04f, y - w * 0.04f, cx + ox, y, d.stroke)
            c.drawLine(cx + ox + w * 0.04f, y - w * 0.04f, cx + ox, y, d.stroke)
        }
    }

    private fun reticle(c: Canvas, l: Float, t: Float, r: Float, b: Float, w: Float, time: Float, targeted: Boolean, a: Float) {
        val pad = w * 0.06f + 4f
        val len = (w * 0.18f).coerceAtLeast(8f)
        val pulse = 0.55f + 0.45f * sin(time * 7f)
        d.stroke.shader = null
        d.stroke.strokeWidth = 3f
        d.stroke.color = Theme.withAlpha(if (targeted) 0xFFFF7A1A.toInt() else 0xFF29E6FF.toInt(), a * (if (targeted) 1f else pulse))
        val L = l - pad; val T = t - pad; val R = r + pad; val B = b + pad
        c.drawLine(L, T, L + len, T, d.stroke); c.drawLine(L, T, L, T + len, d.stroke)
        c.drawLine(R, T, R - len, T, d.stroke); c.drawLine(R, T, R, T + len, d.stroke)
        c.drawLine(L, B, L + len, B, d.stroke); c.drawLine(L, B, L, B - len, d.stroke)
        c.drawLine(R, B, R - len, B, d.stroke); c.drawLine(R, B, R, B - len, d.stroke)
    }

    private fun cracks(c: Canvas, o: Obstacle, stage: Int, l: Float, t: Float, w: Float, h: Float, a: Float) {
        val key = o.id.toLong() * 8 + stage
        val lines = crackCache.getOrPut(key) {
            if (crackCache.size > 300) crackCache.clear()
            buildCracks(o, stage)
        }
        d.stroke.shader = null
        d.stroke.color = Theme.withAlpha(0xFFFFFFFF.toInt(), 0.85f * a)
        d.stroke.strokeWidth = (w * 0.008f).coerceIn(1f, 2.5f)
        var i = 0
        while (i + 3 < lines.size) {
            c.drawLine(l + lines[i] * w, t + lines[i + 1] * h, l + lines[i + 2] * w, t + lines[i + 3] * h, d.stroke)
            i += 4
        }
        d.fill.color = Theme.withAlpha(0xFFFFFFFF.toInt(), 0.5f * a)
        c.drawCircle(l + o.hitU * w, t + o.hitV * h, w * 0.025f * stage, d.fill)
    }

    private fun buildCracks(o: Obstacle, stage: Int): FloatArray {
        val rr = Random(o.crackSeed)
        val out = ArrayList<Float>()
        val pu = o.hitU.coerceIn(0.1f, 0.9f); val pv = o.hitV.coerceIn(0.1f, 0.9f)
        val rays = 5 + stage * 3
        val ends = ArrayList<FloatArray>()
        for (k in 0 until rays) {
            var a = k * 6.2832f / rays + rr.nextFloat() * 0.5f
            var x = pu; var y = pv
            val segs = 2 + stage
            val pts = FloatArray(segs * 2)
            for (sIdx in 0 until segs) {
                val len = (0.06f + rr.nextFloat() * 0.1f) * (0.6f + stage * 0.35f)
                a += (rr.nextFloat() - 0.5f) * 0.6f
                val nx = (x + cos(a) * len * 0.75f).coerceIn(0f, 1f)
                val ny = (y + sin(a) * len * 0.55f).coerceIn(0f, 1f)
                out.add(x); out.add(y); out.add(nx); out.add(ny)
                pts[sIdx * 2] = nx; pts[sIdx * 2 + 1] = ny
                x = nx; y = ny
            }
            ends.add(pts)
        }
        if (stage >= 2) for (k in ends.indices) { // concentric links
            val p1 = ends[k]; val p2 = ends[(k + 1) % ends.size]
            out.add(p1[0]); out.add(p1[1]); out.add(p2[0]); out.add(p2[1])
            if (stage >= 3) { out.add(p1[2]); out.add(p1[3]); out.add(p2[2]); out.add(p2[3]) }
        }
        return out.toFloatArray()
    }

    private fun remnants(c: Canvas, o: Obstacle, color: Int, l: Float, t: Float, w: Float, h: Float, a: Float) {
        val rr = Random(o.crackSeed + 5)
        d.fill.shader = null
        d.fill.color = Theme.withAlpha(Theme.lerpColor(color, 0xFFFFFFFF.toInt(), 0.3f), 0.45f * a)
        d.stroke.shader = null
        d.stroke.strokeWidth = 1.2f
        d.stroke.color = Theme.withAlpha(0xFFFFFFFF.toInt(), 0.6f * a)
        // jagged teeth along the frame edges
        for (edge in 0 until 4) {
            var u = 0f
            while (u < 1f) {
                val step = 0.12f + rr.nextFloat() * 0.12f
                val depth = 0.04f + rr.nextFloat() * 0.12f
                d.path.reset()
                when (edge) {
                    0 -> { d.path.moveTo(l + u * w, t); d.path.lineTo(l + (u + step) * w, t); d.path.lineTo(l + (u + step * 0.5f) * w, t + depth * h) }
                    1 -> { d.path.moveTo(l + u * w, t + h); d.path.lineTo(l + (u + step) * w, t + h); d.path.lineTo(l + (u + step * 0.5f) * w, t + h - depth * h * 0.6f) }
                    2 -> { d.path.moveTo(l, t + u * h); d.path.lineTo(l, t + (u + step) * h); d.path.lineTo(l + depth * w, t + (u + step * 0.5f) * h) }
                    else -> { d.path.moveTo(l + w, t + u * h); d.path.lineTo(l + w, t + (u + step) * h); d.path.lineTo(l + w - depth * w, t + (u + step * 0.5f) * h) }
                }
                d.path.close()
                c.drawPath(d.path, d.fill)
                c.drawPath(d.path, d.stroke)
                u += step
            }
        }
        if (o.state == 1 && o.breakT < 0.25f) Textures.drawGlow(c, l + o.hitU * w, t + o.hitV * h, w * (0.4f + o.breakT * 3f), 0xFFFFFFFF.toInt(), (1f - o.breakT / 0.25f) * a)
    }

    @Suppress("unused") private fun unusedAtan() = atan2(0f, 1f)
    @Suppress("unused") private val unusedPaint = Paint()
}
