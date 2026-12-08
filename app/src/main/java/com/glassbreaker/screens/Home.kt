package com.glassbreaker.screens

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.glassbreaker.audio.Track
import com.glassbreaker.core.Catalog
import com.glassbreaker.data.today
import com.glassbreaker.engine.Game
import com.glassbreaker.engine.Screen
import com.glassbreaker.engine.easeOutBack
import com.glassbreaker.game.RunScreen
import com.glassbreaker.render.Pose
import com.glassbreaker.render.RunnerArt
import com.glassbreaker.render.Textures
import com.glassbreaker.ui.Button
import com.glassbreaker.ui.ButtonStyle
import com.glassbreaker.ui.Icon
import com.glassbreaker.ui.Icons
import com.glassbreaker.ui.Theme
import kotlin.math.min
import kotlin.math.sin

/** The game logo: cracked-glass "GLASS" over a molten "BREAKER", with flying shards. */
object Logo {
    private val path = android.graphics.Path()

    fun draw(c: Canvas, cx: Float, cy: Float, k: Float, t: Float, alpha: Float = 1f) {
        c.save()
        c.scale(k, k, cx, cy)
        Textures.drawGlow(c, cx, cy - 20f, 320f, Theme.CYAN, 0.35f * alpha)
        Theme.drawPunch(c, "GLASS", cx, cy - 30f, 138f, 0xFFF2FDFF.toInt(), 0xFF29B8FF.toInt(), outline = 0xFF061032.toInt(), glow = Theme.CYAN, alpha = alpha)
        // crack lines through GLASS
        Theme.stroke.shader = null
        Theme.stroke.strokeWidth = 3f
        Theme.stroke.color = Theme.withAlpha(0xFFFFFFFF.toInt(), 0.9f * alpha)
        val ix = cx + 40f; val iy = cy - 80f
        val rays = floatArrayOf(-150f, -40f, -90f, 50f, 20f, -70f, 140f, -20f, 80f, 40f, -40f, 55f)
        var i = 0
        while (i < rays.size) {
            path.reset(); path.moveTo(ix, iy)
            path.lineTo(ix + rays[i] * 0.5f, iy + rays[i + 1] * 0.45f + 6f)
            path.lineTo(ix + rays[i], iy + rays[i + 1])
            c.drawPath(path, Theme.stroke)
            i += 2
        }
        Textures.drawGlow(c, ix, iy, 40f, 0xFFFFFFFF.toInt(), 0.9f * alpha)
        Theme.drawPunch(c, "BREAKER", cx, cy + 70f, 92f, 0xFFFFE08A.toInt(), 0xFFFF5A1A.toInt(), outline = 0xFF2A0800.toInt(), glow = Theme.ORANGE, alpha = alpha)
        // shards
        for (q in 0 until 7) {
            val a = q * 0.9f + t * 0.6f
            val sx = cx + (if (q % 2 == 0) -1 else 1) * (230f + (q * 23) % 60) + sin(a) * 8f
            val sy = cy - 120f + q * 30f + sin(a * 1.3f) * 10f
            val sz = 12f + (q * 7) % 14
            path.reset(); path.moveTo(sx, sy - sz); path.lineTo(sx + sz * 0.7f, sy + sz * 0.3f); path.lineTo(sx - sz * 0.4f, sy + sz * 0.8f); path.close()
            Theme.fill.shader = null
            Theme.fill.color = Theme.withAlpha(0xCCB8F4FF.toInt(), alpha)
            c.drawPath(path, Theme.fill)
            Theme.stroke.strokeWidth = 1.5f
            Theme.stroke.color = Theme.withAlpha(0xFFFFFFFF.toInt(), alpha)
            c.drawPath(path, Theme.stroke)
        }
        c.restore()
    }
}

class SplashScreen : Screen() {
    @Volatile private var progress = 0f
    @Volatile private var done = false
    private var shown = 0f

    override fun enter() {
        Thread {
            try { Game.audio.prepare { progress = it } } catch (_: Exception) {}
            progress = 1f
            done = true
        }.apply { isDaemon = true }.start()
    }

    override fun update(dt: Float) {
        super.update(dt)
        shown += (progress - shown) * min(1f, dt * 6f)
        if (done && t > 1.6f) Game.go(HomeScreen())
    }

    override fun draw(c: Canvas) {
        MenuBackdrop.draw(c, 0.6f)
        val a = min(1f, t * 2f)
        val pop = if (t < 0.6f) easeOutBack(t / 0.6f) else 1f
        Logo.draw(c, Game.W / 2, Game.H * 0.36f, pop, t, a)
        val hero = Catalog.character(Game.profile.character)
        val ball = Catalog.ball(Game.profile.ball)
        RunnerArt.drawFront(c, Game.W / 2, Game.H * 0.74f, 150f, hero, t, Pose.IDLE, ball.light, ball.dark, a)
        val bw = 420f
        val y = Game.bottom - 150f
        Theme.progressBar(c, Game.W / 2 - bw / 2, y, bw, 22f, shown, Theme.CYAN)
        Theme.drawText(c, if (done) "READY!" else "Charging launcher…", Game.W / 2, y + 62f, 26f, Theme.TEXT_DIM, Theme.Font.HEAD, alpha = a)
    }
}

class HomeScreen : Screen() {
    private val play = Button("PLAY", Icon.PLAY, ButtonStyle.PRIMARY) { startRun() }
    private val worldB = Button(style = ButtonStyle.SECONDARY) { Game.go(WorldScreen()) }
    private val settings = Button(icon = Icon.SETTINGS, style = ButtonStyle.ROUND) { Game.go(SettingsScreen()) }
    private val tiles = listOf(
        Button("MISSIONS", Icon.TROPHY, ButtonStyle.TILE) { Game.go(MissionsScreen()) },
        Button("UPGRADES", Icon.BOLT, ButtonStyle.TILE) { Game.go(UpgradesScreen()) },
        Button("RUNNERS", Icon.USER, ButtonStyle.TILE) { Game.go(CharactersScreen()) },
        Button("BALLS", Icon.BALL, ButtonStyle.TILE) { Game.go(BallsScreen()) },
        Button("SHOP", Icon.SHOP, ButtonStyle.TILE) { Game.go(ShopScreen()) },
        Button("HOW TO", Icon.BOOK, ButtonStyle.TILE) { Game.go(HowToScreen()) },
    )

    init {
        widgets.addAll(listOf(play, worldB, settings))
        widgets.addAll(tiles)
        play.pulse = true
        play.textSize = 60f
        val accents = intArrayOf(Theme.GOLD, Theme.ORANGE, Theme.CYAN, 0xFFB8C8FF.toInt(), Theme.SUCCESS, Theme.PINK)
        tiles.forEachIndexed { i, b -> b.accent = accents[i]; b.textSize = 22f }
    }

    private fun startRun() = Game.go(RunScreen())

    override fun enter() { Game.audio.music(Track.MENU) }

    override fun layout() {
        val b = Game.bottom
        settings.set(Game.W - 106f, Game.top + 24f, 84f, 84f)
        play.set(110f, b - 520f, Game.W - 220f, 124f)
        worldB.set(150f, b - 376f, Game.W - 300f, 70f)
        val tw = (Game.W - 80f) / 3
        tiles.forEachIndexed { i, t ->
            val col = i % 3; val row = i / 3
            t.set(30f + col * (tw + 10f), b - 282f + row * 132f, tw, 120f)
        }
        val p = Game.profile
        val n = p.claimableCount(today())
        tiles[0].badge = if (n > 0) n.toString() else null
        tiles[2].badge = null
        val w = Catalog.world(p.world)
        worldB.label = w.name.uppercase()
        worldB.icon = Icon.GLOBE
        worldB.textSize = 28f
        if (!p.tutorialDone) play.sub = "TUTORIAL FIRST"
    }

    override fun draw(c: Canvas) {
        MenuBackdrop.draw(c, 0.45f)
        val p = Game.profile
        // player level (top-left)
        Theme.hudCard(c, 22f, Game.top + 28f, 300f, Game.top + 104f, 38f)
        Theme.fill.shader = RadialGradient(62f, Game.top + 60f, 34f, Theme.ORANGE, Theme.shade(Theme.ORANGE, 0.5f), Shader.TileMode.CLAMP)
        c.drawCircle(62f, Game.top + 66f, 30f, Theme.fill)
        Theme.fill.shader = null
        Theme.drawText(c, p.playerLevel().toString(), 62f, Game.top + 78f, 32f, Theme.TEXT, Theme.Font.TITLE)
        Theme.drawText(c, "RUNNER LV", 104f, Game.top + 60f, 20f, Theme.TEXT_DIM, Theme.Font.HEAD, Paint.Align.LEFT)
        Theme.progressBar(c, 104f, Game.top + 72f, 176f, 14f, p.levelProgress(), Theme.CYAN)
        Theme.coinBadge(c, Game.W - 300f, Game.top + 40f, 180f, 56f, p.coins)

        Logo.draw(c, Game.W / 2, Game.top + 250f, 0.95f, t)
        // best distance chip
        val chipY = Game.top + 370f
        Theme.hudCard(c, Game.W / 2 - 170f, chipY, Game.W / 2 + 170f, chipY + 56f, 28f, border = 0x88FFC531.toInt())
        Icons.draw(c, Icon.TROPHY, Game.W / 2 - 132f, chipY + 28f, 32f, Theme.GOLD)
        Theme.drawText(c, "BEST  ${"%,d".format(p.bestDistance)} m", Game.W / 2 + 16f, chipY + 39f, 30f, Theme.TEXT, Theme.Font.TITLE)

        // hero on a glowing platform
        val hero = Catalog.character(p.character)
        val ball = Catalog.ball(p.ball)
        val feet = play.y - 34f
        val u = min(185f, (feet - chipY - 90f) / 1.95f)
        Textures.drawGlow(c, Game.W / 2, feet, 220f, Theme.CYAN, 0.45f)
        Theme.stroke.shader = null
        Theme.stroke.strokeWidth = 3f
        Theme.stroke.color = Theme.withAlpha(Theme.CYAN, 0.7f)
        val rr = android.graphics.RectF(Game.W / 2 - 150f, feet - 22f, Game.W / 2 + 150f, feet + 22f)
        c.drawOval(rr, Theme.stroke)
        RunnerArt.drawFront(c, Game.W / 2, feet, u, hero, t, Pose.IDLE, ball.light, ball.dark)
        Theme.drawText(c, hero.name.uppercase(), Game.W / 2 + 175f, feet - u * 1.5f, 30f, Theme.withAlpha(Theme.TEXT, 0.9f), Theme.Font.TITLE, skew = -0.15f)
        drawWidgets(c)
        drawOverlays(c)
    }

    override fun back() { (Game.view.context as? android.app.Activity)?.moveTaskToBack(true) }
}
