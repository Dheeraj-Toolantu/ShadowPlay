package com.shadowplay.ui

import android.content.res.AssetManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface

/** Design system from the UI board: colours, fonts and shared drawing helpers. */
object Theme {
    const val PRIMARY = 0xFFFFD64D.toInt()
    const val PRIMARY_DARK = 0xFFE89A0C.toInt()
    const val SECONDARY = 0xFF7A3CFF.toInt()
    const val ACCENT = 0xFFFF6A00.toInt()
    const val BACKGROUND = 0xFF1B0E3D.toInt()
    const val SURFACE = 0xFF2D1B5E.toInt()
    const val CARD = 0xFF3E2A7A.toInt()
    const val SUCCESS = 0xFF00E676.toInt()
    const val ALERT = 0xFFFF5252.toInt()
    const val BORDER = 0xFF8E6BFF.toInt()
    const val TEXT = 0xFFFFFFFF.toInt()
    const val TEXT_DIM = 0xFFC9B8F5.toInt()
    const val BROWN = 0xFF4A2300.toInt()
    const val SHADOW_FILL = 0xFF2A1670.toInt()
    const val SHADOW_EDGE = 0xFFB07CFF.toInt()
    const val CYAN = 0xFF4FE3FF.toInt()

    lateinit var titleFont: Typeface
    lateinit var headFont: Typeface
    lateinit var bodyFont: Typeface
    lateinit var bodyBold: Typeface

    fun init(assets: AssetManager) {
        titleFont = variable(assets, "fonts/Baloo2.ttf", 800)
        headFont = variable(assets, "fonts/Baloo2.ttf", 700)
        bodyFont = variable(assets, "fonts/Nunito.ttf", 600)
        bodyBold = variable(assets, "fonts/Nunito.ttf", 800)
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
        font: Font = Font.HEAD, align: Paint.Align = Paint.Align.CENTER, outline: Int = 0, outlineW: Float = 0f, alpha: Float = 1f,
    ) {
        text.typeface = font(font)
        text.textSize = size
        text.textAlign = align
        text.shader = null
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
    }

    fun textWidth(s: String, size: Float, font: Font = Font.HEAD): Float {
        text.typeface = font(font)
        text.textSize = size
        return text.measureText(s)
    }

    /** Big golden title text with dark outline and gradient fill (logo style). */
    fun drawTitle(c: Canvas, s: String, x: Float, y: Float, size: Float, top: Int = 0xFFFFF3B0.toInt(), bottom: Int = 0xFFFFB020.toInt(), alpha: Float = 1f) {
        text.typeface = titleFont
        text.textSize = size
        text.textAlign = Paint.Align.CENTER
        text.shader = null
        text.style = Paint.Style.STROKE
        text.strokeJoin = Paint.Join.ROUND
        text.strokeWidth = size * 0.2f
        text.color = withAlpha(0xFF2A0F55.toInt(), alpha)
        c.drawText(s, x, y + size * 0.06f, text)
        text.strokeWidth = size * 0.11f
        text.color = withAlpha(0xFF7A3A00.toInt(), alpha)
        c.drawText(s, x, y, text)
        text.style = Paint.Style.FILL
        text.shader = LinearGradient(0f, y - size * 0.8f, 0f, y + size * 0.1f, withAlpha(top, alpha), withAlpha(bottom, alpha), Shader.TileMode.CLAMP)
        c.drawText(s, x, y, text)
        text.shader = null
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
        if (r <= 0f) return
        fill.shader = RadialGradient(x, y, r, intArrayOf(withAlpha(color, alpha), withAlpha(color, alpha * 0.35f), 0), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, fill)
        fill.shader = null
    }

    /** Dark violet panel with luminous border (secondary surface). */
    fun panel(c: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float = 22f, border: Int = BORDER, top: Int = 0xF23A2378.toInt(), bottom: Int = 0xF2201046.toInt(), alpha: Float = 1f, borderW: Float = 3f) {
        tmpRect.set(l, t + 4f, r, b + 6f)
        fill.color = withAlpha(0x66000000, alpha)
        c.drawRoundRect(tmpRect, radius, radius, fill)
        tmpRect.set(l, t, r, b)
        fill.shader = LinearGradient(0f, t, 0f, b, withAlpha(top, alpha), withAlpha(bottom, alpha), Shader.TileMode.CLAMP)
        c.drawRoundRect(tmpRect, radius, radius, fill)
        fill.shader = null
        stroke.strokeWidth = borderW + 5f
        stroke.color = withAlpha(border, 0.18f * alpha)
        c.drawRoundRect(tmpRect, radius, radius, stroke)
        stroke.strokeWidth = borderW
        stroke.shader = LinearGradient(0f, t, 0f, b, withAlpha(lerpColor(border, Color.WHITE, 0.35f), alpha), withAlpha(shade(border, 0.55f), alpha), Shader.TileMode.CLAMP)
        c.drawRoundRect(tmpRect, radius, radius, stroke)
        stroke.shader = null
    }

    fun roundRect(c: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int) {
        tmpRect.set(l, t, r, b)
        fill.shader = null
        fill.color = color
        c.drawRoundRect(tmpRect, radius, radius, fill)
    }

    fun gradientRect(c: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float, top: Int, bottom: Int) {
        tmpRect.set(l, t, r, b)
        fill.shader = LinearGradient(0f, t, 0f, b, top, bottom, Shader.TileMode.CLAMP)
        c.drawRoundRect(tmpRect, radius, radius, fill)
        fill.shader = null
    }

    fun progressBar(c: Canvas, l: Float, t: Float, w: Float, h: Float, frac: Float, color: Int = SUCCESS, label: String? = null, alpha: Float = 1f) {
        tmpRect.set(l, t, l + w, t + h)
        fill.color = withAlpha(0xFF140A2E.toInt(), alpha)
        c.drawRoundRect(tmpRect, h / 2, h / 2, fill)
        stroke.strokeWidth = 2f
        stroke.color = withAlpha(0x668E6BFF, alpha)
        c.drawRoundRect(tmpRect, h / 2, h / 2, stroke)
        val f = frac.coerceIn(0f, 1f)
        if (f > 0.01f) {
            val fw = (w - 4f) * f
            tmpRect.set(l + 2f, t + 2f, l + 2f + fw.coerceAtLeast(h - 4f), t + h - 2f)
            fill.shader = LinearGradient(0f, t, 0f, t + h, withAlpha(lerpColor(color, Color.WHITE, 0.35f), alpha), withAlpha(shade(color, 0.75f), alpha), Shader.TileMode.CLAMP)
            c.drawRoundRect(tmpRect, (h - 4f) / 2, (h - 4f) / 2, fill)
            fill.shader = null
            fill.color = withAlpha(0x55FFFFFF, alpha)
            tmpRect.set(l + h / 2, t + 4f, l + 2f + fw - h / 2, t + h * 0.4f)
            if (tmpRect.width() > 0) c.drawRoundRect(tmpRect, h / 4, h / 4, fill)
        }
        if (label != null) drawText(c, label, l + w / 2, t + h * 0.74f, h * 0.72f, TEXT, Font.BODY_BOLD, outline = 0xFF1B0E3D.toInt(), outlineW = 3f, alpha = alpha)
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

    /** Gold star with outline; [filled] false draws an empty socket star. */
    fun star(c: Canvas, cx: Float, cy: Float, r: Float, filled: Boolean = true, alpha: Float = 1f) {
        starPath(starP, cx, cy + r * 0.08f, r)
        fill.shader = null
        fill.color = withAlpha(0xFF3A1A00.toInt(), alpha * 0.6f)
        c.drawPath(starP, fill)
        starPath(starP, cx, cy, r)
        if (filled) {
            fill.shader = LinearGradient(0f, cy - r, 0f, cy + r, withAlpha(0xFFFFF6A8.toInt(), alpha), withAlpha(0xFFFFA800.toInt(), alpha), Shader.TileMode.CLAMP)
        } else {
            fill.shader = LinearGradient(0f, cy - r, 0f, cy + r, withAlpha(0xFF4A3A7E.toInt(), alpha), withAlpha(0xFF2A1E52.toInt(), alpha), Shader.TileMode.CLAMP)
        }
        c.drawPath(starP, fill)
        fill.shader = null
        stroke.strokeWidth = r * 0.12f
        stroke.color = withAlpha(if (filled) 0xFFB35C00.toInt() else 0xFF7B68B8.toInt(), alpha)
        c.drawPath(starP, stroke)
        if (filled) {
            starPath(starP, cx - r * 0.12f, cy - r * 0.15f, r * 0.42f)
            fill.color = withAlpha(0x88FFFFFF.toInt(), alpha)
            c.drawPath(starP, fill)
        }
    }

    fun coin(c: Canvas, cx: Float, cy: Float, r: Float, alpha: Float = 1f) {
        fill.shader = null
        fill.color = withAlpha(0xFFB36B00.toInt(), alpha)
        c.drawCircle(cx, cy + r * 0.12f, r, fill)
        fill.shader = LinearGradient(0f, cy - r, 0f, cy + r, withAlpha(0xFFFFF09A.toInt(), alpha), withAlpha(0xFFFFB300.toInt(), alpha), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r, fill)
        fill.shader = null
        stroke.strokeWidth = r * 0.14f
        stroke.color = withAlpha(0xFFD98A00.toInt(), alpha)
        c.drawCircle(cx, cy, r * 0.68f, stroke)
        fill.color = withAlpha(0xAAFFFFFF.toInt(), alpha)
        c.drawCircle(cx - r * 0.3f, cy - r * 0.32f, r * 0.18f, fill)
    }

    private val gemP = Path()

    fun gem(c: Canvas, cx: Float, cy: Float, r: Float, alpha: Float = 1f) {
        gemP.reset()
        gemP.moveTo(cx - r, cy - r * 0.3f)
        gemP.lineTo(cx - r * 0.5f, cy - r * 0.85f)
        gemP.lineTo(cx + r * 0.5f, cy - r * 0.85f)
        gemP.lineTo(cx + r, cy - r * 0.3f)
        gemP.lineTo(cx, cy + r)
        gemP.close()
        fill.shader = LinearGradient(cx, cy - r, cx, cy + r, withAlpha(0xFFB8F4FF.toInt(), alpha), withAlpha(0xFF1E7BFF.toInt(), alpha), Shader.TileMode.CLAMP)
        c.drawPath(gemP, fill)
        fill.shader = null
        stroke.strokeWidth = r * 0.1f
        stroke.color = withAlpha(0xFF0D3C99.toInt(), alpha)
        c.drawPath(gemP, stroke)
        stroke.color = withAlpha(0x99FFFFFF.toInt(), alpha)
        stroke.strokeWidth = r * 0.07f
        c.drawLine(cx - r, cy - r * 0.3f, cx + r, cy - r * 0.3f, stroke)
        c.drawLine(cx - r * 0.35f, cy - r * 0.3f, cx, cy + r * 0.9f, stroke)
        c.drawLine(cx + r * 0.35f, cy - r * 0.3f, cx, cy + r * 0.9f, stroke)
    }

    /** Resource badge "(coin) 24,580" as on the home top bar. */
    fun resourceBadge(c: Canvas, x: Float, y: Float, w: Float, h: Float, gem: Boolean, value: Int, plus: Boolean = false) {
        tmpRect.set(x, y, x + w, y + h)
        fill.color = 0xCC140A2E.toInt()
        c.drawRoundRect(tmpRect, h / 2, h / 2, fill)
        stroke.strokeWidth = 2f
        stroke.color = 0x998E6BFF.toInt()
        c.drawRoundRect(tmpRect, h / 2, h / 2, stroke)
        if (gem) gem(c, x + h * 0.5f, y + h * 0.52f, h * 0.36f) else coin(c, x + h * 0.5f, y + h * 0.5f, h * 0.38f)
        drawText(c, "%,d".format(value), x + h + (w - h - (if (plus) h else h * 0.3f)) / 2, y + h * 0.68f, h * 0.52f, TEXT, Font.BODY_BOLD)
        if (plus) {
            gradientRect(c, x + w - h * 0.9f, y + h * 0.12f, x + w - h * 0.14f, y + h * 0.88f, h * 0.2f, 0xFF6BFF8E.toInt(), 0xFF12A84A.toInt())
            drawText(c, "+", x + w - h * 0.52f, y + h * 0.72f, h * 0.62f, TEXT, Font.TITLE)
        }
    }
}
