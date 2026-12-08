package com.glassbreaker.screens

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Shader
import com.glassbreaker.core.Catalog
import com.glassbreaker.engine.Game
import com.glassbreaker.engine.Screen
import com.glassbreaker.render.WorldRenderer
import com.glassbreaker.ui.Button
import com.glassbreaker.ui.ButtonStyle
import com.glassbreaker.ui.Icon
import com.glassbreaker.ui.Theme
import kotlin.math.min

/** Live, slowly rolling 3D world used behind every menu, dimmed for legibility. */
object MenuBackdrop {
    private val r = WorldRenderer()
    private var s = 0f

    fun draw(c: Canvas, dim: Float = 0.55f, worldId: String = Game.profile.world) {
        r.world = Catalog.world(worldId)
        r.reducedFx = Game.profile.reducedFx
        s = Game.time * 9f
        r.horizonFrac = 0.4f
        r.place(s)
        c.drawColor(r.world.skyTop)
        r.draw(c, null, s, Game.time)
        Theme.fill.shader = LinearGradient(0f, 0f, 0f, Game.H,
            intArrayOf(Theme.withAlpha(0xFF050824.toInt(), dim * 0.7f), Theme.withAlpha(0xFF050824.toInt(), dim * 0.35f), Theme.withAlpha(0xFF050824.toInt(), dim + 0.25f)),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, Game.W, Game.H, Theme.fill)
        Theme.fill.shader = null
    }
}

/** Sub-page frame: rolling backdrop, back button, title, coin balance and transient toasts. */
abstract class PageScreen(private val title: String, private val icon: Icon? = null) : Screen() {
    protected val backB = Button(icon = Icon.BACK, style = ButtonStyle.ROUND) { back() }
    private var toast: String? = null
    private var toastColor = Theme.CYAN
    private var toastT = 0f
    protected val contentTop get() = Game.top + 150f
    open val showCoins = true

    init { widgets.add(backB) }

    override fun layout() {
        backB.set(22f, Game.top + 26f, 84f, 84f)
        layoutPage()
    }

    abstract fun layoutPage()

    override fun back() = Game.go(HomeScreen())

    fun toast(msg: String, color: Int = Theme.CYAN) { toast = msg; toastColor = color; toastT = 1.8f }

    override fun update(dt: Float) {
        super.update(dt)
        if (toastT > 0f) toastT -= dt
    }

    override fun draw(c: Canvas) {
        MenuBackdrop.draw(c, 0.72f)
        Theme.drawPunch(c, title, Game.W / 2 - (if (showCoins) 20f else 0f), Game.top + 92f, min(54f, 54f * 290f / Theme.textWidth(title, 54f, Theme.Font.TITLE)), 0xFFFFFFFF.toInt(), 0xFF8FE9FF.toInt(), glow = Theme.CYAN)
        if (showCoins) Theme.coinBadge(c, Game.W - 196f, Game.top + 44f, 176f, 52f, Game.profile.coins)
        drawPage(c)
        drawWidgets(c)
        if (toastT > 0f && toast != null) {
            val a = min(1f, toastT / 0.3f)
            val y = Game.bottom - 150f
            Theme.panel(c, 70f, y - 50f, Game.W - 70f, y + 30f, 26f, border = toastColor, alpha = a)
            Theme.drawText(c, toast!!, Game.W / 2, y + 2f, 30f, Theme.TEXT, Theme.Font.HEAD, alpha = a)
        }
        drawOverlays(c)
        @Suppress("UNUSED_EXPRESSION") icon
    }

    abstract fun drawPage(c: Canvas)
}
