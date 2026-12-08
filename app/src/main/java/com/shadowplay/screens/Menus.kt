package com.shadowplay.screens

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.shadowplay.art.Art
import com.shadowplay.art.Explorer
import com.shadowplay.art.Pose
import com.shadowplay.audio.Track
import com.shadowplay.data.Catalog
import com.shadowplay.engine.Game
import com.shadowplay.engine.Particles
import com.shadowplay.engine.Screen
import com.shadowplay.engine.easeOutBack
import com.shadowplay.engine.easeOutCubic
import com.shadowplay.game.GameScreen
import com.shadowplay.ui.Button
import com.shadowplay.ui.ButtonStyle
import com.shadowplay.ui.Icon
import com.shadowplay.ui.Icons
import com.shadowplay.ui.Theme
import com.shadowplay.ui.TouchEvent
import kotlin.math.sin
import kotlin.random.Random

/** Shared hero vignette: explorer holding the light orb on a floating ledge. */
fun drawHero(c: Canvas, x: Float, y: Float, s: Float, t: Float, pose: Pose = Pose.HOLD) {
    Art.floatingIsland(c, x, y + 4f, 120f * s, 0xFF5A4A92.toInt(), 0xFF2E1E62.toInt(), Random(4), ruins = false)
    val def = Catalog.character(Game.profile.character)
    val orb = Catalog.orb(Game.profile.orb)
    Theme.glow(c, x + 40f * s, y - 120f * s, 220f * s, orb.glow, 0.25f)
    Explorer.draw(c, x, y - 6f * s, 1.6f * s, def, pose, t, 0f, true)
    if (pose == Pose.HOLD) Art.orb(c, x + 44f * s, y - 108f * s + sin(t * 2f) * 4f, 16f * s, orb, t)
}

class SplashScreen : Screen() {
    @Volatile private var progress = 0f
    private var shown = 0f
    private var started = false
    private var done = false

    override fun enter() {
        if (started) return
        started = true
        Thread { Game.audio.prepare { progress = it } }.start()
    }

    override fun update(dt: Float) {
        super.update(dt)
        val target = if (t < 0.8f) progress.coerceAtMost(t / 0.8f) else progress
        shown += (target - shown) * (dt * 6f).coerceAtMost(1f)
        if (!done && Game.audio.ready && t > 1.6f && shown > 0.97f) {
            done = true
            Game.audio.music(Track.MENU)
            Game.go(if (Game.profile.introSeen) HomeScreen() else IntroScreen())
        }
    }

    override fun draw(c: Canvas) {
        Art.background(c, Art.Bg.MENU, t)
        val cx = Game.W / 2
        val a = easeOutCubic((t / 0.8f).coerceAtMost(1f))
        val sc = 0.85f + 0.15f * easeOutBack((t / 0.9f).coerceAtMost(1f))
        c.save()
        c.scale(sc, sc, cx + 120f, 220f)
        Theme.glow(c, cx + 120f, 210f, 420f, 0xFF7A3CFF.toInt(), 0.35f * a)
        Theme.drawTitle(c, "Shadow", cx + 120f, 190f, 128f, alpha = a)
        Theme.drawTitle(c, "Play", cx + 160f, 310f, 128f, alpha = a)
        Theme.drawText(c, "Light  •  Shadow  •  Solve", cx + 130f, 372f, 34f, Theme.TEXT, Theme.Font.HEAD, outline = 0xFF2A0F55.toInt(), outlineW = 6f, alpha = a)
        c.restore()
        drawHero(c, Game.left + 270f, 560f, 1.25f, t)
        // loading bar
        val bw = 460f
        Theme.drawText(c, "Loading...  ${(shown * 100).toInt()}%", cx + 130f, 568f, 26f, Theme.TEXT, Theme.Font.BODY_BOLD)
        Theme.progressBar(c, cx + 130f - bw / 2, 588f, bw, 26f, shown, Theme.PRIMARY)
    }
}

class IntroScreen : Screen() {
    private var page = 0
    private var pageT = 0f
    private val texts = listOf(
        "In a world where shadows have lost their path, the ancient floating ruins have fallen silent...",
        "A young explorer discovers the power of Light: a glowing orb that can bend shadows.",
        "Move the light, shape the shadows into bridges, and walk the paths no one else can see!",
    )
    private val next = Button(icon = Icon.RIGHT, style = ButtonStyle.PRIMARY) { advance() }
    private val skip = Button("Skip", style = ButtonStyle.GHOST, textSize = 28f) { finish() }

    init { widgets.addAll(listOf(next, skip)) }

    override fun enter() { Game.audio.music(Track.MENU) }

    override fun layout() {
        next.set(Game.right - 130f, Game.H - 120f, 92f, 92f)
        skip.set(Game.right - 150f, 24f, 120f, 50f)
    }

    private fun advance() {
        if (page < 2) { page++; pageT = 0f; Game.audio.play(com.shadowplay.audio.Sfx.WHOOSH) } else finish()
    }

    private fun finish() {
        Game.profile.introSeen = true
        Game.save()
        Game.go(HomeScreen())
    }

    override fun back() = finish()

    override fun update(dt: Float) { super.update(dt); pageT += dt }

    override fun onTouch(e: TouchEvent) { if (e.up) advance() }

    override fun draw(c: Canvas) {
        Art.background(c, Art.Bg.STORY, t)
        val cx = Game.W / 2
        val a = (pageT / 0.6f).coerceIn(0f, 1f)
        // illustration frame
        val fw = 720f
        val fl = cx - fw / 2
        Theme.panel(c, fl, 60f, fl + fw, 470f, 30f, Theme.PRIMARY, alpha = 1f, borderW = 4f)
        c.save()
        c.clipRect(fl + 6f, 66f, fl + fw - 6f, 464f)
        illustration(c, page, cx, 400f, a)
        c.restore()
        Theme.drawWrapped(c, texts[page], cx, 530f, 30f, 900f, Theme.TEXT, Theme.Font.HEAD, 1.3f, alpha = a)
        // dots
        for (i in 0..2) {
            Theme.fill.shader = null
            Theme.fill.color = if (i == page) Theme.PRIMARY else 0xFF6A5AA8.toInt()
            c.drawCircle(cx - 30f + i * 30f, Game.H - 60f, if (i == page) 9f else 7f, Theme.fill)
        }
        drawWidgets(c)
    }

    private fun illustration(c: Canvas, page: Int, cx: Float, base: Float, a: Float) {
        val def = Catalog.character(Game.profile.character)
        val orb = Catalog.orb(Game.profile.orb)
        when (page) {
            0 -> {
                Art.castle(c, cx + 150f, base - 20f, 1.4f, 0xFF3A2470.toInt(), Random(9))
                Art.floatingIsland(c, cx - 120f, base - 10f, 150f, 0xFF4A3A82.toInt(), 0xFF2A1858.toInt(), Random(2), true)
                Explorer.draw(c, cx - 140f, base - 16f, 1.1f, def, Pose.IDLE, t, 0f, true, a, silhouette = true)
            }
            1 -> {
                Art.floatingIsland(c, cx, base - 10f, 190f, 0xFF5A4A92.toInt(), 0xFF2E1E62.toInt(), Random(5), false)
                val k = easeOutBack((pageT / 1.2f).coerceAtMost(1f))
                Theme.glow(c, cx + 50f, base - 190f, 320f * k, orb.glow, 0.4f)
                Explorer.draw(c, cx, base - 16f, 1.5f, def, Pose.HOLD, t, 0f, true, a)
                Art.orb(c, cx + 36f, base - 178f, 22f * k, orb, t)
            }
            else -> {
                val formed = ((pageT - 0.5f) / 1f).coerceIn(0f, 1f)
                Art.bridgeIllustration(c, cx, base - 60f, 150f, t, formed)
                Explorer.draw(c, cx - 180f + formed * 60f, base - 70f, 0.9f, def, if (formed in 0.01f..0.99f) Pose.WALK else Pose.IDLE, t, t * 4f, true, a)
                Art.portal(c, cx + 185f, base - 50f, 80f, t)
                Art.orb(c, cx - 260f, base - 250f, 20f, orb, t)
            }
        }
    }
}

class HomeScreen : Screen() {
    private val play = Button("Play", Icon.PLAY, ButtonStyle.PRIMARY, 56f) { playLatest() }
    private val worlds = Button("Worlds", Icon.GLOBE, ButtonStyle.TILE) { Game.go(WorldMapScreen()) }
    private val events = Button("Events", Icon.GIFT, ButtonStyle.TILE) { Game.go(EventsScreen()) }
    private val daily = Button("Daily", Icon.CALENDAR, ButtonStyle.TILE) { Game.go(DailyScreen()) }
    private val collection = Button("Collection", Icon.BOOK, ButtonStyle.TILE, 18f) { Game.go(CollectionScreen()) }
    private val shop = Button("Shop", Icon.SHOP, ButtonStyle.TILE, 18f) { Game.go(ShopScreen()) }
    private val achievements = Button("Awards", Icon.TROPHY, ButtonStyle.TILE, 18f) { Game.go(AchievementsScreen()) }
    private val settings = Button("Settings", Icon.SETTINGS, ButtonStyle.TILE, 18f) { Game.go(SettingsScreen()) }
    private val characters = Button(icon = Icon.USER, style = ButtonStyle.ROUND) { Game.go(CharactersScreen()) }
    private val help = Button(icon = Icon.INFO, style = ButtonStyle.ROUND) { Game.go(HowToPlayScreen()) }
    private val fx = Particles(120)

    init {
        widgets.addAll(listOf(play, worlds, events, daily, collection, shop, achievements, settings, characters, help))
        play.pulse = true
    }

    override fun enter() { Game.audio.music(Track.MENU) }

    override fun layout() {
        val r = Game.right
        val panelL = r - 560f
        play.set(panelL + 40f, 300f, 480f, 110f)
        val tw = 144f
        worlds.set(panelL + 40f, 432f, tw, 120f)
        events.set(panelL + 40f + tw + 24f, 432f, tw, 120f)
        daily.set(panelL + 40f + 2 * (tw + 24f), 432f, tw, 120f)
        val sw = 105f
        listOf(collection, shop, achievements, settings).forEachIndexed { i, b -> b.set(panelL + 40f + i * (sw + 20f), 572f, sw, 104f) }
        characters.set(Game.left + 40f, 600f, 70f, 70f)
        help.set(Game.left + 130f, 600f, 70f, 70f)
    }

    private fun playLatest() {
        val idx = Game.profile.lastLevel.coerceIn(0, Game.levels.size - 1)
        val unlocked = LevelSelectScreen.unlockedCount()
        Game.go(GameScreen(idx.coerceAtMost(unlocked - 1)))
    }

    override fun update(dt: Float) {
        super.update(dt)
        fx.update(dt)
        if ((t * 4).toInt() != ((t - dt) * 4).toInt()) {
            fx.emit(Game.left + 100f + Math.random().toFloat() * 500f, 700f, (Math.random().toFloat() - 0.5f) * 20f, -30f - Math.random().toFloat() * 30f, 6f, 3f, 0xFFFFE07A.toInt(), Particles.Kind.DOT)
        }
        events.badge = if (EventsScreen.claimable() > 0) EventsScreen.claimable().toString() else null
        daily.badge = if (DailyScreen.available()) "!" else null
        achievements.badge = if (AchievementsScreen.claimable() > 0) AchievementsScreen.claimable().toString() else null
        val idx = Game.profile.lastLevel.coerceIn(0, minOf(Game.levels.size, LevelSelectScreen.unlockedCount()) - 1)
        play.label = if (Game.profile.completedCount() == 0) "Play" else "Level ${idx + 1}"
    }

    override fun back() { (Game.appContext as? android.app.Activity)?.moveTaskToBack(true) }

    override fun draw(c: Canvas) {
        Art.background(c, Art.Bg.MENU, t)
        fx.draw(c)
        // hero
        drawHero(c, Game.left + 330f, 560f, 1.45f, t)
        // top bar: avatar + name + level
        val l = Game.left + 24f
        Theme.panel(c, l, 18f, l + 330f, 96f, 40f, borderW = 2f)
        Theme.fill.shader = null
        Theme.fill.color = 0xFF2A1A5A.toInt()
        c.drawCircle(l + 40f, 57f, 32f, Theme.fill)
        c.save()
        c.clipPath(Path().apply { addCircle(l + 40f, 57f, 30f, Path.Direction.CW) })
        Explorer.draw(c, l + 40f, 140f, 0.62f, Catalog.character(Game.profile.character), Pose.IDLE, t)
        c.restore()
        Theme.stroke.strokeWidth = 3f
        Theme.stroke.color = Theme.PRIMARY
        c.drawCircle(l + 40f, 57f, 32f, Theme.stroke)
        Theme.drawText(c, Catalog.character(Game.profile.character).name, l + 86f, 50f, 26f, Theme.TEXT, Theme.Font.HEAD, Paint.Align.LEFT)
        val stars = Game.profile.totalStars()
        Theme.drawText(c, "Lv. ${Game.profile.playerLevel()}", l + 86f, 80f, 20f, Theme.PRIMARY, Theme.Font.BODY_BOLD, Paint.Align.LEFT)
        Theme.progressBar(c, l + 150f, 66f, 160f, 16f, (stars % 4) / 4f, Theme.PRIMARY)
        val r = Game.right - 24f
        Theme.resourceBadge(c, r - 170f, 30f, 170f, 50f, true, Game.profile.gems, plus = true)
        Theme.resourceBadge(c, r - 370f, 30f, 186f, 50f, false, Game.profile.coins)
        // title
        val panelL = Game.right - 560f
        val tx = panelL + 280f
        Theme.glow(c, tx, 200f, 300f, 0xFF7A3CFF.toInt(), 0.3f)
        Theme.drawTitle(c, "Shadow Play", tx, 210f, 92f)
        Theme.drawText(c, "Light  •  Shadow  •  Solve", tx, 262f, 26f, Theme.TEXT_DIM, Theme.Font.HEAD)
        drawWidgets(c)
        Theme.drawText(c, "Outfits", characters.x + 35f, characters.y - 10f, 16f, Theme.TEXT_DIM, Theme.Font.BODY_BOLD)
        Theme.drawText(c, "Help", help.x + 35f, help.y - 10f, 16f, Theme.TEXT_DIM, Theme.Font.BODY_BOLD)
        drawOverlays(c)
    }
}

class WorldMapScreen : PageScreen("Worlds") {
    private val names = listOf("The Lost Ruins", "Crystal Caves", "Sky Temples", "Moon Forest")
    private val pos = listOf(0.2f to 0.62f, 0.42f to 0.38f, 0.63f to 0.66f, 0.83f to 0.4f)
    private val path = Path()

    override fun drawContent(c: Canvas) {
        val w = Game.right - Game.left
        fun px(i: Int) = Game.left + w * pos[i].first
        fun py(i: Int) = Game.H * pos[i].second
        // dotted trail
        path.reset()
        path.moveTo(px(0), py(0))
        for (i in 1..3) path.quadTo((px(i - 1) + px(i)) / 2, (py(i - 1) + py(i)) / 2 - 90f, px(i), py(i))
        Theme.stroke.strokeWidth = 7f
        Theme.stroke.color = 0x99E8DCFF.toInt()
        Theme.stroke.pathEffect = android.graphics.DashPathEffect(floatArrayOf(4f, 18f), -t * 30f)
        c.drawPath(path, Theme.stroke)
        Theme.stroke.pathEffect = null
        for (i in 0..3) {
            val locked = i > 0
            Art.worldIsland(c, i, px(i), py(i), 110f, t, locked)
            val ly = py(i) + 110f
            Theme.panel(c, px(i) - 130f, ly, px(i) + 130f, ly + 74f, 20f, if (locked) Theme.BORDER else Theme.PRIMARY, borderW = 2f)
            Theme.drawText(c, names[i], px(i), ly + 32f, 26f, Theme.TEXT, Theme.Font.HEAD)
            if (locked) {
                Icons.draw(c, Icon.LOCK, px(i) - 50f, ly + 54f, 20f, Theme.TEXT_DIM)
                Theme.drawText(c, "Coming soon", px(i) + 12f, ly + 61f, 18f, Theme.TEXT_DIM, Theme.Font.BODY_BOLD)
            } else {
                Theme.star(c, px(i) - 44f, ly + 53f, 12f)
                Theme.drawText(c, "${Game.profile.totalStars()}/${Game.levels.size * 3}", px(i) + 10f, ly + 61f, 20f, Theme.PRIMARY, Theme.Font.BODY_BOLD)
                val bob = sin(t * 3f) * 6f
                Theme.drawText(c, "Tap to explore", px(i), py(i) - 150f + bob, 20f, Theme.PRIMARY, Theme.Font.BODY_BOLD, outline = 0xFF2A0F55.toInt(), outlineW = 4f)
            }
        }
    }

    override fun onTouch(e: TouchEvent) {
        if (!e.up) return
        val w = Game.right - Game.left
        for (i in 0..3) {
            val x = Game.left + w * pos[i].first
            val y = Game.H * pos[i].second
            if (kotlin.math.hypot(e.x - x, e.y - y) < 140f) {
                if (i == 0) Game.go(LevelSelectScreen()) else { Game.audio.play(com.shadowplay.audio.Sfx.INVALID); toast("${names[i]} is coming in a future update!") }
                return
            }
        }
    }
}

class LevelSelectScreen : PageScreen("The Lost Ruins") {
    private val tiles = ArrayList<Button>()
    private val rect = RectF()

    companion object {
        fun unlockedCount(): Int {
            var n = 1
            for (lv in Game.levels) { if (Game.profile.levels[lv.id]?.completed == true) n++ else break }
            return n.coerceAtMost(Game.levels.size)
        }
    }

    init {
        Game.levels.forEachIndexed { i, _ ->
            val b = Button(style = ButtonStyle.GHOST) { open(i) }
            b.sound = false
            tiles.add(b)
            widgets.add(b)
        }
    }

    override fun back() = Game.go(WorldMapScreen())

    private fun open(i: Int) {
        if (i >= unlockedCount()) { Game.audio.play(com.shadowplay.audio.Sfx.INVALID); toast("Complete the previous level to unlock"); return }
        Game.audio.play(com.shadowplay.audio.Sfx.BUTTON)
        Game.go(GameScreen(i))
    }

    override fun layout() {
        super.layout()
        val cols = 5
        val size = 108f
        val gap = 26f
        val totalW = cols * size + (cols - 1) * gap
        val x0 = Game.W / 2 - totalW / 2
        tiles.forEachIndexed { i, b -> b.set(x0 + (i % cols) * (size + gap), 128f + (i / cols) * (size + 30f), size, size) }
    }

    override fun drawContent(c: Canvas) {
        Theme.drawText(c, "World 1  •  ${Game.profile.totalStars()} / ${Game.levels.size * 3} stars", Game.W / 2, 112f, 22f, Theme.TEXT_DIM, Theme.Font.BODY_BOLD)
        val unlocked = unlockedCount()
        tiles.forEachIndexed { i, b ->
            val prog = Game.profile.levels[Game.levels[i].id]
            val locked = i >= unlocked
            val current = i == unlocked - 1 && prog?.completed != true
            val pulse = if (current) 1f + 0.04f * sin(t * 4f) else 1f
            val pressK = if (b.pressed) 0.94f else 1f
            c.save()
            c.scale(pulse * pressK, pulse * pressK, b.x + b.w / 2, b.y + b.h / 2)
            if (current) Theme.glow(c, b.x + b.w / 2, b.y + b.h / 2, b.w, Theme.PRIMARY, 0.4f)
            Theme.panel(c, b.x, b.y, b.x + b.w, b.y + b.h, 22f, if (current) Theme.PRIMARY else Theme.BORDER,
                if (locked) 0xF2241650.toInt() else 0xF25A3AB8.toInt(), if (locked) 0xF2160C36.toInt() else 0xF22E1A70.toInt(), borderW = if (current) 4f else 2.5f)
            if (locked) {
                Theme.drawText(c, "${i + 1}", b.x + b.w / 2, b.y + 50f, 38f, 0xFF6A5AA8.toInt(), Theme.Font.TITLE)
                Icons.draw(c, Icon.LOCK, b.x + b.w / 2, b.y + 78f, 26f, 0xFF8C7BC8.toInt())
            } else {
                Theme.drawText(c, "${i + 1}", b.x + b.w / 2, b.y + 60f, 48f, Theme.TEXT, Theme.Font.TITLE, outline = 0xFF2A0F55.toInt(), outlineW = 6f)
                val stars = prog?.bestStars ?: 0
                for (k in 0 until 3) Theme.star(c, b.x + b.w / 2 + (k - 1) * 28f, b.y + 86f - if (k == 1) 4f else 0f, 12f, k < stars)
            }
            c.restore()
        }
    }
}

class HowToPlayScreen : PageScreen("How to Play", showCurrency = false) {
    private val ok = Button("Got it!", Icon.CHECK, ButtonStyle.PRIMARY) { back() }

    init { widgets.add(ok) }

    override fun layout() {
        super.layout()
        ok.set(Game.W / 2 - 150f, 610f, 300f, 80f)
    }

    override fun drawContent(c: Canvas) {
        val w = 360f
        val gap = 30f
        val x0 = Game.W / 2 - (3 * w + 2 * gap) / 2
        val titles = listOf("Move the Light", "Create Shadow Paths", "Reach the Goal")
        val subs = listOf("Drag the glowing orb. Shadows always fall away from the light.", "Solid shadows over the misty gaps become bridges you can walk on.", "Tap a tile to walk there. Step into the golden portal to win!")
        val orb = Catalog.orb(Game.profile.orb)
        for (i in 0..2) {
            val l = x0 + i * (w + gap)
            Theme.panel(c, l, 110f, l + w, 580f, 26f)
            val cx = l + w / 2
            Theme.fill.shader = null
            Theme.fill.color = Theme.PRIMARY
            c.drawCircle(l + 36f, 146f, 22f, Theme.fill)
            Theme.drawText(c, "${i + 1}", l + 36f, 156f, 28f, Theme.BROWN, Theme.Font.TITLE)
            Theme.drawText(c, titles[i], cx + 14f, 156f, 30f, Theme.TEXT, Theme.Font.HEAD)
            c.save()
            c.clipRect(l + 10f, 180f, l + w - 10f, 430f)
            when (i) {
                0 -> {
                    val k = (sin(t * 1.5f) + 1f) / 2f
                    val ox = cx - 90f + k * 180f
                    Art.stoneSlab(c, cx, 380f, 90f, 40f)
                    Theme.fill.color = 0x881B0E3D.toInt()
                    val sx = cx + (cx - ox) * 0.6f
                    c.drawOval(RectF(sx - 60f, 368f, sx + 60f, 396f), Theme.fill)
                    Art.orb(c, ox, 250f, 22f, orb, t)
                    Icons.draw(c, Icon.LEFT, ox - 60f, 250f, 30f, Theme.PRIMARY)
                    Icons.draw(c, Icon.RIGHT, ox + 60f, 250f, 30f, Theme.PRIMARY)
                }
                1 -> {
                    val formed = ((sin(t * 1.2f) + 1f) / 2f)
                    Art.bridgeIllustration(c, cx, 330f, 110f, t, formed)
                }
                else -> {
                    Art.portal(c, cx + 70f, 400f, 90f, t)
                    Explorer.draw(c, cx - 70f, 400f, 1.1f, Catalog.character(Game.profile.character), Pose.WALK, t, t * 4f, true)
                }
            }
            c.restore()
            Theme.drawWrapped(c, subs[i], cx, 470f, 22f, w - 50f, Theme.TEXT_DIM, Theme.Font.BODY_BOLD)
        }
    }
}
