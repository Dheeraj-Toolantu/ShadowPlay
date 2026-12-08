package com.glassbreaker.ui

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

enum class Icon {
    PLAY, PAUSE, BACK, HOME, UNDO, RESET, HINT, SETTINGS, TROPHY, SHOP, CALENDAR, GIFT, BOOK, GLOBE, LOCK,
    CHECK, MUSIC, SOUND, VIBRATE, LEFT, RIGHT, CLOCK, MOVES, STAR, CLOSE, INFO, ROTATE, MAP, REPLAY, NEXT, USER, ORB, LANG, TRASH,
    BALL, BOLT, SHIELD, MAGNET, TARGET, LIST, HOURGLASS, BOMB, MULTI, EYE, CAMERA, BUG, CROWN, ROAD, GLASS, UP, DOWN, COMBO, COIN, TAP,
}

/** Vector icons drawn with paths, so they stay crisp at any size. */
object Icons {
    private val p = Path()
    private val r = RectF()
    private val f = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    /** Draws [icon] centred at (cx, cy) inside a box of [size]. Colourful icons ignore [color]. */
    fun draw(c: Canvas, icon: Icon, cx: Float, cy: Float, size: Float, color: Int = Theme.TEXT, alpha: Float = 1f) {
        val u = size / 2f
        val col = Theme.withAlpha(color, alpha)
        f.color = col
        f.shader = null
        s.color = col
        s.shader = null
        s.strokeWidth = size * 0.12f
        when (icon) {
            Icon.PLAY, Icon.NEXT -> {
                p.reset(); p.moveTo(cx - u * 0.45f, cy - u * 0.7f); p.lineTo(cx + u * 0.7f, cy); p.lineTo(cx - u * 0.45f, cy + u * 0.7f); p.close()
                s.strokeWidth = size * 0.1f
                c.drawPath(p, f); c.drawPath(p, s)
            }
            Icon.PAUSE -> {
                r.set(cx - u * 0.55f, cy - u * 0.62f, cx - u * 0.15f, cy + u * 0.62f); c.drawRoundRect(r, u * 0.1f, u * 0.1f, f)
                r.set(cx + u * 0.15f, cy - u * 0.62f, cx + u * 0.55f, cy + u * 0.62f); c.drawRoundRect(r, u * 0.1f, u * 0.1f, f)
            }
            Icon.BACK, Icon.LEFT -> {
                s.strokeWidth = size * 0.15f
                c.drawLine(cx + u * 0.25f, cy - u * 0.6f, cx - u * 0.35f, cy, s)
                c.drawLine(cx - u * 0.35f, cy, cx + u * 0.25f, cy + u * 0.6f, s)
                if (icon == Icon.BACK) c.drawLine(cx - u * 0.3f, cy, cx + u * 0.65f, cy, s)
            }
            Icon.RIGHT -> {
                s.strokeWidth = size * 0.15f
                c.drawLine(cx - u * 0.25f, cy - u * 0.6f, cx + u * 0.35f, cy, s)
                c.drawLine(cx + u * 0.35f, cy, cx - u * 0.25f, cy + u * 0.6f, s)
            }
            Icon.HOME -> {
                p.reset(); p.moveTo(cx, cy - u * 0.75f); p.lineTo(cx + u * 0.8f, cy - u * 0.05f); p.lineTo(cx + u * 0.55f, cy - u * 0.05f)
                p.lineTo(cx + u * 0.55f, cy + u * 0.7f); p.lineTo(cx + u * 0.15f, cy + u * 0.7f); p.lineTo(cx + u * 0.15f, cy + u * 0.25f)
                p.lineTo(cx - u * 0.15f, cy + u * 0.25f); p.lineTo(cx - u * 0.15f, cy + u * 0.7f); p.lineTo(cx - u * 0.55f, cy + u * 0.7f)
                p.lineTo(cx - u * 0.55f, cy - u * 0.05f); p.lineTo(cx - u * 0.8f, cy - u * 0.05f); p.close()
                c.drawPath(p, f)
            }
            Icon.UNDO, Icon.REPLAY, Icon.RESET, Icon.ROTATE -> {
                s.strokeWidth = size * 0.13f
                val clockwise = icon == Icon.RESET || icon == Icon.ROTATE
                r.set(cx - u * 0.6f, cy - u * 0.6f, cx + u * 0.6f, cy + u * 0.6f)
                if (icon == Icon.UNDO) {
                    p.reset(); p.moveTo(cx - u * 0.55f, cy - u * 0.15f); p.lineTo(cx + u * 0.25f, cy - u * 0.15f)
                    p.quadTo(cx + u * 0.75f, cy - u * 0.15f, cx + u * 0.75f, cy + u * 0.25f)
                    p.quadTo(cx + u * 0.75f, cy + u * 0.65f, cx + u * 0.2f, cy + u * 0.65f)
                    c.drawPath(p, s)
                    arrowHead(c, cx - u * 0.6f, cy - u * 0.15f, 180f, u * 0.38f, col)
                } else {
                    c.drawArc(r, if (clockwise) -60f else 240f, if (clockwise) 300f else -300f, false, s)
                    val a = Math.toRadians(if (clockwise) -60.0 else 240.0)
                    arrowHead(c, cx + u * 0.6f * cos(a).toFloat(), cy + u * 0.6f * sin(a).toFloat(), if (clockwise) 30f else 150f, u * 0.38f, col)
                }
            }
            Icon.HINT -> {
                Theme.glow(c, cx, cy - u * 0.15f, u * 1.1f, 0xFFFFE07A.toInt(), 0.5f * alpha)
                f.shader = LinearGradient(0f, cy - u * 0.8f, 0f, cy + u * 0.3f, Theme.withAlpha(0xFFFFF8C8.toInt(), alpha), Theme.withAlpha(0xFFFFC21A.toInt(), alpha), Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy - u * 0.2f, u * 0.55f, f)
                f.shader = null
                f.color = Theme.withAlpha(0xFF9AA3B8.toInt(), alpha)
                r.set(cx - u * 0.3f, cy + u * 0.3f, cx + u * 0.3f, cy + u * 0.72f); c.drawRoundRect(r, u * 0.1f, u * 0.1f, f)
                s.color = Theme.withAlpha(0xFF5E6680.toInt(), alpha); s.strokeWidth = size * 0.05f
                c.drawLine(cx - u * 0.28f, cy + u * 0.45f, cx + u * 0.28f, cy + u * 0.45f, s)
                c.drawLine(cx - u * 0.28f, cy + u * 0.58f, cx + u * 0.28f, cy + u * 0.58f, s)
            }
            Icon.SETTINGS -> {
                p.reset()
                val teeth = 8
                for (i in 0 until teeth * 2) {
                    val a = Math.toRadians(i * 360.0 / (teeth * 2))
                    val rr = if (i % 2 == 0) u * 0.82f else u * 0.62f
                    val x1 = cx + rr * cos(a).toFloat(); val y1 = cy + rr * sin(a).toFloat()
                    if (i == 0) p.moveTo(x1, y1) else p.lineTo(x1, y1)
                }
                p.close()
                p.addCircle(cx, cy, u * 0.28f, Path.Direction.CCW)
                p.fillType = Path.FillType.EVEN_ODD
                c.drawPath(p, f)
                p.fillType = Path.FillType.WINDING
            }
            Icon.TROPHY -> {
                val gold = LinearGradient(0f, cy - u, 0f, cy + u, Theme.withAlpha(0xFFFFF1A0.toInt(), alpha), Theme.withAlpha(0xFFFFA200.toInt(), alpha), Shader.TileMode.CLAMP)
                s.shader = gold; s.strokeWidth = size * 0.1f
                r.set(cx - u * 0.85f, cy - u * 0.6f, cx - u * 0.25f, cy + u * 0.05f); c.drawArc(r, 90f, 180f, false, s)
                r.set(cx + u * 0.25f, cy - u * 0.6f, cx + u * 0.85f, cy + u * 0.05f); c.drawArc(r, 270f, 180f, false, s)
                s.shader = null
                f.shader = gold
                p.reset(); p.moveTo(cx - u * 0.55f, cy - u * 0.75f); p.lineTo(cx + u * 0.55f, cy - u * 0.75f)
                p.quadTo(cx + u * 0.55f, cy + u * 0.2f, cx, cy + u * 0.25f); p.quadTo(cx - u * 0.55f, cy + u * 0.2f, cx - u * 0.55f, cy - u * 0.75f); p.close()
                c.drawPath(p, f)
                r.set(cx - u * 0.12f, cy + u * 0.2f, cx + u * 0.12f, cy + u * 0.55f); c.drawRect(r, f)
                r.set(cx - u * 0.45f, cy + u * 0.55f, cx + u * 0.45f, cy + u * 0.8f); c.drawRoundRect(r, u * 0.08f, u * 0.08f, f)
                f.shader = null
                Theme.star(c, cx, cy - u * 0.3f, u * 0.25f, true, alpha)
            }
            Icon.SHOP -> {
                f.shader = LinearGradient(0f, cy - u, 0f, cy + u, Theme.withAlpha(0xFFFFE27A.toInt(), alpha), Theme.withAlpha(0xFFFF9A1F.toInt(), alpha), Shader.TileMode.CLAMP)
                p.reset(); p.moveTo(cx - u * 0.85f, cy - u * 0.55f); p.lineTo(cx + u * 0.85f, cy - u * 0.55f); p.lineTo(cx + u * 0.6f, cy + u * 0.3f); p.lineTo(cx - u * 0.6f, cy + u * 0.3f); p.close()
                c.drawPath(p, f); f.shader = null
                s.color = Theme.withAlpha(0xFF8A4B00.toInt(), alpha); s.strokeWidth = size * 0.06f
                for (i in -1..1) c.drawLine(cx + i * u * 0.35f, cy - u * 0.5f, cx + i * u * 0.28f, cy + u * 0.25f, s)
                s.color = col; s.strokeWidth = size * 0.08f
                c.drawLine(cx - u * 0.85f, cy - u * 0.55f, cx - u * 0.95f, cy - u * 0.85f, s)
                f.color = col
                c.drawCircle(cx - u * 0.4f, cy + u * 0.62f, u * 0.16f, f)
                c.drawCircle(cx + u * 0.4f, cy + u * 0.62f, u * 0.16f, f)
            }
            Icon.CALENDAR -> {
                Theme.gradientRect(c, cx - u * 0.8f, cy - u * 0.65f, cx + u * 0.8f, cy + u * 0.8f, u * 0.18f, Theme.withAlpha(0xFFFFFFFF.toInt(), alpha), Theme.withAlpha(0xFFD9CCFF.toInt(), alpha))
                Theme.gradientRect(c, cx - u * 0.8f, cy - u * 0.65f, cx + u * 0.8f, cy - u * 0.2f, u * 0.18f, Theme.withAlpha(0xFFB57BFF.toInt(), alpha), Theme.withAlpha(0xFF7A3CFF.toInt(), alpha))
                f.color = Theme.withAlpha(0xFF7A3CFF.toInt(), alpha)
                for (i in 0..2) for (j in 0..1) c.drawCircle(cx - u * 0.45f + i * u * 0.45f, cy + u * 0.1f + j * u * 0.38f, u * 0.1f, f)
                s.color = Theme.withAlpha(0xFF4B1FA8.toInt(), alpha); s.strokeWidth = size * 0.08f
                c.drawLine(cx - u * 0.4f, cy - u * 0.85f, cx - u * 0.4f, cy - u * 0.5f, s)
                c.drawLine(cx + u * 0.4f, cy - u * 0.85f, cx + u * 0.4f, cy - u * 0.5f, s)
            }
            Icon.GIFT -> {
                Theme.gradientRect(c, cx - u * 0.75f, cy - u * 0.2f, cx + u * 0.75f, cy + u * 0.8f, u * 0.1f, Theme.withAlpha(0xFFFF7AD9.toInt(), alpha), Theme.withAlpha(0xFFD6247E.toInt(), alpha))
                Theme.gradientRect(c, cx - u * 0.85f, cy - u * 0.5f, cx + u * 0.85f, cy - u * 0.1f, u * 0.1f, Theme.withAlpha(0xFFFF9AE6.toInt(), alpha), Theme.withAlpha(0xFFE0409A.toInt(), alpha))
                f.color = Theme.withAlpha(0xFFFFD64D.toInt(), alpha)
                c.drawRect(cx - u * 0.13f, cy - u * 0.5f, cx + u * 0.13f, cy + u * 0.8f, f)
                s.color = Theme.withAlpha(0xFFFFD64D.toInt(), alpha); s.strokeWidth = size * 0.1f
                r.set(cx - u * 0.6f, cy - u * 0.95f, cx, cy - u * 0.45f); c.drawArc(r, 0f, 300f, false, s)
                r.set(cx, cy - u * 0.95f, cx + u * 0.6f, cy - u * 0.45f); c.drawArc(r, 240f, 300f, false, s)
            }
            Icon.BOOK -> {
                f.shader = LinearGradient(0f, cy - u, 0f, cy + u, Theme.withAlpha(0xFFFFE2A8.toInt(), alpha), Theme.withAlpha(0xFFD9A05B.toInt(), alpha), Shader.TileMode.CLAMP)
                p.reset(); p.moveTo(cx, cy - u * 0.45f); p.quadTo(cx - u * 0.45f, cy - u * 0.75f, cx - u * 0.9f, cy - u * 0.55f)
                p.lineTo(cx - u * 0.9f, cy + u * 0.6f); p.quadTo(cx - u * 0.45f, cy + u * 0.4f, cx, cy + u * 0.7f)
                p.quadTo(cx + u * 0.45f, cy + u * 0.4f, cx + u * 0.9f, cy + u * 0.6f); p.lineTo(cx + u * 0.9f, cy - u * 0.55f)
                p.quadTo(cx + u * 0.45f, cy - u * 0.75f, cx, cy - u * 0.45f); p.close()
                c.drawPath(p, f); f.shader = null
                s.color = Theme.withAlpha(0xFF8A4B00.toInt(), alpha); s.strokeWidth = size * 0.06f
                c.drawLine(cx, cy - u * 0.45f, cx, cy + u * 0.7f, s)
                for (i in 0..2) {
                    c.drawLine(cx - u * 0.7f, cy - u * 0.25f + i * u * 0.25f, cx - u * 0.2f, cy - u * 0.15f + i * u * 0.25f, s)
                    c.drawLine(cx + u * 0.2f, cy - u * 0.15f + i * u * 0.25f, cx + u * 0.7f, cy - u * 0.25f + i * u * 0.25f, s)
                }
            }
            Icon.GLOBE, Icon.MAP -> {
                f.shader = LinearGradient(0f, cy - u, 0f, cy + u, Theme.withAlpha(0xFF7FE0FF.toInt(), alpha), Theme.withAlpha(0xFF2264D6.toInt(), alpha), Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy, u * 0.82f, f); f.shader = null
                f.color = Theme.withAlpha(0xFF52D46A.toInt(), alpha)
                p.reset(); p.moveTo(cx - u * 0.6f, cy - u * 0.4f); p.quadTo(cx - u * 0.1f, cy - u * 0.75f, cx + u * 0.1f, cy - u * 0.3f)
                p.quadTo(cx - u * 0.1f, cy + u * 0.1f, cx - u * 0.4f, cy + u * 0.2f); p.close(); c.drawPath(p, f)
                p.reset(); p.moveTo(cx + u * 0.2f, cy + u * 0.1f); p.quadTo(cx + u * 0.75f, cy - u * 0.1f, cx + u * 0.6f, cy + u * 0.45f)
                p.quadTo(cx + u * 0.3f, cy + u * 0.75f, cx + u * 0.1f, cy + u * 0.5f); p.close(); c.drawPath(p, f)
                s.color = Theme.withAlpha(0xFFFFD64D.toInt(), alpha); s.strokeWidth = size * 0.07f
                r.set(cx - u * 1.0f, cy - u * 0.3f, cx + u * 1.0f, cy + u * 0.3f); c.drawArc(r, 10f, 160f, false, s)
            }
            Icon.LOCK -> {
                s.strokeWidth = size * 0.13f
                r.set(cx - u * 0.38f, cy - u * 0.8f, cx + u * 0.38f, cy - u * 0.05f); c.drawArc(r, 180f, 180f, false, s)
                c.drawLine(cx - u * 0.38f, cy - u * 0.42f, cx - u * 0.38f, cy - u * 0.1f, s)
                c.drawLine(cx + u * 0.38f, cy - u * 0.42f, cx + u * 0.38f, cy - u * 0.1f, s)
                r.set(cx - u * 0.6f, cy - u * 0.15f, cx + u * 0.6f, cy + u * 0.75f); c.drawRoundRect(r, u * 0.15f, u * 0.15f, f)
                f.color = Theme.withAlpha(0xFF2D1B5E.toInt(), alpha)
                c.drawCircle(cx, cy + u * 0.22f, u * 0.13f, f)
                c.drawRect(cx - u * 0.05f, cy + u * 0.25f, cx + u * 0.05f, cy + u * 0.5f, f)
            }
            Icon.CHECK -> {
                s.strokeWidth = size * 0.17f
                p.reset(); p.moveTo(cx - u * 0.55f, cy); p.lineTo(cx - u * 0.12f, cy + u * 0.45f); p.lineTo(cx + u * 0.6f, cy - u * 0.45f)
                c.drawPath(p, s)
            }
            Icon.CLOSE -> {
                s.strokeWidth = size * 0.15f
                c.drawLine(cx - u * 0.5f, cy - u * 0.5f, cx + u * 0.5f, cy + u * 0.5f, s)
                c.drawLine(cx + u * 0.5f, cy - u * 0.5f, cx - u * 0.5f, cy + u * 0.5f, s)
            }
            Icon.MUSIC -> {
                c.drawCircle(cx - u * 0.35f, cy + u * 0.5f, u * 0.25f, f)
                c.drawCircle(cx + u * 0.45f, cy + u * 0.35f, u * 0.25f, f)
                s.strokeWidth = size * 0.1f
                c.drawLine(cx - u * 0.12f, cy + u * 0.5f, cx - u * 0.12f, cy - u * 0.6f, s)
                c.drawLine(cx + u * 0.68f, cy + u * 0.35f, cx + u * 0.68f, cy - u * 0.75f, s)
                s.strokeWidth = size * 0.16f
                c.drawLine(cx - u * 0.12f, cy - u * 0.55f, cx + u * 0.68f, cy - u * 0.72f, s)
            }
            Icon.SOUND -> {
                p.reset(); p.moveTo(cx - u * 0.75f, cy - u * 0.25f); p.lineTo(cx - u * 0.4f, cy - u * 0.25f); p.lineTo(cx, cy - u * 0.65f)
                p.lineTo(cx, cy + u * 0.65f); p.lineTo(cx - u * 0.4f, cy + u * 0.25f); p.lineTo(cx - u * 0.75f, cy + u * 0.25f); p.close()
                c.drawPath(p, f)
                s.strokeWidth = size * 0.08f
                r.set(cx - u * 0.3f, cy - u * 0.4f, cx + u * 0.5f, cy + u * 0.4f); c.drawArc(r, -50f, 100f, false, s)
                r.set(cx - u * 0.35f, cy - u * 0.75f, cx + u * 0.8f, cy + u * 0.75f); c.drawArc(r, -50f, 100f, false, s)
            }
            Icon.VIBRATE -> {
                r.set(cx - u * 0.35f, cy - u * 0.7f, cx + u * 0.35f, cy + u * 0.7f); c.drawRoundRect(r, u * 0.12f, u * 0.12f, f)
                s.strokeWidth = size * 0.07f
                c.drawLine(cx - u * 0.6f, cy - u * 0.35f, cx - u * 0.6f, cy + u * 0.35f, s)
                c.drawLine(cx + u * 0.6f, cy - u * 0.35f, cx + u * 0.6f, cy + u * 0.35f, s)
                c.drawLine(cx - u * 0.85f, cy - u * 0.2f, cx - u * 0.85f, cy + u * 0.2f, s)
                c.drawLine(cx + u * 0.85f, cy - u * 0.2f, cx + u * 0.85f, cy + u * 0.2f, s)
            }
            Icon.CLOCK -> {
                s.strokeWidth = size * 0.11f
                c.drawCircle(cx, cy, u * 0.72f, s)
                c.drawLine(cx, cy, cx, cy - u * 0.42f, s)
                c.drawLine(cx, cy, cx + u * 0.3f, cy + u * 0.18f, s)
            }
            Icon.MOVES -> {
                for (k in 0..1) {
                    val ox = if (k == 0) -u * 0.35f else u * 0.35f
                    val oy = if (k == 0) u * 0.2f else -u * 0.25f
                    r.set(cx + ox - u * 0.22f, cy + oy - u * 0.45f, cx + ox + u * 0.22f, cy + oy + u * 0.2f); c.drawOval(r, f)
                    c.drawCircle(cx + ox, cy + oy + u * 0.38f, u * 0.14f, f)
                }
            }
            Icon.STAR -> Theme.star(c, cx, cy, u * 0.9f, true, alpha)
            Icon.INFO -> {
                s.strokeWidth = size * 0.1f
                c.drawCircle(cx, cy, u * 0.75f, s)
                c.drawCircle(cx, cy - u * 0.35f, u * 0.09f, f)
                s.strokeWidth = size * 0.12f
                c.drawLine(cx, cy - u * 0.05f, cx, cy + u * 0.42f, s)
            }
            Icon.USER -> {
                c.drawCircle(cx, cy - u * 0.3f, u * 0.35f, f)
                r.set(cx - u * 0.65f, cy + u * 0.1f, cx + u * 0.65f, cy + u * 1.0f); c.drawArc(r, 180f, 180f, true, f)
            }
            Icon.ORB -> {
                Theme.glow(c, cx, cy, u, 0xFFFFD64D.toInt(), alpha)
                f.color = Theme.withAlpha(0xFFFFF7D0.toInt(), alpha)
                c.drawCircle(cx, cy, u * 0.35f, f)
            }
            Icon.LANG -> {
                s.strokeWidth = size * 0.08f
                c.drawCircle(cx, cy, u * 0.75f, s)
                r.set(cx - u * 0.32f, cy - u * 0.75f, cx + u * 0.32f, cy + u * 0.75f); c.drawOval(r, s)
                c.drawLine(cx - u * 0.75f, cy, cx + u * 0.75f, cy, s)
            }
            Icon.TRASH -> {
                r.set(cx - u * 0.5f, cy - u * 0.4f, cx + u * 0.5f, cy + u * 0.8f); c.drawRoundRect(r, u * 0.1f, u * 0.1f, f)
                s.strokeWidth = size * 0.1f
                c.drawLine(cx - u * 0.7f, cy - u * 0.55f, cx + u * 0.7f, cy - u * 0.55f, s)
                c.drawLine(cx - u * 0.2f, cy - u * 0.75f, cx + u * 0.2f, cy - u * 0.75f, s)
            }
            Icon.BALL -> {
                f.shader = android.graphics.RadialGradient(cx - u * 0.25f, cy - u * 0.3f, u * 0.95f, Theme.withAlpha(0xFFFFFFFF.toInt(), alpha), Theme.withAlpha(0xFF5A6684.toInt(), alpha), android.graphics.Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy, u * 0.72f, f)
                f.shader = null
            }
            Icon.BOLT -> {
                p.reset(); p.moveTo(cx + u * 0.15f, cy - u * 0.85f); p.lineTo(cx - u * 0.5f, cy + u * 0.12f); p.lineTo(cx - u * 0.02f, cy + u * 0.12f)
                p.lineTo(cx - u * 0.18f, cy + u * 0.85f); p.lineTo(cx + u * 0.52f, cy - u * 0.15f); p.lineTo(cx + u * 0.04f, cy - u * 0.15f); p.close()
                c.drawPath(p, f)
            }
            Icon.SHIELD -> {
                p.reset(); p.moveTo(cx, cy - u * 0.85f); p.lineTo(cx + u * 0.7f, cy - u * 0.55f); p.quadTo(cx + u * 0.7f, cy + u * 0.45f, cx, cy + u * 0.88f)
                p.quadTo(cx - u * 0.7f, cy + u * 0.45f, cx - u * 0.7f, cy - u * 0.55f); p.close()
                c.drawPath(p, f)
                s.color = Theme.withAlpha(0xFF0A1030.toInt(), alpha * 0.6f); s.strokeWidth = size * 0.07f
                c.drawLine(cx, cy - u * 0.55f, cx, cy + u * 0.55f, s)
            }
            Icon.MAGNET -> {
                s.strokeWidth = size * 0.2f; s.strokeCap = Paint.Cap.BUTT
                r.set(cx - u * 0.6f, cy - u * 0.55f, cx + u * 0.6f, cy + u * 0.65f)
                c.drawArc(r, 0f, 180f, false, s)
                c.drawLine(cx - u * 0.6f, cy + u * 0.05f, cx - u * 0.6f, cy - u * 0.5f, s)
                c.drawLine(cx + u * 0.6f, cy + u * 0.05f, cx + u * 0.6f, cy - u * 0.5f, s)
                s.color = Theme.withAlpha(0xFFFFFFFF.toInt(), alpha)
                c.drawLine(cx - u * 0.6f, cy - u * 0.5f, cx - u * 0.6f, cy - u * 0.8f, s)
                c.drawLine(cx + u * 0.6f, cy - u * 0.5f, cx + u * 0.6f, cy - u * 0.8f, s)
                s.strokeCap = Paint.Cap.ROUND
            }
            Icon.TARGET -> {
                s.strokeWidth = size * 0.09f
                c.drawCircle(cx, cy, u * 0.7f, s); c.drawCircle(cx, cy, u * 0.38f, s); c.drawCircle(cx, cy, u * 0.1f, f)
            }
            Icon.LIST -> {
                s.strokeWidth = size * 0.1f
                for (k in 0..2) {
                    val yy = cy - u * 0.5f + k * u * 0.5f
                    c.drawCircle(cx - u * 0.55f, yy, u * 0.11f, f)
                    c.drawLine(cx - u * 0.25f, yy, cx + u * 0.7f, yy, s)
                }
            }
            Icon.HOURGLASS -> {
                p.reset(); p.moveTo(cx - u * 0.5f, cy - u * 0.8f); p.lineTo(cx + u * 0.5f, cy - u * 0.8f); p.lineTo(cx + u * 0.08f, cy); p.lineTo(cx + u * 0.5f, cy + u * 0.8f)
                p.lineTo(cx - u * 0.5f, cy + u * 0.8f); p.lineTo(cx - u * 0.08f, cy); p.close()
                s.strokeWidth = size * 0.08f
                c.drawPath(p, s)
                p.reset(); p.moveTo(cx - u * 0.32f, cy + u * 0.7f); p.lineTo(cx + u * 0.32f, cy + u * 0.7f); p.lineTo(cx, cy + u * 0.3f); p.close()
                c.drawPath(p, f)
            }
            Icon.BOMB -> {
                c.drawCircle(cx - u * 0.08f, cy + u * 0.15f, u * 0.6f, f)
                s.strokeWidth = size * 0.08f
                c.drawLine(cx + u * 0.3f, cy - u * 0.3f, cx + u * 0.55f, cy - u * 0.6f, s)
                f.color = Theme.withAlpha(0xFFFFC531.toInt(), alpha)
                c.drawCircle(cx + u * 0.62f, cy - u * 0.68f, u * 0.16f, f)
            }
            Icon.MULTI -> {
                c.drawCircle(cx - u * 0.42f, cy + u * 0.28f, u * 0.32f, f)
                c.drawCircle(cx + u * 0.42f, cy + u * 0.28f, u * 0.32f, f)
                c.drawCircle(cx, cy - u * 0.38f, u * 0.32f, f)
            }
            Icon.EYE -> {
                p.reset(); p.moveTo(cx - u * 0.85f, cy); p.quadTo(cx, cy - u * 0.85f, cx + u * 0.85f, cy); p.quadTo(cx, cy + u * 0.85f, cx - u * 0.85f, cy); p.close()
                s.strokeWidth = size * 0.08f
                c.drawPath(p, s)
                c.drawCircle(cx, cy, u * 0.25f, f)
            }
            Icon.CAMERA -> {
                r.set(cx - u * 0.8f, cy - u * 0.4f, cx + u * 0.8f, cy + u * 0.6f); c.drawRoundRect(r, u * 0.15f, u * 0.15f, f)
                r.set(cx - u * 0.3f, cy - u * 0.62f, cx + u * 0.3f, cy - u * 0.3f); c.drawRect(r, f)
                f.color = Theme.withAlpha(0xFF0A1030.toInt(), alpha)
                c.drawCircle(cx, cy + u * 0.1f, u * 0.3f, f)
            }
            Icon.BUG -> {
                r.set(cx - u * 0.4f, cy - u * 0.45f, cx + u * 0.4f, cy + u * 0.7f); c.drawOval(r, f)
                c.drawCircle(cx, cy - u * 0.55f, u * 0.25f, f)
                s.strokeWidth = size * 0.07f
                for (k in -1..1) {
                    val yy = cy + k * u * 0.32f + u * 0.1f
                    c.drawLine(cx - u * 0.4f, yy, cx - u * 0.8f, yy - u * 0.1f, s)
                    c.drawLine(cx + u * 0.4f, yy, cx + u * 0.8f, yy - u * 0.1f, s)
                }
            }
            Icon.CROWN -> {
                p.reset(); p.moveTo(cx - u * 0.8f, cy + u * 0.55f); p.lineTo(cx - u * 0.8f, cy - u * 0.45f); p.lineTo(cx - u * 0.38f, cy)
                p.lineTo(cx, cy - u * 0.65f); p.lineTo(cx + u * 0.38f, cy); p.lineTo(cx + u * 0.8f, cy - u * 0.45f); p.lineTo(cx + u * 0.8f, cy + u * 0.55f); p.close()
                c.drawPath(p, f)
            }
            Icon.ROAD -> {
                p.reset(); p.moveTo(cx - u * 0.25f, cy - u * 0.85f); p.lineTo(cx + u * 0.25f, cy - u * 0.85f); p.lineTo(cx + u * 0.85f, cy + u * 0.85f); p.lineTo(cx - u * 0.85f, cy + u * 0.85f); p.close()
                c.drawPath(p, f)
                s.color = Theme.withAlpha(0xFF0A1030.toInt(), alpha); s.strokeWidth = size * 0.07f
                c.drawLine(cx, cy - u * 0.65f, cx, cy - u * 0.35f, s); c.drawLine(cx, cy - u * 0.05f, cx, cy + u * 0.3f, s); c.drawLine(cx, cy + u * 0.55f, cx, cy + u * 0.8f, s)
            }
            Icon.GLASS -> {
                r.set(cx - u * 0.62f, cy - u * 0.82f, cx + u * 0.62f, cy + u * 0.82f)
                f.color = Theme.withAlpha(color, alpha * 0.35f); c.drawRect(r, f)
                s.strokeWidth = size * 0.07f; c.drawRect(r, s)
                s.strokeWidth = size * 0.05f
                c.drawLine(cx + u * 0.1f, cy - u * 0.1f, cx - u * 0.4f, cy - u * 0.7f, s)
                c.drawLine(cx + u * 0.1f, cy - u * 0.1f, cx + u * 0.55f, cy - u * 0.4f, s)
                c.drawLine(cx + u * 0.1f, cy - u * 0.1f, cx + u * 0.3f, cy + u * 0.75f, s)
                c.drawLine(cx + u * 0.1f, cy - u * 0.1f, cx - u * 0.55f, cy + u * 0.3f, s)
            }
            Icon.UP, Icon.DOWN -> {
                val dir = if (icon == Icon.UP) -1f else 1f
                s.strokeWidth = size * 0.13f
                c.drawLine(cx, cy - dir * u * 0.7f, cx, cy + dir * u * 0.5f, s)
                c.drawLine(cx - u * 0.45f, cy + dir * u * 0.1f, cx, cy + dir * u * 0.6f, s)
                c.drawLine(cx + u * 0.45f, cy + dir * u * 0.1f, cx, cy + dir * u * 0.6f, s)
            }
            Icon.COMBO -> {
                p.reset()
                for (k in 0 until 16) {
                    val rr = if (k % 2 == 0) u * 0.9f else u * 0.45f
                    val a = k * Math.PI.toFloat() / 8f
                    if (k == 0) p.moveTo(cx + rr * cos(a), cy + rr * sin(a)) else p.lineTo(cx + rr * cos(a), cy + rr * sin(a))
                }
                p.close(); c.drawPath(p, f)
            }
            Icon.COIN -> Theme.coin(c, cx, cy, u * 0.75f, alpha)
            Icon.TAP -> {
                s.strokeWidth = size * 0.06f
                c.drawCircle(cx, cy - u * 0.3f, u * 0.55f, s)
                c.drawCircle(cx, cy - u * 0.3f, u * 0.22f, f)
                r.set(cx - u * 0.18f, cy - u * 0.3f, cx + u * 0.18f, cy + u * 0.85f); c.drawRoundRect(r, u * 0.18f, u * 0.18f, f)
            }
        }
    }

    private fun arrowHead(c: Canvas, x: Float, y: Float, deg: Float, len: Float, color: Int) {
        val a = Math.toRadians(deg.toDouble())
        val bx = x - len * cos(a).toFloat()
        val by = y - len * sin(a).toFloat()
        val nx = -sin(a).toFloat() * len * 0.6f
        val ny = cos(a).toFloat() * len * 0.6f
        p.reset(); p.moveTo(x + cos(a).toFloat() * len * 0.3f, y + sin(a).toFloat() * len * 0.3f); p.lineTo(bx + nx, by + ny); p.lineTo(bx - nx, by - ny); p.close()
        f.color = color
        c.drawPath(p, f)
    }
}
