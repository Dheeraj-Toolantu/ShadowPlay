package com.shadowplay.art

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.shadowplay.data.OrbDef
import com.shadowplay.engine.Game
import com.shadowplay.ui.Theme
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Shared painterly elements: night skies, ruins, floating islands, orb, portal, relics. */
object Art {
    private val p = Path()
    private val r = RectF()
    private val f get() = Theme.fill
    private val st get() = Theme.stroke

    // ============================================================ backgrounds
    enum class Bg { MENU, GAME, MAP, STORY }

    private val cache = HashMap<String, Bitmap>()
    private var cacheKey = ""

    /** Draws a cached, pre-rendered backdrop plus live twinkles. */
    fun background(c: Canvas, kind: Bg, t: Float) {
        val pxScale = Game.view.height / Game.H
        val sizeKey = "${Game.W.toInt()}_${Game.view.height}"
        if (sizeKey != cacheKey) { cache.clear(); cacheKey = sizeKey }
        val bmp = cache.getOrPut(kind.name) {
            val s = pxScale.coerceAtMost(1.6f)
            val b = Bitmap.createBitmap((Game.W * s).toInt().coerceAtLeast(1), (Game.H * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            val bc = Canvas(b)
            bc.scale(s, s)
            paintBackdrop(bc, kind, Game.W, Game.H)
            b
        }
        r.set(0f, 0f, Game.W, Game.H)
        bmpPaint.isFilterBitmap = true
        c.drawBitmap(bmp, null, r, bmpPaint)
        twinkles(c, t, kind)
    }

    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val twR = Random(99)
    private val twX = FloatArray(60) { twR.nextFloat() }
    private val twY = FloatArray(60) { twR.nextFloat() * 0.55f }
    private val twP = FloatArray(60) { twR.nextFloat() * 6.28f }

    private fun twinkles(c: Canvas, t: Float, kind: Bg) {
        f.shader = null
        for (i in twX.indices) {
            val a = 0.5f + 0.5f * sin(t * (1.3f + (i % 5) * 0.4f) + twP[i])
            val x = twX[i] * Game.W
            val y = twY[i] * Game.H
            f.color = Theme.withAlpha(0xFFFFF4D6.toInt(), a * 0.9f)
            c.drawCircle(x, y, 1.6f + (i % 3) * 0.5f, f)
            if (i % 7 == 0) {
                st.shader = null
                st.strokeWidth = 1.2f
                st.color = Theme.withAlpha(0xFFFFF4D6.toInt(), a * 0.6f)
                c.drawLine(x - 7f * a, y, x + 7f * a, y, st)
                c.drawLine(x, y - 7f * a, x, y + 7f * a, st)
            }
        }
        // drifting mist bands
        val mistA = if (kind == Bg.GAME) 0.10f else 0.14f
        for (k in 0..2) {
            val mx = ((t * (8f + k * 5f) + k * 400f) % (Game.W + 600f)) - 300f
            val my = Game.H * (0.62f + k * 0.12f)
            f.shader = RadialGradient(mx, my, 300f, Theme.withAlpha(0xFF9F8BE8.toInt(), mistA), 0, Shader.TileMode.CLAMP)
            r.set(mx - 300f, my - 60f, mx + 300f, my + 60f)
            c.drawOval(r, f)
        }
        f.shader = null
    }

    private fun paintBackdrop(c: Canvas, kind: Bg, w: Float, h: Float) {
        val rnd = Random(when (kind) { Bg.MENU -> 1; Bg.GAME -> 2; Bg.MAP -> 3; Bg.STORY -> 4 })
        // the shared paint may carry state (alpha, xfermode) from earlier draws
        f.reset(); f.isAntiAlias = true; f.style = Paint.Style.FILL
        c.drawColor(0xFF1B0E3D.toInt())
        // sky
        val skyTop = if (kind == Bg.GAME) 0xFF0E0828.toInt() else 0xFF140A36.toInt()
        val skyMid = if (kind == Bg.GAME) 0xFF241450.toInt() else 0xFF2E1868.toInt()
        val skyLow = if (kind == Bg.GAME) 0xFF3A1F6E.toInt() else 0xFF5A2F90.toInt()
        f.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(skyTop, skyMid, skyLow, 0xFF2A1458.toInt()), floatArrayOf(0f, 0.45f, 0.78f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, f)
        // nebulae
        val neb = intArrayOf(0xFF7A3CFF.toInt(), 0xFF2E6BFF.toInt(), 0xFFD9409A.toInt(), 0xFF7A3CFF.toInt())
        for (i in 0 until 5) {
            val nx = rnd.nextFloat() * w
            val ny = rnd.nextFloat() * h * 0.6f
            val nr = 200f + rnd.nextFloat() * 300f
            f.shader = RadialGradient(nx, ny, nr, Theme.withAlpha(neb[i % neb.size], 0.16f), 0, Shader.TileMode.CLAMP)
            c.drawCircle(nx, ny, nr, f)
        }
        f.shader = null
        // static stars
        for (i in 0 until 260) {
            val sx = rnd.nextFloat() * w
            val sy = rnd.nextFloat() * h * 0.75f
            f.color = Theme.withAlpha(0xFFFFFFFF.toInt(), 0.15f + rnd.nextFloat() * 0.6f)
            c.drawCircle(sx, sy, 0.6f + rnd.nextFloat() * 1.3f, f)
        }
        // moon
        val mx = if (kind == Bg.MAP) w * 0.12f else w * 0.82f
        val my = h * 0.18f
        moon(c, mx, my, if (kind == Bg.GAME) 46f else 58f)
        // far ruins / castle silhouettes on a ridge
        val ridgeY = h * 0.62f
        f.color = 0xFF2A1758.toInt()
        p.reset(); p.moveTo(0f, h)
        var x = 0f
        p.lineTo(0f, ridgeY)
        while (x < w) { x += 40f + rnd.nextFloat() * 80f; p.lineTo(x, ridgeY - rnd.nextFloat() * 40f) }
        p.lineTo(w, h); p.close()
        c.drawPath(p, f)
        val castleCount = if (kind == Bg.GAME) 2 else 3
        for (i in 0 until castleCount) {
            val cx = w * (0.15f + i * 0.7f / castleCount.coerceAtLeast(1)) + rnd.nextFloat() * 80f
            castle(c, cx, ridgeY + 8f, 0.7f + rnd.nextFloat() * 0.5f, 0xFF2F1A63.toInt(), rnd)
        }
        // mid floating islands
        val isl = if (kind == Bg.GAME) 3 else 4
        for (i in 0 until isl) {
            val ix = w * (0.08f + i / isl.toFloat()) + rnd.nextFloat() * 60f
            val iy = h * (0.42f + rnd.nextFloat() * 0.2f)
            floatingIsland(c, ix, iy, 70f + rnd.nextFloat() * 70f, 0xFF3E2678.toInt(), 0xFF2A1858.toInt(), rnd, ruins = true, dim = kind == Bg.GAME)
        }
        // near ground haze
        f.shader = LinearGradient(0f, h * 0.7f, 0f, h, 0, 0xCC140A30.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, h * 0.7f, w, h, f)
        f.shader = null
        if (kind == Bg.GAME) {
            f.shader = RadialGradient(w / 2, h / 2, w * 0.7f, 0, 0x88080318.toInt(), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, f)
            f.shader = null
        }
    }

    fun moon(c: Canvas, x: Float, y: Float, rad: Float) {
        Theme.glow(c, x, y, rad * 3.2f, 0xFFB9A8FF.toInt(), 0.35f)
        f.shader = RadialGradient(x - rad * 0.3f, y - rad * 0.3f, rad * 1.3f, 0xFFFFFDF0.toInt(), 0xFFD8CCF0.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, rad, f)
        f.shader = null
        f.color = 0x22594A8A
        c.drawCircle(x + rad * 0.3f, y + rad * 0.2f, rad * 0.22f, f)
        c.drawCircle(x - rad * 0.35f, y + rad * 0.35f, rad * 0.14f, f)
        c.drawCircle(x - rad * 0.1f, y - rad * 0.4f, rad * 0.1f, f)
    }

    fun castle(c: Canvas, cx: Float, baseY: Float, s: Float, color: Int, rnd: Random) {
        f.shader = null
        val towers = 3 + rnd.nextInt(3)
        val span = 170f * s
        for (i in 0 until towers) {
            val tx = cx - span / 2 + span * i / (towers - 1).coerceAtLeast(1)
            val th = (80f + rnd.nextFloat() * 110f) * s
            val tw = (18f + rnd.nextFloat() * 14f) * s
            f.color = color
            c.drawRect(tx - tw / 2, baseY - th, tx + tw / 2, baseY, f)
            p.reset(); p.moveTo(tx - tw * 0.7f, baseY - th); p.lineTo(tx, baseY - th - tw * 1.6f); p.lineTo(tx + tw * 0.7f, baseY - th); p.close()
            c.drawPath(p, f)
            // lit windows
            val wins = 1 + rnd.nextInt(3)
            for (k in 0 until wins) {
                val wy = baseY - th * (0.25f + k * 0.22f)
                f.color = 0xCCFFC861.toInt()
                r.set(tx - 2.5f * s, wy - 5f * s, tx + 2.5f * s, wy + 4f * s)
                c.drawRoundRect(r, 2f * s, 2f * s, f)
                Theme.glow(c, tx, wy, 12f * s, 0xFFFFC861.toInt(), 0.35f)
            }
        }
        f.color = color
        c.drawRect(cx - span / 2, baseY - 50f * s, cx + span / 2, baseY, f)
        // battlements
        var bx = cx - span / 2
        while (bx < cx + span / 2) { c.drawRect(bx, baseY - 58f * s, bx + 7f * s, baseY - 50f * s, f); bx += 13f * s }
    }

    fun floatingIsland(c: Canvas, cx: Float, cy: Float, wid: Float, top: Int, rock: Int, rnd: Random, ruins: Boolean, dim: Boolean = false) {
        // rock underside
        f.shader = LinearGradient(0f, cy, 0f, cy + wid * 0.9f, rock, Theme.shade(rock, 0.5f), Shader.TileMode.CLAMP)
        p.reset(); p.moveTo(cx - wid, cy)
        val steps = 7
        for (i in 1 until steps) {
            val t = i / steps.toFloat()
            val px = cx - wid + 2 * wid * t
            val depth = sin(t * Math.PI).toFloat() * wid * (0.6f + rnd.nextFloat() * 0.35f)
            p.lineTo(px, cy + depth)
        }
        p.lineTo(cx + wid, cy); p.close()
        c.drawPath(p, f)
        // top
        f.shader = LinearGradient(0f, cy - wid * 0.2f, 0f, cy + wid * 0.12f, Theme.lerpColor(top, 0xFFFFFFFF.toInt(), 0.12f), top, Shader.TileMode.CLAMP)
        r.set(cx - wid, cy - wid * 0.16f, cx + wid, cy + wid * 0.12f)
        c.drawOval(r, f)
        f.shader = null
        // moon rim light
        st.shader = null
        st.strokeWidth = 2f
        st.color = Theme.withAlpha(0xFFB9A8FF.toInt(), if (dim) 0.25f else 0.45f)
        c.drawArc(r, 190f, 120f, false, st)
        if (ruins) {
            val col = Theme.lerpColor(top, 0xFF000000.toInt(), 0.15f)
            f.color = col
            // columns + arch
            val n = 2 + rnd.nextInt(2)
            for (i in 0 until n) {
                val px = cx - wid * 0.5f + wid * i / n.toFloat()
                val ph = wid * (0.35f + rnd.nextFloat() * 0.4f)
                c.drawRect(px - wid * 0.05f, cy - ph, px + wid * 0.05f, cy, f)
                c.drawRect(px - wid * 0.08f, cy - ph - wid * 0.04f, px + wid * 0.08f, cy - ph, f)
            }
            if (rnd.nextBoolean()) {
                st.strokeWidth = wid * 0.08f
                st.color = col
                r.set(cx + wid * 0.1f, cy - wid * 0.7f, cx + wid * 0.6f, cy - wid * 0.1f)
                c.drawArc(r, 180f, 180f, false, st)
                c.drawLine(cx + wid * 0.14f, cy - wid * 0.4f, cx + wid * 0.14f, cy, st)
                c.drawLine(cx + wid * 0.56f, cy - wid * 0.4f, cx + wid * 0.56f, cy, st)
            }
        }
    }

    // ============================================================ light orb
    fun orb(c: Canvas, x: Float, y: Float, rad: Float, def: OrbDef, t: Float, intensity: Float = 1f) {
        Theme.glow(c, x, y, rad * 5.5f * intensity, def.glow, 0.28f)
        // rotating rays
        f.shader = null
        val rays = 10
        for (i in 0 until rays) {
            val a = t * 0.4f + i * 6.2832f / rays
            val len = rad * (2.6f + 0.5f * sin(t * 2f + i)) * intensity
            p.reset()
            p.moveTo(x + cos(a - 0.08f) * rad * 0.8f, y + sin(a - 0.08f) * rad * 0.8f)
            p.lineTo(x + cos(a) * len, y + sin(a) * len)
            p.lineTo(x + cos(a + 0.08f) * rad * 0.8f, y + sin(a + 0.08f) * rad * 0.8f)
            p.close()
            f.color = Theme.withAlpha(def.glow, 0.22f)
            c.drawPath(p, f)
        }
        Theme.glow(c, x, y, rad * 2.2f, def.glow, 0.7f)
        val pulse = 1f + 0.05f * sin(t * 4f)
        f.shader = RadialGradient(x - rad * 0.25f, y - rad * 0.3f, rad * pulse * 1.1f, intArrayOf(0xFFFFFFFF.toInt(), def.core, def.glow, def.ring), floatArrayOf(0f, 0.3f, 0.75f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, rad * pulse, f)
        f.shader = null
        f.color = 0xCCFFFFFF.toInt()
        c.drawCircle(x - rad * 0.32f, y - rad * 0.36f, rad * 0.2f, f)
        // orbiting sparkle
        val oa = t * 2.2f
        Theme.glow(c, x + cos(oa) * rad * 1.6f, y + sin(oa) * rad * 0.6f, rad * 0.35f, 0xFFFFFFFF.toInt(), 0.9f)
    }

    // ============================================================ portal
    fun portal(c: Canvas, x: Float, baseY: Float, size: Float, t: Float, power: Float = 1f) {
        val w = size
        val h = size * 1.45f
        val cy = baseY - h * 0.55f
        Theme.glow(c, x, cy, w * 1.4f, 0xFFFFC84D.toInt(), 0.35f * power)
        // inner vortex
        r.set(x - w * 0.42f, cy - h * 0.42f, x + w * 0.42f, cy + h * 0.42f)
        f.shader = RadialGradient(x, cy, h * 0.42f, intArrayOf(0xFFFFF6D0.toInt(), 0xFFFFB84D.toInt(), 0xFFB04DFF.toInt(), 0xFF3A1580.toInt()), floatArrayOf(0f, 0.25f, 0.65f, 1f), Shader.TileMode.CLAMP)
        c.drawOval(r, f)
        f.shader = null
        c.save()
        c.clipPath(p.apply { reset(); addOval(r, Path.Direction.CW) })
        st.shader = null
        for (k in 0 until 4) {
            val a = t * 90f * (if (k % 2 == 0) 1 else -1) + k * 45f
            st.strokeWidth = 3f
            st.color = Theme.withAlpha(0xFFFFF0B0.toInt(), 0.5f)
            val rr = RectF(x - w * (0.12f + k * 0.08f), cy - h * (0.12f + k * 0.08f), x + w * (0.12f + k * 0.08f), cy + h * (0.12f + k * 0.08f))
            c.drawArc(rr, a, 110f, false, st)
        }
        c.restore()
        // golden ring
        r.set(x - w * 0.5f, cy - h * 0.5f, x + w * 0.5f, cy + h * 0.5f)
        st.strokeWidth = w * 0.13f
        st.shader = LinearGradient(0f, cy - h / 2, 0f, cy + h / 2, 0xFFFFF4B0.toInt(), 0xFFC97A00.toInt(), Shader.TileMode.CLAMP)
        c.drawOval(r, st)
        st.shader = null
        st.strokeWidth = w * 0.03f
        st.color = 0xFF7A4200.toInt()
        r.set(x - w * 0.43f, cy - h * 0.43f, x + w * 0.43f, cy + h * 0.43f)
        c.drawOval(r, st)
        // runes on ring
        for (i in 0 until 8) {
            val a = t * 0.6f + i * 0.785f
            val rx = x + cos(a) * w * 0.5f
            val ry = cy + sin(a) * h * 0.5f
            f.color = Theme.withAlpha(0xFFFFFFFF.toInt(), 0.5f + 0.5f * sin(t * 3f + i))
            c.drawCircle(rx, ry, w * 0.025f, f)
        }
        // keystone gem
        Theme.gem(c, x, cy - h * 0.5f, w * 0.1f)
    }

    // ============================================================ relic icons
    fun relic(c: Canvas, kind: Int, x: Float, y: Float, s: Float, locked: Boolean = false, t: Float = 0f) {
        if (locked) {
            f.shader = null
            f.color = 0xFF2A1E52.toInt()
            c.drawCircle(x, y, s * 0.55f, f)
            com.shadowplay.ui.Icons.draw(c, com.shadowplay.ui.Icon.LOCK, x, y, s * 0.6f, 0xFF8C7BC8.toInt())
            return
        }
        Theme.glow(c, x, y, s * 0.9f, 0xFFFFC84D.toInt(), 0.35f + 0.1f * sin(t * 2f))
        val gold = LinearGradient(0f, y - s / 2, 0f, y + s / 2, 0xFFFFF1A0.toInt(), 0xFFE08A00.toInt(), Shader.TileMode.CLAMP)
        val u = s / 2
        f.shader = null
        st.shader = null
        when (kind) {
            0 -> { // prism
                f.shader = gold
                p.reset(); p.moveTo(x, y - u * 0.9f); p.lineTo(x + u * 0.8f, y + u * 0.7f); p.lineTo(x - u * 0.8f, y + u * 0.7f); p.close(); c.drawPath(p, f)
                f.shader = null; f.color = 0x88FFFFFF.toInt()
                p.reset(); p.moveTo(x, y - u * 0.9f); p.lineTo(x + u * 0.1f, y + u * 0.7f); p.lineTo(x - u * 0.8f, y + u * 0.7f); p.close(); c.drawPath(p, f)
            }
            1 -> { // key
                st.shader = gold; st.strokeWidth = u * 0.22f
                c.drawCircle(x - u * 0.35f, y - u * 0.35f, u * 0.32f, st)
                c.drawLine(x - u * 0.12f, y - u * 0.12f, x + u * 0.7f, y + u * 0.7f, st)
                c.drawLine(x + u * 0.4f, y + u * 0.4f, x + u * 0.6f, y + u * 0.2f, st)
                c.drawLine(x + u * 0.58f, y + u * 0.58f, x + u * 0.78f, y + u * 0.38f, st)
            }
            2 -> { // compass
                f.shader = gold; c.drawCircle(x, y, u * 0.85f, f); f.shader = null
                f.color = 0xFF3A2470.toInt(); c.drawCircle(x, y, u * 0.65f, f)
                f.color = 0xFFFF5252.toInt()
                p.reset(); p.moveTo(x, y - u * 0.55f); p.lineTo(x + u * 0.15f, y); p.lineTo(x - u * 0.15f, y); p.close(); c.drawPath(p, f)
                f.color = 0xFFFFFFFF.toInt()
                p.reset(); p.moveTo(x, y + u * 0.55f); p.lineTo(x + u * 0.15f, y); p.lineTo(x - u * 0.15f, y); p.close(); c.drawPath(p, f)
            }
            3 -> { // scroll
                f.shader = LinearGradient(0f, y - u, 0f, y + u, 0xFFFFF1D0.toInt(), 0xFFD9A860.toInt(), Shader.TileMode.CLAMP)
                r.set(x - u * 0.6f, y - u * 0.7f, x + u * 0.6f, y + u * 0.7f); c.drawRect(r, f)
                f.shader = gold
                r.set(x - u * 0.75f, y - u * 0.85f, x + u * 0.75f, y - u * 0.6f); c.drawRoundRect(r, u * 0.12f, u * 0.12f, f)
                r.set(x - u * 0.75f, y + u * 0.6f, x + u * 0.75f, y + u * 0.85f); c.drawRoundRect(r, u * 0.12f, u * 0.12f, f)
                f.shader = null
                st.strokeWidth = u * 0.06f; st.color = 0xFF8A5A20.toInt()
                for (i in 0..2) c.drawLine(x - u * 0.4f, y - u * 0.3f + i * u * 0.3f, x + u * 0.4f, y - u * 0.3f + i * u * 0.3f, st)
            }
            4 -> { // lotus
                for (i in -2..2) {
                    c.save(); c.rotate(i * 28f, x, y + u * 0.5f)
                    f.shader = LinearGradient(0f, y - u, 0f, y + u * 0.5f, 0xFFFFD6F5.toInt(), 0xFFB04DFF.toInt(), Shader.TileMode.CLAMP)
                    r.set(x - u * 0.22f, y - u * 0.75f, x + u * 0.22f, y + u * 0.5f); c.drawOval(r, f)
                    c.restore()
                }
                f.shader = null
            }
            5 -> { // hourglass
                f.shader = gold
                r.set(x - u * 0.6f, y - u * 0.9f, x + u * 0.6f, y - u * 0.72f); c.drawRect(r, f)
                r.set(x - u * 0.6f, y + u * 0.72f, x + u * 0.6f, y + u * 0.9f); c.drawRect(r, f)
                f.shader = null; f.color = 0xAAE8F7FF.toInt()
                p.reset(); p.moveTo(x - u * 0.45f, y - u * 0.72f); p.lineTo(x + u * 0.45f, y - u * 0.72f); p.lineTo(x, y); p.lineTo(x + u * 0.45f, y + u * 0.72f)
                p.lineTo(x - u * 0.45f, y + u * 0.72f); p.lineTo(x, y); p.close(); c.drawPath(p, f)
                f.color = 0xFFFFB84D.toInt()
                p.reset(); p.moveTo(x - u * 0.3f, y + u * 0.7f); p.lineTo(x + u * 0.3f, y + u * 0.7f); p.lineTo(x, y + u * 0.3f); p.close(); c.drawPath(p, f)
            }
            6 -> { // lantern
                f.shader = gold
                r.set(x - u * 0.45f, y - u * 0.55f, x + u * 0.45f, y + u * 0.7f); c.drawRoundRect(r, u * 0.15f, u * 0.15f, f)
                f.shader = null
                Theme.glow(c, x, y + u * 0.08f, u * 0.6f, 0xFFFFF0A0.toInt(), 1f)
                st.strokeWidth = u * 0.1f; st.shader = gold
                r.set(x - u * 0.3f, y - u * 0.95f, x + u * 0.3f, y - u * 0.4f); c.drawArc(r, 180f, 180f, false, st)
            }
            7 -> { // crown
                f.shader = gold
                p.reset(); p.moveTo(x - u * 0.8f, y + u * 0.5f); p.lineTo(x - u * 0.8f, y - u * 0.4f); p.lineTo(x - u * 0.4f, y)
                p.lineTo(x, y - u * 0.7f); p.lineTo(x + u * 0.4f, y); p.lineTo(x + u * 0.8f, y - u * 0.4f); p.lineTo(x + u * 0.8f, y + u * 0.5f); p.close()
                c.drawPath(p, f); f.shader = null
                Theme.gem(c, x, y + u * 0.15f, u * 0.2f)
            }
            8 -> { // heart gem
                f.shader = LinearGradient(0f, y - u, 0f, y + u, 0xFFFF9AD5.toInt(), 0xFFD6247E.toInt(), Shader.TileMode.CLAMP)
                p.reset(); p.moveTo(x, y + u * 0.8f)
                p.cubicTo(x - u * 1.1f, y, x - u * 0.6f, y - u * 0.9f, x, y - u * 0.35f)
                p.cubicTo(x + u * 0.6f, y - u * 0.9f, x + u * 1.1f, y, x, y + u * 0.8f); p.close()
                c.drawPath(p, f); f.shader = null
                f.color = 0x88FFFFFF.toInt(); c.drawCircle(x - u * 0.35f, y - u * 0.2f, u * 0.15f, f)
            }
            9 -> { // feather
                f.shader = LinearGradient(x - u, 0f, x + u, 0f, 0xFFE0F7FF.toInt(), 0xFF6EC6FF.toInt(), Shader.TileMode.CLAMP)
                p.reset(); p.moveTo(x - u * 0.7f, y + u * 0.8f); p.quadTo(x - u * 0.6f, y - u * 0.6f, x + u * 0.7f, y - u * 0.85f)
                p.quadTo(x + u * 0.5f, y + u * 0.3f, x - u * 0.7f, y + u * 0.8f); p.close(); c.drawPath(p, f); f.shader = null
                st.strokeWidth = u * 0.06f; st.color = 0xFF2A6AAA.toInt(); c.drawLine(x - u * 0.7f, y + u * 0.8f, x + u * 0.5f, y - u * 0.6f, st)
            }
            10 -> { // mask
                f.shader = LinearGradient(0f, y - u, 0f, y + u, 0xFFFF9AE6.toInt(), 0xFF7A3CFF.toInt(), Shader.TileMode.CLAMP)
                r.set(x - u * 0.9f, y - u * 0.5f, x + u * 0.9f, y + u * 0.5f); c.drawRoundRect(r, u * 0.4f, u * 0.4f, f)
                f.shader = null; f.color = 0xFF1B0E3D.toInt()
                r.set(x - u * 0.6f, y - u * 0.2f, x - u * 0.15f, y + u * 0.15f); c.drawOval(r, f)
                r.set(x + u * 0.15f, y - u * 0.2f, x + u * 0.6f, y + u * 0.15f); c.drawOval(r, f)
            }
            else -> { // bell
                f.shader = gold
                p.reset(); p.moveTo(x - u * 0.75f, y + u * 0.5f); p.quadTo(x - u * 0.6f, y - u * 0.8f, x, y - u * 0.8f)
                p.quadTo(x + u * 0.6f, y - u * 0.8f, x + u * 0.75f, y + u * 0.5f); p.close(); c.drawPath(p, f)
                c.drawCircle(x, y + u * 0.62f, u * 0.18f, f); f.shader = null
            }
        }
        f.shader = null
        st.shader = null
    }

    // ============================================================ world islands (map)
    fun worldIsland(c: Canvas, kind: Int, x: Float, y: Float, s: Float, t: Float, locked: Boolean) {
        val rnd = Random(kind * 17 + 5)
        val tops = intArrayOf(0xFF6E5AA8.toInt(), 0xFF3A6AC8.toInt(), 0xFFB8C8F0.toInt(), 0xFF4A2A88.toInt())
        val rocks = intArrayOf(0xFF3A2470.toInt(), 0xFF1E3A78.toInt(), 0xFF6A6AA8.toInt(), 0xFF2A1858.toInt())
        val bob = sin(t * 1.2f + kind) * 5f
        val yy = y + bob
        floatingIsland(c, x, yy, s, tops[kind], rocks[kind], rnd, ruins = false)
        when (kind) {
            0 -> { // stone arch with portal glow
                st.shader = null; st.strokeWidth = s * 0.14f; st.color = 0xFF8A7FB8.toInt()
                r.set(x - s * 0.45f, yy - s * 0.95f, x + s * 0.45f, yy - s * 0.05f); c.drawArc(r, 180f, 180f, false, st)
                c.drawLine(x - s * 0.45f, yy - s * 0.5f, x - s * 0.45f, yy, st)
                c.drawLine(x + s * 0.45f, yy - s * 0.5f, x + s * 0.45f, yy, st)
                Theme.glow(c, x, yy - s * 0.4f, s * 0.5f, 0xFFFFC84D.toInt(), 0.9f)
                Theme.glow(c, x - s * 0.75f, yy - s * 0.25f, s * 0.15f, 0xFFFFC84D.toInt(), 1f)
            }
            1 -> { // crystals
                for (i in -2..2) {
                    val cx = x + i * s * 0.22f
                    val ch = s * (0.4f + (2 - kotlin.math.abs(i)) * 0.18f)
                    f.shader = LinearGradient(0f, yy - ch, 0f, yy, 0xFFB8F4FF.toInt(), 0xFF2E6BFF.toInt(), Shader.TileMode.CLAMP)
                    p.reset(); p.moveTo(cx - s * 0.09f, yy); p.lineTo(cx, yy - ch); p.lineTo(cx + s * 0.09f, yy); p.close(); c.drawPath(p, f)
                }
                f.shader = null
                Theme.glow(c, x, yy - s * 0.3f, s * 0.6f, Theme.CYAN, 0.5f)
            }
            2 -> { // sky temple
                f.color = 0xFFE8E0FF.toInt()
                c.drawRect(x - s * 0.4f, yy - s * 0.45f, x + s * 0.4f, yy, f)
                p.reset(); p.moveTo(x - s * 0.5f, yy - s * 0.45f); p.lineTo(x, yy - s * 0.8f); p.lineTo(x + s * 0.5f, yy - s * 0.45f); p.close(); c.drawPath(p, f)
                f.color = 0xFFB0A0E0.toInt()
                for (i in -1..1) c.drawRect(x + i * s * 0.22f - s * 0.04f, yy - s * 0.4f, x + i * s * 0.22f + s * 0.04f, yy, f)
                for (k in 0..1) {
                    f.color = 0xCCFFFFFF.toInt()
                    val cx = x + (if (k == 0) -s * 0.8f else s * 0.75f)
                    c.drawCircle(cx, yy - s * 0.15f, s * 0.14f, f); c.drawCircle(cx + s * 0.14f, yy - s * 0.2f, s * 0.18f, f); c.drawCircle(cx + s * 0.3f, yy - s * 0.14f, s * 0.12f, f)
                }
            }
            else -> { // moon forest
                for (i in -2..2) {
                    val tx = x + i * s * 0.26f
                    val th = s * (0.45f + rnd.nextFloat() * 0.3f)
                    f.color = 0xFF2A1450.toInt()
                    c.drawRect(tx - s * 0.03f, yy - th * 0.5f, tx + s * 0.03f, yy, f)
                    f.color = if (i % 2 == 0) 0xFF7A3CFF.toInt() else 0xFF2E9E6F.toInt()
                    c.drawCircle(tx, yy - th * 0.6f, s * 0.16f, f)
                    Theme.glow(c, tx, yy - th * 0.6f, s * 0.25f, f.color, 0.5f)
                }
                moon(c, x + s * 0.7f, yy - s * 0.9f, s * 0.15f)
            }
        }
        if (locked) {
            f.shader = null
            f.color = 0x880A0420.toInt()
            c.drawCircle(x, yy - s * 0.2f, s * 1.05f, f)
        }
    }

    /** A little decorative shadow bridge illustration (how-to-play & story). */
    fun bridgeIllustration(c: Canvas, x: Float, y: Float, s: Float, t: Float, formed: Float) {
        // two stone platforms
        stoneSlab(c, x - s * 1.2f, y, s * 0.7f, s * 0.35f)
        stoneSlab(c, x + s * 1.2f, y, s * 0.7f, s * 0.35f)
        if (formed > 0f) {
            f.shader = null
            f.color = Theme.withAlpha(Theme.SHADOW_FILL, 0.9f * formed)
            r.set(x - s * 0.75f, y - s * 0.12f, x + s * 0.75f, y + s * 0.12f)
            c.drawRect(r, f)
            st.shader = null
            st.strokeWidth = 3f
            st.color = Theme.withAlpha(Theme.SHADOW_EDGE, formed * (0.7f + 0.3f * sin(t * 4f)))
            c.drawLine(x - s * 0.75f, y - s * 0.12f, x + s * 0.75f, y - s * 0.12f, st)
            c.drawLine(x - s * 0.75f, y + s * 0.12f, x + s * 0.75f, y + s * 0.12f, st)
        }
    }

    fun stoneSlab(c: Canvas, cx: Float, cy: Float, hw: Float, hh: Float) {
        p.reset(); p.moveTo(cx - hw, cy); p.lineTo(cx, cy - hh); p.lineTo(cx + hw, cy); p.lineTo(cx, cy + hh); p.close()
        f.shader = LinearGradient(0f, cy - hh, 0f, cy + hh, 0xFFA89CD0.toInt(), 0xFF6E62A0.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(p, f)
        f.shader = null
        f.color = 0xFF4A3E78.toInt()
        p.reset(); p.moveTo(cx - hw, cy); p.lineTo(cx, cy + hh); p.lineTo(cx, cy + hh + hh * 0.6f); p.lineTo(cx - hw, cy + hh * 0.6f); p.close(); c.drawPath(p, f)
        f.color = 0xFF3A2E66.toInt()
        p.reset(); p.moveTo(cx + hw, cy); p.lineTo(cx, cy + hh); p.lineTo(cx, cy + hh + hh * 0.6f); p.lineTo(cx + hw, cy + hh * 0.6f); p.close(); c.drawPath(p, f)
    }
}
