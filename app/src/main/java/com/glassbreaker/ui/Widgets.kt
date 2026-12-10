package com.glassbreaker.ui

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import com.glassbreaker.audio.Sfx
import com.glassbreaker.engine.Game

/** Touch event in design coordinates (720-unit-wide virtual canvas). [time] is in seconds. */
class TouchEvent(val action: Int, val x: Float, val y: Float, val time: Float = 0f) {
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

enum class ButtonStyle { PRIMARY, SECONDARY, GREEN, ROUND, TILE, GHOST, MENU }

/** Button with pressed / disabled / selected (focused) states. */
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
    var accent = Theme.CYAN
    var selected = false
    var pulse = false
    var sub: String? = null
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
                    if (sound) Game.audio.play(Sfx.BUTTON)
                    Game.audio.haptic(8)
                    onClick()
                } else if (hit) Game.audio.play(Sfx.INVALID)
                return true
            }
            e.cancel -> { pressed = false; return true }
        }
        return false
    }

    override fun draw(c: Canvas, alpha: Float) {
        if (!visible) return
        val pulseS = if (pulse && enabled) 1f + 0.03f * kotlin.math.sin(time * 4.5f) else 1f
        val sc = (1f - 0.06f * pressAnim) * pulseS
        val cx = x + w / 2
        val cy = y + h / 2
        c.save()
        c.scale(sc, sc, cx, cy)
        val a = if (enabled) alpha else alpha * 0.5f
        when (style) {
            ButtonStyle.PRIMARY -> pill(c, 0xFFFFD45A.toInt(), 0xFFFF6A1A.toInt(), 0xFFB02A00.toInt(), Theme.TEXT, a, true)
            ButtonStyle.SECONDARY -> navy(c, a)
            ButtonStyle.GREEN -> pill(c, 0xFF7DFFB8.toInt(), 0xFF14B866.toInt(), 0xFF07703A.toInt(), Theme.TEXT, a, false)
            ButtonStyle.ROUND -> round(c, a)
            ButtonStyle.TILE -> tile(c, a)
            ButtonStyle.GHOST -> ghost(c, a)
            ButtonStyle.MENU -> menu(c, a)
        }
        badge?.let {
            val br = 16f
            val bx = x + w - 8f
            val by = y + 8f
            Theme.fill.shader = null
            Theme.fill.color = Theme.withAlpha(badgeColor, a)
            c.drawCircle(bx, by, br, Theme.fill)
            Theme.stroke.shader = null
            Theme.stroke.strokeWidth = 2.5f
            Theme.stroke.color = Theme.withAlpha(0xFFFFFFFF.toInt(), a)
            c.drawCircle(bx, by, br, Theme.stroke)
            Theme.drawText(c, it, bx, by + 7f, 19f, Theme.TEXT, Theme.Font.BODY_BOLD, alpha = a)
        }
        c.restore()
    }

    private fun pill(c: Canvas, top: Int, bottom: Int, lip: Int, textColor: Int, a: Float, hot: Boolean) {
        val rad = h * 0.32f
        val lipH = h * 0.09f
        if (hot && enabled) Theme.glow(c, x + w / 2, y + h / 2, w * 0.6f, 0xFFFF7A1A.toInt(), 0.22f * a)
        rect.set(x, y + lipH, x + w, y + h + lipH * 0.4f)
        Theme.fill.shader = null
        Theme.fill.color = Theme.withAlpha(lip, a)
        c.drawRoundRect(rect, rad, rad, Theme.fill)
        rect.set(x, y, x + w, y + h - lipH * 0.4f)
        Theme.fill.shader = LinearGradient(0f, y, 0f, y + h, Theme.withAlpha(top, a), Theme.withAlpha(bottom, a), Shader.TileMode.CLAMP)
        c.drawRoundRect(rect, rad, rad, Theme.fill)
        Theme.fill.shader = null
        Theme.fill.color = Theme.withAlpha(0x50FFFFFF, a)
        rect.set(x + rad * 0.5f, y + h * 0.08f, x + w - rad * 0.5f, y + h * 0.36f)
        c.drawRoundRect(rect, h * 0.12f, h * 0.12f, Theme.fill)
        Theme.stroke.shader = null
        Theme.stroke.strokeWidth = 2.5f
        Theme.stroke.color = Theme.withAlpha(0x88FFFFFF.toInt(), a)
        rect.set(x + 1f, y + 1f, x + w - 1f, y + h - lipH * 0.4f - 1f)
        c.drawRoundRect(rect, rad, rad, Theme.stroke)
        drawContent(c, textColor, a, y + h * 0.47f)
    }

    private fun navy(c: Canvas, a: Float) {
        val rad = h * 0.3f
        Theme.panel(c, x, y, x + w, y + h, rad, if (selected) Theme.GOLD else accent, alpha = a, borderW = 2.5f)
        drawContent(c, Theme.TEXT, a, y + h * 0.5f)
    }

    private fun drawContent(c: Canvas, textColor: Int, a: Float, midY: Float) {
        val ts = if (textSize > 0) textSize else h * 0.44f
        val lbl = label
        val subS = sub
        val ty = midY + ts * 0.36f - (if (subS != null) ts * 0.32f else 0f)
        if (lbl != null && icon != null) {
            val tw = Theme.textWidth(lbl, ts, Theme.Font.TITLE)
            val iconS = ts * 0.95f
            val total = tw + iconS + 12f
            val sx = x + (w - total) / 2
            Icons.draw(c, icon!!, sx + iconS / 2, midY - (if (subS != null) ts * 0.32f else 0f), iconS, textColor, a)
            drawLabel(c, lbl, sx + iconS + 12f + tw / 2, ty, ts, textColor, a)
        } else if (lbl != null) {
            drawLabel(c, lbl, x + w / 2, ty, ts, textColor, a)
        } else if (icon != null) {
            Icons.draw(c, icon!!, x + w / 2, midY, h * 0.5f, textColor, a)
        }
        if (subS != null) Theme.drawText(c, subS, x + w / 2, ty + ts * 0.82f, ts * 0.52f, Theme.withAlpha(0xFFFFFFFF.toInt(), 0.85f), Theme.Font.BODY_BOLD, alpha = a)
    }

    private fun drawLabel(c: Canvas, s: String, cx: Float, y: Float, size: Float, color: Int, a: Float) {
        Theme.drawText(c, s, cx, y, size, color, Theme.Font.TITLE, outline = 0x66000000, outlineW = size * 0.1f, alpha = a)
    }

    private fun round(c: Canvas, a: Float) {
        val r = minOf(w, h) / 2
        val cx = x + w / 2
        val cy = y + h / 2
        Theme.fill.shader = null
        Theme.fill.color = Theme.withAlpha(0x77000000, a)
        c.drawCircle(cx, cy + 4f, r, Theme.fill)
        Theme.fill.shader = LinearGradient(0f, cy - r, 0f, cy + r, Theme.withAlpha(if (selected) 0xFF2E5BD8.toInt() else 0xFF1C2B66.toInt(), a), Theme.withAlpha(if (selected) 0xFF16307E.toInt() else 0xFF0B1236.toInt(), a), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r, Theme.fill)
        Theme.fill.shader = null
        Theme.stroke.shader = null
        Theme.stroke.strokeWidth = 2.5f
        Theme.stroke.color = Theme.withAlpha(accent, a)
        c.drawCircle(cx, cy, r - 1.5f, Theme.stroke)
        icon?.let { Icons.draw(c, it, cx, cy, r * 0.95f, iconColor, a) }
        label?.let { Theme.drawText(c, it, cx, y + h + 24f, 19f, Theme.TEXT, Theme.Font.BODY_BOLD, outline = Theme.BG, outlineW = 4f, alpha = a) }
    }

    private fun tile(c: Canvas, a: Float) {
        Theme.panel(c, x, y, x + w, y + h, 22f, if (selected) Theme.GOLD else accent, 0xF0341E7A.toInt(), 0xF0140A3C.toInt(), a)
        Theme.glow(c, x + w / 2, y + h * 0.4f, minOf(w, h) * 0.5f, accent, 0.18f * a)
        val lbl = label
        val iconY = if (lbl != null) y + h * 0.42f else y + h / 2
        icon?.let { Icons.draw(c, it, x + w / 2, iconY, minOf(w, h) * (if (lbl != null) 0.42f else 0.55f), if (iconColor == Theme.TEXT) accent else iconColor, a) }
        if (lbl != null) Theme.drawText(c, lbl, x + w / 2, y + h - h * 0.12f, if (textSize > 0) textSize else h * 0.18f, Theme.TEXT, Theme.Font.HEAD, alpha = a)
    }

    /** Purple pill with a coloured icon disc on the left and a left-aligned label. */
    private fun menu(c: Canvas, a: Float) {
        val rad = h / 2
        rect.set(x, y + 5f, x + w, y + h + 5f)
        Theme.fill.shader = null
        Theme.fill.color = Theme.withAlpha(0xFF1E0A4A.toInt(), a)
        c.drawRoundRect(rect, rad, rad, Theme.fill)
        rect.set(x, y, x + w, y + h)
        Theme.fill.color = 0xFF4A1EA8.toInt()
        Theme.linear(Theme.fill, 0f, y, 0f, y + h, if (selected) 0xFFA060FF.toInt() else 0xFF8A4CF0.toInt(), 0xFF4A1EA8.toInt(), a)
        c.drawRoundRect(rect, rad, rad, Theme.fill)
        Theme.endLinear(Theme.fill)
        Theme.fill.color = Theme.withAlpha(0x33FFFFFF, a)
        rect.set(x + rad * 0.6f, y + h * 0.08f, x + w - rad * 0.6f, y + h * 0.4f)
        c.drawRoundRect(rect, h * 0.16f, h * 0.16f, Theme.fill)
        Theme.stroke.shader = null
        Theme.stroke.strokeWidth = 2.5f
        Theme.stroke.color = Theme.withAlpha(0xAAD8C0FF.toInt(), a)
        rect.set(x + 1f, y + 1f, x + w - 1f, y + h - 1f)
        c.drawRoundRect(rect, rad, rad, Theme.stroke)
        val ir = h * 0.38f
        val icx = x + rad + 4f
        val icy = y + h / 2
        // icon badge: solid accent disc (opaque paint, so the highlight's alpha above doesn't leak in)
        Theme.fill.color = 0xFFFFFFFF.toInt()
        Theme.fill.shader = android.graphics.RadialGradient(icx - ir * 0.3f, icy - ir * 0.3f, ir * 1.4f, Theme.withAlpha(Theme.lerpColor(accent, 0xFFFFFFFF.toInt(), 0.35f), a), Theme.withAlpha(accent, a), Shader.TileMode.CLAMP)
        c.drawCircle(icx, icy, ir, Theme.fill)
        Theme.fill.shader = null
        Theme.stroke.color = Theme.withAlpha(0xCCFFFFFF.toInt(), a); Theme.stroke.strokeWidth = 3f
        c.drawCircle(icx, icy, ir, Theme.stroke)
        icon?.let { Icons.draw(c, it, icx, icy, ir * 1.1f, 0xFFFFFFFF.toInt(), a) }
        val ts = if (textSize > 0) textSize else h * 0.4f
        label?.let { Theme.drawText(c, it, icx + ir + 22f, y + h / 2 + ts * 0.36f, ts, Theme.TEXT, Theme.Font.TITLE, Paint.Align.LEFT, outline = 0x66000000, outlineW = ts * 0.1f, alpha = a) }
        Icons.draw(c, Icon.RIGHT, x + w - rad, y + h / 2, h * 0.34f, Theme.withAlpha(0xFFFFFFFF.toInt(), 0.7f), a)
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
    var sub: String? = null

    override fun update(dt: Float) {
        knob += ((if (value) 1f else 0f) - knob) * (dt * 14f).coerceAtMost(1f)
    }

    override fun touch(e: TouchEvent): Boolean {
        if (e.down && contains(e.x, e.y)) { down = true; return true }
        if (e.up && down) {
            down = false
            if (contains(e.x, e.y, 24f)) {
                value = !value
                Game.audio.play(Sfx.BUTTON)
                Game.audio.haptic(8)
                onChange(value)
            }
            return true
        }
        return down
    }

    override fun draw(c: Canvas, alpha: Float) {
        Theme.panel(c, x, y, x + w, y + h, 18f, alpha = alpha, borderW = 1.5f, border = 0xFF2A5AB8.toInt())
        Icons.draw(c, icon, x + 40f, y + h / 2, 32f, Theme.CYAN, alpha)
        val subS = sub
        val ly = if (subS != null) y + h / 2 - 2f else y + h / 2 + 10f
        Theme.drawText(c, label, x + 76f, ly, 27f, Theme.TEXT, Theme.Font.HEAD, Paint.Align.LEFT, alpha = alpha)
        if (subS != null) Theme.drawText(c, subS, x + 76f, y + h / 2 + 24f, 18f, Theme.TEXT_DIM, Theme.Font.BODY, Paint.Align.LEFT, alpha = alpha)
        val sw = 78f
        val sh = 40f
        val sx = x + w - sw - 20f
        val sy = y + (h - sh) / 2
        val on = Theme.lerpColor(0xFF243163.toInt(), Theme.CYAN, knob)
        Theme.gradientRect(c, sx, sy, sx + sw, sy + sh, sh / 2, Theme.withAlpha(Theme.lerpColor(on, 0xFFFFFFFF.toInt(), 0.15f), alpha), Theme.withAlpha(Theme.shade(on, 0.75f), alpha))
        val kx = sx + sh / 2 + (sw - sh) * knob
        Theme.fill.color = Theme.withAlpha(0xFFFFFFFF.toInt(), alpha)
        c.drawCircle(kx, sy + sh / 2, sh / 2 - 4f, Theme.fill)
    }
}
