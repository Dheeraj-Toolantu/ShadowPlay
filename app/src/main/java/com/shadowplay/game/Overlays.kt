package com.shadowplay.game

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.Shader
import com.shadowplay.art.Explorer
import com.shadowplay.art.Pose
import com.shadowplay.audio.Sfx
import com.shadowplay.data.Catalog
import com.shadowplay.engine.Game
import com.shadowplay.engine.Overlay
import com.shadowplay.engine.Particles
import com.shadowplay.engine.easeOutBack
import com.shadowplay.screens.HomeScreen
import com.shadowplay.screens.LevelSelectScreen
import com.shadowplay.ui.Button
import com.shadowplay.ui.ButtonStyle
import com.shadowplay.ui.Icon
import com.shadowplay.ui.Icons
import com.shadowplay.ui.Theme
import com.shadowplay.ui.Toggle
import kotlin.math.sin

/** Generic yes/no dialog. */
class ConfirmOverlay(private val title: String, private val message: String, okLabel: String, private val onOk: () -> Unit) : Overlay() {
    private val ok = Button(okLabel, style = ButtonStyle.PRIMARY) { close(); onOk() }
    private val cancel = Button("Cancel", style = ButtonStyle.SECONDARY) { close() }

    init { widgets.addAll(listOf(ok, cancel)) }

    override fun draw(c: Canvas) {
        val cx = Game.W / 2
        val cy = Game.H / 2
        val a = anim
        c.save()
        c.scale(popScale(), popScale(), cx, cy)
        Theme.panel(c, cx - 290f, cy - 160f, cx + 290f, cy + 160f, 28f, alpha = a)
        Theme.drawText(c, title, cx, cy - 90f, 44f, Theme.PRIMARY, Theme.Font.TITLE, outline = 0xFF2A0F55.toInt(), outlineW = 6f, alpha = a)
        Theme.drawWrapped(c, message, cx, cy - 30f, 26f, 480f, Theme.TEXT, Theme.Font.BODY_BOLD, alpha = a)
        cancel.set(cx - 250f, cy + 60f, 220f, 72f)
        ok.set(cx + 30f, cy + 60f, 220f, 72f)
        drawWidgets(c, a)
        c.restore()
    }
}

class PauseOverlay(private val game: GameScreen) : Overlay() {
    private val resume = Button("Resume", Icon.PLAY, ButtonStyle.PRIMARY) { close() }
    private val restart = Button("Restart", Icon.RESET, ButtonStyle.SECONDARY) { close(); game.restart() }
    private val map = Button("Levels", Icon.MAP, ButtonStyle.SECONDARY) { close(); Game.go(LevelSelectScreen()) }
    private val home = Button("Home", Icon.HOME, ButtonStyle.SECONDARY) { close(); Game.go(HomeScreen()) }
    private val music = Toggle("Music", Icon.MUSIC, Game.profile.music) { Game.profile.music = it; Game.applySettings(); Game.save() }
    private val sfx = Toggle("Sound FX", Icon.SOUND, Game.profile.sfx) { Game.profile.sfx = it; Game.applySettings(); Game.save() }

    init { widgets.addAll(listOf(resume, restart, map, home, music, sfx)) }

    override fun draw(c: Canvas) {
        val cx = Game.W / 2
        val cy = Game.H / 2
        val a = anim
        c.save()
        c.scale(popScale(), popScale(), cx, cy)
        Theme.panel(c, cx - 380f, cy - 270f, cx + 380f, cy + 270f, 32f, alpha = a)
        Theme.drawTitle(c, "Paused", cx, cy - 190f, 64f, alpha = a)
        resume.set(cx - 340f, cy - 130f, 320f, 84f)
        restart.set(cx - 340f, cy - 25f, 320f, 72f)
        map.set(cx - 340f, cy + 65f, 320f, 72f)
        home.set(cx - 340f, cy + 155f, 320f, 72f)
        music.set(cx + 20f, cy - 130f, 320f, 76f)
        sfx.set(cx + 20f, cy - 36f, 320f, 76f)
        drawWidgets(c, a)
        // level goals
        val lv = game.level
        var y = cy + 80f
        Theme.drawText(c, "Star goals", cx + 180f, y, 26f, Theme.PRIMARY, Theme.Font.HEAD, alpha = a)
        y += 36f
        val rules = listOf("Reach the portal") + lv.starRules.map { it.label }
        for (r in rules) {
            Theme.star(c, cx + 40f, y - 8f, 12f, true, a)
            Theme.drawText(c, r, cx + 62f, y, 19f, Theme.TEXT, Theme.Font.BODY_BOLD, android.graphics.Paint.Align.LEFT, alpha = a)
            y += 32f
        }
        c.restore()
    }
}

class CompleteOverlay(private val game: GameScreen, private val stars: List<Boolean>, private val coins: Int, private val gems: Int, private val dailyBonus: Boolean) : Overlay() {
    private var tt = 0f
    private val fx = Particles(200)
    private val path = Path()
    private val home = Button(icon = Icon.HOME, style = ButtonStyle.ROUND) { close(); Game.go(HomeScreen()) }
    private val replay = Button(icon = Icon.REPLAY, style = ButtonStyle.ROUND) { close(); game.restart() }
    private val next = Button(if (game.daily) "Done" else if (game.hasNext()) "Next Level" else "Finish", Icon.NEXT, ButtonStyle.PRIMARY) {
        close()
        if (game.daily || !game.hasNext()) Game.go(LevelSelectScreen()) else Game.go(GameScreen(game.levelIndex + 1))
    }
    private var revealed = 0
    override val dim = 0.7f

    init {
        widgets.addAll(listOf(home, replay, next))
        next.pulse = true
    }

    override fun update(dt: Float) {
        super.update(dt)
        tt += dt
        fx.update(dt)
        val cx = Game.W / 2
        for (i in 0 until 3) {
            val at = 0.5f + i * 0.35f
            if (revealed == i && tt >= at) {
                revealed++
                if (stars[i]) {
                    val sx = cx + (i - 1) * 120f
                    val sy = 175f - if (i == 1) 20f else 0f
                    fx.burst(sx, sy, 24, 320f, 0xFFFFE07A.toInt(), Particles.Kind.SPARK, 0.9f, 8f)
                    Game.audio.play(com.shadowplay.audio.Sfx.STAR_REVEAL, 1f, 1f + i * 0.12f)
                    Game.audio.haptic(20)
                }
            }
        }
        if (tt > 1.6f && (tt * 6).toInt() != ((tt - dt) * 6).toInt() && tt < 3f) {
            fx.emit(cx + (Math.random().toFloat() - 0.5f) * 700f, -10f, (Math.random().toFloat() - 0.5f) * 60f, 160f + Math.random().toFloat() * 80f, 3f, 9f, if (Math.random() < 0.5) 0xFFFFD64D.toInt() else 0xFFB07CFF.toInt(), Particles.Kind.STAR, 30f)
        }
    }

    override fun back() { close(); Game.go(LevelSelectScreen()) }

    override fun draw(c: Canvas) {
        val cx = Game.W / 2
        val a = anim
        val s = game.s
        c.save()
        c.scale(popScale(), popScale(), cx, Game.H / 2)
        Theme.panel(c, cx - 400f, 60f, cx + 400f, 690f, 34f, Theme.PRIMARY, alpha = a, borderW = 4f)
        // ribbon
        val ry = 60f
        path.reset()
        path.moveTo(cx - 330f, ry - 34f); path.lineTo(cx + 330f, ry - 34f); path.lineTo(cx + 300f, ry + 6f); path.lineTo(cx + 330f, ry + 46f)
        path.lineTo(cx - 330f, ry + 46f); path.lineTo(cx - 300f, ry + 6f); path.close()
        Theme.fill.shader = LinearGradient(0f, ry - 34f, 0f, ry + 46f, Theme.withAlpha(0xFFFF6B6B.toInt(), a), Theme.withAlpha(0xFFC0172E.toInt(), a), Shader.TileMode.CLAMP)
        c.drawPath(path, Theme.fill)
        Theme.fill.shader = null
        Theme.drawTitle(c, "Level Complete!", cx, ry + 24f, 50f, 0xFFFFFFFF.toInt(), 0xFFFFE28A.toInt(), a)
        // stars
        for (i in 0 until 3) {
            val sx = cx + (i - 1) * 120f
            val sy = 175f - if (i == 1) 20f else 0f
            val big = if (i == 1) 58f else 48f
            Theme.star(c, sx, sy, big, false, a)
            if (i < revealed && stars[i]) {
                val k = ((tt - (0.5f + i * 0.35f)) / 0.35f).coerceIn(0f, 1f)
                val sc = easeOutBack(k)
                Theme.glow(c, sx, sy, big * 2f, 0xFFFFD64D.toInt(), 0.5f * a)
                Theme.star(c, sx, sy, big * sc, true, a)
            }
        }
        // explorer celebrating
        Explorer.draw(c, cx - 300f, 330f, 1.05f, Catalog.character(Game.profile.character), Pose.CELEBRATE, tt, 0f, true, a)
        // stats
        val lx = cx - 210f
        var y = 270f
        fun stat(icon: Icon, label: String, value: String) {
            Icons.draw(c, icon, lx + 16f, y - 9f, 30f, Theme.PRIMARY, a)
            Theme.drawText(c, label, lx + 44f, y, 27f, Theme.TEXT, Theme.Font.HEAD, android.graphics.Paint.Align.LEFT, alpha = a)
            Theme.drawText(c, value, lx + 330f, y, 27f, Theme.PRIMARY, Theme.Font.HEAD, android.graphics.Paint.Align.RIGHT, alpha = a)
            y += 44f
        }
        stat(Icon.CLOCK, "Time", "%d:%02d".format((s.time / 60).toInt(), (s.time % 60).toInt()))
        stat(Icon.MOVES, "Moves", "${s.moves}")
        stat(Icon.STAR, "Stars", "${stars.count { it }}/3")
        if (game.level.stars.isNotEmpty()) stat(Icon.STAR, "Collected", "${s.collected.size}/${game.level.stars.size}")
        // goal checklist
        val gx = cx + 150f
        var gy = 270f
        val rules = listOf("Reach the portal") + game.level.starRules.map { it.label }
        rules.forEachIndexed { i, r ->
            val ok = stars.getOrElse(i) { true }
            Icons.draw(c, if (ok) Icon.CHECK else Icon.CLOSE, gx, gy - 8f, 24f, if (ok) Theme.SUCCESS else Theme.ALERT, a)
            Theme.drawWrapped(c, r, gx + 22f, gy, 19f, 210f, if (ok) Theme.TEXT else Theme.TEXT_DIM, Theme.Font.BODY_BOLD, 1.15f, android.graphics.Paint.Align.LEFT, a)
            gy += 54f
        }
        // rewards
        val k = ((tt - 1.4f) / 0.9f).coerceIn(0f, 1f)
        Theme.panel(c, cx - 300f, 470f, cx + 300f, 560f, 20f, alpha = a, borderW = 2f)
        Theme.drawText(c, if (dailyBonus) "Rewards  (daily bonus!)" else "Rewards", cx, 500f, 24f, Theme.TEXT_DIM, Theme.Font.HEAD, alpha = a)
        Theme.coin(c, cx - 130f, 532f, 18f, a)
        Theme.drawText(c, "+${(coins * k).toInt()}", cx - 104f, 542f, 30f, Theme.TEXT, Theme.Font.TITLE, android.graphics.Paint.Align.LEFT, alpha = a)
        Theme.gem(c, cx + 60f, 532f, 17f, a)
        Theme.drawText(c, "+${(gems * k).toInt()}", cx + 86f, 542f, 30f, Theme.TEXT, Theme.Font.TITLE, android.graphics.Paint.Align.LEFT, alpha = a)
        home.set(cx - 360f, 590f, 76f, 76f)
        replay.set(cx - 260f, 590f, 76f, 76f)
        next.set(cx - 130f, 590f, 470f, 80f)
        drawWidgets(c, a)
        fx.draw(c)
        c.restore()
    }
}
