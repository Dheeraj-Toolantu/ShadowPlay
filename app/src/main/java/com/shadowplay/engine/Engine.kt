package com.shadowplay.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import com.shadowplay.audio.AudioManager
import com.shadowplay.core.LevelDef
import com.shadowplay.data.Profile
import com.shadowplay.data.SaveManager
import com.shadowplay.ui.Theme
import com.shadowplay.ui.TouchEvent
import com.shadowplay.ui.Widget

/** Global services. Everything is drawn on a virtual canvas 720 units tall; width follows the aspect ratio. */
object Game {
    const val H = 720f
    var W = 1280f
    var safeLeft = 0f
    var safeRight = 0f
    var time = 0f
    lateinit var view: GameView
    lateinit var audio: AudioManager
    lateinit var saves: SaveManager
    lateinit var profile: Profile
    var levels: List<LevelDef> = emptyList()
    lateinit var appContext: Context

    /** Left/right edges of the safe content area (respects display cutouts). */
    val left get() = safeLeft
    val right get() = W - safeRight

    fun save() = saves.save(profile)
    fun go(s: Screen) = view.navigate(s)
    fun applySettings() {
        audio.musicOn = profile.music
        audio.sfxOn = profile.sfx
        audio.hapticsOn = profile.haptics
    }
}

abstract class Overlay {
    val widgets = ArrayList<Widget>()
    private var captured: Widget? = null
    var anim = 0f
    var closing = false
    open val dim = 0.6f

    open fun update(dt: Float) {
        anim = if (closing) (anim - dt * 5f).coerceAtLeast(0f) else (anim + dt * 4f).coerceAtMost(1f)
        widgets.forEach { it.update(dt) }
    }

    abstract fun draw(c: Canvas)
    fun drawWidgets(c: Canvas, alpha: Float = 1f) = widgets.forEach { if (it.visible) it.draw(c, alpha) }

    fun touch(e: TouchEvent) {
        if (closing) return
        if (e.down) {
            captured = widgets.lastOrNull { it.visible && it.touch(e) }
            if (captured == null) onTouch(e)
        } else {
            val cap = captured
            if (cap != null) { cap.touch(e); if (e.up || e.cancel) captured = null } else onTouch(e)
        }
    }

    open fun onTouch(e: TouchEvent) {}
    open fun back() { close() }
    fun close() { closing = true }
    /** Pop-in scale for dialog content. */
    fun popScale(): Float {
        val t = anim
        return if (closing) 0.9f + 0.1f * t else 0.85f + 0.15f * easeOutBack(t)
    }
}

abstract class Screen {
    val widgets = ArrayList<Widget>()
    private var captured: Widget? = null
    val overlays = ArrayList<Overlay>()
    var t = 0f

    /** Called when the screen becomes active and whenever the canvas size changes. */
    open fun layout() {}
    open fun enter() {}
    open fun leave() {}

    open fun update(dt: Float) {
        t += dt
        widgets.forEach { it.update(dt) }
        overlays.forEach { it.update(dt) }
        overlays.removeAll { it.closing && it.anim <= 0f }
    }

    abstract fun draw(c: Canvas)

    fun drawWidgets(c: Canvas, alpha: Float = 1f) = widgets.forEach { if (it.visible) it.draw(c, alpha) }

    fun drawOverlays(c: Canvas) {
        for (o in overlays) {
            if (o.dim > 0f) {
                Theme.fill.shader = null
                Theme.fill.color = Theme.withAlpha(0xFF0A0420.toInt(), o.dim * o.anim)
                c.drawRect(0f, 0f, Game.W, Game.H, Theme.fill)
            }
            o.draw(c)
        }
    }

    fun touch(e: TouchEvent) {
        val top = overlays.lastOrNull { !it.closing }
        if (top != null) { top.touch(e); captured = null; return }
        if (e.down) {
            captured = widgets.lastOrNull { it.visible && it.touch(e) }
            if (captured == null) onTouch(e)
        } else {
            val cap = captured
            if (cap != null) { cap.touch(e); if (e.up || e.cancel) captured = null } else onTouch(e)
        }
    }

    open fun onTouch(e: TouchEvent) {}

    fun handleBack() {
        val top = overlays.lastOrNull { !it.closing }
        if (top != null) top.back() else back()
    }

    open fun back() {}
    open fun onPause() {}
}

@SuppressLint("ViewConstructor")
class GameView(ctx: Context, first: Screen) : View(ctx) {
    private var screen: Screen = first
    private var next: Screen? = null
    private var fade = 1f
    private var fadingOut = false
    private var last = 0L
    private var scale = 1f
    private var laidOut = false

    init {
        isFocusable = true
        setOnApplyWindowInsetsListener { _, insets ->
            val cut = insets.displayCutout
            if (cut != null && scale > 0f) {
                Game.safeLeft = cut.safeInsetLeft / scale
                Game.safeRight = cut.safeInsetRight / scale
                if (laidOut) screen.layout()
            }
            insets
        }
    }

    fun navigate(s: Screen) {
        if (next != null) return
        next = s
        fadingOut = true
    }

    fun current() = screen

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w == 0 || h == 0) return
        scale = h / Game.H
        Game.W = w / scale
        rootWindowInsets?.displayCutout?.let {
            Game.safeLeft = it.safeInsetLeft / scale
            Game.safeRight = it.safeInsetRight / scale
        }
        if (!laidOut) { laidOut = true; screen.layout(); screen.enter() } else screen.layout()
    }

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceIn(0f, 0.05f)
        last = now
        tick(dt)
        render(canvas)
        postInvalidateOnAnimation()
    }

    /** Advances transitions and the active screen by [dt] seconds. */
    fun tick(dt: Float) {
        if (!laidOut) return
        Game.time += dt
        if (fadingOut) {
            fade -= dt * 6f
            if (fade <= 0f) {
                fade = 0f
                fadingOut = false
                screen.leave()
                screen = next!!
                next = null
                screen.layout()
                screen.enter()
            }
        } else if (fade < 1f) fade = (fade + dt * 5f).coerceAtMost(1f)
        screen.update(dt)
    }

    /** Draws the active screen in virtual 720-unit coordinates. */
    fun render(canvas: Canvas) {
        if (!laidOut) return
        canvas.save()
        canvas.scale(scale, scale)
        screen.draw(canvas)
        if (fade < 1f) {
            Theme.fill.shader = null
            Theme.fill.color = Theme.withAlpha(0xFF0A0420.toInt(), 1f - fade)
            canvas.drawRect(0f, 0f, Game.W, Game.H, Theme.fill)
        }
        canvas.restore()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (fadingOut || ev.actionIndex != 0 && ev.actionMasked != MotionEvent.ACTION_MOVE) return true
        val action = when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> MotionEvent.ACTION_DOWN
            MotionEvent.ACTION_MOVE -> MotionEvent.ACTION_MOVE
            MotionEvent.ACTION_UP -> MotionEvent.ACTION_UP
            MotionEvent.ACTION_CANCEL -> MotionEvent.ACTION_CANCEL
            else -> return true
        }
        screen.touch(TouchEvent(action, ev.getX(0) / scale, ev.getY(0) / scale))
        return true
    }

    fun back() = screen.handleBack()
    fun pause() { last = 0L; screen.onPause() }
}

fun easeOutBack(t: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val x = t - 1f
    return 1f + c3 * x * x * x + c1 * x * x
}

fun easeOutCubic(t: Float): Float { val x = 1f - t.coerceIn(0f, 1f); return 1f - x * x * x }
fun easeInOut(t: Float): Float { val x = t.coerceIn(0f, 1f); return x * x * (3f - 2f * x) }
fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
