package com.glassbreaker.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import com.glassbreaker.audio.AudioManager
import com.glassbreaker.data.Profile
import com.glassbreaker.data.SaveManager
import com.glassbreaker.ui.Theme
import com.glassbreaker.ui.TouchEvent
import com.glassbreaker.ui.Widget
import kotlin.math.abs

/**
 * Global services. The game is portrait: everything is drawn on a virtual canvas 720 units wide;
 * the height follows the device aspect ratio (≈1280–1600).
 */
object Game {
    const val W = 720f
    var H = 1480f
    var safeTop = 0f
    var safeBottom = 0f
    var time = 0f
    lateinit var view: GameView
    lateinit var audio: AudioManager
    lateinit var saves: SaveManager
    lateinit var profile: Profile
    lateinit var appContext: Context
    var initialised = false

    /** Top/bottom edges of the safe content area (respects display cutouts). */
    val top get() = safeTop
    val bottom get() = H - safeBottom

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
    open val dim = 0.65f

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
    open fun close() { closing = true }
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
                Theme.fill.color = Theme.withAlpha(0xFF02040F.toInt(), o.dim * o.anim)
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
    /** Vsync timestamp of the frame being drawn, from [Choreographer]. */
    private var frameNanos = 0L
    private var smoothDt = 1f / 60f
    private val frameCallback = Choreographer.FrameCallback { t ->
        frameNanos = t
        invalidate()
    }
    private var scale = 1f
    private var laidOut = false

    init {
        isFocusable = true
        setOnApplyWindowInsetsListener { _, insets ->
            val cut = insets.displayCutout
            if (cut != null && scale > 0f) {
                Game.safeTop = cut.safeInsetTop / scale
                Game.safeBottom = cut.safeInsetBottom / scale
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
        scale = w / Game.W
        Game.H = h / scale
        rootWindowInsets?.displayCutout?.let {
            Game.safeTop = it.safeInsetTop / scale
            Game.safeBottom = it.safeInsetBottom / scale
        }
        if (!laidOut) { laidOut = true; screen.layout(); screen.enter() } else screen.layout()
    }

    override fun onDraw(canvas: Canvas) {
        // Step the game with vsync timestamps rather than System.nanoTime() at draw time: draw
        // time jitters by a few ms frame to frame, which showed up as uneven motion (judder).
        val now = if (frameNanos != 0L) frameNanos else System.nanoTime()
        val dt = if (last == 0L) smoothDt else ((now - last) / 1e9f).coerceIn(0f, 0.05f)
        last = now
        if (dt > 0f) {
            // light smoothing absorbs single-frame hiccups; real rate changes pass through quickly
            smoothDt = if (abs(dt - smoothDt) > smoothDt * 0.5f) dt else smoothDt + (dt - smoothDt) * 0.3f
            tick(smoothDt)
        }
        render(canvas)
        // next frame: the callback runs on the next vsync and invalidates, so the loop stops by
        // itself whenever the view is not being drawn (app in background)
        val ch = Choreographer.getInstance()
        ch.removeFrameCallback(frameCallback) // at most one pending, even if drawn twice in a frame
        ch.postFrameCallback(frameCallback)
    }

    override fun onDetachedFromWindow() {
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        super.onDetachedFromWindow()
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

    /** Draws the active screen in virtual 720-unit-wide coordinates. */
    fun render(canvas: Canvas) {
        if (!laidOut) return
        canvas.save()
        canvas.scale(scale, scale)
        screen.draw(canvas)
        if (fade < 1f) {
            Theme.fill.shader = null
            Theme.fill.color = Theme.withAlpha(0xFF02040F.toInt(), 1f - fade)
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
        screen.touch(TouchEvent(action, ev.getX(0) / scale, ev.getY(0) / scale, ev.eventTime / 1000f))
        return true
    }

    fun back() = screen.handleBack()
    fun pause() { last = 0L; frameNanos = 0L; screen.onPause() }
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
