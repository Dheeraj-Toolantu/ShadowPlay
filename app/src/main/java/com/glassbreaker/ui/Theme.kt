package com.glassbreaker.ui

import android.content.res.AssetManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface

/**
 * Visual identity: cinematic neon action. Dark navy/indigo surfaces, electric-cyan glass highlights,
 * hot orange-red action accents and bright gold coins. Oswald (bold condensed) for display text,
 * Nunito (rounded sans) for HUD and body labels.
 */
object Theme {
    const val BG = 0xFF0C0626.toInt()
    const val SURFACE = 0xFF111A3F.toInt()
    const val CARD = 0xFF18245A.toInt()
    const val CYAN = 0xFF29E6FF.toInt()
    const val BLUE = 0xFF3D7BFF.toInt()
    const val BORDER = 0xFFA77BFF.toInt()
    const val ORANGE = 0xFFFF7A1A.toInt()
    const val RED = 0xFFFF3B3B.toInt()
    const val GOLD = 0xFFFFC531.toInt()
    const val SUCCESS = 0xFF2BE38A.toInt()
    const val ALERT = 0xFFFF3B5C.toInt()
    const val PINK = 0xFFFF3DD8.toInt()
    const val PURPLE = 0xFF8B5CFF.toInt()
    const val TEXT = 0xFFFFFFFF.toInt()
    const val TEXT_DIM = 0xFF9FB3E8.toInt()
    const val INK = 0xFF2A0E00.toInt()

    lateinit var titleFont: Typeface
    lateinit var headFont: Typeface
    lateinit var bodyFont: Typeface
    lateinit var bodyBold: Typeface

    fun init(assets: AssetManager) {
        titleFont = variable(assets, "fonts/Oswald.ttf", 700)
        headFont = variable(assets, "fonts/Oswald.ttf", 600)
        bodyFont = variable(assets, "fonts/Nunito.ttf", 700)
        bodyBold = variable(assets, "fonts/Nunito.ttf", 900)
    }

    private fun variable(assets: AssetManager, path: String, weight: Int): Typeface = try {
        Typeface.Builder(assets, path).setFontVariationSettings("'wght' $weight").build()
    } catch (e: Exception) {
        Typeface.DEFAULT_BOLD
    }

    // ---------------------------------------------------------------- paints
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val tmpRect = RectF()
    private val tmpPath = Path()

    // ---------------------------------------------------------------- shaders
    private val gradCache = HashMap<Long, LinearGradient>()
    private val gradMatrix = Matrix()
    private val gradVals = FloatArray(9).also { it[8] = 1f }

    private var linPaint: Paint? = null
    private var linAlpha = 255

    /**
     * Sets a two-stop linear gradient on [p], running from [c0] at (x0, y0) to [c1] at (x1, y1),
     * faded by [alpha]. One unit gradient per colour pair is cached and positioned with its local
     * matrix, so per-frame drawing allocates no new shader objects.
     *
     * Like a freshly built gradient, the result is also scaled by the alpha the paint already has
     * (the art was tuned with that). Call [endLinear] after drawing to clear the shader and put the
     * paint's alpha back.
     */
    fun linear(p: Paint, x0: Float, y0: Float, x1: Float, y1: Float, c0: Int, c1: Int, alpha: Float = 1f) {
        val key = (c0.toLong() shl 32) or (c1.toLong() and 0xFFFFFFFFL)
        var g = gradCache[key]
        if (g == null) {
            if (gradCache.size >= 512) gradCache.clear()
            g = LinearGradient(0f, 0f, 1f, 0f, c0, c1, Shader.TileMode.CLAMP)
            gradCache[key] = g
        }
        var dx = x1 - x0
        var dy = y1 - y0
        if (dx * dx + dy * dy < 1e-8f) { dx = 0f; dy = 1e-4f }
        // maps the unit axis (0,0)→(1,0) onto (x0,y0)→(x1,y1); the perpendicular axis follows
        val v = gradVals
        v[0] = dx; v[1] = -dy; v[2] = x0
        v[3] = dy; v[4] = dx; v[5] = y0
        v[6] = 0f; v[7] = 0f
        gradMatrix.setValues(v)
        g.setLocalMatrix(gradMatrix)
        val prev = p.alpha
        p.shader = g
        p.alpha = (prev * alpha.coerceIn(0f, 1f)).toInt()
        linPaint = p
        linAlpha = prev
    }

    /** Clears the shader set by [linear] and restores the paint's previous alpha. */
    fun endLinear(p: Paint) {
        p.shader = null
        if (linPaint === p) { p.alpha = linAlpha; linPaint = null }
    }

    fun withAlpha(color: Int, a: Float): Int = Color.argb((Color.alpha(color) * a.coerceIn(0f, 1f)).toInt(), Color.red(color), Color.green(color), Color.blue(color))

    fun lerpColor(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        return Color.argb(
            (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * k).toInt(),
            (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt(),
        )
    }

    fun shade(color: Int, f: Float): Int = Color.argb(
        Color.alpha(color),
        (Color.red(color) * f).toInt().coerceIn(0, 255),
        (Color.green(color) * f).toInt().coerceIn(0, 255),
        (Color.blue(color) * f).toInt().coerceIn(0, 255),
    )

    // ---------------------------------------------------------------- text
    enum class Font { TITLE, HEAD, BODY, BODY_BOLD }

    fun font(f: Font) = when (f) {
        Font.TITLE -> titleFont
        Font.HEAD -> headFont
        Font.BODY -> bodyFont
        Font.BODY_BOLD -> bodyBold
    }

    fun drawText(
        c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int = TEXT,
        font: Font = Font.HEAD, align: Paint.Align = Paint.Align.CENTER, outline: Int = 0, outlineW: Float = 0f, alpha: Float = 1f, skew: Float = 0f,
    ) {
        text.typeface = font(font)
        text.textSize = size
        text.textAlign = align
        text.shader = null
        text.textSkewX = skew
        if (outline != 0 && outlineW > 0f) {
            text.style = Paint.Style.STROKE
            text.strokeWidth = outlineW
            text.strokeJoin = Paint.Join.ROUND
            text.color = withAlpha(outline, alpha)
            c.drawText(s, x, y, text)
        }
        text.style = Paint.Style.FILL
        text.color = withAlpha(color, alpha)
        c.drawText(s, x, y, text)
        text.textSkewX = 0f
    }

    fun textWidth(s: String, size: Float, font: Font = Font.HEAD): Float {
        text.typeface = font(font)
        text.textSize = size
        return text.measureText(s)
    }

    /** Punchy display text: gradient fill, dark outline, optional coloured glow and italic skew. */
    fun drawPunch(
        c: Canvas, s: String, x: Float, y: Float, size: Float, top: Int, bottom: Int, outline: Int = 0xFF0A0620.toInt(),
        glow: Int = 0, alpha: Float = 1f, skew: Float = -0.18f, align: Paint.Align = Paint.Align.CENTER,
    ) {
        text.typeface = titleFont
        text.textSize = size
        text.textAlign = align
        text.textSkewX = skew
        text.shader = null
        if (glow != 0) {
            text.style = Paint.Style.STROKE
            text.strokeJoin = Paint.Join.ROUND
            text.strokeWidth = size * 0.32f
            text.color = withAlpha(glow, 0.22f * alpha)
            c.drawText(s, x, y, text)
        }
        text.style = Paint.Style.STROKE
        text.strokeJoin = Paint.Join.ROUND
        text.strokeWidth = size * 0.16f
        text.color = withAlpha(outline, alpha)
        c.drawText(s, x, y + size * 0.05f, text)
        text.style = Paint.Style.FILL
        linear(text, 0f, y - size * 0.75f, 0f, y + size * 0.05f, top, bottom, alpha)
        c.drawText(s, x, y, text)
        endLinear(text)
        text.textSkewX = 0f
    }

    /** Wraps text into lines that fit [maxW]. */
    fun wrap(s: String, size: Float, maxW: Float, font: Font = Font.BODY): List<String> {
        val words = s.split(' ')
        val lines = ArrayList<String>()
        var cur = ""
        for (w in words) {
            val t = if (cur.isEmpty()) w else "$cur $w"
            if (textWidth(t, size, font) > maxW && cur.isNotEmpty()) { lines.add(cur); cur = w } else cur = t
        }
        if (cur.isNotEmpty()) lines.add(cur)
        return lines
    }

    fun drawWrapped(c: Canvas, s: String, x: Float, y: Float, size: Float, maxW: Float, color: Int = TEXT, font: Font = Font.BODY, lineH: Float = 1.3f, align: Paint.Align = Paint.Align.CENTER, alpha: Float = 1f): Float {
        val lines = wrap(s, size, maxW, font)
        var yy = y
        for (l in lines) { drawText(c, l, x, yy, size, color, font, align, alpha = alpha); yy += size * lineH }
        return yy
    }

    // ---------------------------------------------------------------- shapes
    fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int, alpha: Float = 1f) {
        if (r <= 0.5f || alpha <= 0.01f) return
        fill.shader = RadialGradient(x, y, r, intArrayOf(withAlpha(color, alpha), withAlpha(color, alpha * 0.3f), 0), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, fill)
        fill.shader = null
    }

    /** Dark navy panel with an electric-blue luminous border (secondary surface / cards). */
    fun panel(
        c: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float = 22f, border: Int = BORDER,
        top: Int = 0xF02C1A6A.toInt(), bottom: Int = 0xF0130A3A.toInt(), alpha: Float = 1f, borderW: Float = 2.5f,
    ) {
        tmpRect.set(l, t + 5f, r, b + 7f)
        fill.shader = null
        fill.color = withAlpha(0x77000000, alpha)
        c.drawRoundRect(tmpRect, radius, radius, fill)
        tmpRect.set(l, t, r, b)
        linear(fill, 0f, t, 0f, b, top, bottom, alpha)
        c.drawRoundRect(tmpRect, radius, radius, fill)
        endLinear(fill)
        if (borderW > 0f) {
            stroke.shader = null
            stroke.strokeWidth = borderW + 6f
            stroke.color = withAlpha(border, 0.14f * alpha)
            c.drawRoundRect(tmpRect, radius, radius, stroke)
            stroke.strokeWidth = borderW
            linear(stroke, 0f, t, 0f, b, lerpColor(border, Color.WHITE, 0.35f), shade(border, 0.45f), alpha)
            c.drawRoundRect(tmpRect, radius, radius, stroke)
            endLinear(stroke)
        }
    }

    /** Translucent HUD card. */
    fun hudCard(c: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float = 18f, alpha: Float = 1f, border: Int = 0x88A77BFF.toInt()) {
        tmpRect.set(l, t, r, b)
        fill.shader = null
        fill.color = withAlpha(0xC0140A3A.toInt(), alpha)
        c.drawRoundRect(tmpRect, radius, radius, fill)
        stroke.shader = null
        stroke.strokeWidth = 2f
        stroke.color = withAlpha(border, alpha)
        c.drawRoundRect(tmpRect, radius, radius, stroke)
    }

    fun roundRect(c: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int) {
        tmpRect.set(l, t, r, b)
        fill.shader = null
        fill.color = color
        c.drawRoundRect(tmpRect, radius, radius, fill)
    }

    fun gradientRect(c: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float, top: Int, bottom: Int) {
        tmpRect.set(l, t, r, b)
        linear(fill, 0f, t, 0f, b, top, bottom)
        c.drawRoundRect(tmpRect, radius, radius, fill)
        endLinear(fill)
    }

    fun progressBar(c: Canvas, l: Float, t: Float, w: Float, h: Float, frac: Float, color: Int = CYAN, label: String? = null, alpha: Float = 1f) {
        tmpRect.set(l, t, l + w, t + h)
        fill.shader = null
        fill.color = withAlpha(0xFF050820.toInt(), alpha)
        c.drawRoundRect(tmpRect, h / 2, h / 2, fill)
        stroke.shader = null
        stroke.strokeWidth = 2f
        stroke.color = withAlpha(0x662FA8FF, alpha)
        c.drawRoundRect(tmpRect, h / 2, h / 2, stroke)
        val f = frac.coerceIn(0f, 1f)
        if (f > 0.01f) {
            val fw = (w - 4f) * f
            tmpRect.set(l + 2f, t + 2f, l + 2f + fw.coerceAtLeast(h - 4f), t + h - 2f)
            linear(fill, 0f, t, 0f, t + h, lerpColor(color, Color.WHITE, 0.4f), shade(color, 0.7f), alpha)
            c.drawRoundRect(tmpRect, (h - 4f) / 2, (h - 4f) / 2, fill)
            endLinear(fill)
        }
        if (label != null) drawText(c, label, l + w / 2, t + h * 0.74f, h * 0.7f, TEXT, Font.BODY_BOLD, outline = 0xFF050820.toInt(), outlineW = 3f, alpha = alpha)
    }

    fun starPath(path: Path, cx: Float, cy: Float, r: Float, inner: Float = 0.48f, points: Int = 5, rot: Float = -90f) {
        path.reset()
        val n = points * 2
        for (i in 0 until n) {
            val rr = if (i % 2 == 0) r else r * inner
            val a = Math.toRadians((rot + i * 360.0 / n)).toFloat()
            val px = cx + rr * kotlin.math.cos(a)
            val py = cy + rr * kotlin.math.sin(a)
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
    }

    private val starP = Path()

    fun star(c: Canvas, cx: Float, cy: Float, r: Float, filled: Boolean = true, alpha: Float = 1f) {
        starPath(starP, cx, cy, r)
        if (filled) linear(fill, 0f, cy - r, 0f, cy + r, 0xFFFFF3A8.toInt(), 0xFFFFA800.toInt(), alpha)
        else linear(fill, 0f, cy - r, 0f, cy + r, 0xFF2A3A78.toInt(), 0xFF141E48.toInt(), alpha)
        c.drawPath(starP, fill)
        endLinear(fill)
        stroke.strokeWidth = r * 0.12f
        stroke.color = withAlpha(if (filled) 0xFFB35C00.toInt() else 0xFF3D5AA8.toInt(), alpha)
        c.drawPath(starP, stroke)
    }

    fun coin(c: Canvas, cx: Float, cy: Float, r: Float, alpha: Float = 1f) {
        fill.shader = null
        fill.color = withAlpha(0xFFB36B00.toInt(), alpha)
        c.drawCircle(cx, cy + r * 0.12f, r, fill)
        linear(fill, 0f, cy - r, 0f, cy + r, 0xFFFFF4A0.toInt(), 0xFFFFB000.toInt(), alpha)
        c.drawCircle(cx, cy, r, fill)
        endLinear(fill)
        stroke.shader = null
        stroke.strokeWidth = r * 0.14f
        stroke.color = withAlpha(0xFFD98A00.toInt(), alpha)
        c.drawCircle(cx, cy, r * 0.66f, stroke)
        starPath(tmpPath, cx, cy, r * 0.45f)
        fill.color = withAlpha(0xFFFFF4B0.toInt(), alpha)
        c.drawPath(tmpPath, fill)
        fill.color = withAlpha(0xAAFFFFFF.toInt(), alpha)
        c.drawCircle(cx - r * 0.3f, cy - r * 0.32f, r * 0.18f, fill)
    }

    /** Coin balance badge. */
    fun coinBadge(c: Canvas, x: Float, y: Float, w: Float, h: Float, value: Int, alpha: Float = 1f) {
        tmpRect.set(x, y, x + w, y + h)
        fill.shader = null
        fill.color = withAlpha(0xCC060A22.toInt(), alpha)
        c.drawRoundRect(tmpRect, h / 2, h / 2, fill)
        stroke.shader = null
        stroke.strokeWidth = 2f
        stroke.color = withAlpha(0x99FFC531.toInt(), alpha)
        c.drawRoundRect(tmpRect, h / 2, h / 2, stroke)
        coin(c, x + h * 0.5f, y + h * 0.5f, h * 0.36f, alpha)
        drawText(c, "%,d".format(value), x + h * 0.95f + (w - h * 1.15f) / 2, y + h * 0.68f, h * 0.5f, TEXT, Font.BODY_BOLD, alpha = alpha)
    }
}
