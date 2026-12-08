package com.shadowplay.screens

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.Shader
import com.shadowplay.art.Art
import com.shadowplay.audio.Track
import com.shadowplay.engine.Game
import com.shadowplay.engine.Screen
import com.shadowplay.ui.Button
import com.shadowplay.ui.ButtonStyle
import com.shadowplay.ui.Icon
import com.shadowplay.ui.Theme

/** Base for menu pages: starry backdrop, back button, ribbon title, currency badges, toasts. */
abstract class PageScreen(val title: String, private val showCurrency: Boolean = true) : Screen() {
    protected val backBtn = Button(icon = Icon.BACK, style = ButtonStyle.ROUND) { back() }
    private var toast: String? = null
    private var toastT = 0f
    private val path = Path()

    init { widgets.add(backBtn) }

    override fun enter() { Game.audio.music(Track.MENU) }

    override fun layout() {
        backBtn.set(Game.left + 24f, 22f, 66f, 66f)
    }

    override fun back() = Game.go(HomeScreen())

    fun toast(msg: String) { toast = msg; toastT = 2.6f }

    override fun update(dt: Float) {
        super.update(dt)
        if (toastT > 0f) toastT -= dt
    }

    override fun draw(c: Canvas) {
        Art.background(c, Art.Bg.MENU, t)
        drawContent(c)
        drawHeader(c)
        drawWidgets(c)
        drawAfter(c)
        drawToast(c)
        drawOverlays(c)
    }

    abstract fun drawContent(c: Canvas)
    open fun drawAfter(c: Canvas) {}

    protected fun drawHeader(c: Canvas) {
        val cx = Game.W / 2
        ribbon(c, cx, 56f, Theme.textWidth(title, 46f, Theme.Font.TITLE) + 150f, title)
        if (showCurrency) {
            val r = Game.right - 24f
            Theme.resourceBadge(c, r - 160f, 30f, 160f, 48f, true, Game.profile.gems)
            Theme.resourceBadge(c, r - 350f, 30f, 180f, 48f, false, Game.profile.coins)
        }
    }

    companion object {
        private val rp = Path()

        /** Golden ribbon banner with title text (as on the World / Level screens of the UI board). */
        fun ribbon(c: Canvas, cx: Float, cy: Float, w: Float, text: String, size: Float = 46f) {
            val h = size * 1.3f
            val hw = w / 2
            rp.reset()
            rp.moveTo(cx - hw - 40f, cy - h * 0.3f); rp.lineTo(cx - hw + 10f, cy - h * 0.3f); rp.lineTo(cx - hw + 10f, cy + h * 0.55f)
            rp.lineTo(cx - hw - 40f, cy + h * 0.55f); rp.lineTo(cx - hw - 22f, cy + h * 0.12f); rp.close()
            rp.moveTo(cx + hw + 40f, cy - h * 0.3f); rp.lineTo(cx + hw - 10f, cy - h * 0.3f); rp.lineTo(cx + hw - 10f, cy + h * 0.55f)
            rp.lineTo(cx + hw + 40f, cy + h * 0.55f); rp.lineTo(cx + hw + 22f, cy + h * 0.12f); rp.close()
            Theme.fill.shader = null
            Theme.fill.color = 0xFFA8640A.toInt()
            c.drawPath(rp, Theme.fill)
            rp.reset()
            rp.moveTo(cx - hw, cy - h / 2); rp.quadTo(cx, cy - h / 2 - 12f, cx + hw, cy - h / 2)
            rp.lineTo(cx + hw, cy + h / 2); rp.quadTo(cx, cy + h / 2 - 12f, cx - hw, cy + h / 2); rp.close()
            Theme.fill.shader = LinearGradient(0f, cy - h / 2, 0f, cy + h / 2, 0xFFFFE9A0.toInt(), 0xFFE8A020.toInt(), Shader.TileMode.CLAMP)
            c.drawPath(rp, Theme.fill)
            Theme.fill.shader = null
            Theme.stroke.strokeWidth = 3f
            Theme.stroke.color = 0xFF9A5A00.toInt()
            c.drawPath(rp, Theme.stroke)
            Theme.drawText(c, text, cx, cy + size * 0.32f, size, Theme.BROWN, Theme.Font.TITLE)
        }
    }

    private fun drawToast(c: Canvas) {
        val m = toast ?: return
        if (toastT <= 0f) return
        val a = (toastT / 0.4f).coerceIn(0f, 1f)
        val w = Theme.textWidth(m, 24f, Theme.Font.BODY_BOLD) + 60f
        val cx = Game.W / 2
        Theme.panel(c, cx - w / 2, Game.H - 100f, cx + w / 2, Game.H - 48f, 26f, Theme.PRIMARY, alpha = a, borderW = 2f)
        Theme.drawText(c, m, cx, Game.H - 66f, 24f, Theme.TEXT, Theme.Font.BODY_BOLD, alpha = a)
    }
}
