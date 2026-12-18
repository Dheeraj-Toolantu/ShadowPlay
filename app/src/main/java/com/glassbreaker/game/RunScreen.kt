package com.glassbreaker.game

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.glassbreaker.audio.Sfx
import com.glassbreaker.audio.Track
import com.glassbreaker.core.AutoPilot
import com.glassbreaker.core.Catalog
import com.glassbreaker.core.Difficulty
import com.glassbreaker.core.EvType
import com.glassbreaker.core.GestureRecognizer
import com.glassbreaker.core.GestureType
import com.glassbreaker.core.GlassType
import com.glassbreaker.core.Obstacle
import com.glassbreaker.core.PowerUp
import com.glassbreaker.core.RunConfig
import com.glassbreaker.core.RunSim
import com.glassbreaker.core.TutReq
import com.glassbreaker.core.Tuning
import com.glassbreaker.core.Upgrade
import com.glassbreaker.data.RunRecord
import com.glassbreaker.data.today
import com.glassbreaker.engine.Game
import com.glassbreaker.engine.Particles
import com.glassbreaker.engine.Screen
import com.glassbreaker.engine.easeOutBack
import com.glassbreaker.render.Textures
import com.glassbreaker.render.WorldRenderer
import com.glassbreaker.ui.Button
import com.glassbreaker.ui.ButtonStyle
import com.glassbreaker.ui.Icon
import com.glassbreaker.ui.Icons
import com.glassbreaker.ui.Theme
import com.glassbreaker.ui.TouchEvent
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The run: input (gestures + glass taps), simulation stepping, camera director, effects, HUD,
 * tutorial prompts, pause / game over flow and the QA debug overlay.
 */
class RunScreen(
    private val tutorial: Boolean = !Game.profile.tutorialDone,
    private val seed: Long = System.nanoTime(),
    private val worldId: String = Game.profile.world,
) : Screen() {
    val r = WorldRenderer()
    lateinit var sim: RunSim
    private val gr = GestureRecognizer()
    /** Optional autopilot (attract mode / automated screenshots). */
    var bot: AutoPilot? = null
    private val fx = Particles(500)

    private enum class Phase { PLAY, PAUSED, COUNTDOWN, ENDING, OVER }
    private var phase = Phase.PLAY
    private var countdown = 0f
    private var endT = 0f
    var record: RunRecord? = null; private set

    private class Popup(var text: String, var x: Float, var y: Float, var color: Int, var size: Float, var life: Float, val max: Float, val big: Boolean)
    private val popups = ArrayList<Popup>()
    private class Flyer(var x: Float, var y: Float, var t: Float)
    private val flyers = ArrayList<Flyer>()
    private var banner: String? = null
    private var bannerSub: String? = null
    private var bannerT = 0f
    private var bannerColor = Theme.CYAN
    private var flash = 0f
    private var flashColor = 0xFFFFFFFF.toInt()
    private var coinPulse = 0f
    private var comboPulse = 0f
    private var oopsText: String? = null
    private var oopsT = 0f
    private var lastScore = 0
    private var shownScore = 0f
    private var fps = 60f
    private var music: Track? = null
    private var boostsUsed = ArrayList<String>()

    private companion object {
        const val HUD_BAR_Y = 88f
        const val HUD_BAR_H = 78f
    }

    private val pauseBtn = Button(icon = Icon.PAUSE, style = ButtonStyle.GHOST) { pause() }.apply { iconColor = 0xFFFFFFFF.toInt() }
    private var comboBannerT = 0f
    private var comboBannerN = 0
    private var comboPts = 0
    private var comboShownPts = 0
    private class Ripple(val x: Float, val y: Float, var t: Float, val hit: Boolean)
    private val ripples = ArrayList<Ripple>()
    private val tmp = RectF()

    /** Caches a formatted HUD string until its value changes (String.format every frame churns memory). */
    private class NumText(private val fmt: (Int) -> String) {
        private var v = Int.MIN_VALUE
        private var s = ""
        fun of(n: Int): String { if (n != v) { v = n; s = fmt(n) }; return s }
    }
    private val levelText = NumText { "Lv. $it" }
    private val distText = NumText { "%,d m".format(it) }
    private val multText = NumText { "x$it" }
    private val scoreText = NumText { "%,d".format(it) }
    private val coinText = NumText { "%,d".format(it) }
    private val comboPtsText = NumText { "+%,d".format(it) }
    private val tierText = NumText { "${Difficulty.tierNames[it / 1000]}  ·  ${"%.2f".format((it % 1000) / 100f)}x" }
    private val tierWidth = object {
        private var key: String? = null
        private var w = 0f
        fun of(s: String): Float { if (s !== key) { key = s; w = Theme.textWidth(s, 20f) + 30f }; return w }
    }

    init {
        widgets.add(pauseBtn)
        start()
    }

    private fun start() {
        val p = Game.profile
        boostsUsed.clear()
        fun useBoost(k: String): Boolean {
            val n = p.boosts[k] ?: 0
            if (n <= 0) return false
            p.boosts[k] = n - 1
            boostsUsed.add(k)
            return true
        }
        val cfg = RunConfig(
            seed = seed, tutorial = tutorial,
            ballPower = p.level(Upgrade.BALL_POWER), comboLevel = p.level(Upgrade.COMBO_TIME),
            magnetLevel = p.level(Upgrade.MAGNET_RANGE), shieldLevel = p.level(Upgrade.SHIELD_TIME),
            startShield = useBoost("shield"), startMagnet = useBoost("magnet"), startMulti = useBoost("multi"),
        )
        if (boostsUsed.isNotEmpty()) Game.save()
        sim = RunSim(cfg)
        r.world = Catalog.world(worldId)
        r.character = Catalog.character(p.character)
        r.ball = Catalog.ball(p.ball)
        r.reducedFx = p.reducedFx
        r.reducedCamera = p.reducedCamera
        r.glass.clear()
        fx.clear()
        popups.clear(); flyers.clear()
        phase = Phase.PLAY
        record = null
        endT = 0f
        flash = 0f
        shownScore = 0f
        r.updateCamera(sim, 0.016f)
        if (tutorial) showBanner("TUTORIAL", "Follow the prompts", Theme.CYAN)
        else showBanner("GO!", r.world.name.uppercase(), Theme.ORANGE)
        if (boostsUsed.isNotEmpty()) popup("BOOSTS ACTIVE", Game.W / 2, Game.H * 0.62f, Theme.GOLD, 34f, true)
    }

    override fun layout() {
        pauseBtn.set(Game.W - 108f, Game.top + 20f + HUD_BAR_Y, 86f, HUD_BAR_H)
    }

    override fun enter() {
        playMusic(Track.RUN)
        Game.audio.play(Sfx.GO)
    }

    private fun playMusic(t: Track) { if (music != t) { music = t; Game.audio.music(t) } }

    fun restart() {
        Game.go(RunScreen(tutorial = false, worldId = worldId))
    }

    fun pause() {
        if (phase != Phase.PLAY && phase != Phase.COUNTDOWN) return
        phase = Phase.PAUSED
        gr.cancel()
        Game.audio.pause()
        overlays.add(PauseOverlay(this))
    }

    fun resume() {
        phase = Phase.COUNTDOWN
        countdown = 2.4f
        Game.audio.resume()
        Game.audio.play(Sfx.COUNT)
    }

    override fun onPause() { if (phase == Phase.PLAY || phase == Phase.COUNTDOWN) pause() }
    override fun back() { if (phase == Phase.PLAY || phase == Phase.COUNTDOWN) pause() }

    // ------------------------------------------------------------------ input
    override fun onTouch(e: TouchEvent) {
        if (phase != Phase.PLAY) return
        when {
            e.down -> gr.down(e.x, e.y, e.time)
            e.move -> { val g = gr.move(e.x, e.y, e.time); if (g != GestureType.NONE) sim.swipe(g) }
            e.up -> {
                when (val g = gr.up(e.x, e.y, e.time)) {
                    GestureType.TAP -> tap(e.x, e.y)
                    GestureType.NONE -> {}
                    else -> sim.swipe(g)
                }
            }
            e.cancel -> gr.cancel()
        }
    }

    fun inRange(o: Obstacle) = o.isGlass && o.state == 0 && o.z - sim.s in 1.5f..Tuning.TARGET_RANGE

    /** Resolves a tap to a glass panel: padded hit-rects first (nearest wins), then a proximity fallback. */
    fun tap(x: Float, y: Float): Boolean {
        val hit = tapTarget(x, y)
        if (ripples.size < 6) ripples.add(Ripple(x, y, 0f, hit))
        return hit
    }

    private fun tapTarget(x: Float, y: Float): Boolean {
        var best: Obstacle? = null
        var bestScore = Float.MAX_VALUE
        for (o in sim.obstacles) {
            if (!inRange(o)) continue
            if (!r.glassRect(o, tmp, 26f + 18f * (1f - (o.z - sim.s) / Tuning.TARGET_RANGE))) continue
            val inside = tmp.contains(x, y)
            val dist = hypot(tmp.centerX() - x, tmp.centerY() - y)
            val needs = r.needsBall(sim, o)
            // inside beats proximity; panels still needing hits beat ones already covered; nearer z breaks ties
            val sc = (if (inside) 0f else 10000f + dist) + (if (needs) 0f else 5000f) + (o.z - sim.s) * 0.5f
            if (!inside && dist > 150f) continue
            if (sc < bestScore) { bestScore = sc; best = o }
        }
        val t = best ?: return false
        if (!sim.shoot(t)) return false
        return true
    }

    // ------------------------------------------------------------------ update
    override fun update(dt: Float) {
        super.update(dt)
        if (dt > 0f) fps += (1f / dt - fps) * 0.05f
        when (phase) {
            Phase.PAUSED -> return
            Phase.COUNTDOWN -> {
                val before = countdown
                countdown -= dt
                if (before.toInt() != countdown.toInt() && countdown > 0f) Game.audio.play(Sfx.COUNT)
                if (countdown <= 0f) { phase = Phase.PLAY; Game.audio.play(Sfx.GO) }
                return
            }
            else -> {}
        }
        // fixed sub-steps so thin glass can never be tunnelled at top speed
        var left = dt
        while (left > 1e-5f) {
            val step = min(left, 1f / 120f)
            bot?.update(step)
            sim.update(step)
            handleEvents()
            r.glass.update(step * sim.timeScale)
            left -= step
        }
        r.updateCamera(sim, dt)
        fx.update(dt)
        val k = min(1f, dt * 10f)
        shownScore += (sim.stats.score - shownScore) * k
        if (abs(sim.stats.score - shownScore) < 1f) shownScore = sim.stats.score.toFloat()
        for (p in popups) { p.life -= dt; p.y -= dt * (if (p.big) 30f else 70f) }
        popups.removeAll { it.life <= 0f }
        for (f in flyers) f.t += dt * 2.4f
        flyers.removeAll { it.t >= 1f }
        if (bannerT > 0f) bannerT -= dt
        if (flash > 0f) flash = max(0f, flash - dt * 2.5f)
        if (coinPulse > 0f) coinPulse = max(0f, coinPulse - dt * 4f)
        if (comboPulse > 0f) comboPulse = max(0f, comboPulse - dt * 3f)
        if (oopsT > 0f) oopsT -= dt
        if (comboBannerT > 0f) comboBannerT -= dt
        for (rp in ripples) rp.t += dt
        ripples.removeAll { it.t > 0.45f }
        if (sim.tier >= 3) playMusic(Track.RUN_HIGH)
        Game.audio.duck(if (sim.timeScale < 0.8f) 0.45f else 1f)

        if (phase == Phase.ENDING) {
            endT += dt
            if (endT > 1.25f && record != null) {
                phase = Phase.OVER
                overlays.add(GameOverOverlay(this, record!!))
            }
        }
    }

    private fun project(x: Float, y: Float, z: Float, out: FloatArray) {
        out[0] = r.cam.sx(x, z); out[1] = r.cam.sy(y, z)
    }
    private val pt = FloatArray(2)

    private fun handleEvents() {
        val a = Game.audio
        val reduced = Game.profile.reducedFx
        for (e in sim.events) {
            when (e.type) {
                EvType.COIN -> {
                    project(e.x, e.y + 0.5f, max(e.z, r.cam.z + 1f), pt)
                    if (e.value == 1) {
                        a.play(Sfx.COIN, 0.55f, 1f + (sim.stats.coins % 6) * 0.04f)
                        if (flyers.size < 24) flyers.add(Flyer(pt[0], pt[1], 0f))
                    } else {
                        a.play(Sfx.COIN, 0.9f, 1.25f)
                        popup("+${e.value}", pt[0], pt[1] - 40f, Theme.GOLD, 34f, false)
                        fx.burst(pt[0], pt[1], if (reduced) 6 else 14, 380f, Theme.GOLD, Particles.Kind.STAR, 0.8f, 9f)
                    }
                    coinPulse = 1f
                }
                EvType.THROW -> { a.play(Sfx.THROW, 0.7f, 0.95f + (sim.balls.size % 4) * 0.04f); a.haptic(6) }
                EvType.GLASS_HIT -> {
                    val o = e.ref as Obstacle
                    a.play(if (o.glass == GlassType.ARMOURED) Sfx.ARMOR_HIT else Sfx.CRACK, 0.9f, 0.9f + e.value * 0.08f)
                    project(e.x, e.y, o.z, pt)
                    fx.burst(pt[0], pt[1], if (reduced) 4 else 10, 300f, if (o.glass == GlassType.ARMOURED) Theme.GOLD else 0xFFFFFFFF.toInt(), Particles.Kind.SPARK, 0.4f, 5f)
                    a.haptic(10)
                }
                EvType.GLASS_BREAK -> {
                    val o = e.ref as Obstacle
                    val g = o.glass ?: GlassType.STANDARD
                    a.play(when (g) {
                        GlassType.REINFORCED, GlassType.ARMOURED -> Sfx.SHATTER_HEAVY
                        GlassType.CRYSTAL -> Sfx.SHATTER_CRYSTAL
                        GlassType.NEON -> Sfx.SHATTER_NEON
                        else -> Sfx.SHATTER
                    }, 1f, 0.92f + ((o.id * 13) % 7) * 0.025f)
                    r.glass.shatter(o, r.world, reduced, sim.speed)
                    project(o.x, 1.6f, o.z, pt)
                    popup("+${e.value}", pt[0], pt[1] - 30f, r.glass.colorOf(g, r.world), 36f, false)
                    comboPts += e.value
                    if (!reduced) fx.burst(pt[0], pt[1], 12, 420f, r.glass.colorOf(g, r.world), Particles.Kind.SPARK, 0.5f, 6f)
                    r.shake = max(r.shake, if (g == GlassType.ARMOURED || g == GlassType.REINFORCED) 0.35f else 0.18f)
                    a.haptic(if (g == GlassType.ARMOURED) 28 else 16, g == GlassType.ARMOURED)
                }
                EvType.JUMP -> a.play(Sfx.JUMP, 0.8f)
                EvType.LAND -> a.play(Sfx.LAND, 0.5f)
                EvType.SLIDE -> a.play(Sfx.SLIDE, 0.8f)
                EvType.LANE -> a.play(Sfx.LANE, 0.5f, if (e.value < 0) 0.95f else 1.05f)
                EvType.BLOCKED -> { a.play(Sfx.INVALID, 0.5f); r.shake = max(r.shake, 0.12f) }
                EvType.NEAR_MISS -> {
                    a.play(Sfx.NEAR_MISS)
                    popup("NEAR MISS +30", Game.W / 2, Game.H * 0.46f, Theme.CYAN, 38f, true)
                    a.haptic(12)
                }
                EvType.PERFECT -> {
                    a.play(Sfx.PERFECT)
                    popup("${e.text} +40", Game.W / 2, Game.H * 0.42f, Theme.SUCCESS, 40f, true)
                }
                EvType.COMBO -> {
                    a.play(Sfx.COMBO, 0.8f, (0.9f + e.value * 0.05f).coerceAtMost(1.6f))
                    comboPulse = 1f
                    e.text?.removePrefix("+")?.toIntOrNull()?.let { comboPts += it }
                    if (e.value >= 3) { comboBannerT = 1.4f; comboBannerN = e.value; comboShownPts = comboPts }
                    if (e.text != null) a.haptic(25, true)
                }
                EvType.SLOWMO -> {
                    a.play(Sfx.SLOWMO)
                    flash = 0.35f; flashColor = Theme.CYAN
                }
                EvType.POWERUP -> {
                    a.play(Sfx.POWERUP)
                    val k = e.ref as PowerUp
                    popup(k.label.uppercase(), Game.W / 2, Game.H * 0.5f, r.powerColor(k), 42f, true)
                    flash = 0.3f; flashColor = r.powerColor(k)
                    a.haptic(20)
                }
                EvType.SHIELD_HIT -> {
                    a.play(Sfx.SHIELD_BREAK)
                    r.shake = 0.7f
                    flash = 0.5f; flashColor = Theme.CYAN
                    popup("SHIELD SAVED YOU!", Game.W / 2, Game.H * 0.46f, Theme.CYAN, 40f, true)
                    a.hapticPattern(0, 30, 40, 30)
                }
                EvType.CRASH -> crash(e.text)
                EvType.TIER -> {
                    a.play(Sfx.TIER)
                    showBanner(e.text ?: "", "SPEED UP!", Theme.ORANGE)
                }
                EvType.MILESTONE -> {
                    a.play(Sfx.BEST, 0.6f)
                    popup("${e.value} m!  +100", Game.W / 2, Game.top + 250f, Theme.GOLD, 38f, true)
                }
                EvType.MYSTERY -> {
                    a.play(Sfx.MYSTERY)
                    project(e.x, 2.2f, e.z, pt)
                    popup(e.text ?: "", Game.W / 2, Game.H * 0.36f, Theme.GOLD, 42f, true)
                    fx.burst(pt[0], pt[1], if (reduced) 8 else 20, 450f, Theme.GOLD, Particles.Kind.STAR, 0.9f, 10f)
                }
                EvType.TUTORIAL_DONE -> {
                    a.play(Sfx.BEST)
                    showBanner("TUTORIAL COMPLETE!", "Now run as far as you can", Theme.SUCCESS, 2.4f)
                    if (!Game.profile.tutorialDone) { Game.profile.tutorialDone = true; Game.save() }
                }
                EvType.MEGA_SMASH -> {
                    a.play(Sfx.SHATTER_HEAVY, 1f, 0.8f)
                    flash = 0.6f; flashColor = Theme.ORANGE
                    r.shake = 0.6f
                    showBanner("MEGA SMASH!", null, Theme.ORANGE, 1.2f)
                }
                EvType.TUTORIAL_OOPS -> {
                    a.play(Sfx.INVALID)
                    oopsText = e.text
                    oopsT = 2.2f
                    flash = 0.3f; flashColor = Theme.ALERT
                }
                EvType.COMBO_END -> comboPts = 0
            }
        }
    }

    private fun crash(tip: String?) {
        val a = Game.audio
        a.play(Sfx.CRASH)
        a.hapticPattern(0, 60, 50, 90)
        r.shake = 1f
        flash = 0.8f; flashColor = Theme.ALERT
        phase = Phase.ENDING
        endT = 0f
        gr.cancel()
        crashTip = tip
        record = Game.profile.record(sim.stats, today())
        Game.save()
        Game.audio.duck(0.3f)
    }

    var crashTip: String? = null; private set

    private fun popup(text: String, x: Float, y: Float, color: Int, size: Float, big: Boolean) {
        if (big) popups.removeAll { it.big && it.y > y - 60f && it.y < y + 60f }
        popups.add(Popup(text, x, y, color, size, if (big) 1.2f else 0.8f, if (big) 1.2f else 0.8f, big))
    }

    private fun showBanner(title: String, sub: String?, color: Int, len: Float = 1.8f) {
        banner = title; bannerSub = sub; bannerColor = color; bannerT = len
    }

    // ------------------------------------------------------------------ draw
    override fun draw(c: Canvas) {
        Theme.fill.reset(); Theme.fill.isAntiAlias = true
        c.drawColor(r.world.skyTop)
        r.draw(c, sim, sim.s, t, { o -> inRange(o) })
        fx.draw(c)
        drawSpeedLines(c)
        drawSlowmo(c)
        drawFlyers(c)
        drawPopups(c)
        drawRipples(c)
        drawComboBanner(c)
        if (phase != Phase.OVER) drawHud(c)
        drawTutorial(c)
        drawBanner(c)
        if (phase == Phase.COUNTDOWN) drawCountdown(c)
        if (flash > 0f) {
            Theme.fill.shader = null
            Theme.fill.color = Theme.withAlpha(flashColor, flash * 0.45f)
            c.drawRect(0f, 0f, Game.W, Game.H, Theme.fill)
        }
        if (Game.profile.debug) drawDebug(c)
        drawWidgets(c, if (phase == Phase.OVER || phase == Phase.ENDING) 0f else 1f)
        drawOverlays(c)
    }

    private fun drawSpeedLines(c: Canvas) {
        if (Game.profile.reducedFx) return
        val mul = sim.speed / Tuning.BASE_SPEED
        val k = ((mul - 1.15f) / 0.6f).coerceIn(0f, 1f) + (if (sim.comboSlowT > 0f) 0.6f else 0f)
        if (k <= 0.02f || sim.over) return
        val cx = Game.W / 2; val cy = r.cam.horizon
        Theme.stroke.shader = null
        for (i in 0 until 22) {
            val ang = i * 0.2856f + 0.3f
            val ph = ((t * (1.6f + (i % 5) * 0.3f) + i * 0.37f) % 1f)
            val d0 = 380f + ph * 700f
            val len = 90f + 120f * k
            val dx = kotlin.math.cos(ang * 6.2832f / 6.2832f * 1f + i); val dy = sin(ang + i * 1.3f)
            val n = hypot(dx, dy).coerceAtLeast(0.01f)
            val ux = dx / n; val uy = dy / n
            if (abs(uy) < 0.15f && abs(ux) < 0.5f) continue
            Theme.stroke.color = Theme.withAlpha(0xFFFFFFFF.toInt(), 0.16f * k * (1f - ph))
            Theme.stroke.strokeWidth = 2.5f
            c.drawLine(cx + ux * d0, cy + uy * d0, cx + ux * (d0 + len), cy + uy * (d0 + len), Theme.stroke)
        }
    }

    private fun drawSlowmo(c: Canvas) {
        val k = ((1f - sim.timeScale) / 0.6f).coerceIn(0f, 1f)
        if (k <= 0.02f || sim.tutorialActive && sim.tutorialFreeze > 0.1f && sim.comboSlowT <= 0f) {
            if (sim.tutorialFreeze > 0.05f) vignette(c, Theme.CYAN, sim.tutorialFreeze * 0.35f)
            return
        }
        vignette(c, if (sim.slowPowerT > 0f) Theme.PURPLE else Theme.CYAN, 0.5f * k)
        // cinematic letterbox
        val bar = 46f * k
        Theme.fill.shader = null
        Theme.fill.color = Theme.withAlpha(0xFF000000.toInt(), 0.85f)
        c.drawRect(0f, 0f, Game.W, bar, Theme.fill)
        c.drawRect(0f, Game.H - bar, Game.W, Game.H, Theme.fill)
    }

    private fun vignette(c: Canvas, color: Int, a: Float) {
        Theme.fill.shader = RadialGradient(Game.W / 2, Game.H / 2, Game.H * 0.62f, intArrayOf(0x00000000, 0x00000000, Theme.withAlpha(color, a)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, Game.W, Game.H, Theme.fill)
        Theme.fill.shader = null
    }

    private val coinHudX get() = Game.W - 150f
    private val coinHudY get() = Game.top + 54f

    private fun drawFlyers(c: Canvas) {
        val frames = Textures.coinFrames()
        for (f in flyers) {
            val k = f.t * f.t
            val x = f.x + (coinHudX - f.x) * k
            val y = f.y + (coinHudY - f.y) * k - sin(f.t * 3.14f) * 80f
            val rad = 16f - 4f * f.t
            tmp.set(x - rad, y - rad, x + rad, y + rad)
            c.drawBitmap(frames[((t * 16f).toInt() + flyers.indexOf(f)).mod(frames.size)], null, tmp, Textures.bmpPaint)
        }
    }

    private fun drawPopups(c: Canvas) {
        for (p in popups) {
            val age = p.max - p.life
            val pop = if (age < 0.18f) easeOutBack(age / 0.18f) else 1f
            val a = min(1f, p.life / 0.3f)
            if (p.big) Theme.drawPunch(c, p.text, p.x, p.y, p.size * pop, Theme.lerpColor(p.color, 0xFFFFFFFF.toInt(), 0.55f), p.color, glow = p.color, alpha = a)
            else Theme.drawText(c, p.text, p.x, p.y, p.size * pop, p.color, Theme.Font.TITLE, outline = 0xFF0A0620.toInt(), outlineW = 6f, alpha = a)
        }
    }

    private var avatarBmp: android.graphics.Bitmap? = null
    private var avatarFor: String? = null

    /** Circular HUD portrait, painted once per character instead of every frame through a clip path. */
    private fun avatar(): android.graphics.Bitmap {
        val ch = r.character
        avatarBmp?.let { if (avatarFor == ch.id) return it }
        val k = 3f // supersampled so it stays crisp on high-density screens
        val b = android.graphics.Bitmap.createBitmap((70f * k).toInt(), (70f * k).toInt(), android.graphics.Bitmap.Config.ARGB_8888)
        val bc = Canvas(b)
        bc.scale(k, k)
        com.glassbreaker.render.RunnerArt.drawFront(bc, 35f, 35f + 1.6f * 120f + 6f, 120f, ch, 0f)
        val mask = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN) }
        bc.drawCircle(35f, 35f, 35f, mask)
        avatarBmp = b
        avatarFor = ch.id
        return b
    }

    private fun drawHud(c: Canvas) {
        val p = Game.profile
        val top = Game.top + 20f
        // --- row 1: avatar + name/level (left), speed tier (right)
        val ax = 60f; val ay = top + 39f
        Theme.fill.shader = null
        Theme.fill.color = 0xFF2A1A5A.toInt()
        c.drawCircle(ax, ay, 38f, Theme.fill)
        tmp.set(ax - 35f, ay - 35f, ax + 35f, ay + 35f)
        c.drawBitmap(avatar(), null, tmp, Textures.bmpPaint)
        Theme.stroke.shader = null; Theme.stroke.strokeWidth = 3f; Theme.stroke.color = 0xFFFFC531.toInt()
        c.drawCircle(ax, ay, 37f, Theme.stroke)
        Theme.drawText(c, r.character.name, ax + 48f, top + 30f, 26f, Theme.TEXT, Theme.Font.HEAD, Paint.Align.LEFT)
        Theme.drawText(c, levelText.of(p.playerLevel()), ax + 48f, top + 56f, 20f, Theme.TEXT_DIM, Theme.Font.BODY_BOLD, Paint.Align.LEFT)
        Theme.progressBar(c, ax + 48f, top + 64f, 130f, 10f, p.levelProgress(), Theme.GOLD)
        // tier chip (top right)
        if (!sim.tutorialActive) {
            val txt = tierText.of(sim.tier * 1000 + (sim.speed / Tuning.BASE_SPEED * 100f + 0.5f).toInt())
            val tw = tierWidth.of(txt)
            val tx1 = Game.W - 22f
            Theme.hudCard(c, tx1 - tw, top + 22f, tx1, top + 56f, 17f, alpha = 0.85f, border = 0x55FF7A1A)
            Theme.drawText(c, txt, tx1 - tw / 2, top + 46f, 20f, if (sim.tier >= 3) Theme.ORANGE else Theme.TEXT_DIM, Theme.Font.HEAD)
        }
        // --- row 2: one bar [xN | score | coins | flag distance] with the pause button beside it
        val by0 = top + HUD_BAR_Y; val by1 = by0 + HUD_BAR_H
        val bx0 = 20f; val bx1 = pauseBtn.x - 12f
        val midY = (by0 + by1) / 2
        Theme.hudCard(c, bx0, by0, bx1, by1, 24f)
        val mult = maxOf(1, sim.combo)
        val ms = 1f + comboPulse * 0.2f
        tmp.set(bx0 + 7f, by0 + 7f, bx0 + 112f, by1 - 7f)
        Theme.linear(Theme.fill, 0f, tmp.top, 0f, tmp.bottom, 0xFFFFC531.toInt(), 0xFFE07800.toInt())
        c.drawRoundRect(tmp, 18f, 18f, Theme.fill)
        Theme.endLinear(Theme.fill)
        Theme.stroke.shader = null; Theme.stroke.strokeWidth = 2.5f; Theme.stroke.color = 0xAAFFF4C0.toInt()
        c.drawRoundRect(tmp, 18f, 18f, Theme.stroke)
        Theme.drawPunch(c, multText.of(mult), tmp.centerX(), tmp.bottom - 13f, 44f * ms, 0xFFFFFFFF.toInt(), 0xFFFFF0B0.toInt(), glow = if (mult > 1) Theme.ORANGE else 0, skew = 0f)
        if (sim.combo >= 2) {
            val frac = (sim.comboT / com.glassbreaker.core.Effects.comboWindow(p.level(Upgrade.COMBO_TIME))).coerceIn(0f, 1f)
            Theme.roundRect(c, tmp.left + 8f, tmp.bottom - 6f, tmp.left + 8f + (tmp.width() - 16f) * frac, tmp.bottom - 2f, 2f, 0xFFFFFFFF.toInt())
        }
        Theme.drawText(c, scoreText.of(shownScore.toInt()), bx0 + 126f, by1 - 22f, 42f, Theme.TEXT, Theme.Font.TITLE, Paint.Align.LEFT)
        // coins
        val cs = 1f + coinPulse * 0.25f
        val ccx = bx0 + 300f
        Theme.coin(c, ccx, midY, 19f * cs)
        Theme.drawText(c, coinText.of(sim.stats.coins), ccx + 26f, by1 - 24f, 34f, Theme.GOLD, Theme.Font.TITLE, Paint.Align.LEFT)
        // divider, then the checkered flag and distance
        val fx0 = bx0 + 420f
        Theme.roundRect(c, fx0, by0 + 16f, fx0 + 2f, by1 - 16f, 1f, 0x44FFFFFF)
        Theme.roundRect(c, fx0 + 14f, by0 + 18f, fx0 + 17f, by1 - 16f, 1.5f, 0xFFE8E8F0.toInt())
        for (fy in 0 until 3) for (fx in 0 until 4) {
            val col = if ((fx + fy) % 2 == 0) 0xFFFFFFFF.toInt() else 0xFF20203A.toInt()
            val x0 = fx0 + 17f + fx * 6f; val y0 = by0 + 18f + fy * 6f + kotlin.math.sin(t * 6f + fx) * 1.2f
            Theme.roundRect(c, x0, y0, x0 + 6f, y0 + 6f, 0f, col)
        }
        Theme.drawText(c, distText.of(sim.stats.distance.toInt()), bx1 - 14f, by1 - 24f, 32f, Theme.TEXT, Theme.Font.TITLE, Paint.Align.RIGHT)
        // pause: blue rounded square behind the ghost button
        tmp.set(pauseBtn.x, pauseBtn.y, pauseBtn.x + pauseBtn.w, pauseBtn.y + pauseBtn.h)
        Theme.linear(Theme.fill, 0f, tmp.top, 0f, tmp.bottom, 0xFF4A8CFF.toInt(), 0xFF1A44C8.toInt())
        c.drawRoundRect(tmp, 22f, 22f, Theme.fill)
        Theme.endLinear(Theme.fill)
        Theme.stroke.strokeWidth = 2.5f; Theme.stroke.color = 0xAAFFFFFF.toInt()
        c.drawRoundRect(tmp, 22f, 22f, Theme.stroke)
        // power-up timers (left column)
        var py = by1 + 14f
        fun timer(k: PowerUp, left: Float, total: Float) {
            if (left <= 0f) return
            val col = r.powerColor(k)
            val cx = 26f + 36f; val cy = py + 36f
            Theme.fill.shader = null
            Theme.fill.color = 0xC0140A3A.toInt()
            c.drawCircle(cx, cy, 33f, Theme.fill)
            Theme.stroke.shader = null
            Theme.stroke.strokeWidth = 6f
            Theme.stroke.color = Theme.withAlpha(col, 0.25f)
            c.drawCircle(cx, cy, 30f, Theme.stroke)
            Theme.stroke.color = col
            tmp.set(cx - 30f, cy - 30f, cx + 30f, cy + 30f)
            val blink = left < 2f && ((t * 8f).toInt() % 2 == 0)
            if (!blink) c.drawArc(tmp, -90f, 360f * (left / total).coerceIn(0f, 1f), false, Theme.stroke)
            Icons.draw(c, r.powerIcon(k), cx, cy, 30f, 0xFFFFFFFF.toInt())
            py += 78f
        }
        timer(PowerUp.SHIELD, sim.shieldT, com.glassbreaker.core.Effects.shieldDuration(p.level(Upgrade.SHIELD_TIME)))
        timer(PowerUp.MAGNET, sim.magnetT, com.glassbreaker.core.Effects.magnetDuration(p.level(Upgrade.MAGNET_RANGE)))
        timer(PowerUp.MULTIBALL, sim.multiT, PowerUp.MULTIBALL.baseDuration)
        timer(PowerUp.SLOWMO, sim.slowPowerT, PowerUp.SLOWMO.baseDuration)
    }

    private val tmpPath = android.graphics.Path()

    /** Tilted "COMBO xN / +points" slash banner (left side), as in the key art. */
    private fun drawComboBanner(c: Canvas) {
        if (comboBannerT <= 0f) return
        val age = 1.4f - comboBannerT
        val k = if (age < 0.22f) easeOutBack(age / 0.22f) else 1f
        val a = min(1f, comboBannerT / 0.3f)
        val cx = 220f; val cy = Game.top + 330f
        c.save()
        c.rotate(-12f, cx, cy)
        c.scale(k, k, cx, cy)
        // red slash ribbon
        tmpPath.reset()
        tmpPath.moveTo(cx - 200f, cy + 18f); tmpPath.lineTo(cx + 210f, cy + 4f); tmpPath.lineTo(cx + 190f, cy + 62f); tmpPath.lineTo(cx - 170f, cy + 70f); tmpPath.close()
        Theme.linear(Theme.fill, cx - 200f, 0f, cx + 210f, 0f, 0x00E8102A, 0xFFE8102A.toInt(), a)
        c.drawPath(tmpPath, Theme.fill)
        Theme.endLinear(Theme.fill)
        Theme.drawPunch(c, "COMBO x$comboBannerN", cx, cy, 66f, 0xFFFFF4B0.toInt(), 0xFFFFA000.toInt(), glow = Theme.ORANGE, alpha = a)
        Theme.drawPunch(c, comboPtsText.of(comboShownPts), cx + 30f, cy + 56f, 42f, 0xFFFFFFFF.toInt(), 0xFFFFD0D0.toInt(), alpha = a)
        c.restore()
    }

    private fun drawRipples(c: Canvas) {
        for (rp in ripples) {
            val k = rp.t / 0.45f
            val col = if (rp.hit) Theme.CYAN else 0xAAFFFFFF.toInt()
            Theme.stroke.shader = null
            for (q in 0 until 3) {
                val rr = 14f + q * 16f + k * 40f
                Theme.stroke.strokeWidth = 5f - q
                Theme.stroke.color = Theme.withAlpha(col, (1f - k) * (1f - q * 0.25f))
                c.drawCircle(rp.x, rp.y, rr, Theme.stroke)
            }
            Theme.fill.shader = null
            Theme.fill.color = Theme.withAlpha(0xFFFFFFFF.toInt(), 1f - k)
            c.drawCircle(rp.x, rp.y, 7f, Theme.fill)
        }
    }

    private fun drawBanner(c: Canvas) {
        val title = banner ?: return
        if (bannerT <= 0f) return
        val total = 1.8f
        val age = (total - bannerT).coerceAtLeast(0f)
        val inK = if (age < 0.25f) easeOutBack(age / 0.25f) else 1f
        val a = min(1f, bannerT / 0.3f)
        val y = Game.H * 0.3f
        Theme.fill.shader = LinearGradient(0f, 0f, Game.W, 0f, intArrayOf(0x00000000, Theme.withAlpha(0xFF0A0F2E.toInt(), 0.8f * a), Theme.withAlpha(0xFF0A0F2E.toInt(), 0.8f * a), 0x00000000), floatArrayOf(0f, 0.2f, 0.8f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, y - 70f, Game.W, y + (if (bannerSub != null) 50f else 24f), Theme.fill)
        Theme.fill.shader = null
        Theme.drawPunch(c, title, Game.W / 2, y, 72f * inK, Theme.lerpColor(bannerColor, 0xFFFFFFFF.toInt(), 0.6f), bannerColor, glow = bannerColor, alpha = a)
        bannerSub?.let { Theme.drawText(c, it, Game.W / 2, y + 38f, 26f, Theme.TEXT, Theme.Font.HEAD, alpha = a) }
    }

    private fun drawCountdown(c: Canvas) {
        val n = countdown.toInt() + 1
        val f = countdown - countdown.toInt()
        Theme.drawPunch(c, n.toString(), Game.W / 2, Game.H * 0.45f, 160f * (0.8f + 0.4f * f), 0xFFFFFFFF.toInt(), Theme.CYAN, glow = Theme.CYAN, alpha = min(1f, f * 3f + 0.2f))
    }

    // ------------------------------------------------------------------ tutorial
    private fun drawTutorial(c: Canvas) {
        if (oopsT > 0f && oopsText != null) {
            val a = min(1f, oopsT / 0.3f)
            Theme.panel(c, 60f, Game.H * 0.56f, Game.W - 60f, Game.H * 0.56f + 90f, 22f, border = Theme.ALERT, alpha = a)
            Theme.drawText(c, "OOPS!", Game.W / 2, Game.H * 0.56f + 36f, 28f, Theme.ALERT, Theme.Font.TITLE, alpha = a)
            Theme.drawText(c, oopsText!!, Game.W / 2, Game.H * 0.56f + 70f, 24f, Theme.TEXT, Theme.Font.BODY_BOLD, alpha = a)
        }
        if (!sim.tutorialActive || !sim.tutorialPromptVisible || sim.tutorialStep < 0) return
        val step = sim.tutorialSteps[sim.tutorialStep]
        val y = Game.top + 300f
        val a = 1f
        Theme.panel(c, 50f, y - 52f, Game.W - 50f, y + 26f, 24f, border = Theme.CYAN, alpha = 0.95f)
        Theme.drawPunch(c, step.prompt, Game.W / 2, y, 36f, 0xFFFFFFFF.toInt(), 0xFFB8F4FF.toInt(), glow = Theme.CYAN, skew = -0.1f, alpha = a)
        // animated hand
        val ph = (t * 1.1f) % 1f
        when (step.req) {
            TutReq.GLASS -> {
                val target = sim.obstacles.filter { it.tutorialStep == sim.tutorialStep && it.state == 0 && inRange(it) }.minByOrNull { it.z }
                if (target != null && r.glassRect(target, tmp, 0f)) {
                    val cx = tmp.centerX(); val cy = tmp.centerY()
                    val ring = 20f + ph * 60f
                    Theme.stroke.shader = null
                    Theme.stroke.strokeWidth = 5f
                    Theme.stroke.color = Theme.withAlpha(Theme.CYAN, 1f - ph)
                    c.drawCircle(cx, cy, ring, Theme.stroke)
                    hand(c, cx + 20f, cy + 30f - (if (ph < 0.3f) ph * 40f else 12f))
                }
            }
            else -> {
                val (dx, dy) = when (step.req) {
                    TutReq.JUMP -> 0f to -1f
                    TutReq.SLIDE -> 0f to 1f
                    else -> (if (step.lane < sim.lane) -1f else 1f) to 0f
                }
                val cx = Game.W / 2; val cy = Game.H * 0.7f
                val k = com.glassbreaker.engine.easeInOut(ph)
                Theme.stroke.shader = null
                Theme.stroke.strokeWidth = 10f
                Theme.stroke.color = Theme.withAlpha(Theme.CYAN, 0.6f * (1f - ph))
                c.drawLine(cx - dx * 90f, cy - dy * 90f, cx - dx * 90f + dx * 180f * k, cy - dy * 90f + dy * 180f * k, Theme.stroke)
                hand(c, cx - dx * 90f + dx * 180f * k + 16f, cy - dy * 90f + dy * 180f * k + 20f)
            }
        }
    }

    private fun hand(c: Canvas, x: Float, y: Float) {
        Theme.fill.shader = null
        Theme.fill.color = 0xFFFFFFFF.toInt()
        tmp.set(x - 14f, y - 40f, x + 6f, y + 10f)
        c.drawRoundRect(tmp, 10f, 10f, Theme.fill)
        tmp.set(x - 18f, y - 2f, x + 36f, y + 50f)
        c.drawRoundRect(tmp, 18f, 18f, Theme.fill)
        Theme.stroke.shader = null
        Theme.stroke.strokeWidth = 3f
        Theme.stroke.color = 0xFF0A0F2E.toInt()
        tmp.set(x - 14f, y - 40f, x + 6f, y + 10f)
        c.drawRoundRect(tmp, 10f, 10f, Theme.stroke)
        tmp.set(x - 18f, y - 2f, x + 36f, y + 50f)
        c.drawRoundRect(tmp, 18f, 18f, Theme.stroke)
    }

    // ------------------------------------------------------------------ debug
    private fun drawDebug(c: Canvas) {
        val lines = listOf(
            "FPS ${fps.toInt()}   seed $seed",
            "speed %.1f m/s (%.2fx)  tier ${sim.tier}  clock %.1fs".format(sim.speed, sim.speed / Tuning.BASE_SPEED, sim.clock),
            "pattern ${sim.lastPatternName}  gap %.2fs".format(sim.lastGap),
            "lanes ${sim.laneOccupancy()}",
            "gesture ${gr.last}  timeScale %.2f".format(sim.timeScale),
            "balls ${sim.balls.size}  shards ${r.glass.count}  obstacles ${sim.obstacles.size}",
        )
        val y0 = Game.bottom - 24f - lines.size * 26f
        Theme.fill.shader = null
        Theme.fill.color = 0xAA000000.toInt()
        c.drawRect(0f, y0 - 30f, Game.W, Game.bottom, Theme.fill)
        for ((i, l) in lines.withIndex()) Theme.drawText(c, l, 16f, y0 + i * 26f, 20f, 0xFF7CFFB0.toInt(), Theme.Font.BODY, Paint.Align.LEFT)
    }

    /** For tests: run [seconds] of simulation with an autopilot, as fast as possible. */
    fun simulate(seconds: Float, dt: Float = 1f / 60f) {
        var t0 = 0f
        while (t0 < seconds) { update(dt); t0 += dt }
    }
}
