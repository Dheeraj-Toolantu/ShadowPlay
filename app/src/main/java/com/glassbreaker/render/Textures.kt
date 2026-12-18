package com.glassbreaker.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.glassbreaker.core.BallDef
import com.glassbreaker.core.Catalog
import com.glassbreaker.core.Scenery
import com.glassbreaker.core.WorldDef
import com.glassbreaker.ui.Theme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Procedurally painted, cached bitmaps: backdrops, facades and sprites (no image assets). */
object Textures {
    private val f = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val r = RectF()
    private val p = Path()
    private val backdrops = HashMap<String, Bitmap>()
    private val facades = HashMap<String, List<Bitmap>>()
    private var coinFrames: List<Bitmap>? = null
    private val balls = HashMap<String, Bitmap>()
    private var glowBmp: Bitmap? = null
    private val tints = android.util.SparseArray<PorterDuffColorFilter>() // int keys: no boxing per glow
    val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    fun clear() { backdrops.clear() }

    // ------------------------------------------------------------------ sprites
    fun glow(): Bitmap = glowBmp ?: Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b)
        f.shader = RadialGradient(32f, 32f, 32f, intArrayOf(0xFFFFFFFF.toInt(), 0x66FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(32f, 32f, 32f, f)
        f.shader = null
        glowBmp = b
    }

    fun tint(color: Int): PorterDuffColorFilter =
        tints.get(color) ?: PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN).also { tints.put(color, it) }

    /** Draws a tinted soft glow centred at (x, y). */
    fun drawGlow(c: Canvas, x: Float, y: Float, radius: Float, color: Int, alpha: Float) {
        if (radius < 1f || alpha <= 0.01f) return
        bmpPaint.colorFilter = tint(color)
        bmpPaint.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
        r.set(x - radius, y - radius, x + radius, y + radius)
        c.drawBitmap(glow(), null, r, bmpPaint)
        bmpPaint.colorFilter = null
        bmpPaint.alpha = 255
    }

    fun coinFrames(): List<Bitmap> = coinFrames ?: List(12) { i ->
        val b = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888)
        f.reset(); f.isAntiAlias = true
        val c = Canvas(b)
        val a = i / 12f * 2f * PI.toFloat()
        val w = kotlin.math.abs(cos(a)).coerceAtLeast(0.12f)
        val cx = 36f; val cy = 36f; val rad = 30f
        // edge (thickness)
        f.shader = null
        f.color = 0xFFB86A00.toInt()
        r.set(cx - rad * w - 4f * (1 - w), cy - rad, cx + rad * w + 4f * (1 - w), cy + rad)
        c.drawOval(r, f)
        r.set(cx - rad * w, cy - rad, cx + rad * w, cy + rad)
        f.shader = LinearGradient(0f, cy - rad, 0f, cy + rad, 0xFFFFF6A8.toInt(), 0xFFFFA500.toInt(), Shader.TileMode.CLAMP)
        c.drawOval(r, f)
        f.shader = null
        s.strokeWidth = 4f
        s.color = 0xFFD98200.toInt()
        r.set(cx - rad * w * 0.68f, cy - rad * 0.68f, cx + rad * w * 0.68f, cy + rad * 0.68f)
        c.drawOval(r, s)
        if (w > 0.3f) { // embossed star
            c.save()
            c.scale(w, 1f, cx, cy)
            Theme.starPath(p, cx, cy + 1.5f, rad * 0.5f)
            f.color = 0xFFC86E00.toInt(); c.drawPath(p, f)
            Theme.starPath(p, cx, cy, rad * 0.5f)
            f.shader = LinearGradient(0f, cy - rad * 0.5f, 0f, cy + rad * 0.5f, 0xFFFFF8C8.toInt(), 0xFFFFB800.toInt(), Shader.TileMode.CLAMP)
            c.drawPath(p, f); f.shader = null
            c.restore()
        }
        f.color = 0xCCFFFFFF.toInt()
        c.drawCircle(cx - rad * w * 0.35f, cy - rad * 0.4f, 4.5f, f)
        b
    }.also { coinFrames = it }

    fun ball(def: BallDef): Bitmap = balls.getOrPut(def.id) {
        val b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        f.shader = RadialGradient(24f, 22f, 40f, intArrayOf(0xFFFFFFFF.toInt(), def.light, def.dark, Theme.shade(def.dark, 0.5f)), floatArrayOf(0f, 0.18f, 0.75f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(32f, 32f, 29f, f)
        // reflected horizon band
        f.shader = LinearGradient(0f, 34f, 0f, 46f, Theme.withAlpha(def.trail, 0.0f), Theme.withAlpha(def.trail, 0.55f), Shader.TileMode.CLAMP)
        r.set(8f, 34f, 56f, 50f)
        c.drawOval(r, f)
        f.shader = null
        f.color = 0xEEFFFFFF.toInt()
        c.drawCircle(22f, 20f, 6f, f)
        if (def.id == "magma" || def.id == "plasma") {
            s.strokeWidth = 2.5f
            s.color = Theme.withAlpha(def.trail, 0.9f)
            c.drawLine(20f, 40f, 32f, 30f, s); c.drawLine(32f, 30f, 44f, 38f, s); c.drawLine(32f, 30f, 34f, 16f, s)
        }
        if (def.id == "prism") {
            val cols = intArrayOf(0xFFFF4D6A.toInt(), 0xFFFFC531.toInt(), 0xFF2BE38A.toInt(), 0xFF29E6FF.toInt(), 0xFF8B5CFF.toInt())
            for ((i, col) in cols.withIndex()) { s.color = Theme.withAlpha(col, 0.6f); s.strokeWidth = 3f; r.set(10f + i * 2, 10f + i * 2, 54f - i * 2, 54f - i * 2); c.drawArc(r, 200f, 60f, false, s) }
        }
        b
    }

    // ------------------------------------------------------------------ facades
    fun facades(w: WorldDef): List<Bitmap> = facades.getOrPut(w.id) { List(4) { i -> facade(w, i) } }

    private fun facade(w: WorldDef, v: Int): Bitmap {
        val bw = 128; val bh = 256
        val b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val rnd = Random(w.id.hashCode() * 31 + v)
        when (w.scenery) {
            Scenery.CITY, Scenery.BRIDGE -> {
                val base = if (w.scenery == Scenery.CITY) intArrayOf(0xFF151A3A.toInt(), 0xFF1D1440.toInt(), 0xFF0E1E36.toInt(), 0xFF22183E.toInt())[v]
                else intArrayOf(0xFF1E0A32.toInt(), 0xFF2A0C3A.toInt(), 0xFF140A2A.toInt(), 0xFF240A30.toInt())[v]
                f.shader = LinearGradient(0f, 0f, 0f, bh.toFloat(), Theme.lerpColor(base, 0xFF000000.toInt(), 0.1f), Theme.lerpColor(base, 0xFF000000.toInt(), 0.45f), Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), f)
                f.shader = null
                val cols = 4 + v % 3
                val rows = 14 + v * 2
                val cw = bw / cols.toFloat()
                val rh = bh / rows.toFloat()
                val warm = if (w.scenery == Scenery.CITY) intArrayOf(0xFFFFD27A.toInt(), 0xFF7AE8FF.toInt(), 0xFFFF9AE0.toInt()) else intArrayOf(0xFFFF6AE0.toInt(), 0xFF6AF0FF.toInt(), 0xFFFFB070.toInt())
                for (yy in 0 until rows) for (xx in 0 until cols) {
                    val lit = rnd.nextFloat() < 0.42f
                    f.color = if (lit) Theme.withAlpha(warm[rnd.nextInt(warm.size)], 0.55f + rnd.nextFloat() * 0.45f) else 0xFF0A0C1C.toInt()
                    c.drawRect(xx * cw + cw * 0.18f, yy * rh + rh * 0.22f, (xx + 1) * cw - cw * 0.18f, (yy + 1) * rh - rh * 0.18f, f)
                }
                if (v % 2 == 0) { // vertical neon trim
                    f.color = Theme.withAlpha(if (v == 0) w.neonA else w.neonB, 0.9f)
                    c.drawRect(0f, 0f, 3f, bh.toFloat(), f); c.drawRect(bw - 3f, 0f, bw.toFloat(), bh.toFloat(), f)
                }
                f.color = Theme.withAlpha(w.neonB, 0.85f)
                c.drawRect(0f, 0f, bw.toFloat(), 3f, f)
            }
            Scenery.TEMPLE -> {
                f.shader = LinearGradient(0f, 0f, 0f, bh.toFloat(), 0xFF7A5A48.toInt(), 0xFF3A2820.toInt(), Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), f)
                f.shader = null
                s.strokeWidth = 2f
                s.color = 0x66221410
                var yy = 0f
                var row = 0
                while (yy < bh) {
                    c.drawLine(0f, yy, bw.toFloat(), yy, s)
                    var xx = if (row % 2 == 0) 0f else 20f
                    while (xx < bw) { c.drawLine(xx, yy, xx, yy + 18f, s); xx += 40f }
                    yy += 18f; row++
                }
                // carved arch / window
                f.color = 0xFF1E120C.toInt()
                r.set(34f, 70f + v * 10, 94f, 200f)
                c.drawRoundRect(r, 30f, 30f, f)
                f.color = Theme.withAlpha(0xFFFFB347.toInt(), 0.75f)
                r.set(48f, 130f + v * 6, 80f, 196f)
                c.drawRoundRect(r, 16f, 16f, f)
                s.color = 0xAAFFD28A.toInt(); s.strokeWidth = 3f
                c.drawLine(10f, 40f, 118f, 40f, s)
            }
            Scenery.FROZEN -> {
                f.shader = LinearGradient(0f, 0f, bw.toFloat(), bh.toFloat(), 0xFFE8F6FF.toInt(), 0xFF5A8AC8.toInt(), Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), f)
                f.shader = null
                s.strokeWidth = 2f
                for (k in 0 until 14) {
                    s.color = Theme.withAlpha(if (k % 2 == 0) 0xFFFFFFFF.toInt() else 0xFF2A5A9A.toInt(), 0.35f)
                    val x0 = rnd.nextFloat() * bw
                    c.drawLine(x0, 0f, x0 + rnd.nextFloat() * 40f - 20f, bh.toFloat(), s)
                }
                f.color = 0xEEFFFFFF.toInt()
                c.drawRect(0f, 0f, bw.toFloat(), 14f, f)
            }
            Scenery.SPACE -> {
                f.shader = LinearGradient(0f, 0f, 0f, bh.toFloat(), 0xFF3A4260.toInt(), 0xFF1A1F30.toInt(), Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), f)
                f.shader = null
                s.strokeWidth = 2f
                s.color = 0x55000000
                for (k in 0..4) c.drawLine(0f, k * 52f + 10f, bw.toFloat(), k * 52f + 10f, s)
                c.drawLine(64f, 0f, 64f, bh.toFloat(), s)
                f.color = Theme.withAlpha(w.neonA, 0.9f)
                for (k in 0..4) c.drawRect(8f, k * 52f + 24f, 56f, k * 52f + 29f, f)
                f.color = Theme.withAlpha(w.neonB, 0.7f)
                for (k in 0..4) c.drawRect(72f, k * 52f + 34f, 120f, k * 52f + 37f, f)
                f.color = 0xFF8A93B0.toInt()
                for (k in 0..4) { c.drawCircle(6f, k * 52f + 14f, 2f, f); c.drawCircle(122f, k * 52f + 14f, 2f, f) }
            }
        }
        return b
    }

    // ------------------------------------------------------------------ backdrops
    /** Sky, celestial body and distant silhouettes for a world; wider than the screen for parallax. */
    fun backdrop(w: WorldDef, width: Float, horizon: Float, px: Float): Bitmap {
        val key = "${w.id}_${width.toInt()}_${horizon.toInt()}_${(px * 10).toInt()}"
        return backdrops[key] ?: run {
            // Only a handful of backdrops are live at once (current world, menu previews); drop
            // stale ones so a long session never piles up full-width bitmaps.
            if (backdrops.size >= 8) backdrops.clear()
            val bw = width + 160f
            val bh = horizon + 60f
            val b = Bitmap.createBitmap((bw * px).toInt().coerceAtLeast(1), (bh * px).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            c.scale(px, px)
            paintBackdrop(c, w, bw, bh, horizon)
            backdrops[key] = b
            b
        }
    }

    private fun paintBackdrop(c: Canvas, w: WorldDef, bw: Float, bh: Float, hz: Float) {
        val rnd = Random(w.id.hashCode())
        f.reset(); f.isAntiAlias = true
        f.shader = LinearGradient(0f, 0f, 0f, hz, intArrayOf(w.skyTop, w.skyMid, w.skyLow), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, bw, bh, f)
        f.shader = null
        // stars
        val starCount = when (w.scenery) { Scenery.SPACE -> 260; Scenery.TEMPLE -> 40; Scenery.CITY -> 50; else -> 140 }
        for (i in 0 until starCount) {
            val sx = rnd.nextFloat() * bw
            val sy = rnd.nextFloat() * hz * (if (w.scenery == Scenery.SPACE) 1f else 0.7f)
            f.color = Theme.withAlpha(0xFFFFFFFF.toInt(), 0.25f + rnd.nextFloat() * 0.7f)
            c.drawCircle(sx, sy, 0.6f + rnd.nextFloat() * 1.5f, f)
        }
        when (w.scenery) {
            Scenery.CITY -> {
                // sunset: low sun, glowing cloud streaks, layered purple skyline with warm windows
                Theme.glow(c, bw * 0.5f, hz * 0.9f, 420f, 0xFFFF9A40.toInt(), 0.75f)
                f.shader = RadialGradient(bw * 0.5f, hz * 0.84f, 95f, 0xFFFFF0B0.toInt(), 0xFFFF7A3A.toInt(), Shader.TileMode.CLAMP)
                c.drawCircle(bw * 0.5f, hz * 0.84f, 90f, f)
                f.shader = null
                for (k in 0 until 7) {
                    val cy = hz * (0.18f + k * 0.09f) + rnd.nextFloat() * 20f
                    val cx = rnd.nextFloat() * bw
                    val cw = 180f + rnd.nextFloat() * 260f
                    f.shader = LinearGradient(cx - cw / 2, 0f, cx + cw / 2, 0f, intArrayOf(0, Theme.withAlpha(if (k > 3) 0xFFFFB070.toInt() else 0xFFE070C0.toInt(), 0.55f), 0), null, Shader.TileMode.CLAMP)
                    r.set(cx - cw / 2, cy, cx + cw / 2, cy + 10f + rnd.nextFloat() * 14f)
                    c.drawRoundRect(r, 12f, 12f, f)
                }
                f.shader = null
                skyline(c, rnd, bw, hz, 0.7f, 0xFF5A2A72.toInt(), 0.25f, w)
                glowBand(c, bw, hz, 0xFFFF7A3A.toInt(), 0.35f)
                skyline(c, rnd, bw, hz, 0.42f, 0xFF2A1240.toInt(), 0.7f, w)
            }
            Scenery.TEMPLE -> {
                Theme.glow(c, bw * 0.5f, hz * 0.86f, 260f, 0xFFFFB347.toInt(), 0.6f)
                f.color = 0xFFFFD08A.toInt()
                c.drawCircle(bw * 0.5f, hz * 0.86f, 70f, f)
                mountains(c, rnd, bw, hz, 0.55f, 0xFF6A3038.toInt(), 9)
                mountains(c, rnd, bw, hz, 0.38f, 0xFF3A1A22.toInt(), 13)
                pagodas(c, rnd, bw, hz)
                for (i in 0 until 26) {
                    val lx = rnd.nextFloat() * bw; val ly = rnd.nextFloat() * hz * 0.6f
                    Theme.glow(c, lx, ly, 10f, 0xFFFFA040.toInt(), 0.7f)
                    f.color = 0xFFFFD08A.toInt(); c.drawCircle(lx, ly, 2.2f, f)
                }
            }
            Scenery.FROZEN -> {
                aurora(c, bw, hz)
                moon(c, bw * 0.25f, hz * 0.22f, 36f, 0xFFFFFFFF.toInt(), 0xFFB8D8FF.toInt())
                mountains(c, rnd, bw, hz, 0.6f, 0xFF4A6A9A.toInt(), 7, snow = true)
                mountains(c, rnd, bw, hz, 0.38f, 0xFF2A4470.toInt(), 11, snow = true)
            }
            Scenery.SPACE -> {
                for (k in 0 until 3) {
                    val nx = rnd.nextFloat() * bw; val ny = rnd.nextFloat() * hz * 0.7f
                    Theme.glow(c, nx, ny, 200f + rnd.nextFloat() * 120f, intArrayOf(0xFFFF3DD8.toInt(), 0xFF3D7BFF.toInt(), 0xFF8B5CFF.toInt())[k], 0.22f)
                }
                planet(c, bw * 0.3f, hz * 0.42f, 120f)
                moon(c, bw * 0.82f, hz * 0.2f, 22f, 0xFFE0E6F4.toInt(), 0xFF6A7490.toInt())
                stationSilhouette(c, rnd, bw, hz)
            }
            Scenery.BRIDGE -> {
                synthSun(c, bw * 0.5f, hz * 0.7f, 130f)
                skyline(c, rnd, bw, hz, 0.62f, 0xFF3A0E50.toInt(), 0.2f, w)
                glowBand(c, bw, hz, w.neonA, 0.4f)
                skyline(c, rnd, bw, hz, 0.4f, 0xFF16062A.toInt(), 0.6f, w)
            }
        }
        // haze at the horizon line
        f.shader = LinearGradient(0f, hz - 70f, 0f, hz + 20f, 0, Theme.withAlpha(w.fog, 0.85f), Shader.TileMode.CLAMP)
        c.drawRect(0f, hz - 70f, bw, bh, f)
        f.shader = null
    }

    private fun moon(c: Canvas, x: Float, y: Float, rad: Float, light: Int, dark: Int) {
        Theme.glow(c, x, y, rad * 3.2f, light, 0.25f)
        f.shader = RadialGradient(x - rad * 0.3f, y - rad * 0.3f, rad * 1.3f, light, dark, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, rad, f)
        f.shader = null
        f.color = Theme.withAlpha(dark, 0.4f)
        c.drawCircle(x + rad * 0.3f, y + rad * 0.1f, rad * 0.18f, f)
        c.drawCircle(x - rad * 0.25f, y + rad * 0.35f, rad * 0.12f, f)
    }

    private fun glowBand(c: Canvas, bw: Float, hz: Float, col: Int, a: Float) {
        f.shader = LinearGradient(0f, hz * 0.6f, 0f, hz, 0, Theme.withAlpha(col, a), Shader.TileMode.CLAMP)
        c.drawRect(0f, hz * 0.6f, bw, hz, f)
        f.shader = null
    }

    private fun skyline(c: Canvas, rnd: Random, bw: Float, hz: Float, maxH: Float, col: Int, lit: Float, w: WorldDef) {
        var x = -10f
        while (x < bw) {
            val bwid = 24f + rnd.nextFloat() * 50f
            val h = hz * maxH * (0.25f + rnd.nextFloat() * 0.75f)
            f.color = col
            c.drawRect(x, hz - h, x + bwid, hz + 10f, f)
            if (rnd.nextFloat() < 0.25f) { // antenna / spire
                s.color = col; s.strokeWidth = 2f
                c.drawLine(x + bwid / 2, hz - h, x + bwid / 2, hz - h - 20f - rnd.nextFloat() * 30f, s)
                f.color = Theme.withAlpha(0xFFFF4D4D.toInt(), 0.9f)
                c.drawCircle(x + bwid / 2, hz - h - 22f, 1.8f, f)
            }
            if (lit > 0f) {
                for (k in 0 until (h / 9f).toInt()) for (j in 0 until (bwid / 8f).toInt()) {
                    if (rnd.nextFloat() < 0.22f * lit) {
                        f.color = Theme.withAlpha(if (rnd.nextBoolean()) 0xFFFFD27A.toInt() else w.neonA, 0.5f + rnd.nextFloat() * 0.4f)
                        c.drawRect(x + 3f + j * 8f, hz - h + 4f + k * 9f, x + 6f + j * 8f, hz - h + 8f + k * 9f, f)
                    }
                }
                if (rnd.nextFloat() < 0.3f) { // neon outline on roof
                    s.color = Theme.withAlpha(if (rnd.nextBoolean()) w.neonA else w.neonB, 0.8f); s.strokeWidth = 2f
                    c.drawLine(x, hz - h, x + bwid, hz - h, s)
                }
            }
            x += bwid + rnd.nextFloat() * 6f
        }
    }

    private fun mountains(c: Canvas, rnd: Random, bw: Float, hz: Float, maxH: Float, col: Int, peaks: Int, snow: Boolean = false) {
        p.reset()
        p.moveTo(-20f, hz + 10f)
        val pts = ArrayList<Pair<Float, Float>>()
        for (i in 0..peaks) {
            val x = -20f + (bw + 40f) * i / peaks
            val y = hz - hz * maxH * (0.35f + rnd.nextFloat() * 0.65f)
            pts.add(Pair(x, y))
            p.lineTo(x - (bw / peaks) * 0.5f, hz - hz * maxH * 0.25f * rnd.nextFloat())
            p.lineTo(x, y)
        }
        p.lineTo(bw + 20f, hz + 10f)
        p.close()
        f.shader = LinearGradient(0f, hz - hz * maxH, 0f, hz, Theme.lerpColor(col, 0xFFFFFFFF.toInt(), 0.12f), Theme.shade(col, 0.7f), Shader.TileMode.CLAMP)
        c.drawPath(p, f)
        f.shader = null
        if (snow) for ((x, y) in pts) {
            p.reset()
            p.moveTo(x, y); p.lineTo(x + 22f, y + 26f); p.lineTo(x + 8f, y + 20f); p.lineTo(x - 4f, y + 30f); p.lineTo(x - 20f, y + 24f); p.close()
            f.color = 0xEEF4FAFF.toInt()
            c.drawPath(p, f)
        }
    }

    private fun pagodas(c: Canvas, rnd: Random, bw: Float, hz: Float) {
        for (k in 0 until 4) {
            val x = bw * (0.12f + k * 0.26f) + rnd.nextFloat() * 30f
            val base = hz - 6f
            f.color = 0xFF24101A.toInt()
            var w = 60f
            var y = base
            for (tier in 0 until 4) {
                c.drawRect(x - w * 0.32f, y - 22f, x + w * 0.32f, y, f)
                p.reset(); p.moveTo(x - w * 0.62f, y - 20f); p.lineTo(x + w * 0.62f, y - 20f); p.lineTo(x + w * 0.4f, y - 32f); p.lineTo(x - w * 0.4f, y - 32f); p.close()
                c.drawPath(p, f)
                Theme.glow(c, x, y - 10f, 8f, 0xFFFFA040.toInt(), 0.8f)
                y -= 32f; w *= 0.8f
            }
            s.color = 0xFF24101A.toInt(); s.strokeWidth = 2f
            c.drawLine(x, y, x, y - 18f, s)
        }
    }

    private fun aurora(c: Canvas, bw: Float, hz: Float) {
        val cols = intArrayOf(0xFF2BE38A.toInt(), 0xFF29E6FF.toInt(), 0xFFB98CFF.toInt())
        for (k in 0 until 3) {
            p.reset()
            val base = hz * (0.18f + k * 0.12f)
            p.moveTo(0f, base)
            var x = 0f
            while (x <= bw) { p.lineTo(x, base + sin(x * 0.012f + k * 2f) * 30f); x += 20f }
            x = bw
            while (x >= 0f) { p.lineTo(x, base + 90f + sin(x * 0.01f + k) * 20f); x -= 20f }
            p.close()
            f.shader = LinearGradient(0f, base, 0f, base + 100f, Theme.withAlpha(cols[k], 0.4f), 0, Shader.TileMode.CLAMP)
            c.drawPath(p, f)
            f.shader = null
        }
    }

    private fun planet(c: Canvas, x: Float, y: Float, rad: Float) {
        Theme.glow(c, x, y, rad * 1.8f, 0xFF3D7BFF.toInt(), 0.35f)
        f.shader = RadialGradient(x - rad * 0.4f, y - rad * 0.4f, rad * 1.5f, intArrayOf(0xFFFFC9A0.toInt(), 0xFFD9603A.toInt(), 0xFF3A1020.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, rad, f)
        f.shader = null
        s.strokeWidth = 2f
        for (k in 0 until 5) { s.color = Theme.withAlpha(0xFF7A2A1A.toInt(), 0.35f); c.drawLine(x - rad * 0.9f, y - rad * 0.5f + k * rad * 0.25f, x + rad * 0.9f, y - rad * 0.35f + k * rad * 0.25f, s) }
        s.strokeWidth = 7f
        s.color = 0x99FFE0C0.toInt()
        r.set(x - rad * 1.9f, y - rad * 0.32f, x + rad * 1.9f, y + rad * 0.32f)
        c.save(); c.rotate(-14f, x, y); c.drawOval(r, s); c.restore()
    }

    private fun stationSilhouette(c: Canvas, rnd: Random, bw: Float, hz: Float) {
        f.color = 0xFF0C1022.toInt()
        var x = 0f
        while (x < bw) {
            val h = 20f + rnd.nextFloat() * 60f
            c.drawRect(x, hz - h, x + 30f + rnd.nextFloat() * 40f, hz + 10f, f)
            if (rnd.nextFloat() < 0.4f) { f.color = Theme.withAlpha(0xFFFF7A1A.toInt(), 0.9f); c.drawCircle(x + 10f, hz - h + 6f, 2f, f); f.color = 0xFF0C1022.toInt() }
            x += 40f + rnd.nextFloat() * 50f
        }
    }

    private fun synthSun(c: Canvas, x: Float, y: Float, rad: Float) {
        Theme.glow(c, x, y, rad * 2.4f, 0xFFFF3DD8.toInt(), 0.35f)
        f.shader = LinearGradient(0f, y - rad, 0f, y + rad, 0xFFFFE070.toInt(), 0xFFFF2A8A.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, rad, f)
        f.shader = null
        f.color = 0xFF3A0A5A.toInt()
        for (k in 0 until 6) { val yy = y + rad * (0.1f + k * 0.15f); c.drawRect(x - rad, yy, x + rad, yy + 3f + k * 1.6f, f) }
    }

    fun worldsAll() = Catalog.worlds
}
