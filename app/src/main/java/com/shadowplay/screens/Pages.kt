package com.shadowplay.screens

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import com.shadowplay.art.Art
import com.shadowplay.art.Explorer
import com.shadowplay.art.Pose
import com.shadowplay.audio.Sfx
import com.shadowplay.data.Catalog
import com.shadowplay.data.RelicDef
import com.shadowplay.engine.Game
import com.shadowplay.engine.Overlay
import com.shadowplay.engine.Particles
import com.shadowplay.game.ConfirmOverlay
import com.shadowplay.game.GameScreen
import com.shadowplay.ui.Button
import com.shadowplay.ui.ButtonStyle
import com.shadowplay.ui.Icon
import com.shadowplay.ui.Icons
import com.shadowplay.ui.Theme
import com.shadowplay.ui.Toggle
import kotlin.math.sin

private fun spend(page: PageScreen, coins: Int): Boolean {
    if (Game.profile.coins < coins) {
        Game.audio.play(Sfx.INVALID)
        page.toast("Not enough coins. Earn more by completing levels!")
        return false
    }
    Game.profile.coins -= coins
    Game.audio.play(Sfx.COIN)
    Game.save()
    return true
}

/** Carousel of explorer outfits (cosmetic only). */
class CharactersScreen : PageScreen("Characters") {
    private var index = Catalog.characters.indexOfFirst { it.id == Game.profile.character }.coerceAtLeast(0)
    private val prev = Button(icon = Icon.LEFT, style = ButtonStyle.ROUND) { index = (index + Catalog.characters.size - 1) % Catalog.characters.size; swap() }
    private val next = Button(icon = Icon.RIGHT, style = ButtonStyle.ROUND) { index = (index + 1) % Catalog.characters.size; swap() }
    private val action = Button("Select", style = ButtonStyle.GREEN) { act() }
    private val thumbs = Catalog.characters.indices.map { i -> Button(style = ButtonStyle.TILE) { index = i; swap() } }
    private var swapT = 1f

    init { widgets.addAll(listOf(prev, next, action)); widgets.addAll(thumbs) }

    private fun swap() { swapT = 0f; Game.audio.play(Sfx.WHOOSH, 0.6f) }

    override fun layout() {
        super.layout()
        val cx = Game.W / 2 - 160f
        prev.set(cx - 260f, 300f, 74f, 74f)
        next.set(cx + 186f, 300f, 74f, 74f)
        action.set(Game.W / 2 + 120f, 470f, 360f, 84f)
        thumbs.forEachIndexed { i, b -> b.set(Game.W / 2 - 330f + i * 132f - 160f + 160f, 590f, 112f, 104f) }
    }

    private fun act() {
        val def = Catalog.characters[index]
        val prof = Game.profile
        if (def.id in prof.ownedCharacters) {
            prof.character = def.id; Game.save(); toast("${def.name} selected!")
        } else if (spend(this, def.cost)) {
            prof.ownedCharacters.add(def.id); prof.character = def.id; Game.save(); toast("Unlocked ${def.name}!")
        }
    }

    override fun update(dt: Float) {
        super.update(dt)
        swapT = (swapT + dt * 4f).coerceAtMost(1f)
        val def = Catalog.characters[index]
        val owned = def.id in Game.profile.ownedCharacters
        action.label = when { def.id == Game.profile.character -> "Selected"; owned -> "Select"; else -> "Unlock  ${def.cost}" }
        action.style = if (owned) ButtonStyle.GREEN else ButtonStyle.PRIMARY
        action.enabled = def.id != Game.profile.character
        thumbs.forEachIndexed { i, b -> b.selected = i == index }
    }

    override fun drawContent(c: Canvas) {
        val def = Catalog.characters[index]
        val owned = def.id in Game.profile.ownedCharacters
        val cx = Game.W / 2 - 160f
        Theme.glow(c, cx, 330f, 260f, 0xFF7A3CFF.toInt(), 0.5f)
        // pedestal
        Art.stoneSlab(c, cx, 500f, 150f, 46f)
        val a = swapT
        Explorer.draw(c, cx, 500f, 2.6f, def, Pose.IDLE, t, 0f, true, a, silhouette = !owned)
        if (!owned) Icons.draw(c, Icon.LOCK, cx, 300f, 60f, Theme.TEXT, a)
        // info card
        val l = Game.W / 2 + 100f
        Theme.panel(c, l, 140f, l + 400f, 450f, 26f)
        Theme.drawText(c, def.name, l + 200f, 200f, 42f, Theme.PRIMARY, Theme.Font.TITLE)
        Theme.drawText(c, if (index == 0) "(Default)" else "Outfit", l + 200f, 232f, 20f, Theme.TEXT_DIM, Theme.Font.BODY_BOLD)
        Theme.drawWrapped(c, def.desc, l + 200f, 290f, 24f, 340f, Theme.TEXT, Theme.Font.BODY_BOLD)
        Theme.drawText(c, "Cosmetic only: every puzzle is fair for all.", l + 200f, 410f, 18f, Theme.TEXT_DIM, Theme.Font.BODY)
        if (def.id == Game.profile.character) {
            Theme.fill.color = Theme.SUCCESS
            c.drawCircle(cx + 150f, 470f, 26f, Theme.fill)
            Icons.draw(c, Icon.CHECK, cx + 150f, 470f, 30f, Theme.TEXT)
        }
    }

    override fun drawAfter(c: Canvas) {
        thumbs.forEachIndexed { i, b ->
            val d = Catalog.characters[i]
            c.save()
            c.clipRect(b.x + 4f, b.y + 4f, b.x + b.w - 4f, b.y + b.h - 4f)
            Explorer.draw(c, b.x + b.w / 2, b.y + b.h + 48f, 1.05f, d, Pose.IDLE, t, 0f, true, 1f, silhouette = d.id !in Game.profile.ownedCharacters)
            c.restore()
            if (d.id !in Game.profile.ownedCharacters) Icons.draw(c, Icon.LOCK, b.x + b.w - 22f, b.y + b.h - 22f, 22f, Theme.TEXT)
        }
    }
}

class OrbsScreen : PageScreen("Light Orbs") {
    private var index = Catalog.orbs.indexOfFirst { it.id == Game.profile.orb }.coerceAtLeast(0)
    private val prev = Button(icon = Icon.LEFT, style = ButtonStyle.ROUND) { index = (index + Catalog.orbs.size - 1) % Catalog.orbs.size }
    private val next = Button(icon = Icon.RIGHT, style = ButtonStyle.ROUND) { index = (index + 1) % Catalog.orbs.size }
    private val action = Button("Select", style = ButtonStyle.PRIMARY) { act() }
    private val thumbs = Catalog.orbs.indices.map { i -> Button(style = ButtonStyle.TILE) { index = i } }

    init { widgets.addAll(listOf(prev, next, action)); widgets.addAll(thumbs) }

    override fun back() = Game.go(ShopScreen())

    override fun layout() {
        super.layout()
        val cx = Game.W / 2
        prev.set(cx - 300f, 250f, 74f, 74f)
        next.set(cx + 226f, 250f, 74f, 74f)
        thumbs.forEachIndexed { i, b -> b.set(cx - 260f + i * 132f, 470f, 112f, 100f) }
        action.set(cx - 180f, 600f, 360f, 84f)
    }

    private fun act() {
        val def = Catalog.orbs[index]
        val prof = Game.profile
        if (def.id in prof.ownedOrbs) { prof.orb = def.id; Game.save(); toast("${def.name} equipped!") }
        else if (spend(this, def.cost)) { prof.ownedOrbs.add(def.id); prof.orb = def.id; Game.save(); toast("Unlocked ${def.name}!") }
    }

    override fun update(dt: Float) {
        super.update(dt)
        val def = Catalog.orbs[index]
        val owned = def.id in Game.profile.ownedOrbs
        action.label = when { def.id == Game.profile.orb -> "Equipped"; owned -> "Equip"; else -> "Unlock  ${def.cost}" }
        action.style = if (owned) ButtonStyle.GREEN else ButtonStyle.PRIMARY
        action.enabled = def.id != Game.profile.orb
        thumbs.forEachIndexed { i, b -> b.selected = i == index }
    }

    override fun drawContent(c: Canvas) {
        val def = Catalog.orbs[index]
        val cx = Game.W / 2
        Art.orb(c, cx, 270f, 58f, def, t, 1.1f)
        Theme.panel(c, cx - 200f, 360f, cx + 200f, 440f, 22f)
        Theme.drawText(c, def.name, cx, 396f, 34f, Theme.PRIMARY, Theme.Font.TITLE)
        Theme.drawText(c, def.desc, cx, 428f, 20f, Theme.TEXT_DIM, Theme.Font.BODY_BOLD)
    }

    override fun drawAfter(c: Canvas) {
        thumbs.forEachIndexed { i, b ->
            val d = Catalog.orbs[i]
            Art.orb(c, b.x + b.w / 2, b.y + b.h / 2, 16f, d, t, 0.6f)
            if (d.id !in Game.profile.ownedOrbs) Icons.draw(c, Icon.LOCK, b.x + b.w - 22f, b.y + b.h - 22f, 22f, Theme.TEXT)
            if (d.id == Game.profile.orb) {
                Theme.fill.color = Theme.SUCCESS
                c.drawCircle(b.x + b.w - 18f, b.y + b.h - 18f, 14f, Theme.fill)
                Icons.draw(c, Icon.CHECK, b.x + b.w - 18f, b.y + b.h - 18f, 18f, Theme.TEXT)
            }
        }
    }
}

class CollectionScreen : PageScreen("Collection") {
    private var tab = 0
    private val tabs = listOf("Relics", "Artifacts", "Scenes").mapIndexed { i, s -> Button(s, style = ButtonStyle.CARD, textSize = 24f) { tab = i } }

    init { widgets.addAll(tabs) }

    override fun layout() {
        super.layout()
        tabs.forEachIndexed { i, b -> b.set(Game.W / 2 - 300f + i * 205f, 108f, 190f, 54f) }
    }

    override fun update(dt: Float) {
        super.update(dt)
        tabs.forEachIndexed { i, b -> b.selected = i == tab }
    }

    override fun drawContent(c: Canvas) {
        val cw = 300f
        val ch = 220f
        val x0 = Game.W / 2 - (3 * cw + 2 * 26f) / 2
        if (tab < 2) {
            val list: List<RelicDef> = if (tab == 0) Catalog.relics else Catalog.artifacts
            list.forEachIndexed { i, r ->
                val l = x0 + (i % 3) * (cw + 26f)
                val top = 186f + (i / 3) * (ch + 22f)
                val unlocked = r.unlock(Game.profile)
                Theme.panel(c, l, top, l + cw, top + ch, 22f, if (unlocked) Theme.PRIMARY else Theme.BORDER, borderW = 2.5f)
                Art.relic(c, r.kind, l + cw / 2, top + 80f, 92f, !unlocked, t)
                Theme.drawText(c, if (unlocked) r.name else "???", l + cw / 2, top + 160f, 26f, if (unlocked) Theme.TEXT else Theme.TEXT_DIM, Theme.Font.HEAD)
                Theme.drawText(c, if (unlocked) r.desc else r.hint, l + cw / 2, top + 192f, 17f, Theme.TEXT_DIM, Theme.Font.BODY_BOLD)
            }
        } else {
            val names = listOf("The Lost Ruins", "Crystal Caves", "Sky Temples", "Moon Forest")
            val sw = 300f
            val sx0 = Game.W / 2 - (2 * sw + 26f) / 2
            for (i in 0..3) {
                val l = sx0 + (i % 2) * (sw + 26f)
                val top = 186f + (i / 2) * 242f
                val unlocked = i == 0
                Theme.panel(c, l, top, l + sw, top + 220f, 22f, if (unlocked) Theme.PRIMARY else Theme.BORDER, borderW = 2.5f)
                c.save(); c.clipRect(l + 6f, top + 6f, l + sw - 6f, top + 170f)
                Art.worldIsland(c, i, l + sw / 2, top + 120f, 70f, t, !unlocked)
                c.restore()
                Theme.drawText(c, names[i], l + sw / 2, top + 200f, 24f, if (unlocked) Theme.TEXT else Theme.TEXT_DIM, Theme.Font.HEAD)
                if (!unlocked) Icons.draw(c, Icon.LOCK, l + sw - 30f, top + 30f, 26f, Theme.TEXT_DIM)
            }
        }
    }
}

class DailyScreen : PageScreen("Daily Challenge") {
    private val play = Button("Play Challenge", Icon.NEXT, ButtonStyle.GREEN) { start() }
    private val fx = Particles(80)
    private val path = Path()

    init { widgets.add(play); play.pulse = true }

    companion object {
        fun today() = System.currentTimeMillis() / 86_400_000L
        fun available() = Game.profile.dailyClaimedDay != today()
        fun levelIndex(): Int {
            val pool = LevelSelectScreen.unlockedCount()
            return ((today() * 7 + 3) % pool).toInt()
        }
    }

    override fun layout() {
        super.layout()
        play.set(Game.W / 2 - 200f, 590f, 400f, 88f)
    }

    private fun start() { Game.go(GameScreen(levelIndex(), daily = true)) }

    override fun update(dt: Float) {
        super.update(dt)
        fx.update(dt)
        if ((t * 5).toInt() != ((t - dt) * 5).toInt()) fx.emit(Game.W / 2 + (Math.random().toFloat() - 0.5f) * 220f, 330f, (Math.random().toFloat() - 0.5f) * 40f, -60f, 1.6f, 4f, 0xFFFFE07A.toInt(), Particles.Kind.SPARK, -10f)
        play.label = if (available()) "Play Challenge" else "Play Again"
    }

    override fun drawContent(c: Canvas) {
        val cx = Game.W / 2
        Theme.panel(c, cx - 420f, 110f, cx + 420f, 570f, 30f)
        // treasure chest on an island
        Art.floatingIsland(c, cx, 380f, 190f, 0xFF4E8A4A.toInt(), 0xFF3A2470.toInt(), kotlin.random.Random(8), false)
        chest(c, cx, 360f, 1.3f)
        fx.draw(c)
        val lv = Game.levels[levelIndex()]
        Theme.drawText(c, "Today's puzzle: Level ${lv.number}  •  ${lv.name}", cx, 470f, 26f, Theme.TEXT, Theme.Font.HEAD)
        Theme.drawText(c, "Solve a puzzle every day and win rewards!", cx, 502f, 22f, Theme.TEXT_DIM, Theme.Font.BODY_BOLD)
        if (available()) {
            Theme.panel(c, cx - 170f, 514f, cx - 10f, 560f, 23f, borderW = 2f)
            Theme.coin(c, cx - 140f, 537f, 15f)
            Theme.drawText(c, "200", cx - 70f, 546f, 26f, Theme.TEXT, Theme.Font.TITLE)
            Theme.panel(c, cx + 10f, 514f, cx + 170f, 560f, 23f, borderW = 2f)
            Theme.gem(c, cx + 40f, 537f, 14f)
            Theme.drawText(c, "20", cx + 110f, 546f, 26f, Theme.TEXT, Theme.Font.TITLE)
        } else {
            val now = System.currentTimeMillis()
            val left = 86_400_000L - now % 86_400_000L
            Theme.drawText(c, "Reward claimed! New challenge in %dh %02dm".format(left / 3_600_000L, (left / 60_000L) % 60), cx, 545f, 24f, Theme.SUCCESS, Theme.Font.BODY_BOLD)
        }
    }

    private fun chest(c: Canvas, x: Float, y: Float, s: Float) {
        val f = Theme.fill
        Theme.glow(c, x, y - 60f * s, 160f * s, 0xFFFFD64D.toInt(), 0.5f + 0.15f * sin(t * 3f))
        f.shader = LinearGradient(0f, y - 70f * s, 0f, y, 0xFFB0632A.toInt(), 0xFF6A3412.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(x - 70f * s, y - 60f * s, x + 70f * s, y), 10f * s, 10f * s, f)
        // lid (open)
        path.reset(); path.moveTo(x - 72f * s, y - 62f * s); path.lineTo(x - 60f * s, y - 112f * s); path.lineTo(x + 60f * s, y - 112f * s); path.lineTo(x + 72f * s, y - 62f * s); path.close()
        f.shader = LinearGradient(0f, y - 112f * s, 0f, y - 60f * s, 0xFFC9783A.toInt(), 0xFF7A3E16.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, f)
        f.shader = null
        // treasure
        for (i in -3..3) Theme.coin(c, x + i * 16f * s, y - 64f * s - (3 - kotlin.math.abs(i)) * 5f * s, 11f * s)
        Theme.gem(c, x - 30f * s, y - 82f * s, 13f * s)
        Theme.gem(c, x + 26f * s, y - 86f * s, 15f * s)
        // gold trims
        f.color = 0xFFFFC94D.toInt()
        c.drawRect(x - 70f * s, y - 40f * s, x + 70f * s, y - 32f * s, f)
        c.drawRoundRect(RectF(x - 12f * s, y - 46f * s, x + 12f * s, y - 22f * s), 4f * s, 4f * s, f)
    }
}

class EventsScreen : PageScreen("Events") {
    private val claims = Catalog.events.map { ev -> Button("Claim", style = ButtonStyle.GREEN, textSize = 26f) { claim(ev.id) } }

    init { widgets.addAll(claims) }

    companion object {
        fun period(days: Int) = DailyScreen.today() / days
        fun key(id: String, days: Int) = "event_${id}_${period(days)}"
        fun claimable() = Catalog.events.count { it.value(Game.profile) >= it.target && key(it.id, it.periodDays) !in Game.profile.claimed }
    }

    private fun claim(id: String) {
        val ev = Catalog.events.first { it.id == id }
        val p = Game.profile
        p.claimed.add(key(ev.id, ev.periodDays))
        p.coins += ev.rewardCoins; p.gems += ev.rewardGems; p.hints += ev.rewardHints
        Game.save()
        Game.audio.play(Sfx.COIN)
        toast("Reward claimed!")
    }

    override fun layout() {
        super.layout()
        claims.forEachIndexed { i, b -> b.set(Game.W / 2 + 260f, 150f + i * 180f + 70f, 170f, 64f) }
    }

    override fun update(dt: Float) {
        super.update(dt)
        Catalog.events.forEachIndexed { i, ev ->
            val done = ev.value(Game.profile) >= ev.target
            val claimed = key(ev.id, ev.periodDays) in Game.profile.claimed
            claims[i].visible = done && !claimed
        }
    }

    override fun drawContent(c: Canvas) {
        val l = Game.W / 2 - 460f
        val now = System.currentTimeMillis()
        Catalog.events.forEachIndexed { i, ev ->
            val top = 120f + i * 180f
            val bottom = top + 160f
            Theme.panel(c, l, top, l + 920f, bottom, 24f, Theme.PRIMARY, Theme.withAlpha(ev.colorA, 0.95f), Theme.withAlpha(ev.colorB, 0.95f), borderW = 2.5f)
            Art.relic(c, when (i) { 0 -> 10; 1 -> 4; else -> 1 }, l + 90f, top + 80f, 100f, false, t)
            Theme.drawText(c, ev.name, l + 170f, top + 50f, 34f, Theme.TEXT, Theme.Font.TITLE, Paint.Align.LEFT, outline = 0xFF2A0F55.toInt(), outlineW = 5f)
            Theme.drawText(c, ev.sub, l + 170f, top + 82f, 22f, Theme.TEXT_DIM, Theme.Font.BODY_BOLD, Paint.Align.LEFT)
            val end = (EventsScreen.period(ev.periodDays) + 1) * ev.periodDays * 86_400_000L
            val left = (end - now).coerceAtLeast(0)
            Icons.draw(c, Icon.CLOCK, l + 184f, top + 120f, 24f, Theme.TEXT)
            Theme.drawText(c, "%dd %dh".format(left / 86_400_000L, (left / 3_600_000L) % 24), l + 204f, top + 128f, 22f, Theme.TEXT, Theme.Font.BODY_BOLD, Paint.Align.LEFT)
            val v = ev.value(Game.profile).coerceAtMost(ev.target)
            Theme.progressBar(c, l + 330f, top + 106f, 300f, 28f, v / ev.target.toFloat(), Theme.SUCCESS, "$v / ${ev.target}")
            // reward preview
            val rx = l + 690f
            when {
                ev.rewardCoins > 0 -> { Theme.coin(c, rx, top + 60f, 18f); Theme.drawText(c, "${ev.rewardCoins}", rx + 28f, top + 70f, 28f, Theme.TEXT, Theme.Font.TITLE, Paint.Align.LEFT) }
                ev.rewardGems > 0 -> { Theme.gem(c, rx, top + 60f, 17f); Theme.drawText(c, "${ev.rewardGems}", rx + 28f, top + 70f, 28f, Theme.TEXT, Theme.Font.TITLE, Paint.Align.LEFT) }
                else -> { Icons.draw(c, Icon.HINT, rx, top + 60f, 36f); Theme.drawText(c, "x${ev.rewardHints}", rx + 28f, top + 70f, 28f, Theme.TEXT, Theme.Font.TITLE, Paint.Align.LEFT) }
            }
            if (key(ev.id, ev.periodDays) in Game.profile.claimed) {
                Icons.draw(c, Icon.CHECK, l + 860f, top + 100f, 40f, Theme.SUCCESS)
                Theme.drawText(c, "Claimed", l + 800f, top + 110f, 22f, Theme.SUCCESS, Theme.Font.BODY_BOLD, Paint.Align.RIGHT)
            }
        }
    }
}

class AchievementsScreen : PageScreen("Achievements") {
    private val claims = Catalog.achievements.map { a -> Button("Claim", style = ButtonStyle.GREEN, textSize = 22f) { claim(a.id) } }

    init { widgets.addAll(claims) }

    companion object {
        fun claimable() = Catalog.achievements.count { it.value(Game.profile) >= it.target && "ach_${it.id}" !in Game.profile.claimed }
    }

    private fun claim(id: String) {
        val a = Catalog.achievements.first { it.id == id }
        Game.profile.claimed.add("ach_$id")
        if (a.gems) Game.profile.gems += a.reward else Game.profile.coins += a.reward
        Game.save()
        Game.audio.play(Sfx.COIN)
        toast("Achievement reward claimed!")
    }

    override fun layout() {
        super.layout()
        val cw = 450f
        val x0 = Game.W / 2 - cw - 12f
        claims.forEachIndexed { i, b -> b.set(x0 + (i % 2) * (cw + 24f) + cw - 150f, 130f + (i / 2) * 182f + 98f, 130f, 52f) }
    }

    override fun update(dt: Float) {
        super.update(dt)
        Catalog.achievements.forEachIndexed { i, a -> claims[i].visible = a.value(Game.profile) >= a.target && "ach_${a.id}" !in Game.profile.claimed }
    }

    override fun drawContent(c: Canvas) {
        val cw = 450f
        val x0 = Game.W / 2 - cw - 12f
        Catalog.achievements.forEachIndexed { i, a ->
            val l = x0 + (i % 2) * (cw + 24f)
            val top = 120f + (i / 2) * 182f
            val v = a.value(Game.profile).coerceAtMost(a.target)
            val done = v >= a.target
            Theme.panel(c, l, top, l + cw, top + 166f, 22f, if (done) Theme.PRIMARY else Theme.BORDER, borderW = 2.5f)
            Theme.fill.shader = null
            Theme.fill.color = 0xFF2A1A5A.toInt()
            c.drawCircle(l + 70f, top + 70f, 46f, Theme.fill)
            when (a.icon) {
                0 -> Icons.draw(c, Icon.TROPHY, l + 70f, top + 70f, 62f)
                1 -> Theme.star(c, l + 70f, top + 72f, 34f)
                2 -> bolt(c, l + 70f, top + 70f)
                3 -> Art.bridgeIllustration(c, l + 70f, top + 74f, 26f, t, 1f)
                4 -> Art.relic(c, 7, l + 70f, top + 70f, 70f, false, t)
                else -> Art.relic(c, 2, l + 70f, top + 70f, 70f, false, t)
            }
            Theme.drawText(c, a.name, l + 136f, top + 50f, 30f, Theme.TEXT, Theme.Font.HEAD, Paint.Align.LEFT)
            Theme.drawText(c, a.desc, l + 136f, top + 80f, 19f, Theme.TEXT_DIM, Theme.Font.BODY_BOLD, Paint.Align.LEFT)
            Theme.progressBar(c, l + 136f, top + 100f, if (claims[i].visible) 150f else 290f, 26f, v / a.target.toFloat(), Theme.SUCCESS, "$v/${a.target}")
            if (a.gems) Theme.gem(c, l + 36f, top + 138f, 12f) else Theme.coin(c, l + 36f, top + 138f, 12f)
            Theme.drawText(c, "${a.reward}", l + 54f, top + 146f, 20f, Theme.TEXT, Theme.Font.BODY_BOLD, Paint.Align.LEFT)
            if ("ach_${a.id}" in Game.profile.claimed) Icons.draw(c, Icon.CHECK, l + cw - 40f, top + 40f, 34f, Theme.SUCCESS)
        }
    }

    private val bp = Path()
    private fun bolt(c: Canvas, x: Float, y: Float) {
        bp.reset(); bp.moveTo(x + 6f, y - 36f); bp.lineTo(x - 18f, y + 6f); bp.lineTo(x - 2f, y + 6f); bp.lineTo(x - 8f, y + 36f); bp.lineTo(x + 18f, y - 8f); bp.lineTo(x + 2f, y - 8f); bp.close()
        Theme.fill.shader = LinearGradient(0f, y - 36f, 0f, y + 36f, 0xFFFFF1A0.toInt(), 0xFFFF9A00.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(bp, Theme.fill)
        Theme.fill.shader = null
    }
}

class ShopScreen : PageScreen("Shop") {
    private val buyHints = Button("300", style = ButtonStyle.PRIMARY, textSize = 28f) { if (spend(this, 300)) { Game.profile.hints += 3; Game.save(); toast("+3 hints!") } }
    private val exchange = Button("20", style = ButtonStyle.SECONDARY, textSize = 28f) {
        if (Game.profile.gems >= 20) { Game.profile.gems -= 20; Game.profile.coins += 500; Game.save(); Game.audio.play(Sfx.COIN); toast("+500 coins!") }
        else { Game.audio.play(Sfx.INVALID); toast("Not enough gems. Earn them with 3-star clears!") }
    }
    private val outfits = Button("Browse", style = ButtonStyle.SECONDARY, textSize = 28f) { Game.go(CharactersScreen()) }
    private val orbs = Button("Browse", style = ButtonStyle.SECONDARY, textSize = 28f) { Game.go(OrbsScreen()) }

    init { widgets.addAll(listOf(buyHints, exchange, outfits, orbs)) }

    override fun layout() {
        super.layout()
        val cw = 250f
        val x0 = Game.W / 2 - (4 * cw + 3 * 24f) / 2
        listOf(buyHints, exchange, outfits, orbs).forEachIndexed { i, b -> b.set(x0 + i * (cw + 24f) + 30f, 500f, cw - 60f, 70f) }
    }

    override fun drawContent(c: Canvas) {
        val cw = 250f
        val x0 = Game.W / 2 - (4 * cw + 3 * 24f) / 2
        val titles = listOf("Hint Pack", "Coin Bag", "Outfits", "Light Orbs")
        val subs = listOf("3 hints", "500 coins", "${Game.profile.ownedCharacters.size}/${Catalog.characters.size} owned", "${Game.profile.ownedOrbs.size}/${Catalog.orbs.size} owned")
        for (i in 0..3) {
            val l = x0 + i * (cw + 24f)
            Theme.panel(c, l, 130f, l + cw, 600f, 26f, if (i < 2) Theme.PRIMARY else Theme.BORDER)
            Theme.drawText(c, titles[i], l + cw / 2, 180f, 32f, Theme.TEXT, Theme.Font.TITLE)
            val cy = 320f
            when (i) {
                0 -> { Icons.draw(c, Icon.HINT, l + cw / 2, cy, 110f) }
                1 -> { for (k in 0..5) Theme.coin(c, l + cw / 2 + (k % 3 - 1) * 34f, cy + 20f - (k / 3) * 30f, 24f) }
                2 -> Explorer.draw(c, l + cw / 2, cy + 90f, 1.4f, Catalog.characters[(t / 2).toInt() % Catalog.characters.size], Pose.IDLE, t)
                else -> Art.orb(c, l + cw / 2, cy, 34f, Catalog.orbs[(t / 2).toInt() % Catalog.orbs.size], t)
            }
            Theme.drawText(c, subs[i], l + cw / 2, 460f, 24f, Theme.TEXT_DIM, Theme.Font.BODY_BOLD)
        }
        Theme.drawText(c, "Everything here is earned by playing. No real-money purchases.", Game.W / 2, 650f, 22f, Theme.TEXT_DIM, Theme.Font.BODY_BOLD)
    }

    override fun drawAfter(c: Canvas) {
        Theme.coin(c, buyHints.x + 40f, buyHints.y + buyHints.h / 2 - 3f, 15f)
        Theme.gem(c, exchange.x + 40f, exchange.y + exchange.h / 2 - 3f, 14f)
    }
}

class SettingsScreen : PageScreen("Settings", showCurrency = false) {
    private val music = Toggle("Music", Icon.MUSIC, Game.profile.music) { Game.profile.music = it; Game.applySettings(); Game.save() }
    private val sfx = Toggle("Sound Effects", Icon.SOUND, Game.profile.sfx) { Game.profile.sfx = it; Game.applySettings(); Game.save() }
    private val haptics = Toggle("Haptics", Icon.VIBRATE, Game.profile.haptics) { Game.profile.haptics = it; Game.applySettings(); Game.save(); if (it) Game.audio.haptic(40) }
    private val lang = Button("Language: English", Icon.LANG, ButtonStyle.SECONDARY, 24f) { toast("More languages are coming soon.") }
    private val howTo = Button("How to Play", Icon.INFO, ButtonStyle.SECONDARY, 24f) { Game.go(HowToPlayScreen()) }
    private val story = Button("Replay Story", Icon.BOOK, ButtonStyle.SECONDARY, 24f) { Game.go(IntroScreen()) }
    private val about = Button("Privacy & About", Icon.INFO, ButtonStyle.SECONDARY, 24f) { overlays.add(AboutOverlay()) }
    private val reset = Button("Reset Progress", Icon.TRASH, ButtonStyle.ORANGE, 24f) {
        overlays.add(ConfirmOverlay("Reset progress?", "All levels, stars, coins and unlocks will be erased. This cannot be undone.", "Reset") {
            Game.saves.wipe()
            Game.profile = com.shadowplay.data.Profile()
            Game.save()
            Game.applySettings()
            Game.go(SplashScreen())
        })
    }

    init { widgets.addAll(listOf(music, sfx, haptics, lang, howTo, story, about, reset)) }

    override fun layout() {
        super.layout()
        val l = Game.W / 2 - 470f
        music.set(l, 130f, 440f, 84f)
        sfx.set(l, 236f, 440f, 84f)
        haptics.set(l, 342f, 440f, 84f)
        val r = Game.W / 2 + 30f
        lang.set(r, 130f, 440f, 76f)
        howTo.set(r, 226f, 440f, 76f)
        story.set(r, 322f, 440f, 76f)
        about.set(r, 418f, 440f, 76f)
        reset.set(r, 540f, 440f, 76f)
    }

    override fun drawContent(c: Canvas) {
        Theme.drawWrapped(c, "Shadow Play works fully offline. Progress and settings are stored only on this device.", Game.W / 2 - 250f, 490f, 21f, 440f, Theme.TEXT_DIM, Theme.Font.BODY_BOLD)
        Theme.drawText(c, "Version 1.0.0", Game.W / 2 - 250f, 600f, 20f, Theme.TEXT_DIM, Theme.Font.BODY_BOLD)
    }
}

class AboutOverlay : Overlay() {
    private val ok = Button("Close", style = ButtonStyle.PRIMARY) { close() }
    init { widgets.add(ok) }

    override fun draw(c: Canvas) {
        val cx = Game.W / 2
        val cy = Game.H / 2
        c.save()
        c.scale(popScale(), popScale(), cx, cy)
        Theme.panel(c, cx - 380f, cy - 250f, cx + 380f, cy + 250f, 30f, alpha = anim)
        Theme.drawTitle(c, "Shadow Play", cx, cy - 170f, 56f, alpha = anim)
        Theme.drawWrapped(
            c,
            "A light-and-shadow puzzle adventure. Move the light, shape the shadows, and guide the explorer through the floating Lost Ruins. " +
                "Privacy: the game collects no personal data, needs no account, shows no ads and works without an internet connection. " +
                "All progress is saved locally on your device.",
            cx, cy - 100f, 24f, 660f, Theme.TEXT, Theme.Font.BODY_BOLD, 1.35f, alpha = anim,
        )
        ok.set(cx - 130f, cy + 150f, 260f, 72f)
        drawWidgets(c, anim)
        c.restore()
    }
}
