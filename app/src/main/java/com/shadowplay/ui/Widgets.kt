package com.shadowplay.ui

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent

/** Touch event in design coordinates (720 px tall virtual canvas). */
class TouchEvent(val action: Int, val x: Float, val y: Float) {
    val down get() = action == MotionEvent.ACTION_DOWN
    val move get() = action == MotionEvent.ACTION_MOVE
    val up get() = action == MotionEvent.ACTION_UP
    val cancel get() = action == MotionEvent.ACTION_CANCEL
}

abstract class Widget {
    var x = 0f
    var y = 0f
    var w = 0f
    var h = 0f
    var visible = true
    var enabled = true

    fun set(x: Float, y: Float, w: Float, h: Float): Widget { this.x = x; this.y = y; this.w = w; this.h = h; return this }
    fun contains(px: Float, py: Float, pad: Float = 6f) = px >= x - pad && px <= x + w + pad && py >= y - pad && py <= y + h + pad
    abstract fun draw(c: Canvas, alpha: Float = 1f)
    open fun update(dt: Float) {}
    /** Returns true when the widget captured the gesture. */
    abstract fun touch(e: TouchEvent): Boolean
}

enum class ButtonStyle { PRIMARY, SECONDARY, GREEN, ORANGE, ROUND, TILE, CARD, GHOST }

class Button(
    var label: String? = null,
    var icon: Icon? = null,
    var style: ButtonStyle = ButtonStyle.PRIMARY,
    var textSize: Float = 0f,
    var onClick: () -> Unit = {},
) : Widget() {
    var pressed = false
    private var pressAnim = 0f
    var badge: String? = null
    var badgeColor = Theme.ALERT
    var iconColor = Theme.TEXT
    var selected = false
    var pulse = false
    private var time = 0f
    var sound = true
    private val rect = RectF()

    override fun update(dt: Float) {
        time += dt
        val target = if (pressed) 1f else 0f
        pressAnim += (target - pressAnim) * (dt * 22f).coerceAtMost(1f)
    }

    override fun touch(e: TouchEvent): Boolean {
        if (!visible) return false
        when {
            e.down -> if (contains(e.x, e.y)) { pressed = true; return true }
            e.move -> { pressed = contains(e.x, e.y, 24f); return true }
            e.up -> {
                val hit = pressed && contains(e.x, e.y, 24f)
                pressed = false
                if (hit && enabled) {
                    if (sound) com.shadowplay.engine.Game.audio.play(com.shadowplay.audio.Sfx.BUTTON)
                    com.shadowplay.engine.Game.audio.haptic(8)
                    onClick()
                } else if (hit) {
                    com.shadowplay.engine.Game.audio.play(com.shadowplay.audio.Sfx.INVALID)
                }
                return true
            }
            e.cancel -> { pressed = false; return true }
        }
        return false
    }

    override fun draw(c: Canvas, alpha: Float) {
        if (!visible) return
        val pulseS = if (pulse) 1f + 0.035f * kotlin.math.sin(time * 4f) else 1f
        val sc = (1f - 0.06f * pressAnim) * pulseS
        val cx = x + w / 2
        val cy = y + h / 2
        c.save()
        c.scale(sc, sc, cx, cy)
        val a = if (enabled) alpha else alpha * 0.55f
        when (style) {
            ButtonStyle.PRIMARY -> pill(c, 0xFFFFF09A.toInt(), 0xFFFFC21A.toInt(), 0xFFC77700.toInt(), Theme.BROWN, a)
            ButtonStyle.SECONDARY -> pill(c, 0xFF9B6BFF.toInt(), 0xFF5A25D0.toInt(), 0xFF35127F.toInt(), Theme.TEXT, a)
            ButtonStyle.GREEN -> pill(c, 0xFF8BFF9E.toInt(), 0xFF19C25A.toInt(), 0xFF0B7A36.toInt(), Theme.TEXT, a)
            ButtonStyle.ORANGE -> pill(c, 0xFFFFC27A.toInt(), 0xFFFF7A1A.toInt(), 0xFFB34700.toInt(), Theme.TEXT, a)
            ButtonStyle.ROUND -> round(c, a)
            ButtonStyle.TILE -> tile(c, a)
            ButtonStyle.CARD -> card(c, a)
            ButtonStyle.GHOST -> ghost(c, a)
        }
        badge?.let {
            val br = 15f
            val bx = x + w - 6f
            val by = y + 6f
            Theme.fill.shader = null
            Theme.fill.color = Theme.withAlpha(badgeColor, a)
            c.drawCircle(bx, by, br, Theme.fill)
            Theme.stroke.strokeWidth = 2.5f
            Theme.stroke.color = Theme.withAlpha(0xFFFFFFFF.toInt(), a)
            c.drawCircle(bx, by, br, Theme.stroke)
            Theme.drawText(c, it, bx, by + 6.5f, 18f, Theme.TEXT, Theme.Font.BODY_BOLD, alpha = a)
        }
        c.restore()
    }

    private fun pill(c: Canvas, top: Int, bottom: Int, lip: Int, textColor: Int, a: Float) {
        val rad = h * 0.42f
        val lipH = h * 0.1f
        Theme.glow(c, x + w / 2, y + h / 2, w * 0.62f, top, 0.18f * a)
        rect.set(x, y + lipH, x + w, y + h + lipH * 0.4f)
        Theme.fill.shader = null
        Theme.fill.color = Theme.withAlpha(lip, a)
        c.drawRoundRect(rect, rad, rad, Theme.fill)
        rect.set(x, y, x + w, y + h - lipH * 0.4f)
        Theme.fill.shader = LinearGradient(0f, y, 0f, y + h, Theme.withAlpha(top, a), Theme.withAlpha(bottom, a), Shader.TileMode.CLAMP)
        c.drawRoundRect(rect, rad, rad, Theme.fill)
        Theme.fill.shader = null
        Theme.fill.color = Theme.withAlpha(0x55FFFFFF, a)
        rect.set(x + rad * 0.6f, y + h * 0.1f, x + w - rad * 0.6f, y + h * 0.38f)
        c.drawRoundRect(rect, h * 0.14f, h * 0.14f, Theme.fill)
        Theme.stroke.strokeWidth = 2.5f
        Theme.stroke.color = Theme.withAlpha(Theme.shade(lip, 0.8f), a)
        rect.set(x, y, x + w, y + h - lipH * 0.4f)
        c.drawRoundRect(rect, rad, rad, Theme.stroke)
        val ts = if (textSize > 0) textSize else h * 0.5f
        val lbl = label
        val ty = y + h * 0.5f + ts * 0.33f
        if (lbl != null && icon != null) {
            val tw = Theme.textWidth(lbl, ts, Theme.Font.TITLE)
            val iconS = ts * 0.9f
            val total = tw + iconS + 10f
            val sx = x + (w - total) / 2
            drawLabel(c, lbl, sx + tw / 2, ty, ts, textColor, a)
            Icons.draw(c, icon!!, sx + tw + 10f + iconS / 2, y + h * 0.47f, iconS, textColor, a)
        } else if (lbl != null) {
            drawLabel(c, lbl, x + w / 2, ty, ts, textColor, a)
        } else if (icon != null) {
            Icons.draw(c, icon!!, x + w / 2, y + h * 0.47f, h * 0.5f, textColor, a)
        }
    }

    private fun drawLabel(c: Canvas, s: String, cx: Float, y: Float, size: Float, color: Int, a: Float) {
        if (color == Theme.TEXT) Theme.drawText(c, s, cx, y, size, color, Theme.Font.TITLE, outline = 0x88200A40.toInt(), outlineW = size * 0.12f, alpha = a)
        else Theme.drawText(c, s, cx, y, size, color, Theme.Font.TITLE, alpha = a)
    }

    private fun round(c: Canvas, a: Float) {
        val r = minOf(w, h) / 2
        val cx = x + w / 2
        val cy = y + h / 2
        Theme.fill.shader = null
        Theme.fill.color = Theme.withAlpha(0x66000000, a)
        c.drawCircle(cx, cy + 4f, r, Theme.fill)
        Theme.fill.shader = LinearGradient(0f, cy - r, 0f, cy + r, Theme.withAlpha(if (selected) 0xFF9B6BFF.toInt() else 0xFF5B3AB0.toInt(), a), Theme.withAlpha(if (selected) 0xFF5A25D0.toInt() else 0xFF2D1B6E.toInt(), a), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r, Theme.fill)
        Theme.fill.shader = null
        Theme.stroke.strokeWidth = 3f
        Theme.stroke.color = Theme.withAlpha(0xFFB49BFF.toInt(), a)
        c.drawCircle(cx, cy, r - 1.5f, Theme.stroke)
        icon?.let { Icons.draw(c, it, cx, cy, r * 0.95f, iconColor, a) }
        label?.let { Theme.drawText(c, it, cx, y + h + 22f, 18f, Theme.TEXT, Theme.Font.BODY_BOLD, outline = 0xFF1B0E3D.toInt(), outlineW = 4f, alpha = a) }
    }

    private fun tile(c: Canvas, a: Float) {
        Theme.panel(c, x, y, x + w, y + h, 18f, if (selected) Theme.PRIMARY else Theme.BORDER, 0xF2493089.toInt(), 0xF2261552.toInt(), a)
        val lbl = label
        val iconY = if (lbl != null) y + h * 0.42f else y + h / 2
        icon?.let { Icons.draw(c, it, x + w / 2, iconY, minOf(w, h) * (if (lbl != null) 0.46f else 0.55f), iconColor, a) }
        if (lbl != null) Theme.drawText(c, lbl, x + w / 2, y + h - h * 0.12f, if (textSize > 0) textSize else h * 0.2f, Theme.TEXT, Theme.Font.HEAD, outline = 0xFF1B0E3D.toInt(), outlineW = 3f, alpha = a)
    }

    private fun card(c: Canvas, a: Float) {
        Theme.panel(c, x, y, x + w, y + h, 16f, if (selected) Theme.PRIMARY else Theme.BORDER, if (selected) 0xF26A45C8.toInt() else 0xF2412A86.toInt(), 0xF2241450.toInt(), a)
        label?.let { Theme.drawText(c, it, x + w / 2, y + h / 2 + (if (textSize > 0) textSize else h * 0.36f) * 0.34f, if (textSize > 0) textSize else h * 0.36f, if (selected) Theme.BROWN else Theme.TEXT, Theme.Font.HEAD, alpha = a) }
        if (selected) {
            rect.set(x, y, x + w, y + h)
            Theme.fill.shader = LinearGradient(0f, y, 0f, y + h, Theme.withAlpha(0xFFFFE680.toInt(), a), Theme.withAlpha(0xFFFFB31A.toInt(), a), Shader.TileMode.CLAMP)
            c.drawRoundRect(rect, 16f, 16f, Theme.fill)
            Theme.fill.shader = null
            label?.let { Theme.drawText(c, it, x + w / 2, y + h / 2 + (if (textSize > 0) textSize else h * 0.36f) * 0.34f, if (textSize > 0) textSize else h * 0.36f, Theme.BROWN, Theme.Font.HEAD, alpha = a) }
        }
    }

    private fun ghost(c: Canvas, a: Float) {
        val ts = if (textSize > 0) textSize else h * 0.45f
        if (icon != null) Icons.draw(c, icon!!, x + h / 2, y + h / 2, h * 0.6f, iconColor, a)
        label?.let { Theme.drawText(c, it, if (icon != null) x + h + Theme.textWidth(it, ts) / 2 else x + w / 2, y + h / 2 + ts * 0.35f, ts, Theme.TEXT_DIM, Theme.Font.HEAD, alpha = a) }
    }
}

/** On/off switch used in settings and pause. */
class Toggle(val label: String, val icon: Icon, var value: Boolean, val onChange: (Boolean) -> Unit) : Widget() {
    private var knob = if (value) 1f else 0f
    private var down = false
    override fun update(dt: Float) {
        knob += ((if (value) 1f else 0f) - knob) * (dt * 14f).coerceAtMost(1f)
    }

    override fun touch(e: TouchEvent): Boolean {
        if (e.down && contains(e.x, e.y)) { down = true; return true }
        if (e.up && down) {
            down = false
            if (contains(e.x, e.y, 24f)) {
                value = !value
                com.shadowplay.engine.Game.audio.play(com.shadowplay.audio.Sfx.BUTTON)
                onChange(value)
            }
            return true
        }
        return down
    }

    override fun draw(c: Canvas, alpha: Float) {
        Theme.panel(c, x, y, x + w, y + h, 16f, alpha = alpha, top = 0xE6341F6E.toInt(), bottom = 0xE6211248.toInt(), borderW = 2f)
        Icons.draw(c, icon, x + 36f, y + h / 2, 30f, Theme.PRIMARY, alpha)
        Theme.drawText(c, label, x + 66f, y + h / 2 + 9f, 26f, Theme.TEXT, Theme.Font.HEAD, android.graphics.Paint.Align.LEFT, alpha = alpha)
        val sw = 74f
        val sh = 38f
        val sx = x + w - sw - 18f
        val sy = y + (h - sh) / 2
        val on = Theme.lerpColor(0xFF3A2A66.toInt(), Theme.SUCCESS, knob)
        Theme.gradientRect(c, sx, sy, sx + sw, sy + sh, sh / 2, Theme.withAlpha(Theme.lerpColor(on, 0xFFFFFFFF.toInt(), 0.15f), alpha), Theme.withAlpha(Theme.shade(on, 0.8f), alpha))
        val kx = sx + sh / 2 + (sw - sh) * knob
        Theme.fill.color = Theme.withAlpha(0xFFFFFFFF.toInt(), alpha)
        c.drawCircle(kx, sy + sh / 2, sh / 2 - 4f, Theme.fill)
        Theme.drawText(c, if (value) "ON" else "OFF", sx - 34f, y + h / 2 + 8f, 20f, if (value) Theme.SUCCESS else Theme.TEXT_DIM, Theme.Font.BODY_BOLD, alpha = alpha)
    }
}
