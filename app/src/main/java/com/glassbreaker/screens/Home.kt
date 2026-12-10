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
import kotlin.math.cos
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
    private val ring = android.graphics.RectF()
    private val play = Button("PLAY", Icon.PLAY, ButtonStyle.PRIMARY) { startRun() }
    private val settings = Button(icon = Icon.SETTINGS, style = ButtonStyle.ROUND) { Game.go(SettingsScreen()) }
    private val menu = listOf(
        Button("MISSIONS", Icon.TARGET, ButtonStyle.MENU) { Game.go(MissionsScreen()) },
        Button("UPGRADE", Icon.UP, ButtonStyle.MENU) { Game.go(UpgradesScreen()) },
        Button("CHARACTERS", Icon.USER, ButtonStyle.MENU) { Game.go(CharactersScreen()) },
        Button("SHOP", Icon.SHOP, ButtonStyle.MENU) { Game.go(ShopScreen()) },
    )
    private val small = listOf(
        Button("WORLDS", Icon.GLOBE, ButtonStyle.ROUND) { Game.go(WorldScreen()) },
        Button("BALLS", Icon.BALL, ButtonStyle.ROUND) { Game.go(BallsScreen()) },
        Button("HOW TO", Icon.BOOK, ButtonStyle.ROUND) { Game.go(HowToScreen()) },
    )

    init {
        widgets.addAll(listOf(play, settings))
        widgets.addAll(menu)
        widgets.addAll(small)
        play.pulse = true
        play.textSize = 64f
        val accents = intArrayOf(0xFFFF4A5A.toInt(), Theme.SUCCESS, Theme.CYAN, Theme.ORANGE)
        menu.forEachIndexed { i, b -> b.accent = accents[i]; b.textSize = 34f }
    }

    private fun startRun() = Game.go(RunScreen())

    override fun enter() { Game.audio.music(Track.MENU) }

    override fun layout() {
        val b = Game.bottom
        settings.set(Game.W - 106f, Game.top + 24f, 84f, 84f)
        val rowH = 84f; val gap = 14f
        val listTop = b - 150f - menu.size * (rowH + gap)
        menu.forEachIndexed { i, m -> m.set(70f, listTop + i * (rowH + gap), Game.W - 140f, rowH) }
        // PLAY sits in the left column under the logo, the hero stands to its right
        play.set(34f, listTop - 168f, 384f, 128f)
        val sw = 74f
        small.forEachIndexed { i, s -> s.set(Game.W / 2 - 1.5f * 150f + 75f - sw / 2 + i * 150f, b - 128f, sw, sw) }
        val p = Game.profile
        val n = p.claimableCount(today())
        menu[0].badge = if (n > 0) n.toString() else null
        menu[3].badge = "!"
        play.sub = if (!p.tutorialDone) "TUTORIAL FIRST" else Catalog.world(p.world).name.uppercase()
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

        // large hero on a glowing platform, to the right of the logo and PLAY
        val hero = Catalog.character(p.character)
        val ball = Catalog.ball(p.ball)
        val feet = play.y + play.h - 6f
        val u = min(300f, (feet - Game.top - 150f) / 1.95f)
        val hx = Game.W - 40f - u * 0.5f
        drawShardBurst(c, hx, feet - u * 1.1f, u * 1.05f)
        Textures.drawGlow(c, hx, feet, u * 0.9f, Theme.CYAN, 0.5f)
        Theme.stroke.shader = null
        Theme.stroke.strokeWidth = 3f
        Theme.stroke.color = Theme.withAlpha(Theme.CYAN, 0.7f)
        ring.set(hx - u * 0.55f, feet - u * 0.08f, hx + u * 0.55f, feet + u * 0.08f)
        c.drawOval(ring, Theme.stroke)
        RunnerArt.drawFront(c, hx, feet, u, hero, t, Pose.IDLE, ball.light, ball.dark)
        // logo and best-distance chip in the left column
        val lx = 236f
        Logo.draw(c, lx, Game.top + 235f, 0.8f, t)
        val chipY = Game.top + 360f
        Theme.hudCard(c, lx - 170f, chipY, lx + 170f, chipY + 56f, 28f, border = 0x88FFC531.toInt())
        Icons.draw(c, Icon.TROPHY, lx - 132f, chipY + 28f, 32f, Theme.GOLD)
        Theme.drawText(c, "BEST  ${"%,d".format(p.bestDistance)} m", lx + 16f, chipY + 39f, 30f, Theme.TEXT, Theme.Font.TITLE)
        // runner name tag between the chip and PLAY
        val tagY = (chipY + 56f + play.y) / 2
        Theme.drawText(c, hero.name.uppercase(), lx, tagY + 6f, 40f, Theme.withAlpha(Theme.TEXT, 0.92f), Theme.Font.TITLE, skew = -0.15f)
        Theme.drawText(c, "LV ${p.playerLevel()} RUNNER", lx, tagY + 38f, 20f, Theme.TEXT_DIM, Theme.Font.HEAD)
        drawWidgets(c)
        drawOverlays(c)
    }

    /** Radiating blue glass shards behind the hero, like the key art. */
    private fun drawShardBurst(c: Canvas, cx: Float, cy: Float, r: Float) {
        Textures.drawGlow(c, cx, cy, r * 1.1f, Theme.CYAN, 0.35f)
        val path = android.graphics.Path()
        for (i in 0 until 14) {
            val ang = i * (Math.PI * 2 / 14).toFloat() + 0.2f + sin(t * 0.6f + i) * 0.04f
            val d0 = r * (0.55f + (i * 37 % 10) * 0.03f)
            val d1 = d0 + r * (0.25f + (i * 53 % 7) * 0.05f)
            val w = 0.07f + (i % 3) * 0.03f
            path.reset()
            path.moveTo(cx + cos(ang) * d0, cy + sin(ang) * d0)
            path.lineTo(cx + cos(ang + w) * (d0 + d1) / 2, cy + sin(ang + w) * (d0 + d1) / 2)
            path.lineTo(cx + cos(ang) * d1, cy + sin(ang) * d1)
            path.lineTo(cx + cos(ang - w) * (d0 + d1) / 2, cy + sin(ang - w) * (d0 + d1) / 2)
            path.close()
            Theme.fill.shader = null
            Theme.fill.color = Theme.withAlpha(0xFF7FE8FF.toInt(), 0.35f)
            c.drawPath(path, Theme.fill)
            Theme.stroke.shader = null
            Theme.stroke.strokeWidth = 2f
            Theme.stroke.color = Theme.withAlpha(0xFFCFF8FF.toInt(), 0.8f)
            c.drawPath(path, Theme.stroke)
        }
    }

    override fun back() { (Game.view.context as? android.app.Activity)?.moveTaskToBack(true) }
}
