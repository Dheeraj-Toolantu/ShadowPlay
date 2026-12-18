package com.glassbreaker.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.glassbreaker.ui.Theme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Flat, screen-space versions of the game's objects for menu illustrations (How to Play cards and
 * tiles): a night street with a perspective road, the delivery truck, barricades, glass panes,
 * cracked lava road and power-up orbs. Pixel coordinates; nothing is allocated per frame.
 */
object MiniArt {
    private val f = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val p = Path()
    private val r = RectF()
    private val SIDES = intArrayOf(-1, 1)
    private const val WHITE = 0xFFFFFFFF.toInt()
    const val TRUCK_RED = 0xFFE3262F.toInt()

    private fun shade(c: Int, k: Float) = Theme.lerpColor(c, 0xFF000000.toInt(), k)
    private fun tint(c: Int, k: Float) = Theme.lerpColor(c, WHITE, k)

    private fun vGrad(top: Float, bottom: Float, cTop: Int, cBottom: Int) {
        f.shader = null
        f.color = cBottom
        Theme.linear(f, 0f, top, 0f, bottom, cTop, cBottom)
    }

    private fun box(l: Float, t: Float, rt: Float, b: Float, rad: Float, col: Int, top: Int? = null) {
        r.set(l, t, rt, b)
        f.shader = null
        f.color = col
        if (top != null) Theme.linear(f, 0f, t, 0f, b, top, col)
        canvasRef.drawRoundRect(r, rad, rad, f)
        Theme.endLinear(f)
    }

    private lateinit var canvasRef: Canvas

    /**
     * Neon street at night: sky, skyline, and a three-lane road narrowing to the horizon.
     * Returns the horizon y; use [laneX]/[depth] to place things on the road.
     */
    fun street(c: Canvas, l: Float, t: Float, rt: Float, b: Float, road: Int = 0xFF2E3552.toInt(), line: Int = Theme.GOLD): Float {
        canvasRef = c
        val w = rt - l
        val h = b - t
        val hz = t + h * 0.36f
        val cx = (l + rt) / 2
        vGrad(t, hz, 0xFF2A1660.toInt(), 0xFFB0408A.toInt())
        c.drawRect(l, t, rt, hz, f)
        Theme.endLinear(f)
        f.color = 0xFF150F2E.toInt()
        c.drawRect(l, hz, rt, b, f)
        for (i in 0 until 8) {
            val bx = l + w * i / 8f
            val bh = h * (0.07f + ((i * 37) % 5) * 0.035f)
            f.color = if (i % 2 == 0) 0xFF1E1444.toInt() else 0xFF251A52.toInt()
            c.drawRect(bx, hz - bh, bx + w / 8f - 1.5f, hz, f)
            f.color = 0x88FFC531.toInt()
            c.drawRect(bx + w * 0.03f, hz - bh * 0.7f, bx + w * 0.045f, hz - bh * 0.6f, f)
        }
        p.reset()
        p.moveTo(cx - w * 0.07f, hz); p.lineTo(cx + w * 0.07f, hz); p.lineTo(cx + w * 0.62f, b); p.lineTo(cx - w * 0.62f, b); p.close()
        vGrad(hz, b, shade(road, 0.35f), road)
        c.drawPath(p, f)
        Theme.endLinear(f)
        s.shader = null; s.color = line; s.strokeWidth = w * 0.012f
        for (k in SIDES) c.drawLine(cx + k * w * 0.023f, hz, cx + k * w * 0.207f, b, s)
        s.color = Theme.withAlpha(0xFFFF4AE0.toInt(), 0.8f); s.strokeWidth = w * 0.008f
        for (k in SIDES) c.drawLine(cx + k * w * 0.07f, hz, cx + k * w * 0.62f, b, s)
        return hz
    }

    /** 0 at the horizon, 1 at the bottom edge: how big things look at screen y. */
    fun depth(y: Float, hz: Float, b: Float) = ((y - hz) / (b - hz)).coerceIn(0.05f, 1f)

    /** Screen x of lane -1/0/1 at screen y. */
    fun laneX(lane: Float, cx: Float, w: Float, y: Float, hz: Float, b: Float): Float {
        val q = (y - hz) / (b - hz)
        return cx + lane * (w * 0.047f + w * 0.367f * q)
    }

    /** Red delivery truck seen head-on: cargo box, cab, windscreen, grille, headlights, bumper. [w] is the cab width. */
    fun truck(c: Canvas, cx: Float, bottom: Float, w: Float, cargo: Int = 0xFFF2F4FA.toInt()) {
        canvasRef = c
        val h = w * 0.95f
        // cargo box behind the cab, with a livery stripe
        box(cx - w * 0.56f, bottom - h * 1.55f, cx + w * 0.56f, bottom - h * 0.5f, w * 0.05f, shade(cargo, 0.12f), cargo)
        f.color = TRUCK_RED
        c.drawRect(cx - w * 0.56f, bottom - h * 1.3f, cx + w * 0.56f, bottom - h * 1.22f, f)
        // wheels
        for (sd in SIDES) box(cx + sd * w * 0.36f - w * 0.1f, bottom - h * 0.2f, cx + sd * w * 0.36f + w * 0.1f, bottom, w * 0.03f, 0xFF0A0A12.toInt())
        // cab
        box(cx - w / 2, bottom - h, cx + w / 2, bottom - h * 0.12f, w * 0.08f, shade(TRUCK_RED, 0.25f), tint(TRUCK_RED, 0.15f))
        // windscreen with a sheen
        p.reset()
        p.moveTo(cx - w * 0.43f, bottom - h * 0.56f); p.lineTo(cx + w * 0.43f, bottom - h * 0.56f)
        p.lineTo(cx + w * 0.39f, bottom - h * 0.92f); p.lineTo(cx - w * 0.39f, bottom - h * 0.92f); p.close()
        vGrad(bottom - h * 0.92f, bottom - h * 0.56f, 0xFF9AD8FF.toInt(), 0xFF173058.toInt())
        c.drawPath(p, f)
        Theme.endLinear(f)
        s.shader = null; s.color = 0xFF15161C.toInt(); s.strokeWidth = w * 0.035f
        c.drawPath(p, s)
        p.reset()
        p.moveTo(cx - w * 0.22f, bottom - h * 0.91f); p.lineTo(cx - w * 0.08f, bottom - h * 0.91f)
        p.lineTo(cx - w * 0.26f, bottom - h * 0.57f); p.lineTo(cx - w * 0.4f, bottom - h * 0.57f); p.close()
        f.color = 0x44FFFFFF
        c.drawPath(p, f)
        // grille
        r.set(cx - w * 0.27f, bottom - h * 0.48f, cx + w * 0.27f, bottom - h * 0.24f)
        f.color = 0xFF15171F.toInt(); c.drawRoundRect(r, w * 0.03f, w * 0.03f, f)
        s.color = 0xFFC9D1DE.toInt(); s.strokeWidth = w * 0.022f
        c.drawRoundRect(r, w * 0.03f, w * 0.03f, s)
        for (q in 1..3) { val yy = r.top + r.height() * q / 4f; c.drawLine(r.left + w * 0.03f, yy, r.right - w * 0.03f, yy, s) }
        // headlights with a glow
        for (sd in SIDES) {
            val lx = cx + sd * w * 0.38f
            val ly = bottom - h * 0.36f
            Textures.drawGlow(c, lx, ly, w * 0.3f, 0xFFFFF2C0.toInt(), 0.8f)
            f.color = 0xFFFFF8E0.toInt()
            r.set(lx - w * 0.07f, ly - w * 0.055f, lx + w * 0.07f, ly + w * 0.055f)
            c.drawRoundRect(r, w * 0.03f, w * 0.03f, f)
        }
        // bumper
        box(cx - w * 0.53f, bottom - h * 0.2f, cx + w * 0.53f, bottom - h * 0.08f, w * 0.03f, 0xFF5A6070.toInt(), 0xFFDDE3EC.toInt())
    }

    /** Car seen from behind: body, rear window, tail lights, wheels. [w] is its width. */
    fun car(c: Canvas, cx: Float, bottom: Float, w: Float, col: Int = 0xFF2A8AFF.toInt()) {
        canvasRef = c
        val h = w * 0.62f
        for (sd in SIDES) box(cx + sd * w * 0.34f - w * 0.09f, bottom - h * 0.25f, cx + sd * w * 0.34f + w * 0.09f, bottom, w * 0.03f, 0xFF0A0A12.toInt())
        box(cx - w * 0.36f, bottom - h, cx + w * 0.36f, bottom - h * 0.55f, w * 0.1f, shade(col, 0.2f), tint(col, 0.2f))
        box(cx - w * 0.28f, bottom - h * 0.93f, cx + w * 0.28f, bottom - h * 0.62f, w * 0.06f, 0xFF173058.toInt(), 0xFF6AA8E0.toInt())
        box(cx - w / 2, bottom - h * 0.62f, cx + w / 2, bottom - h * 0.15f, w * 0.08f, shade(col, 0.35f), col)
        for (sd in SIDES) {
            val lx = cx + sd * w * 0.36f
            Textures.drawGlow(c, lx, bottom - h * 0.45f, w * 0.22f, 0xFFFF2A3A.toInt(), 0.8f)
            box(lx - w * 0.09f, bottom - h * 0.52f, lx + w * 0.09f, bottom - h * 0.4f, w * 0.02f, 0xFFFF4A5A.toInt())
        }
        box(cx - w * 0.12f, bottom - h * 0.36f, cx + w * 0.12f, bottom - h * 0.24f, w * 0.01f, 0xFFF2F4FF.toInt())
    }

    /** Barricade: two posts and a yellow/red striped bar between [l] and [rt], bar top at [top]. */
    fun barricade(c: Canvas, l: Float, top: Float, rt: Float, barH: Float, floor: Float) {
        canvasRef = c
        val pw = barH * 0.35f
        for (x in floatArrayOf(l + pw, rt - pw)) box(x - pw / 2, top, x + pw / 2, floor, pw * 0.3f, 0xFF3A3F52.toInt(), 0xFF8A94B8.toInt())
        r.set(l, top, rt, top + barH)
        c.save()
        c.clipRect(r)
        f.shader = null
        f.color = Theme.GOLD
        c.drawRect(r, f)
        f.color = 0xFFE8202A.toInt()
        var x = l - barH
        while (x < rt) {
            p.reset()
            p.moveTo(x, top + barH); p.lineTo(x + barH * 0.6f, top + barH); p.lineTo(x + barH * 1.6f, top); p.lineTo(x + barH, top); p.close()
            c.drawPath(p, f)
            x += barH * 1.2f
        }
        c.restore()
        s.shader = null; s.color = 0xFF1A1A22.toInt(); s.strokeWidth = barH * 0.08f
        c.drawRect(r, s)
        // warning lamps
        for (x2 in floatArrayOf(l + pw, rt - pw)) {
            Textures.drawGlow(c, x2, top - barH * 0.3f, barH * 1.1f, Theme.ORANGE, 0.8f)
            f.color = 0xFFFFD060.toInt(); c.drawCircle(x2, top - barH * 0.3f, barH * 0.22f, f)
        }
    }

    /**
     * Bright blue glass pane; [crack] 0..1 grows a starburst from the impact point ([ix], [iy] as
     * fractions of the pane).
     */
    fun glass(c: Canvas, l: Float, t: Float, rt: Float, b: Float, crack: Float, ix: Float = 0.55f, iy: Float = 0.45f, boss: Boolean = false) {
        canvasRef = c
        val w = rt - l
        val h = b - t
        Textures.drawGlow(c, (l + rt) / 2, (t + b) / 2, w * 0.9f, if (boss) 0xFFFF4AE0.toInt() else Theme.CYAN, 0.45f)
        box(l, t, rt, b, w * 0.04f, if (boss) 0xCC7A2AD8.toInt() else 0xCC1E8CFF.toInt(), if (boss) 0xEEE0A8FF.toInt() else 0xEE9AF4FF.toInt())
        // diagonal sheen
        p.reset()
        p.moveTo(l + w * 0.1f, t); p.lineTo(l + w * 0.3f, t); p.lineTo(l, t + h * 0.45f); p.lineTo(l, t + h * 0.2f); p.close()
        f.color = 0x55FFFFFF
        c.drawPath(p, f)
        s.shader = null; s.color = WHITE; s.strokeWidth = w * 0.03f
        r.set(l, t, rt, b)
        c.drawRoundRect(r, w * 0.04f, w * 0.04f, s)
        if (crack > 0f) {
            val px = l + w * ix
            val py = t + h * iy
            s.strokeWidth = w * 0.018f
            for (q in 0 until 9) {
                val a = q * (2f * PI.toFloat() / 9f) + 0.3f
                val len = (0.35f + (q * 37 % 5) * 0.06f) * w * crack
                val mx = px + cos(a + 0.15f) * len * 0.5f
                val my = py + sin(a + 0.15f) * len * 0.5f
                c.drawLine(px, py, mx, my, s)
                c.drawLine(mx, my, px + cos(a) * len, py + sin(a) * len, s)
            }
            s.strokeWidth = w * 0.012f
            c.drawCircle(px, py, w * 0.12f * crack, s)
            Textures.drawGlow(c, px, py, w * 0.25f, WHITE, crack)
        }
    }

    /** Broken road slab glowing with lava through zig-zag cracks. */
    fun lavaRoad(c: Canvas, l: Float, t: Float, rt: Float, b: Float, time: Float) {
        canvasRef = c
        val w = rt - l
        val h = b - t
        box(l, t, rt, b, w * 0.06f, 0xFF242838.toInt(), 0xFF3A4058.toInt())
        val pulse = 0.75f + 0.25f * sin(time * 4f)
        Textures.drawGlow(c, (l + rt) / 2, (t + b) / 2, w * 0.6f, 0xFFFF5A1A.toInt(), 0.7f * pulse)
        s.shader = null
        for (pass in 0..1) {
            s.color = if (pass == 0) Theme.withAlpha(0xFFFF4A1A.toInt(), pulse) else 0xFFFFE08A.toInt()
            s.strokeWidth = if (pass == 0) w * 0.07f else w * 0.025f
            p.reset()
            p.moveTo(l + w * 0.08f, t + h * 0.3f); p.lineTo(l + w * 0.3f, t + h * 0.45f); p.lineTo(l + w * 0.45f, t + h * 0.32f)
            p.lineTo(l + w * 0.62f, t + h * 0.6f); p.lineTo(l + w * 0.9f, t + h * 0.5f)
            p.moveTo(l + w * 0.45f, t + h * 0.32f); p.lineTo(l + w * 0.5f, t + h * 0.08f)
            p.moveTo(l + w * 0.62f, t + h * 0.6f); p.lineTo(l + w * 0.55f, t + h * 0.92f)
            c.drawPath(p, s)
        }
    }

    /** Glowing power-up orb with its icon. */
    fun orb(c: Canvas, cx: Float, cy: Float, rad: Float, col: Int, icon: com.glassbreaker.ui.Icon) {
        canvasRef = c
        Textures.drawGlow(c, cx, cy, rad * 2.2f, col, 0.55f)
        vGrad(cy - rad, cy + rad, tint(col, 0.5f), shade(col, 0.45f))
        c.drawCircle(cx, cy, rad, f)
        Theme.endLinear(f)
        s.shader = null; s.color = WHITE; s.strokeWidth = rad * 0.1f
        c.drawCircle(cx, cy, rad, s)
        com.glassbreaker.ui.Icons.draw(c, icon, cx, cy, rad * 1.1f, WHITE)
    }

    /** Hand with a swipe trail: [dx]/[dy] is the direction, [k] 0..1 the progress along it. */
    fun swipe(c: Canvas, x0: Float, y0: Float, dx: Float, dy: Float, len: Float, k: Float, col: Int = Theme.CYAN) {
        s.shader = null
        s.strokeWidth = len * 0.09f
        s.color = Theme.withAlpha(col, 0.85f * (1f - k * 0.6f))
        c.drawLine(x0, y0, x0 + dx * len * k, y0 + dy * len * k, s)
        // arrow head at the far end
        val ex = x0 + dx * len; val ey = y0 + dy * len
        val a = len * 0.16f
        s.color = col
        c.drawLine(ex, ey, ex - dx * a - dy * a, ey - dy * a - dx * a, s)
        c.drawLine(ex, ey, ex - dx * a + dy * a, ey - dy * a + dx * a, s)
        com.glassbreaker.ui.Icons.draw(c, com.glassbreaker.ui.Icon.TAP, x0 + dx * len * k + len * 0.08f, y0 + dy * len * k + len * 0.28f, len * 0.62f, WHITE)
    }

    /** Expanding tap rings. */
    fun tapRing(c: Canvas, x: Float, y: Float, rad: Float, k: Float) {
        s.shader = null
        for (q in 0 until 2) {
            val kk = (k + q * 0.5f) % 1f
            s.strokeWidth = rad * 0.12f * (1f - kk)
            s.color = Theme.withAlpha(Theme.ORANGE, 1f - kk)
            c.drawCircle(x, y, rad * (0.3f + kk), s)
        }
    }
}
