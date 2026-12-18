package com.glassbreaker.game

import android.graphics.Canvas
import com.glassbreaker.audio.Sfx
import com.glassbreaker.data.RunRecord
import com.glassbreaker.engine.Game
import com.glassbreaker.engine.Overlay
import com.glassbreaker.screens.HomeScreen
import com.glassbreaker.screens.ResultsScreen
import com.glassbreaker.ui.Button
import com.glassbreaker.ui.ButtonStyle
import com.glassbreaker.ui.Icon
import com.glassbreaker.ui.Icons
import com.glassbreaker.ui.Theme
import com.glassbreaker.ui.Toggle
import kotlin.math.sin

class PauseOverlay(private val run: RunScreen) : Overlay() {
    private val top get() = Game.H / 2 - 430f
    private val resumeB = Button("RESUME", Icon.PLAY, ButtonStyle.PRIMARY) { close(); run.resume() }
    private val restartB = Button("RESTART", Icon.REPLAY, ButtonStyle.SECONDARY) { close(); run.restart() }
    private val homeB = Button("QUIT TO HOME", Icon.HOME, ButtonStyle.GHOST) { close(); Game.go(HomeScreen()) }
    private val music = Toggle("Music", Icon.MUSIC, Game.profile.music) { Game.profile.music = it; Game.applySettings(); Game.save() }
    private val sfx = Toggle("Sound effects", Icon.SOUND, Game.profile.sfx) { Game.profile.sfx = it; Game.applySettings(); Game.save() }
    private val haptics = Toggle("Haptics", Icon.VIBRATE, Game.profile.haptics) { Game.profile.haptics = it; Game.applySettings(); Game.save() }

    init {
        val l = 100f; val w = Game.W - 200f
        resumeB.set(l, top + 200f, w, 104f)
        restartB.set(l, top + 320f, w, 88f)
        music.set(l, top + 430f, w, 84f)
        sfx.set(l, top + 524f, w, 84f)
        haptics.set(l, top + 618f, w, 84f)
        homeB.set(l, top + 730f, w, 76f)
        widgets.addAll(listOf(resumeB, restartB, music, sfx, haptics, homeB))
    }

    override fun back() { close(); run.resume() }

    override fun draw(c: Canvas) {
        val s = popScale()
        c.save()
        c.scale(s, s, Game.W / 2, Game.H / 2)
        Theme.panel(c, 70f, top, Game.W - 70f, top + 850f, 34f, alpha = anim)
        Theme.drawPunch(c, "PAUSED", Game.W / 2, top + 100f, 78f, 0xFFFFFFFF.toInt(), 0xFF8FE9FF.toInt(), glow = Theme.CYAN, alpha = anim)
        val st = run.sim.stats
        Theme.drawText(c, "${st.distance.toInt()} m   ·   ${"%,d".format(st.score)} pts   ·   ${st.glass} glass", Game.W / 2, top + 152f, 24f, Theme.TEXT_DIM, Theme.Font.HEAD, alpha = anim)
        drawWidgets(c, anim)
        c.restore()
    }
}

class GameOverOverlay(private val run: RunScreen, private val rec: RunRecord) : Overlay() {
    override val dim = 0.55f
    private val top get() = Game.H / 2 - 470f
    private val contB = Button("CONTINUE", Icon.NEXT, ButtonStyle.PRIMARY) { Game.go(ResultsScreen(rec, run.r.world.id)) }
    private val retryB = Button("RESTART", Icon.REPLAY, ButtonStyle.SECONDARY) { run.restart() }
    private val homeB = Button("HOME", Icon.HOME, ButtonStyle.GHOST) { Game.go(HomeScreen()) }
    private var t = 0f

    init {
        contB.set(90f, top + 700f, Game.W - 180f, 108f)
        retryB.set(90f, top + 825f, (Game.W - 200f) / 2, 86f)
        homeB.set(110f + (Game.W - 200f) / 2, top + 825f, (Game.W - 200f) / 2, 86f)
        widgets.addAll(listOf(contB, retryB, homeB))
        contB.pulse = true
        Game.audio.play(if (rec.newBestDistance || rec.newBestScore) Sfx.BEST else Sfx.GAMEOVER)
    }

    override fun update(dt: Float) { super.update(dt); t += dt }
    override fun back() { Game.go(ResultsScreen(rec, run.r.world.id)) }

    override fun draw(c: Canvas) {
        val s = popScale()
        c.save()
        c.scale(s, s, Game.W / 2, Game.H / 2)
        val a = anim
        Theme.panel(c, 50f, top, Game.W - 50f, top + 670f, 34f, border = Theme.ORANGE, alpha = a)
        Theme.drawPunch(c, "CRASHED!", Game.W / 2, top + 105f, 96f, 0xFFFFE0C0.toInt(), Theme.RED, glow = Theme.ORANGE, alpha = a)
        // crash reason / tip
        val tip = run.crashTip
        if (tip != null) {
            Theme.roundRect(c, 90f, top + 140f, Game.W - 90f, top + 214f, 20f, Theme.withAlpha(0xFF0A0F2E.toInt(), a))
            val ts = if (Theme.textWidth(tip, 25f, Theme.Font.BODY_BOLD) > Game.W - 260f) 21f else 25f
            val tw = Theme.textWidth(tip, ts, Theme.Font.BODY_BOLD)
            val x0 = Game.W / 2 - (tw + 48f) / 2
            Icons.draw(c, Icon.INFO, x0 + 18f, top + 177f, 34f, Theme.CYAN, a)
            Theme.drawText(c, tip, x0 + 48f + tw / 2, top + 186f, ts, Theme.TEXT, Theme.Font.BODY_BOLD, alpha = a)
        }
        val st = rec.stats
        Theme.drawText(c, "SCORE", Game.W / 2, top + 270f, 26f, Theme.TEXT_DIM, Theme.Font.HEAD, alpha = a)
        Theme.drawPunch(c, "%,d".format(st.score), Game.W / 2, top + 360f, 96f, 0xFFFFFFFF.toInt(), 0xFFB8E8FF.toInt(), glow = Theme.CYAN, alpha = a, skew = 0f)
        if (rec.newBestScore || rec.newBestDistance) {
            val pulse = 1f + 0.06f * sin(t * 6f)
            c.save(); c.rotate(-6f, Game.W - 150f, top + 300f); c.scale(pulse, pulse, Game.W - 150f, top + 300f)
            Theme.gradientRect(c, Game.W - 250f, top + 270f, Game.W - 60f, top + 326f, 28f, Theme.withAlpha(0xFFFFE070.toInt(), a), Theme.withAlpha(0xFFFF9A00.toInt(), a))
            Theme.drawText(c, "NEW BEST!", Game.W - 155f, top + 308f, 30f, Theme.INK, Theme.Font.TITLE, alpha = a)
            c.restore()
        }
        // stat chips
        val cw = (Game.W - 180f) / 3
        val items = listOf(
            Triple(Icon.ROAD, "${st.distance.toInt()} m", "DISTANCE"),
            Triple(Icon.GLASS, st.glass.toString(), "GLASS"),
            Triple(Icon.COIN, "+${st.coins}", "COINS"),
        )
        for ((i, it) in items.withIndex()) {
            val l = 90f + i * cw
            Theme.hudCard(c, l + 6f, top + 410f, l + cw - 6f, top + 560f, 22f, alpha = a)
            Icons.draw(c, it.first, l + cw / 2, top + 452f, 40f, if (it.first == Icon.COIN) Theme.GOLD else Theme.CYAN, a)
            Theme.drawText(c, it.second, l + cw / 2, top + 512f, 36f, Theme.TEXT, Theme.Font.TITLE, alpha = a)
            Theme.drawText(c, it.third, l + cw / 2, top + 544f, 18f, Theme.TEXT_DIM, Theme.Font.HEAD, alpha = a)
        }
        Theme.drawText(c, "Best: ${maxOf(rec.prevBestDistance, st.distance.toInt())} m  ·  best combo ${st.bestCombo}x", Game.W / 2, top + 620f, 24f, Theme.TEXT_DIM, Theme.Font.HEAD, alpha = a)
        drawWidgets(c, a)
        c.restore()
    }
}

/** Generic yes/no dialog. */
class ConfirmOverlay(private val title: String, private val message: String, yes: String, private val onYes: () -> Unit) : Overlay() {
    private val top get() = Game.H / 2 - 260f
    private val yesB = Button(yes, null, ButtonStyle.PRIMARY) { close(); onYes() }
    private val noB = Button("CANCEL", null, ButtonStyle.SECONDARY) { close() }

    init {
        yesB.set(90f, top + 330f, (Game.W - 200f) / 2, 96f)
        noB.set(110f + (Game.W - 200f) / 2, top + 330f, (Game.W - 200f) / 2, 96f)
        widgets.addAll(listOf(yesB, noB))
    }

    override fun draw(c: Canvas) {
        val s = popScale()
        c.save(); c.scale(s, s, Game.W / 2, Game.H / 2)
        Theme.panel(c, 60f, top, Game.W - 60f, top + 470f, 30f, alpha = anim)
        Theme.drawPunch(c, title, Game.W / 2, top + 100f, 56f, 0xFFFFFFFF.toInt(), 0xFF8FE9FF.toInt(), glow = Theme.CYAN, alpha = anim)
        Theme.drawWrapped(c, message, Game.W / 2, top + 170f, 27f, Game.W - 200f, Theme.TEXT, Theme.Font.BODY, alpha = anim)
        drawWidgets(c, anim)
        c.restore()
    }
}

/** Scrollless text sheet (About & privacy). An optional [link] adds a second button beside OK. */
class InfoOverlay(
    private val title: String,
    private val body: List<String>,
    link: Pair<String, () -> Unit>? = null,
    private val textSize: Float = 25f,
) : Overlay() {
    private val okB = Button("OK", null, ButtonStyle.PRIMARY) { close() }
    private val linkB = link?.let { (label, action) -> Button(label, Icon.BOOK, ButtonStyle.SECONDARY) { action() } }
    private val top get() = Game.top + 120f
    private val bottom get() = Game.bottom - 120f

    init {
        if (linkB != null) {
            okB.set(Game.W / 2 + 10f, bottom - 130f, 230f, 92f)
            linkB.set(Game.W / 2 - 250f, bottom - 130f, 240f, 92f)
            linkB.textSize = 24f
            widgets.add(linkB)
        } else okB.set(Game.W / 2 - 150f, bottom - 130f, 300f, 92f)
        widgets.add(okB)
    }

    override fun draw(c: Canvas) {
        val s = popScale()
        c.save(); c.scale(s, s, Game.W / 2, Game.H / 2)
        Theme.panel(c, 50f, top, Game.W - 50f, bottom, 30f, alpha = anim)
        Theme.drawPunch(c, title, Game.W / 2, top + 90f, 54f, 0xFFFFFFFF.toInt(), 0xFF8FE9FF.toInt(), glow = Theme.CYAN, alpha = anim)
        var y = top + 160f
        for (p in body) {
            y = Theme.drawWrapped(c, p, Game.W / 2, y, textSize, Game.W - 170f, Theme.TEXT, Theme.Font.BODY, alpha = anim) + 16f
        }
        drawWidgets(c, anim)
        c.restore()
    }
}
