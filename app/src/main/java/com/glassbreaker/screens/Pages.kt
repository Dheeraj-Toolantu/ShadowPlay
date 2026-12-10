package com.glassbreaker.screens

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.glassbreaker.audio.Sfx
import com.glassbreaker.core.Catalog
import com.glassbreaker.core.Effects
import com.glassbreaker.core.MissionDef
import com.glassbreaker.core.Missions
import com.glassbreaker.core.Upgrade
import com.glassbreaker.data.Profile
import com.glassbreaker.data.RunRecord
import com.glassbreaker.data.today
import com.glassbreaker.engine.Game
import com.glassbreaker.engine.easeOutBack
import com.glassbreaker.game.ConfirmOverlay
import com.glassbreaker.game.InfoOverlay
import com.glassbreaker.game.RunScreen
import com.glassbreaker.render.MiniArt
import com.glassbreaker.render.Pose
import com.glassbreaker.render.RunnerArt
import com.glassbreaker.render.Textures
import com.glassbreaker.ui.Button
import com.glassbreaker.ui.ButtonStyle
import com.glassbreaker.ui.Icon
import com.glassbreaker.ui.Icons
import com.glassbreaker.ui.Theme
import com.glassbreaker.ui.Toggle
import kotlin.math.min
import kotlin.math.sin

private fun buy(price: Int, onDone: () -> Unit): Boolean {
    val p = Game.profile
    if (p.coins < price) { Game.audio.play(Sfx.INVALID); return false }
    p.coins -= price
    onDone()
    Game.save()
    Game.audio.play(Sfx.PURCHASE)
    Game.audio.haptic(20)
    return true
}

// ====================================================================== results
class ResultsScreen(private val rec: RunRecord, private val worldId: String) : PageScreen("RUN RESULTS") {
    private val retry = Button("RUN AGAIN", Icon.REPLAY, ButtonStyle.PRIMARY) { Game.go(RunScreen(tutorial = false, worldId = worldId)) }
    private val home = Button("HOME", Icon.HOME, ButtonStyle.SECONDARY) { Game.go(HomeScreen()) }
    override val showCoins = true

    init { widgets.addAll(listOf(retry, home)); retry.pulse = true }

    override fun layoutPage() {
        retry.set(60f, Game.bottom - 150f, Game.W - 320f, 112f)
        home.set(Game.W - 240f, Game.bottom - 150f, 180f, 112f)
    }

    override fun drawPage(c: Canvas) {
        val s = rec.stats
        var y = contentTop + 10f
        val pop = if (t < 0.5f) easeOutBack(t / 0.5f) else 1f
        Theme.panel(c, 40f, y, Game.W - 40f, y + 230f, 30f)
        Theme.drawText(c, "FINAL SCORE", Game.W / 2, y + 52f, 26f, Theme.TEXT_DIM, Theme.Font.HEAD)
        Theme.drawPunch(c, "%,d".format(s.score), Game.W / 2, y + 150f, 104f * pop, 0xFFFFFFFF.toInt(), 0xFFB8E8FF.toInt(), glow = Theme.CYAN, skew = 0f)
        val bestLine = if (rec.newBestScore) "NEW PERSONAL BEST!" else "Personal best  ${"%,d".format(maxOf(rec.prevBestScore, s.score))}"
        Theme.drawText(c, bestLine, Game.W / 2, y + 200f, 26f, if (rec.newBestScore) Theme.GOLD else Theme.TEXT_DIM, Theme.Font.TITLE)
        y += 256f
        val rows = listOf(
            Triple(Icon.ROAD, "Distance  ${s.distance.toInt()} m", "+${s.distance.toInt()}"),
            Triple(Icon.GLASS, "Glass smashed  ${s.glass}", "${s.reinforced} reinforced"),
            Triple(Icon.COMBO, "Best combo  ${s.bestCombo}x", if (rec.newBestCombo) "NEW BEST" else ""),
            Triple(Icon.BOLT, "Near misses  ${s.nearMiss}", "+${s.nearMiss * 30}"),
            Triple(Icon.STAR, "Perfect moves  ${s.perfect}", "+${s.perfect * 40}"),
            Triple(Icon.CLOCK, "Survived  ${s.time.toInt()} s", ""),
            Triple(Icon.COIN, "Coins earned", "+${s.coins}"),
        )
        val rh = 64f
        Theme.panel(c, 40f, y, Game.W - 40f, y + rows.size * rh + 20f, 26f)
        for ((i, r) in rows.withIndex()) {
            val ry = y + 10f + i * rh
            val appear = ((t - 0.2f - i * 0.07f) / 0.25f).coerceIn(0f, 1f)
            Icons.draw(c, r.first, 92f, ry + rh / 2, 34f, if (r.first == Icon.COIN) Theme.GOLD else Theme.CYAN, appear)
            Theme.drawText(c, r.second, 130f, ry + rh / 2 + 10f, 28f, Theme.TEXT, Theme.Font.HEAD, Paint.Align.LEFT, alpha = appear)
            Theme.drawText(c, r.third, Game.W - 70f, ry + rh / 2 + 10f, 28f, if (r.first == Icon.COIN || r.third == "NEW BEST") Theme.GOLD else Theme.SUCCESS, Theme.Font.TITLE, Paint.Align.RIGHT, alpha = appear)
        }
        y += rows.size * rh + 44f
        val notes = rec.missionsCompleted.map { "✔ ${it.text}" } + rec.unlockedWorlds.map { "World unlocked: $it" }
        if (notes.isNotEmpty()) {
            val h = 56f + min(4, notes.size) * 40f
            if (y + h < Game.bottom - 170f) {
                Theme.panel(c, 40f, y, Game.W - 40f, y + h, 26f, border = Theme.GOLD)
                Theme.drawText(c, "UNLOCKED THIS RUN", Game.W / 2, y + 40f, 24f, Theme.GOLD, Theme.Font.TITLE)
                for ((i, n) in notes.take(4).withIndex()) Theme.drawText(c, n, Game.W / 2, y + 80f + i * 40f, 25f, Theme.TEXT, Theme.Font.BODY_BOLD)
            }
        }
    }
}

// ====================================================================== how to play
class HowToScreen : PageScreen("HOW TO PLAY") {
    private val practice = Button("PRACTICE RUN", Icon.PLAY, ButtonStyle.PRIMARY) { Game.go(RunScreen(tutorial = true)) }
    private val ok = Button("GOT IT", Icon.CHECK, ButtonStyle.SECONDARY) { Game.go(HomeScreen()) }

    init { widgets.addAll(listOf(practice, ok)) }

    override fun layoutPage() {
        practice.set(60f, Game.bottom - 150f, Game.W - 340f, 110f)
        ok.set(Game.W - 260f, Game.bottom - 150f, 200f, 110f)
    }

    override fun drawPage(c: Canvas) {
        val cards = listOf(
            Triple("Swipe Up", "to JUMP", 1),
            Triple("Swipe Down", "to SLIDE", 2),
            Triple("Swipe Left / Right", "to CHANGE LANE", 3),
            Triple("Tap on Glass", "to SHOOT & BREAK", 0),
        )
        val hero = Catalog.character(Game.profile.character)
        val avail = Game.bottom - 180f - contentTop
        val featH = 150f
        val ch = min(170f, (avail - 2 * featH - 70f) / 4f - 18f)
        for ((i, cd) in cards.withIndex()) {
            val y = contentTop + i * (ch + 18f)
            Theme.panel(c, 36f, y, Game.W - 36f, y + ch, 22f, border = if (i == 3) Theme.ORANGE else Theme.BORDER)
            // illustrated scene thumbnail
            val ts = ch - 20f
            val tw = ts * 1.5f
            thumb.set(46f, y + 10f, 46f + tw, y + 10f + ts)
            c.save()
            clip.reset(); clip.addRoundRect(thumb, 16f, 16f, android.graphics.Path.Direction.CW)
            c.clipPath(clip)
            gesture(c, cd.third, thumb.left, thumb.top, thumb.right, thumb.bottom, hero)
            c.restore()
            Theme.stroke.shader = null; Theme.stroke.strokeWidth = 2f; Theme.stroke.color = 0x66FFFFFF
            c.drawRoundRect(thumb, 16f, 16f, Theme.stroke)
            val tx = thumb.right + 24f
            Theme.drawText(c, cd.first, tx, y + ch * 0.44f, 34f, Theme.TEXT, Theme.Font.TITLE, Paint.Align.LEFT)
            val kw = cd.second.removePrefix("to ")
            val pre = "to "
            Theme.drawText(c, pre, tx, y + ch * 0.78f, 30f, Theme.TEXT_DIM, Theme.Font.HEAD, Paint.Align.LEFT)
            Theme.drawText(c, kw, tx + Theme.textWidth(pre, 30f, Theme.Font.HEAD), y + ch * 0.78f, 34f, Theme.GOLD, Theme.Font.TITLE, Paint.Align.LEFT, outline = 0x66000000, outlineW = 3f)
        }
        // feature tiles, each a small scene drawn with the game's own art
        val fy = contentTop + 4 * (ch + 18f) + 20f
        Theme.drawText(c, "WHAT YOU'LL MEET", Game.W / 2, fy + 8f, 26f, Theme.TEXT_DIM, Theme.Font.HEAD)
        val cols = intArrayOf(Theme.CYAN, Theme.ORANGE, Theme.SUCCESS, 0xFFFF4A5A.toInt(), 0xFFFF7A1A.toInt(), Theme.GOLD, 0xFFB46BFF.toInt(), 0xFFFF4AE0.toInt())
        val fw = (Game.W - 72f - 3 * 10f) / 4
        for ((i, name) in FEATURES.withIndex()) {
            val x = 36f + (i % 4) * (fw + 10f)
            val y = fy + 26f + (i / 4) * (featH + 10f)
            Theme.panel(c, x, y, x + fw, y + featH, 18f, border = Theme.withAlpha(cols[i], 0.8f))
            thumb.set(x + 7f, y + 7f, x + fw - 7f, y + featH - 36f)
            c.save()
            clip.reset(); clip.addRoundRect(thumb, 12f, 12f, android.graphics.Path.Direction.CW)
            c.clipPath(clip)
            Theme.gradientRect(c, thumb.left, thumb.top, thumb.right, thumb.bottom, 12f, 0xFF2A1660.toInt(), 0xFF0A0828.toInt())
            feature(c, i, thumb.left, thumb.top, thumb.right, thumb.bottom, hero, cols[i])
            c.restore()
            Theme.drawText(c, name, x + fw / 2, y + featH - 12f, 17f, Theme.TEXT, Theme.Font.BODY_BOLD)
        }
    }

    private val thumb = RectF()
    private val clip = android.graphics.Path()

    /** Gesture card scene: the runner on a street doing the move, with the swipe or tap drawn over it. */
    private fun gesture(c: Canvas, kind: Int, l: Float, tp: Float, rt: Float, b: Float, hero: com.glassbreaker.core.CharacterDef) {
        val w = rt - l; val h = b - tp; val cx = (l + rt) / 2
        val hz = MiniArt.street(c, l, tp, rt, b)
        val ph = (t * 0.7f) % 1f
        val k = com.glassbreaker.engine.easeInOut(ph)
        val u = h * 0.36f
        val feet = b - h * 0.05f
        val run = t * 9f
        when (kind) {
            1 -> { // jump over a car
                val cy = hz + (b - hz) * 0.62f
                MiniArt.car(c, cx, cy, w * 0.3f * MiniArt.depth(cy, hz, b) * 1.3f, 0xFF2A8AFF.toInt())
                val lift = sin(Math.PI.toFloat() * ph) * h * 0.42f
                RunnerArt.drawBack(c, cx, feet - lift, u, hero, Pose.JUMP, run, ph, 0f, 0f)
                MiniArt.swipe(c, rt - w * 0.14f, b - h * 0.18f, 0f, -1f, h * 0.55f, k)
            }
            2 -> { // slide under a barricade
                val by = hz + (b - hz) * 0.5f
                val q = MiniArt.depth(by, hz, b)
                MiniArt.barricade(c, cx - w * 0.26f * q, by - h * 0.32f * q, cx + w * 0.26f * q, h * 0.09f * q, by)
                RunnerArt.drawBack(c, cx, feet, u, hero, Pose.SLIDE, run, 0.5f, 0f, 0f)
                MiniArt.swipe(c, rt - w * 0.14f, tp + h * 0.3f, 0f, 1f, h * 0.5f, k)
            }
            3 -> { // lane change around a truck
                val ty = hz + (b - hz) * 0.42f
                MiniArt.truck(c, cx, ty, w * 0.27f * MiniArt.depth(ty, hz, b) * 1.4f)
                val m = (t * 0.45f) % 1f
                val go = if (m < 0.5f) com.glassbreaker.engine.easeInOut((m * 2.5f).coerceAtMost(1f)) else 1f - com.glassbreaker.engine.easeInOut(((m - 0.5f) * 2.5f).coerceAtMost(1f))
                val rx = MiniArt.laneX(go, cx, w, feet, hz, b)
                RunnerArt.drawBack(c, rx, feet, u, hero, Pose.RUN, run, 0f, 0f, if (m < 0.5f) -(1f - go) else go * 0.6f)
                MiniArt.swipe(c, l + w * 0.12f, tp + h * 0.2f, 1f, 0f, w * 0.34f, k)
            }
            else -> { // tap the glass and the ball smashes it
                val pl = cx - w * 0.2f; val pr = cx + w * 0.2f
                val pt = tp + h * 0.12f; val pb = tp + h * 0.62f
                val hit = 0.4f
                val crack = ((ph - hit) / 0.25f).coerceIn(0f, 1f)
                MiniArt.glass(c, pl, pt, pr, pb, crack)
                val ix = pl + (pr - pl) * 0.55f; val iy = pt + (pb - pt) * 0.45f
                if (ph < hit) {
                    val bk = ph / hit
                    val bx = cx + u * 0.4f + (ix - cx - u * 0.4f) * bk
                    val by = feet - u * 1.4f + (iy - feet + u * 1.4f) * bk
                    Textures.drawGlow(c, bx, by, u * 0.35f, Theme.ORANGE, 0.7f)
                    Theme.fill.shader = null; Theme.fill.color = 0xFFE9EEF7.toInt()
                    c.drawCircle(bx, by, u * 0.1f * (1.1f - bk * 0.5f), Theme.fill)
                }
                RunnerArt.drawBack(c, cx, feet, u, hero, Pose.RUN, run, 0f, if (ph < hit) 1f - ph / hit else 0f, 0f)
                MiniArt.tapRing(c, ix, iy, h * 0.18f, ph)
                Icons.draw(c, Icon.TAP, ix + w * 0.06f, iy + h * 0.16f, h * 0.32f, 0xFFFFFFFF.toInt())
            }
        }
    }

    /** Feature tile scene. */
    private fun feature(c: Canvas, i: Int, l: Float, tp: Float, rt: Float, b: Float, hero: com.glassbreaker.core.CharacterDef, @Suppress("UNUSED_PARAMETER") col: Int) {
        val w = rt - l; val h = b - tp; val cx = (l + rt) / 2; val cy = (tp + b) / 2
        val ph = (t * 0.6f + i * 0.13f) % 1f
        when (i) {
            0 -> MiniArt.glass(c, cx - w * 0.28f, tp + h * 0.1f, cx + w * 0.28f, b - h * 0.1f, ((ph - 0.2f) / 0.3f).coerceIn(0f, 1f))
            1 -> { // red combo ribbon with the multiplier
                Icons.draw(c, Icon.HOURGLASS, l + w * 0.2f, tp + h * 0.28f, h * 0.36f, Theme.ORANGE)
                clip2.reset()
                clip2.moveTo(l, cy + h * 0.05f); clip2.lineTo(rt, cy - h * 0.12f); clip2.lineTo(rt, cy + h * 0.22f); clip2.lineTo(l, cy + h * 0.36f); clip2.close()
                Theme.fill.shader = null; Theme.fill.color = 0xFFE8102A.toInt()
                c.drawPath(clip2, Theme.fill)
                Theme.drawPunch(c, "x6", cx + w * 0.1f, cy + h * 0.2f, h * 0.48f * (1f + 0.08f * sin(t * 6f)), 0xFFFFF4B0.toInt(), 0xFFFFA000.toInt(), glow = Theme.ORANGE)
            }
            2 -> { // runner arcing over a car
                MiniArt.car(c, cx, b - h * 0.06f, w * 0.55f, 0xFFE83A5A.toInt())
                val lift = sin(Math.PI.toFloat() * ph) * h * 0.25f
                RunnerArt.drawBack(c, cx, b - h * 0.5f - lift, h * 0.24f, hero, Pose.JUMP, t * 9f, ph, 0f, 0f)
            }
            3 -> { // sliding under the barricade
                MiniArt.barricade(c, l + w * 0.12f, tp + h * 0.22f, rt - w * 0.12f, h * 0.14f, b - h * 0.2f)
                RunnerArt.drawBack(c, cx, b - h * 0.04f, h * 0.34f, hero, Pose.SLIDE, 0f, 0.5f, 0f, 0f)
            }
            4 -> MiniArt.lavaRoad(c, l + w * 0.08f, tp + h * 0.14f, rt - w * 0.08f, b - h * 0.14f, t)
            5 -> for (q in 0 until 3) {
                val a = q - 1f
                Theme.coin(c, cx + a * w * 0.27f, cy - (1f - a * a) * h * 0.12f + sin(t * 4f + q) * h * 0.05f + h * 0.05f, h * 0.17f)
            }
            6 -> {
                MiniArt.orb(c, cx - w * 0.28f, cy + h * 0.08f, h * 0.17f, 0xFFFF3B5C.toInt(), Icon.MAGNET)
                MiniArt.orb(c, cx, cy - h * 0.1f, h * 0.19f, 0xFF29E6FF.toInt(), Icon.SHIELD)
                MiniArt.orb(c, cx + w * 0.28f, cy + h * 0.08f, h * 0.17f, 0xFFFFC531.toInt(), Icon.BOLT)
            }
            else -> { // boss glass with crown and health bar
                MiniArt.glass(c, cx - w * 0.3f, tp + h * 0.24f, cx + w * 0.3f, b - h * 0.06f, ((ph - 0.5f) / 0.4f).coerceIn(0f, 0.6f), boss = true)
                Theme.progressBar(c, cx - w * 0.3f, tp + h * 0.1f, w * 0.6f, h * 0.07f, 1f - ((ph - 0.5f) / 0.5f).coerceIn(0f, 0.6f), 0xFFFF4AE0.toInt())
                Icons.draw(c, Icon.CROWN, cx, tp + h * 0.48f, h * 0.3f, Theme.GOLD)
            }
        }
        if (i == 0) Icons.draw(c, Icon.TAP, cx + w * 0.18f, b - h * 0.22f, h * 0.3f, 0xFFFFFFFF.toInt())
    }

    private val clip2 = android.graphics.Path()

    private companion object {
        val FEATURES = listOf("Glass Break", "Slow-Mo Combo", "Jump Vehicles", "Slide Barriers", "Damaged Road", "Collect Coins", "Power-Ups", "Boss Glass")
    }
}

// ====================================================================== worlds
class WorldScreen : PageScreen("WORLD SELECT") {
    private val cards = Catalog.worlds.map { w -> Button(style = ButtonStyle.GHOST) { pick(w.id) } }
    private val rect = RectF()

    init { widgets.addAll(cards) }

    private fun pick(id: String) {
        val p = Game.profile
        val w = Catalog.world(id)
        if (!p.worldUnlocked(id)) { Game.audio.play(Sfx.INVALID); toast("Reach ${"%,d".format(w.unlockDistance)} m in one run", Theme.ALERT); return }
        p.world = id
        Game.save()
        toast("${w.name} selected", Theme.SUCCESS)
    }

    override fun layoutPage() {
        val avail = Game.bottom - 40f - contentTop
        val ch = min(230f, (avail - 4 * 14f) / 5f)
        cards.forEachIndexed { i, b -> b.set(36f, contentTop + i * (ch + 14f), Game.W - 72f, ch) }
    }

    override fun drawPage(c: Canvas) {
        val p = Game.profile
        for ((i, w) in Catalog.worlds.withIndex()) {
            val b = cards[i]
            val unlocked = p.worldUnlocked(w.id)
            val sel = p.world == w.id
            val sc = if (b.pressed) 0.97f else 1f
            c.save(); c.scale(sc, sc, b.x + b.w / 2, b.y + b.h / 2)
            Theme.panel(c, b.x, b.y, b.x + b.w, b.y + b.h, 24f, border = if (sel) Theme.GOLD else w.neonA, borderW = if (sel) 4f else 2.5f)
            // backdrop preview
            c.save()
            rect.set(b.x + 6f, b.y + 6f, b.x + b.w - 6f, b.y + b.h - 6f)
            val clip = android.graphics.Path().apply { addRoundRect(rect, 20f, 20f, android.graphics.Path.Direction.CW) }
            c.clipPath(clip)
            val bmp = Textures.backdrop(w, Game.W, 520f, 0.5f)
            val bh = rect.width() * bmp.height / bmp.width
            rect.set(b.x + 6f, b.y + b.h - 6f - bh * 0.92f, b.x + b.w - 6f, b.y + b.h - 6f + bh * 0.08f)
            Textures.bmpPaint.alpha = if (unlocked) 255 else 110
            c.drawBitmap(bmp, null, rect, Textures.bmpPaint)
            Textures.bmpPaint.alpha = 255
            Theme.fill.shader = android.graphics.LinearGradient(b.x, 0f, b.x + b.w, 0f, 0xE6050824.toInt(), 0x00050824, android.graphics.Shader.TileMode.CLAMP)
            c.drawRect(b.x, b.y, b.x + b.w, b.y + b.h, Theme.fill)
            Theme.fill.shader = null
            c.restore()
            Theme.drawText(c, w.name.uppercase(), b.x + 30f, b.y + b.h * 0.42f, 42f, if (unlocked) Theme.TEXT else Theme.TEXT_DIM, Theme.Font.TITLE, Paint.Align.LEFT, skew = -0.12f)
            Theme.drawText(c, w.desc, b.x + 30f, b.y + b.h * 0.42f + 36f, 21f, Theme.TEXT_DIM, Theme.Font.BODY, Paint.Align.LEFT)
            when {
                sel -> { Theme.roundRect(c, b.x + b.w - 190f, b.y + b.h - 62f, b.x + b.w - 22f, b.y + b.h - 18f, 22f, Theme.GOLD); Theme.drawText(c, "SELECTED", b.x + b.w - 106f, b.y + b.h - 31f, 24f, Theme.INK, Theme.Font.TITLE) }
                !unlocked -> {
                    Icons.draw(c, Icon.LOCK, b.x + b.w - 60f, b.y + 50f, 44f, Theme.TEXT_DIM)
                    Theme.drawText(c, "Reach ${"%,d".format(w.unlockDistance)} m", b.x + b.w - 30f, b.y + b.h - 30f, 24f, Theme.ORANGE, Theme.Font.HEAD, Paint.Align.RIGHT)
                }
                else -> Theme.drawText(c, "TAP TO SELECT", b.x + b.w - 30f, b.y + b.h - 30f, 22f, Theme.CYAN, Theme.Font.HEAD, Paint.Align.RIGHT)
            }
            c.restore()
        }
    }
}

// ====================================================================== characters
class CharactersScreen : PageScreen("RUNNERS") {
    private var idx = Catalog.characters.indexOfFirst { it.id == Game.profile.character }.coerceAtLeast(0)
    private val prev = Button(icon = Icon.LEFT, style = ButtonStyle.ROUND) { idx = (idx + Catalog.characters.size - 1) % Catalog.characters.size; refresh() }
    private val next = Button(icon = Icon.RIGHT, style = ButtonStyle.ROUND) { idx = (idx + 1) % Catalog.characters.size; refresh() }
    private val action = Button("SELECT", null, ButtonStyle.PRIMARY) { act() }
    private val thumbs = Catalog.characters.mapIndexed { i, _ -> Button(style = ButtonStyle.TILE) { idx = i; refresh() } }

    init { widgets.addAll(listOf(prev, next, action)); widgets.addAll(thumbs); refresh() }

    private fun act() {
        val d = Catalog.characters[idx]
        val p = Game.profile
        if (d.id in p.ownedCharacters) { p.character = d.id; Game.save(); toast("${d.name} is ready to run!", Theme.SUCCESS) }
        else if (buy(d.price) { p.ownedCharacters.add(d.id); p.character = d.id }) toast("Unlocked ${d.name}!", Theme.GOLD)
        else toast("Not enough coins", Theme.ALERT)
        refresh()
    }

    private fun refresh() {
        val d = Catalog.characters[idx]
        val p = Game.profile
        thumbs.forEachIndexed { i, b -> b.selected = i == idx; b.accent = Catalog.characters[i].accent }
        when {
            p.character == d.id -> { action.label = "SELECTED"; action.sub = null; action.enabled = false; action.style = ButtonStyle.SECONDARY }
            d.id in p.ownedCharacters -> { action.label = "SELECT"; action.sub = null; action.enabled = true; action.style = ButtonStyle.GREEN }
            else -> { action.label = "UNLOCK  ${"%,d".format(d.price)}"; action.icon = Icon.COIN; action.enabled = p.coins >= d.price; action.style = ButtonStyle.PRIMARY }
        }
        if (d.id in p.ownedCharacters) action.icon = null
    }

    override fun layoutPage() {
        val b = Game.bottom
        val tw = (Game.W - 60f - 4 * 10f) / 5
        thumbs.forEachIndexed { i, t -> t.set(30f + i * (tw + 10f), b - 180f, tw, 150f) }
        action.set(110f, b - 320f, Game.W - 220f, 110f)
        val midY = (contentTop + b - 340f) / 2
        prev.set(26f, midY - 42f, 84f, 84f)
        next.set(Game.W - 110f, midY - 42f, 84f, 84f)
    }

    override fun drawPage(c: Canvas) {
        val d = Catalog.characters[idx]
        val p = Game.profile
        val feet = Game.bottom - 440f
        val u = min(230f, (feet - contentTop - 160f) / 1.95f)
        Textures.drawGlow(c, Game.W / 2, feet - u * 0.8f, u * 1.6f, d.accent, 0.4f)
        Textures.drawGlow(c, Game.W / 2, feet, 220f, d.jacket, 0.5f)
        RunnerArt.drawFront(c, Game.W / 2, feet, u, d, t, if (p.character == d.id) Pose.CHEER else Pose.IDLE)
        Theme.drawPunch(c, d.name.uppercase(), Game.W / 2, contentTop + 50f, 64f, 0xFFFFFFFF.toInt(), Theme.lerpColor(d.jacket, 0xFFFFFFFF.toInt(), 0.3f), glow = d.jacket)
        Theme.drawText(c, d.desc, Game.W / 2, contentTop + 92f, 24f, Theme.TEXT_DIM, Theme.Font.BODY)
        if (d.id !in p.ownedCharacters) Icons.draw(c, Icon.LOCK, Game.W / 2 + u * 0.6f, feet - u * 1.7f, 48f, Theme.TEXT_DIM)
        for ((i, b) in thumbs.withIndex()) {
            val cd = Catalog.characters[i]
            val owned = cd.id in p.ownedCharacters
            c.save()
            c.clipRect(b.x, b.y, b.x + b.w, b.y + b.h)
            RunnerArt.drawFront(c, b.x + b.w / 2, b.y + b.h + 60f, 92f, cd, 0f, Pose.IDLE, alpha = if (owned) 1f else 0.45f)
            c.restore()
            if (!owned) Icons.draw(c, Icon.LOCK, b.x + b.w - 24f, b.y + 26f, 26f, Theme.TEXT_DIM)
            if (p.character == cd.id) Icons.draw(c, Icon.CHECK, b.x + b.w - 24f, b.y + 26f, 26f, Theme.SUCCESS)
        }
    }
}

// ====================================================================== balls
class BallsScreen : PageScreen("BALL WORKSHOP") {
    private var idx = Catalog.balls.indexOfFirst { it.id == Game.profile.ball }.coerceAtLeast(0)
    private val tiles = Catalog.balls.mapIndexed { i, _ -> Button(style = ButtonStyle.TILE) { idx = i; refresh() } }
    private val action = Button("SELECT", null, ButtonStyle.PRIMARY) { act() }
    private val rect = RectF()

    init { widgets.addAll(tiles); widgets.add(action); refresh() }

    private fun act() {
        val d = Catalog.balls[idx]
        val p = Game.profile
        if (d.id in p.ownedBalls) { p.ball = d.id; Game.save(); toast("${d.name} loaded!", Theme.SUCCESS) }
        else if (buy(d.price) { p.ownedBalls.add(d.id); p.ball = d.id }) toast("Unlocked ${d.name}!", Theme.GOLD)
        else toast("Not enough coins", Theme.ALERT)
        refresh()
    }

    private fun refresh() {
        val d = Catalog.balls[idx]
        val p = Game.profile
        tiles.forEachIndexed { i, b -> b.selected = i == idx; b.accent = Catalog.balls[i].trail }
        action.icon = null
        when {
            p.ball == d.id -> { action.label = "EQUIPPED"; action.enabled = false; action.style = ButtonStyle.SECONDARY }
            d.id in p.ownedBalls -> { action.label = "EQUIP"; action.enabled = true; action.style = ButtonStyle.GREEN }
            else -> { action.label = "UNLOCK  ${"%,d".format(d.price)}"; action.icon = Icon.COIN; action.enabled = p.coins >= d.price; action.style = ButtonStyle.PRIMARY }
        }
    }

    override fun layoutPage() {
        val b = Game.bottom
        val tw = (Game.W - 60f - 2 * 14f) / 3
        tiles.forEachIndexed { i, t -> t.set(30f + (i % 3) * (tw + 14f), b - 370f + (i / 3) * 172f, tw, 160f) }
        action.set(110f, b - 510f, Game.W - 220f, 110f)
    }

    override fun drawPage(c: Canvas) {
        val d = Catalog.balls[idx]
        val p = Game.profile
        val cy = (contentTop + Game.bottom - 530f) / 2 + 30f
        val rad = min(150f, (Game.bottom - 530f - contentTop) * 0.3f)
        // orbiting trail
        Theme.stroke.shader = null
        for (q in 0 until 18) {
            val a0 = t * 2.4f - q * 0.12f
            val a = 1f - q / 18f
            Theme.stroke.color = Theme.withAlpha(d.trail, 0.6f * a)
            Theme.stroke.strokeWidth = 18f * a
            val r1 = rad * 1.45f
            c.drawLine(Game.W / 2 + kotlin.math.cos(a0) * r1, cy + sin(a0) * r1 * 0.35f, Game.W / 2 + kotlin.math.cos(a0 - 0.12f) * r1, cy + sin(a0 - 0.12f) * r1 * 0.35f, Theme.stroke)
        }
        Textures.drawGlow(c, Game.W / 2, cy, rad * 2.2f, d.trail, 0.55f)
        rect.set(Game.W / 2 - rad, cy - rad, Game.W / 2 + rad, cy + rad)
        c.drawBitmap(Textures.ball(d), null, rect, Textures.bmpPaint)
        Theme.drawPunch(c, d.name.uppercase(), Game.W / 2, contentTop + 40f, 56f, 0xFFFFFFFF.toInt(), Theme.lerpColor(d.trail, 0xFFFFFFFF.toInt(), 0.3f), glow = d.trail)
        Theme.drawText(c, d.desc, Game.W / 2, cy + rad + 70f, 24f, Theme.TEXT_DIM, Theme.Font.BODY)
        for ((i, b) in tiles.withIndex()) {
            val bd = Catalog.balls[i]
            val owned = bd.id in p.ownedBalls
            val r = b.h * 0.24f
            rect.set(b.x + b.w / 2 - r, b.y + b.h * 0.38f - r, b.x + b.w / 2 + r, b.y + b.h * 0.38f + r)
            Textures.bmpPaint.alpha = if (owned) 255 else 120
            c.drawBitmap(Textures.ball(bd), null, rect, Textures.bmpPaint)
            Textures.bmpPaint.alpha = 255
            val lbl = if (p.ball == bd.id) "EQUIPPED" else if (owned) bd.name else "%,d".format(bd.price)
            Theme.drawText(c, lbl, b.x + b.w / 2, b.y + b.h - 20f, 22f, if (owned) Theme.TEXT else Theme.GOLD, Theme.Font.HEAD)
            if (!owned) Icons.draw(c, Icon.LOCK, b.x + b.w - 24f, b.y + 26f, 24f, Theme.TEXT_DIM)
        }
    }
}

// ====================================================================== upgrades
class UpgradesScreen : PageScreen("UPGRADES") {
    private val buttons = Upgrade.values().map { u -> Button("", null, ButtonStyle.PRIMARY) { up(u) } }
    private val icons = mapOf(Upgrade.BALL_POWER to Icon.BALL, Upgrade.COMBO_TIME to Icon.COMBO, Upgrade.MAGNET_RANGE to Icon.MAGNET, Upgrade.SHIELD_TIME to Icon.SHIELD)

    init { widgets.addAll(buttons); refresh() }

    private fun up(u: Upgrade) {
        val p = Game.profile
        val lvl = p.level(u)
        if (lvl >= u.maxLevel) return
        if (buy(u.cost(lvl)) { p.upgrades[u.name] = lvl + 1 }) toast("${u.label} → level ${lvl + 1}", Theme.SUCCESS)
        else toast("Not enough coins", Theme.ALERT)
        refresh()
    }

    private fun refresh() {
        val p = Game.profile
        Upgrade.values().forEachIndexed { i, u ->
            val lvl = p.level(u)
            val b = buttons[i]
            if (lvl >= u.maxLevel) { b.label = "MAX"; b.icon = null; b.enabled = false; b.style = ButtonStyle.SECONDARY }
            else { b.label = "%,d".format(u.cost(lvl)); b.icon = Icon.COIN; b.enabled = p.coins >= u.cost(lvl); b.style = ButtonStyle.PRIMARY }
            b.textSize = 30f
        }
    }

    private fun rowH() = min(250f, (Game.bottom - 40f - contentTop - 3 * 16f) / 4f)

    override fun layoutPage() {
        val h = rowH()
        buttons.forEachIndexed { i, b -> b.set(Game.W - 250f, contentTop + i * (h + 16f) + h - 92f, 200f, 72f) }
    }

    private fun effect(u: Upgrade, lvl: Int) = when (u) {
        Upgrade.BALL_POWER -> "${"%.2f".format(Effects.ballDamage(lvl))} dmg per ball"
        Upgrade.COMBO_TIME -> "${"%.1f".format(Effects.comboWindow(lvl))} s combo window"
        Upgrade.MAGNET_RANGE -> "${"%.1f".format(Effects.magnetDuration(lvl))} s magnet · ${"%.1f".format(Effects.pickupRadius(lvl))} m reach"
        Upgrade.SHIELD_TIME -> "${"%.0f".format(Effects.shieldDuration(lvl))} s shield"
    }

    override fun drawPage(c: Canvas) {
        val p = Game.profile
        val h = rowH()
        for ((i, u) in Upgrade.values().withIndex()) {
            val y = contentTop + i * (h + 16f)
            val lvl = p.level(u)
            Theme.panel(c, 30f, y, Game.W - 30f, y + h, 26f)
            Textures.drawGlow(c, 100f, y + 70f, 70f, Theme.CYAN, 0.35f)
            Icons.draw(c, icons[u]!!, 100f, y + 70f, 64f, Theme.CYAN)
            Theme.drawText(c, u.label.uppercase(), 160f, y + 58f, 36f, Theme.TEXT, Theme.Font.TITLE, Paint.Align.LEFT, skew = -0.1f)
            Theme.drawText(c, effect(u, lvl), 160f, y + 92f, 22f, Theme.SUCCESS, Theme.Font.BODY_BOLD, Paint.Align.LEFT)
            Theme.drawWrapped(c, u.desc, 160f, y + 128f, 21f, Game.W - 230f, Theme.TEXT_DIM, Theme.Font.BODY, align = Paint.Align.LEFT)
            for (q in 0 until u.maxLevel) {
                val px = 60f + q * 52f
                Theme.roundRect(c, px, y + h - 56f, px + 44f, y + h - 34f, 8f, if (q < lvl) Theme.CYAN else 0xFF1E2A5A.toInt())
            }
            Theme.drawText(c, "LV $lvl/${u.maxLevel}", 60f + u.maxLevel * 52f + 10f, y + h - 37f, 22f, Theme.TEXT_DIM, Theme.Font.HEAD, Paint.Align.LEFT)
        }
    }
}

// ====================================================================== missions
class MissionsScreen : PageScreen("MISSIONS") {
    private var tab = 0
    private val tabs = listOf("DAILY", "MILESTONES", "ACHIEVE").mapIndexed { i, s -> Button(s, null, ButtonStyle.SECONDARY) { tab = i; refresh() } }
    private val claims = List(8) { i -> Button("CLAIM", null, ButtonStyle.GREEN) { claim(i) } }
    private var list: List<MissionDef> = emptyList()

    init { widgets.addAll(tabs); widgets.addAll(claims); Game.profile.ensureDaily(today()); refresh() }

    private fun value(m: MissionDef): Int {
        val p = Game.profile
        return when (tab) { 0 -> p.dailyValue(m); 1 -> p.milestoneValue(m); else -> p.achievementValue(m) }
    }

    private fun claimed(m: MissionDef) = if (tab == 0) m.id in Game.profile.dailyClaimed else m.id in Game.profile.claimed

    private fun claim(i: Int) {
        val m = list.getOrNull(i) ?: return
        if (claimed(m) || value(m) < m.target) return
        val p = Game.profile
        if (tab == 0) p.dailyClaimed.add(m.id) else p.claimed.add(m.id)
        p.coins += m.reward
        Game.save()
        Game.audio.play(Sfx.PURCHASE)
        toast("+${m.reward} coins", Theme.GOLD)
        refresh()
    }

    private fun refresh() {
        list = when (tab) { 0 -> Missions.daily(today()); 1 -> Missions.milestones; else -> Missions.achievements }
        tabs.forEachIndexed { i, b -> b.selected = i == tab; b.textSize = 26f }
        layoutPage()
    }

    private fun rowH() = min(120f, (Game.bottom - 40f - contentTop - 100f - 7 * 10f) / 8f)

    override fun layoutPage() {
        val tw = (Game.W - 60f - 20f) / 3
        tabs.forEachIndexed { i, b -> b.set(30f + i * (tw + 10f), contentTop, tw, 72f) }
        val h = if (tab == 0) 150f else rowH()
        claims.forEachIndexed { i, b ->
            val m = list.getOrNull(i)
            b.visible = m != null && !claimed(m) && value(m) >= m.target
            b.set(Game.W - 200f, contentTop + 100f + i * (h + 10f) + (h - 60f) / 2, 160f, 60f)
            b.textSize = 26f
        }
    }

    override fun drawPage(c: Canvas) {
        val h = if (tab == 0) 150f else rowH()
        if (tab == 0) Theme.drawText(c, "Optional daily goals · refresh at midnight", Game.W / 2, contentTop + 100f + 3 * (h + 10f) + 40f, 22f, Theme.TEXT_DIM, Theme.Font.BODY)
        for ((i, m) in list.withIndex()) {
            val y = contentTop + 100f + i * (h + 10f)
            val v = value(m).coerceAtMost(m.target)
            val done = v >= m.target
            val cl = claimed(m)
            Theme.panel(c, 30f, y, Game.W - 30f, y + h, 20f, border = if (cl) 0xFF2A5A4A.toInt() else if (done) Theme.SUCCESS else Theme.BORDER, borderW = 2f)
            val ic = if (tab == 2) Icon.TROPHY else if (tab == 1) Icon.ROAD else Icon.CALENDAR
            Icons.draw(c, if (cl) Icon.CHECK else ic, 76f, y + h / 2, h * 0.38f, if (cl) Theme.SUCCESS else if (done) Theme.GOLD else Theme.CYAN)
            Theme.drawText(c, m.text, 116f, y + h * 0.4f, min(28f, h * 0.27f), if (cl) Theme.TEXT_DIM else Theme.TEXT, Theme.Font.HEAD, Paint.Align.LEFT)
            Theme.progressBar(c, 116f, y + h * 0.55f, Game.W - 380f, min(16f, h * 0.14f), v / m.target.toFloat(), if (done) Theme.SUCCESS else Theme.CYAN)
            Theme.drawText(c, "$v/${m.target}", 116f, y + h * 0.9f, min(20f, h * 0.2f), Theme.TEXT_DIM, Theme.Font.BODY_BOLD, Paint.Align.LEFT)
            if (!claims[i].visible) {
                Theme.coin(c, Game.W - 160f, y + h / 2, min(16f, h * 0.15f))
                Theme.drawText(c, if (cl) "DONE" else "+${m.reward}", Game.W - 60f, y + h / 2 + 9f, min(26f, h * 0.24f), if (cl) Theme.TEXT_DIM else Theme.GOLD, Theme.Font.TITLE, Paint.Align.RIGHT)
            }
        }
    }
}

// ====================================================================== shop
class ShopScreen : PageScreen("SHOP") {
    private class Item(val key: String, val name: String, val desc: String, val price: Int, val icon: Icon, val color: Int)
    private val items = listOf(
        Item("shield", "Starting Shield", "Begin your next run protected from one crash.", 300, Icon.SHIELD, 0xFF29E6FF.toInt()),
        Item("magnet", "Starting Magnet", "Pull in every coin for the first seconds.", 250, Icon.MAGNET, 0xFFFF3B5C.toInt()),
        Item("multi", "Starting Multi-Ball", "Each throw launches three balls at the start.", 350, Icon.MULTI, 0xFFFFC531.toInt()),
    )
    private val gift = Button("CLAIM", Icon.GIFT, ButtonStyle.GREEN) { claimGift() }
    private val buys = items.map { it -> Button("%,d".format(it.price), Icon.COIN, ButtonStyle.PRIMARY) { purchase(it) } }

    init { widgets.add(gift); widgets.addAll(buys); refresh() }

    private fun claimGift() {
        val p = Game.profile
        if (p.giftDay == today()) return
        p.giftDay = today()
        p.coins += 100
        Game.save()
        Game.audio.play(Sfx.PURCHASE)
        toast("+100 free coins!", Theme.GOLD)
        refresh()
    }

    private fun purchase(it: Item) {
        val p = Game.profile
        if (buy(it.price) { p.boosts[it.key] = (p.boosts[it.key] ?: 0) + 1 }) toast("${it.name} armed for your next run", Theme.SUCCESS)
        else toast("Not enough coins", Theme.ALERT)
        refresh()
    }

    private fun refresh() {
        val p = Game.profile
        val got = p.giftDay == today()
        gift.enabled = !got
        gift.label = if (got) "CLAIMED" else "CLAIM"
        items.forEachIndexed { i, it -> buys[i].enabled = p.coins >= it.price; buys[i].textSize = 28f }
    }

    private fun rowH() = min(190f, (Game.bottom - 140f - contentTop - 220f - 2 * 14f) / 3f)

    override fun layoutPage() {
        gift.set(Game.W - 250f, contentTop + 110f, 200f, 76f)
        val h = rowH()
        buys.forEachIndexed { i, b -> b.set(Game.W - 250f, contentTop + 240f + i * (h + 14f) + (h - 76f) / 2, 200f, 76f) }
    }

    override fun drawPage(c: Canvas) {
        val p = Game.profile
        Theme.panel(c, 30f, contentTop, Game.W - 30f, contentTop + 216f, 26f, border = Theme.GOLD)
        Textures.drawGlow(c, 110f, contentTop + 108f, 90f, Theme.GOLD, 0.5f)
        Icons.draw(c, Icon.GIFT, 110f, contentTop + 108f, 84f, Theme.GOLD)
        Theme.drawText(c, "FREE DAILY GIFT", 180f, contentTop + 82f, 36f, Theme.TEXT, Theme.Font.TITLE, Paint.Align.LEFT)
        Theme.drawText(c, "100 coins every day", 180f, contentTop + 120f, 24f, Theme.TEXT_DIM, Theme.Font.BODY, Paint.Align.LEFT)
        val h = rowH()
        for ((i, it) in items.withIndex()) {
            val y = contentTop + 240f + i * (h + 14f)
            Theme.panel(c, 30f, y, Game.W - 30f, y + h, 24f, border = it.color)
            Textures.drawGlow(c, 100f, y + h / 2, 70f, it.color, 0.4f)
            Icons.draw(c, it.icon, 100f, y + h / 2, 62f, it.color)
            Theme.drawText(c, it.name.uppercase(), 160f, y + h * 0.36f, 30f, Theme.TEXT, Theme.Font.TITLE, Paint.Align.LEFT)
            Theme.drawWrapped(c, it.desc, 160f, y + h * 0.56f, 20f, Game.W - 450f, Theme.TEXT_DIM, Theme.Font.BODY, align = Paint.Align.LEFT)
            val owned = p.boosts[it.key] ?: 0
            if (owned > 0) Theme.drawText(c, "Armed ×$owned", 160f, y + h - 18f, 21f, Theme.SUCCESS, Theme.Font.BODY_BOLD, Paint.Align.LEFT)
        }
        Theme.drawText(c, "Everything is bought with coins earned in-game. No real money.", Game.W / 2, Game.bottom - 40f, 21f, Theme.TEXT_DIM, Theme.Font.BODY)
    }
}

// ====================================================================== settings
class SettingsScreen : PageScreen("SETTINGS") {
    private val p: Profile get() = Game.profile
    private val toggles = listOf(
        Toggle("Music", Icon.MUSIC, p.music) { p.music = it; apply() },
        Toggle("Sound effects", Icon.SOUND, p.sfx) { p.sfx = it; apply() },
        Toggle("Haptics", Icon.VIBRATE, p.haptics) { p.haptics = it; apply() },
        Toggle("Reduced effects", Icon.EYE, p.reducedFx) { p.reducedFx = it; apply() }.apply { sub = "Fewer shards, particles and speed lines" },
        Toggle("Reduced camera motion", Icon.CAMERA, p.reducedCamera) { p.reducedCamera = it; apply() }.apply { sub = "Less shake, tilt and zoom" },
        Toggle("QA debug overlay", Icon.BUG, p.debug) { p.debug = it; apply() }.apply { sub = "Speed, tier, pattern, lanes, FPS" },
    )
    private val tutorialB = Button("REPLAY TUTORIAL", Icon.BOOK, ButtonStyle.SECONDARY) { Game.go(RunScreen(tutorial = true)) }
    private val aboutB = Button("ABOUT & PRIVACY", Icon.INFO, ButtonStyle.SECONDARY) {
        overlays.add(InfoOverlay("ABOUT", listOf(
            "Glass Breaker — a neon endless runner. Smash glass, dodge traffic and chase combos.",
            "Privacy: the game works fully offline. No account, no ads, no tracking and no data leaves your device. Progress is stored only on this phone.",
            "No real-money purchases: everything is earned by playing.",
            "Version 1.0",
        )))
    }
    private val resetB = Button("RESET PROGRESS", Icon.TRASH, ButtonStyle.GHOST) {
        overlays.add(ConfirmOverlay("RESET?", "This erases coins, unlocks, upgrades and records on this device.", "RESET") {
            Game.saves.wipe()
            Game.profile = Profile()
            Game.save()
            Game.applySettings()
            Game.go(HomeScreen())
        })
    }

    init { widgets.addAll(toggles); widgets.addAll(listOf(tutorialB, aboutB, resetB)) }

    private fun apply() {
        Game.applySettings()
        Game.save()
    }

    override fun layoutPage() {
        val h = min(100f, (Game.bottom - contentTop - 330f) / 6f - 10f)
        toggles.forEachIndexed { i, tg -> tg.set(30f, contentTop + i * (h + 10f), Game.W - 60f, h) }
        val y = contentTop + 6 * (h + 10f) + 10f
        tutorialB.set(30f, y, (Game.W - 70f) / 2, 90f)
        aboutB.set(40f + (Game.W - 70f) / 2, y, (Game.W - 70f) / 2, 90f)
        tutorialB.textSize = 25f; aboutB.textSize = 25f
        resetB.set(Game.W / 2 - 170f, y + 120f, 340f, 70f)
        resetB.textSize = 26f
        resetB.iconColor = Theme.ALERT
    }

    override fun drawPage(c: Canvas) {}
}
