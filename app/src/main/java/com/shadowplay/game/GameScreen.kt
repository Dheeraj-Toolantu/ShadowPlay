package com.shadowplay.game

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Path
import android.graphics.RectF
import com.shadowplay.art.Art
import com.shadowplay.art.Explorer
import com.shadowplay.art.Pose
import com.shadowplay.audio.Sfx
import com.shadowplay.audio.Track
import com.shadowplay.core.Cell
import com.shadowplay.core.PlanStep
import com.shadowplay.core.PuzzleAction
import com.shadowplay.core.ShadowField
import com.shadowplay.core.Solver
import com.shadowplay.core.StarRule
import com.shadowplay.core.Tile
import com.shadowplay.data.Catalog
import com.shadowplay.engine.Game
import com.shadowplay.engine.Particles
import com.shadowplay.engine.Screen
import com.shadowplay.engine.easeInOut
import com.shadowplay.engine.easeOutBack
import com.shadowplay.engine.lerp
import com.shadowplay.ui.Button
import com.shadowplay.ui.ButtonStyle
import com.shadowplay.ui.Icon
import com.shadowplay.ui.Icons
import com.shadowplay.ui.Theme
import com.shadowplay.ui.TouchEvent
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

class GameScreen(val levelIndex: Int, val daily: Boolean = false) : Screen() {
    val level = Game.levels[levelIndex]
    var s = Session(level)
    private val board = Board(level)
    private val fx = Particles(500)
    private val charDef = Catalog.character(Game.profile.character)
    private val orbDef = Catalog.orb(Game.profile.orb)

    // live light (grid units) and preview while dragging
    private var lightX = s.cfg.lightX
    private var lightY = s.cfg.lightY
    private var settleFrom = Pair(0f, 0f)
    private var settleTo = Pair(0f, 0f)
    private var settleT = 1f
    private var preview: ShadowField? = null
    private val bridge = FloatArray(level.width * level.height)

    // explorer
    private var px = level.spawn.x.toFloat()
    private var py = level.spawn.y.toFloat()
    private var path: List<Cell> = emptyList()
    private var pathIdx = 0
    private var segT = 0f
    private var walkPhase = 0f
    private var facingRight = true
    private var fallT = -1f
    private var winT = -1f
    private var target: Cell? = null
    private var targetT = 0f
    private var invalidAt: Cell? = null
    private var invalidT = 0f

    // casters (animated)
    private val casterX = FloatArray(level.casters.size) { level.casters[it].x + 0.5f }
    private val casterY = FloatArray(level.casters.size) { level.casters[it].y + 0.5f }
    private val casterRot = FloatArray(level.casters.size)

    // interaction
    private enum class Drag { NONE, LIGHT, PRESS, CASTER, TAP }
    private var drag = Drag.NONE
    private var dragCaster = -1
    private var dragSocket = -1
    private var downX = 0f
    private var downY = 0f
    private var grabDX = 0f
    private var grabDY = 0f

    // UI state
    private var introT = 0f
    private var tipT = 7f
    private var toast: String? = null
    private var toastT = 0f
    private var hint: PlanStep? = null
    private var hintGoal = false
    private var hintBusy = false
    private var hintFree = false
    private var tutorial = false
    private var paused = false
    private var tmpRect = RectF()
    private val pth = Path()
    private val dash = DashPathEffect(floatArrayOf(10f, 10f), 0f)

    private val pauseBtn = Button(icon = Icon.PAUSE, style = ButtonStyle.ROUND) { openPause() }
    private val hintBtn = Button(icon = Icon.HINT, style = ButtonStyle.ROUND, label = "Hint") { requestHint() }
    private val undoBtn = Button(icon = Icon.UNDO, style = ButtonStyle.ROUND, label = "Undo") { doUndo() }
    private val resetBtn = Button(icon = Icon.RESET, style = ButtonStyle.ROUND, label = "Reset") { askReset() }

    init {
        widgets.addAll(listOf(pauseBtn, hintBtn, undoBtn, resetBtn))
        refreshBridges(instant = true)
        val prog = Game.profile.levels[level.id]
        val firstTime = prog?.completed != true
        // Mechanic introductions get a free, animated hint (on-screen tutorial).
        tutorial = firstTime && level.number in setOf(1, 7, 16)
        if (tutorial) { hintFree = true; requestHint() }
    }

    override fun enter() {
        Game.audio.music(Track.GAME)
        Game.profile.lastLevel = levelIndex
        Game.save()
    }

    override fun layout() {
        val l = Game.left
        val r = Game.right
        pauseBtn.set(l + 22f, 20f, 64f, 64f)
        hintBtn.set(l + 30f, 250f, 76f, 76f)
        undoBtn.set(l + 30f, 380f, 76f, 76f)
        resetBtn.set(l + 30f, 510f, 76f, 76f)
        board.fit(l + 150f, 120f, r - 70f, 700f)
    }

    private fun refreshBridges(instant: Boolean) {
        val f = preview ?: s.field
        if (instant) for (i in bridge.indices) bridge[i] = if (f.shadowCells[i]) 1f else 0f
    }

    // ================================================================ update
    override fun update(dt: Float) {
        super.update(dt)
        fx.update(dt)
        introT += dt
        if (tipT > 0f) tipT -= dt
        if (toastT > 0f) toastT -= dt
        if (targetT > 0f) targetT -= dt
        if (invalidT > 0f) invalidT -= dt
        val active = overlays.isEmpty() && !paused
        if (active && winT < 0f && introT > 0.4f) s.time += dt

        // light settle tween
        if (settleT < 1f) {
            settleT = (settleT + dt * 6f).coerceAtMost(1f)
            val k = easeOutBack(settleT)
            lightX = lerp(settleFrom.first, settleTo.first, k)
            lightY = lerp(settleFrom.second, settleTo.second, k)
        }
        // bridge fade
        val f = preview ?: s.field
        for (i in bridge.indices) {
            val target = if (f.shadowCells[i]) 1f else 0f
            bridge[i] += (target - bridge[i]) * (dt * 9f).coerceAtMost(1f)
        }
        // casters glide to their sockets
        for (i in level.casters.indices) {
            val def = level.casters[i]
            val sock = if (drag == Drag.CASTER && dragCaster == i && dragSocket >= 0) def.sockets[dragSocket] else def.sockets[s.cfg.socket[i]]
            casterX[i] += (sock.x + 0.5f - casterX[i]) * (dt * 14f).coerceAtMost(1f)
            casterY[i] += (sock.y + 0.5f - casterY[i]) * (dt * 14f).coerceAtMost(1f)
            casterRot[i] += (s.cfg.rot[i] - casterRot[i]) * (dt * 12f).coerceAtMost(1f)
        }
        updateWalk(dt)
        updateFall(dt)
        updateWin(dt)
        // ambient motes around the orb
        if ((t * 10).toInt() != ((t - dt) * 10).toInt()) {
            val ox = board.sx(lightX, lightY)
            val oy = board.sy(lightX, lightY, level.lightHeight)
            fx.emit(ox + (Math.random().toFloat() - 0.5f) * 40f, oy + (Math.random().toFloat() - 0.5f) * 30f, 0f, -20f - Math.random().toFloat() * 20f, 1.4f, 3f, orbDef.glow, Particles.Kind.DOT)
        }
    }

    private fun updateWalk(dt: Float) {
        if (path.isEmpty() || fallT >= 0f) return
        val speed = 3.4f
        segT += dt * speed
        walkPhase += dt * speed * 2f
        while (segT >= 1f && path.isNotEmpty()) {
            segT -= 1f
            pathIdx++
            val c = path[pathIdx]
            px = c.x.toFloat(); py = c.y.toFloat()
            Game.audio.play(Sfx.STEP, 0.5f, 0.9f + (pathIdx % 3) * 0.08f)
            val star = s.arrive(c)
            if (star >= 0) collectStar(c)
            if (s.atGoal()) { startWin(); path = emptyList(); return }
            if (pathIdx >= path.size - 1) { path = emptyList(); segT = 0f; return }
        }
        if (path.isNotEmpty()) {
            val a = path[pathIdx]
            val b = path[pathIdx + 1]
            px = lerp(a.x.toFloat(), b.x.toFloat(), segT)
            py = lerp(a.y.toFloat(), b.y.toFloat(), segT)
            val dxs = (b.x - b.y) - (a.x - a.y)
            if (dxs != 0) facingRight = dxs > 0
        }
    }

    private fun collectStar(c: Cell) {
        val x = board.sx(c.x + 0.5f, c.y + 0.5f)
        val y = board.sy(c.x + 0.5f, c.y + 0.5f, 0.6f)
        fx.burst(x, y, 22, 260f, 0xFFFFE07A.toInt(), Particles.Kind.SPARK, 0.9f, 7f)
        fx.ring(x, y, 0xFFFFE07A.toInt(), board.tw * 0.8f)
        Game.audio.play(Sfx.STAR)
        Game.audio.haptic(25)
        showToast("Star collected!  ${s.collected.size}/${level.stars.size}")
    }

    private fun updateFall(dt: Float) {
        if (fallT < 0f) return
        fallT += dt
        if (fallT >= 1.1f) {
            fallT = -1f
            s.respawn()
            px = s.player.x.toFloat(); py = s.player.y.toFloat()
            val x = board.sx(px + 0.5f, py + 0.5f)
            val y = board.sy(px + 0.5f, py + 0.5f, 0.3f)
            fx.burst(x, y, 18, 180f, 0xFFB07CFF.toInt(), Particles.Kind.SPARK, 0.7f, 6f, 0f)
            showToast("The shadow faded! Back to safe ground.")
        }
    }

    private fun updateWin(dt: Float) {
        if (winT < 0f) return
        val before = winT
        winT += dt
        if (before < 0.9f && winT >= 0.9f) {
            val gx = board.sx(level.goal.x + 0.5f, level.goal.y + 0.5f)
            val gy = board.sy(level.goal.x + 0.5f, level.goal.y + 0.5f, 0.9f)
            fx.burst(gx, gy, 60, 420f, 0xFFFFD64D.toInt(), Particles.Kind.SPARK, 1.2f, 8f, 60f)
            fx.burst(gx, gy, 30, 300f, 0xFFB07CFF.toInt(), Particles.Kind.DOT, 1.2f, 5f, 0f)
            fx.ring(gx, gy, 0xFFFFE07A.toInt(), board.tw * 2f, 0.8f)
        }
        if (before < 1.8f && winT >= 1.8f) finishLevel()
    }

    private fun startWin() {
        s.finished = true
        winT = 0f
        hint = null
        Game.audio.play(Sfx.PORTAL)
        Game.audio.hapticPattern(30, 60, 30, 60, 80)
    }

    // ================================================================ actions
    private fun applyCfg(next: com.shadowplay.core.PuzzleConfig, sfx: Sfx) {
        val ch = s.apply(next) ?: return
        Game.audio.play(sfx)
        hint = null
        hintGoal = false
        onChange(ch)
    }

    private fun onChange(ch: Session.Change) {
        preview = null
        if (ch.newBridgeCells.isNotEmpty()) {
            for (c in ch.newBridgeCells) {
                val x = board.sx(c.x + 0.5f, c.y + 0.5f)
                val y = board.sy(c.x + 0.5f, c.y + 0.5f)
                fx.burst(x, y, 6, 120f, 0xFFC6A8FF.toInt(), Particles.Kind.SPARK, 0.8f, 5f, -40f)
            }
            // does a bridge now connect the explorer somewhere new?
            Game.audio.play(Sfx.BRIDGE)
            Game.audio.haptic(30)
            Game.profile.bridgesFormed++
        }
        if (ch.lostSupport) startFall()
        if (tutorial && s.field.component(level.goal) == s.field.component(s.player)) {
            hintGoal = true
        }
    }

    private fun startFall() {
        path = emptyList()
        fallT = 0f
        Game.audio.play(Sfx.FALL)
        Game.audio.haptic(60, true)
    }

    private fun walkTo(c: Cell) {
        val from = if (path.isNotEmpty() && pathIdx + 1 < path.size) path[pathIdx + 1] else s.player
        val route = s.field.path(from, c)
        if (route == null || c in s.field.casterCells) {
            invalidAt = c; invalidT = 0.7f
            Game.audio.play(Sfx.INVALID)
            Game.audio.haptic(40)
            showToast(if (level.tile(c.x, c.y) == Tile.ZONE && !s.field.walkable(c)) "That shadow can't hold you. Shape a bridge first!" else "Can't reach that spot yet.")
            return
        }
        if (route.size <= 1 && path.isEmpty()) return
        val wasWalking = path.isNotEmpty()
        // When re-routing mid-step, keep the current segment and continue from the next tile.
        path = if (wasWalking) listOf(path[pathIdx]) + route else route
        pathIdx = 0
        if (!wasWalking) segT = 0f
        s.moves++
        target = c; targetT = 1.2f
        if (hintGoal && c == level.goal) { hintGoal = false; tutorial = false }
    }

    private fun doUndo() {
        if (busy()) return
        val ch = s.undo()
        if (ch == null) { showToast("Nothing to undo"); return }
        Game.audio.play(Sfx.WHOOSH)
        px = s.player.x.toFloat(); py = s.player.y.toFloat()
        settleFrom = Pair(lightX, lightY); settleTo = Pair(s.cfg.lightX, s.cfg.lightY); settleT = 0f
        preview = null
        hint = null
        if (ch.newBridgeCells.isNotEmpty()) Game.audio.play(Sfx.BRIDGE, 0.6f)
    }

    private fun askReset() {
        if (busy()) return
        if (s.moves == 0) { restart(); return }
        overlays.add(ConfirmOverlay("Restart level?", "Your current moves and time will be reset.", "Restart") { restart() })
    }

    fun restart() {
        Game.go(GameScreen(levelIndex, daily))
    }

    private fun busy() = fallT >= 0f || winT >= 0f

    fun openPause() {
        if (winT >= 0f) return
        overlays.add(PauseOverlay(this))
    }

    private fun requestHint() {
        if (busy() || hintBusy) return
        val free = hintFree
        if (!free && Game.profile.hints <= 0) {
            overlays.add(ConfirmOverlay("Out of hints", "Get 3 more hints for 300 coins?", "Buy") {
                if (Game.profile.coins >= 300) {
                    Game.profile.coins -= 300; Game.profile.hints += 3; Game.save()
                    Game.audio.play(Sfx.COIN)
                    showToast("+3 hints")
                } else showToast("Not enough coins. Complete levels to earn more!")
            })
            return
        }
        hintBusy = true
        val cfg = s.cfg
        val from = s.player
        Thread {
            val plan = try { Solver(level).solve(cfg, from) } catch (e: Throwable) { null }
            Game.view.post {
                hintBusy = false
                if (plan == null) { showToast("Try resetting the level."); return@post }
                if (!free) { Game.profile.hints--; Game.save() }
                hintFree = false
                Game.audio.play(Sfx.LIGHT_GRAB, 0.7f)
                if (plan.steps.isEmpty()) { hintGoal = true; hint = null; showToast("The path is open. Walk to the portal!") }
                else {
                    hint = plan.steps.first()
                    hintGoal = false
                    showToast(
                        when (val a = hint!!.action) {
                            is PuzzleAction.MoveLight -> if (hint!!.standAt != s.player) "Walk to the marked tile, then move the light." else "Drag the light to the glowing spot."
                            is PuzzleAction.MoveCaster -> "Drag the glowing block to the marked socket."
                            is PuzzleAction.RotateCaster -> "Tap the wall to turn it."
                        }
                    )
                }
            }
        }.start()
    }

    fun showToast(msg: String) { toast = msg; toastT = 2.8f }

    private fun finishLevel() {
        val stars = s.evaluate()
        val count = stars.count { it }
        val prof = Game.profile
        val prog = prof.progress(level.id)
        val first = !prog.completed
        val newStars = (count - prog.bestStars).coerceAtLeast(0)
        var coins = if (first) 50 + 25 * count else 10 + 30 * newStars
        var gems = if (count == 3 && prog.bestStars < 3) 5 else 0
        prog.completed = true
        prog.bestStars = maxOf(prog.bestStars, count)
        prog.bestTime = if (prog.bestTime <= 0f) s.time else minOf(prog.bestTime, s.time)
        prog.bestMoves = if (prog.bestMoves <= 0) s.moves else minOf(prog.bestMoves, s.moves)
        prog.collected.addAll(s.collected)
        if (s.time < 30f && first) prof.fastClears++
        var dailyBonus = false
        if (daily) {
            val today = System.currentTimeMillis() / 86_400_000L
            if (prof.dailyClaimedDay != today) { prof.dailyClaimedDay = today; coins += 200; gems += 20; dailyBonus = true }
        }
        prof.coins += coins
        prof.gems += gems
        if (levelIndex + 1 < Game.levels.size) prof.lastLevel = levelIndex + 1
        if (level.number == 1) prof.tutorialSeen = true
        Game.save() // persist before showing results
        Game.audio.play(Sfx.VICTORY)
        overlays.add(CompleteOverlay(this, stars, coins, gems, dailyBonus))
    }

    fun hasNext() = levelIndex + 1 < Game.levels.size

    // ================================================================ input
    override fun onTouch(e: TouchEvent) {
        if (introT < 2.6f && e.down && introT > 0.3f) { introT = 2.6f }
        if (busy()) return
        when {
            e.down -> {
                downX = e.x; downY = e.y
                val ox = board.sx(lightX, lightY)
                val oy = board.sy(lightX, lightY, level.lightHeight)
                val gx = board.sx(lightX, lightY)
                val gy = board.sy(lightX, lightY)
                val grabR = maxOf(56f, board.tw * 0.7f)
                if (path.isEmpty() && (hypot(e.x - ox, e.y - oy) < grabR || hypot(e.x - gx, e.y - gy) < grabR * 0.7f)) {
                    drag = Drag.LIGHT
                    grabDX = ox - e.x
                    grabDY = oy - e.y
                    settleT = 1f
                    Game.audio.play(Sfx.LIGHT_GRAB)
                    Game.audio.haptic(10)
                    return
                }
                val ci = hitCaster(e.x, e.y)
                if (ci >= 0 && path.isEmpty()) { drag = Drag.PRESS; dragCaster = ci; dragSocket = -1; return }
                drag = Drag.TAP
            }
            e.move -> when (drag) {
                Drag.LIGHT -> {
                    val g = board.ground(e.x + grabDX, e.y + grabDY, level.lightHeight)
                    val (cx, cy) = level.clampLight(g.x, g.y)
                    if (abs(cx - lightX) + abs(cy - lightY) > 0.01f) {
                        lightX = cx; lightY = cy
                        preview = ShadowField(level, lightX, lightY, s.cfg.socket, s.cfg.rot)
                    }
                }
                Drag.PRESS -> if (level.casters[dragCaster].movable && hypot(e.x - downX, e.y - downY) > 14f) {
                    drag = Drag.CASTER
                    Game.audio.play(Sfx.BLOCK, 0.5f, 1.3f)
                }
                Drag.CASTER -> {
                    val g = board.ground(e.x, e.y + board.zh * 0.6f, 0f)
                    dragSocket = nearestSocket(dragCaster, g.x, g.y)
                }
                else -> {}
            }
            e.up -> {
                when (drag) {
                    Drag.LIGHT -> releaseLight()
                    Drag.PRESS -> {
                        val def = level.casters[dragCaster]
                        if (def.rotates) {
                            val next = Solver.apply(s.cfg, PuzzleAction.RotateCaster(dragCaster))
                            applyCfg(next, Sfx.ROTATE)
                            Game.audio.haptic(15)
                        } else if (def.movable) showToast("Drag the glowing block to another rune socket.")
                    }
                    Drag.CASTER -> {
                        val sock = dragSocket
                        if (sock >= 0 && sock != s.cfg.socket[dragCaster]) {
                            val next = Solver.apply(s.cfg, PuzzleAction.MoveCaster(dragCaster, sock))
                            applyCfg(next, Sfx.BLOCK)
                            Game.audio.haptic(20)
                        }
                        dragSocket = -1
                    }
                    Drag.TAP -> if (hypot(e.x - downX, e.y - downY) < 24f) tapBoard(e.x, e.y)
                    Drag.NONE -> {}
                }
                drag = Drag.NONE
            }
            e.cancel -> { if (drag == Drag.LIGHT) releaseLight(); drag = Drag.NONE; dragSocket = -1 }
        }
    }

    private fun releaseLight() {
        val (qx, qy) = level.snapLightQ(lightX, lightY)
        settleFrom = Pair(lightX, lightY)
        settleTo = Pair(qx / 4f, qy / 4f)
        settleT = 0f
        val next = s.cfg.copy(lqx = qx, lqy = qy)
        if (next != s.cfg) applyCfg(next, Sfx.LIGHT_DROP) else { preview = null; Game.audio.play(Sfx.LIGHT_DROP, 0.5f) }
        Game.audio.haptic(12)
    }

    private fun tapBoard(x: Float, y: Float) {
        // Tapping the portal (drawn above its tile) also counts as tapping the goal tile.
        val gpx = board.sx(level.goal.x + 0.5f, level.goal.y + 0.5f)
        val gpy = board.sy(level.goal.x + 0.5f, level.goal.y + 0.5f, 0.8f)
        if (hypot(x - gpx, y - gpy) < board.tw * 0.5f) { walkTo(level.goal); return }
        val g = board.ground(x, y)
        val c = Cell(kotlin.math.floor(g.x).toInt(), kotlin.math.floor(g.y).toInt())
        if (!level.inside(c.x, c.y) || level.tile(c.x, c.y) == Tile.VOID) {
            invalidAt = null
            return
        }
        walkTo(c)
    }

    private fun hitCaster(x: Float, y: Float): Int {
        var best = -1
        var bestDepth = -1f
        for (i in level.casters.indices) {
            val def = level.casters[i]
            if (!def.movable && !def.rotates) continue
            val cx = casterX[i]; val cy = casterY[i]
            val sxp = board.sx(cx, cy)
            val top = board.sy(cx, cy, def.height + if (def.rotates) 0.8f else 0f)
            val bot = board.sy(cx, cy) + board.th * 0.4f
            if (x > sxp - board.tw * 0.45f && x < sxp + board.tw * 0.45f && y > top - 10f && y < bot) {
                val depth = cx + cy
                if (depth > bestDepth) { bestDepth = depth; best = i }
            }
        }
        return best
    }

    private fun nearestSocket(ci: Int, gx: Float, gy: Float): Int {
        val def = level.casters[ci]
        val occupied = level.casters.indices.filter { it != ci }.map { level.casters[it].sockets[s.cfg.socket[it]] }.toSet()
        var best = s.cfg.socket[ci]
        var bestD = 1.3f
        def.sockets.forEachIndexed { i, c ->
            if (c in occupied || c == s.player) return@forEachIndexed
            val d = hypot(c.x + 0.5f - gx, c.y + 0.5f - gy)
            if (d < bestD) { bestD = d; best = i }
        }
        return best
    }

    override fun back() = openPause()
    override fun onPause() { if (overlays.isEmpty() && winT < 0f) openPause() }

    // ================================================================ draw
    override fun draw(c: Canvas) {
        Art.background(c, Art.Bg.GAME, t)
        val field = preview ?: s.field
        board.drawTerrain(c, t, lightX, lightY)
        board.drawShadows(c, field, bridge, t, preview != null)
        val dragging = drag == Drag.LIGHT
        board.drawBounds(c, if (dragging) 1f else 0.45f)
        // sockets for movable blocks
        level.casters.forEachIndexed { i, def ->
            if (def.movable) def.sockets.forEachIndexed { si, sc ->
                val active = (drag == Drag.CASTER && dragCaster == i && dragSocket == si) || (hint?.action as? PuzzleAction.MoveCaster)?.let { it.caster == i && it.socket == si } == true
                board.drawSocket(c, sc.x, sc.y, t, active)
            }
        }
        drawGoalBase(c)
        drawTargets(c)
        drawHintGround(c)
        drawSprites(c)
        drawLight(c)
        drawHintAir(c)
        fx.draw(c)
        drawHud(c)
        drawWidgets(c)
        drawIntro(c)
        drawToast(c)
        drawOverlays(c)
    }

    private fun drawGoalBase(c: Canvas) {
        val g = level.goal
        val x = board.sx(g.x + 0.5f, g.y + 0.5f)
        val y = board.sy(g.x + 0.5f, g.y + 0.5f)
        Theme.glow(c, x, y, board.tw * 0.9f, 0xFFFFC84D.toInt(), 0.5f + 0.15f * sin(t * 3f))
        board.rhombus(pth, g.x.toFloat(), g.y.toFloat(), 0f, 0.12f)
        Theme.stroke.strokeWidth = board.tw * 0.03f
        Theme.stroke.color = Theme.withAlpha(0xFFFFD64D.toInt(), 0.7f)
        c.drawPath(pth, Theme.stroke)
    }

    private fun drawTargets(c: Canvas) {
        target?.let { tc ->
            if (targetT > 0f) {
                val a = (targetT / 1.2f).coerceIn(0f, 1f)
                val x = board.sx(tc.x + 0.5f, tc.y + 0.5f); val y = board.sy(tc.x + 0.5f, tc.y + 0.5f)
                tmpRect.set(x - board.tw * 0.35f * (1.4f - a * 0.4f), y - board.th * 0.35f * (1.4f - a * 0.4f), x + board.tw * 0.35f * (1.4f - a * 0.4f), y + board.th * 0.35f * (1.4f - a * 0.4f))
                Theme.stroke.strokeWidth = 4f
                Theme.stroke.color = Theme.withAlpha(0xFFFFE28A.toInt(), a)
                c.drawOval(tmpRect, Theme.stroke)
            }
        }
        invalidAt?.let { ic ->
            if (invalidT > 0f) {
                val a = (invalidT / 0.7f).coerceIn(0f, 1f)
                val x = board.sx(ic.x + 0.5f, ic.y + 0.5f) + sin(t * 60f) * 4f * a
                val y = board.sy(ic.x + 0.5f, ic.y + 0.5f)
                board.rhombus(pth, ic.x.toFloat(), ic.y.toFloat(), 0f, 0.1f)
                Theme.fill.color = Theme.withAlpha(Theme.ALERT, 0.3f * a)
                c.drawPath(pth, Theme.fill)
                Icons.draw(c, Icon.CLOSE, x, y, board.tw * 0.3f, Theme.ALERT, a)
            }
        }
    }

    private class Sprite(val depth: Float, val order: Int, val draw: () -> Unit)

    private fun drawSprites(c: Canvas) {
        val list = ArrayList<Sprite>()
        level.casters.forEachIndexed { i, def ->
            val selected = (drag == Drag.CASTER || drag == Drag.PRESS) && dragCaster == i
            val hinted = (hint?.action as? PuzzleAction.MoveCaster)?.caster == i || (hint?.action as? PuzzleAction.RotateCaster)?.caster == i
            list.add(Sprite(casterX[i] + casterY[i], 1) { board.drawCaster(c, def, casterX[i], casterY[i], casterRot[i], lightX, lightY, t, 1f, selected || hinted) })
        }
        level.stars.forEachIndexed { i, sc ->
            if (i in s.collected) return@forEachIndexed
            val solid = level.tile(sc.x, sc.y) == Tile.FLOOR || (preview ?: s.field).walkable(sc)
            list.add(Sprite(sc.x + sc.y + 1f, 0) {
                val x = board.sx(sc.x + 0.5f, sc.y + 0.5f)
                val gy = board.sy(sc.x + 0.5f, sc.y + 0.5f)
                val y = board.sy(sc.x + 0.5f, sc.y + 0.5f, 0.55f + 0.08f * sin(t * 2.5f + i))
                Theme.fill.color = Theme.withAlpha(0xFF0A0420.toInt(), 0.3f)
                tmpRect.set(x - board.tw * 0.14f, gy - board.th * 0.1f, x + board.tw * 0.14f, gy + board.th * 0.1f)
                c.drawOval(tmpRect, Theme.fill)
                Theme.glow(c, x, y, board.tw * 0.5f, 0xFFFFD64D.toInt(), if (solid) 0.7f else 0.35f)
                c.save()
                c.scale(0.55f + 0.45f * abs(sin(t * 1.8f + i)), 1f, x, y)
                Theme.star(c, x, y, board.tw * 0.19f, true, if (solid) 1f else 0.6f)
                c.restore()
            })
        }
        // portal
        val g = level.goal
        list.add(Sprite(g.x + g.y + 1.05f, 2) {
            val power = if (winT >= 0f) 1f + winT else 1f
            Art.portal(c, board.sx(g.x + 0.5f, g.y + 0.5f), board.sy(g.x + 0.5f, g.y + 0.5f) - board.th * 0.1f, board.tw * 0.62f, t, power)
        })
        // explorer
        list.add(Sprite(px + py + 1.02f, 3) { drawExplorer(c) })
        list.sortWith(compareBy<Sprite>({ it.depth }, { it.order }))
        for (sp in list) sp.draw()
    }

    private fun drawExplorer(c: Canvas) {
        val x = board.sx(px + 0.5f, py + 0.5f)
        var y = board.sy(px + 0.5f, py + 0.5f)
        val scale = board.tw / 165f
        var alpha = 1f
        var pose = if (path.isNotEmpty()) Pose.WALK else Pose.IDLE
        if (fallT >= 0f) {
            pose = Pose.FALL
            val k = (fallT / 1.1f).coerceIn(0f, 1f)
            y += k * k * board.tw * 3f
            alpha = 1f - k
        }
        if (winT >= 0f) {
            pose = Pose.CELEBRATE
            if (winT > 0.9f) alpha = (1f - (winT - 0.9f) * 2f).coerceIn(0f, 1f)
        }
        if (alpha <= 0f) return
        c.save()
        if (fallT >= 0f) c.rotate(fallT * 90f * (if (facingRight) 1 else -1), x, y - board.tw * 0.3f)
        Explorer.draw(c, x, y, scale, charDef, pose, t, walkPhase, facingRight, alpha)
        c.restore()
    }

    private fun drawLight(c: Canvas) {
        val h = level.lightHeight
        val ox = board.sx(lightX, lightY)
        val oy = board.sy(lightX, lightY, h)
        val gx = board.sx(lightX, lightY)
        val gy = board.sy(lightX, lightY)
        val dragging = drag == Drag.LIGHT
        // tether + ground marker
        Theme.stroke.strokeWidth = 3f
        Theme.stroke.pathEffect = dash
        Theme.stroke.color = Theme.withAlpha(orbDef.glow, if (dragging) 0.8f else 0.4f)
        c.drawLine(ox, oy, gx, gy, Theme.stroke)
        Theme.stroke.pathEffect = null
        tmpRect.set(gx - board.tw * 0.3f, gy - board.th * 0.3f, gx + board.tw * 0.3f, gy + board.th * 0.3f)
        Theme.stroke.strokeWidth = 3f
        Theme.stroke.color = Theme.withAlpha(orbDef.glow, if (dragging) 0.9f else 0.5f)
        c.drawOval(tmpRect, Theme.stroke)
        Theme.glow(c, gx, gy, board.tw * 0.5f, orbDef.glow, 0.4f)
        if (dragging) {
            // guide ring around the orb
            Theme.stroke.strokeWidth = 2.5f
            Theme.stroke.color = Theme.withAlpha(0xFFFFFFFF.toInt(), 0.5f)
            c.drawCircle(ox, oy, board.tw * 0.55f + 4f * sin(t * 8f), Theme.stroke)
        }
        val r = maxOf(14f, board.tw * 0.22f) * (if (dragging) 1.12f else 1f)
        Art.orb(c, ox, oy, r, orbDef, t, if (dragging) 1.2f else 1f)
    }

    private fun drawHintGround(c: Canvas) {
        val h = hint
        if (hintGoal && winT < 0f) {
            val g = level.goal
            val x = board.sx(g.x + 0.5f, g.y + 0.5f); val y = board.sy(g.x + 0.5f, g.y + 0.5f, 2.2f)
            arrowDown(c, x, y + 8f * sin(t * 5f))
        }
        if (h == null) return
        if (h.standAt != s.player) {
            val x = board.sx(h.standAt.x + 0.5f, h.standAt.y + 0.5f)
            val y = board.sy(h.standAt.x + 0.5f, h.standAt.y + 0.5f)
            board.rhombus(pth, h.standAt.x.toFloat(), h.standAt.y.toFloat(), 0f, 0.1f)
            Theme.fill.color = Theme.withAlpha(Theme.SUCCESS, 0.25f + 0.15f * sin(t * 5f))
            c.drawPath(pth, Theme.fill)
            arrowDown(c, x, y - board.tw * 0.9f + 8f * sin(t * 5f))
        }
        val a = h.action
        if (a is PuzzleAction.MoveLight) {
            val hx = a.qx / 4f; val hy = a.qy / 4f
            val gx = board.sx(hx, hy); val gy = board.sy(hx, hy)
            tmpRect.set(gx - board.tw * 0.35f, gy - board.th * 0.35f, gx + board.tw * 0.35f, gy + board.th * 0.35f)
            Theme.stroke.strokeWidth = 4f
            Theme.stroke.color = Theme.withAlpha(Theme.SUCCESS, 0.6f + 0.3f * sin(t * 6f))
            c.drawOval(tmpRect, Theme.stroke)
        }
    }

    private fun drawHintAir(c: Canvas) {
        val h = hint ?: return
        when (val a = h.action) {
            is PuzzleAction.MoveLight -> {
                val hx = a.qx / 4f; val hy = a.qy / 4f
                val x = board.sx(hx, hy); val y = board.sy(hx, hy, level.lightHeight)
                val ox = board.sx(lightX, lightY); val oy = board.sy(lightX, lightY, level.lightHeight)
                val near = hypot(hx - lightX, hy - lightY) < 0.3f
                Theme.stroke.strokeWidth = 4f
                Theme.stroke.pathEffect = dash
                Theme.stroke.color = Theme.withAlpha(Theme.SUCCESS, 0.7f)
                c.drawLine(ox, oy, x, y, Theme.stroke)
                Theme.stroke.pathEffect = null
                Theme.glow(c, x, y, board.tw * 0.8f, if (near) Theme.SUCCESS else 0xFFFFFFFF.toInt(), 0.35f + 0.2f * sin(t * 5f))
                Theme.stroke.strokeWidth = 3f
                Theme.stroke.color = Theme.withAlpha(Theme.SUCCESS, 0.9f)
                c.drawCircle(x, y, board.tw * 0.3f, Theme.stroke)
                if (tutorial && h.standAt == s.player) drawHand(c, ox, oy, x, y)
            }
            is PuzzleAction.MoveCaster -> {
                val sc = level.casters[a.caster].sockets[a.socket]
                val x = board.sx(sc.x + 0.5f, sc.y + 0.5f); val y = board.sy(sc.x + 0.5f, sc.y + 0.5f)
                val bx = board.sx(casterX[a.caster], casterY[a.caster]); val by = board.sy(casterX[a.caster], casterY[a.caster], level.casters[a.caster].height * 0.5f)
                Theme.glow(c, x, y, board.tw * 0.6f, Theme.SUCCESS, 0.4f + 0.2f * sin(t * 5f))
                if (tutorial && h.standAt == s.player) drawHand(c, bx, by, x, y) else arrowDown(c, x, y - board.tw * 0.5f + 8f * sin(t * 5f))
            }
            is PuzzleAction.RotateCaster -> {
                val def = level.casters[a.caster]
                val x = board.sx(casterX[a.caster], casterY[a.caster]); val y = board.sy(casterX[a.caster], casterY[a.caster], def.height + 0.55f)
                Theme.stroke.strokeWidth = 4f
                Theme.stroke.color = Theme.withAlpha(Theme.SUCCESS, 0.5f + 0.4f * sin(t * 6f))
                c.drawCircle(x, y, board.tw * 0.28f + 5f * sin(t * 6f), Theme.stroke)
                if (tutorial) drawTapHand(c, x, y)
            }
        }
    }

    private fun arrowDown(c: Canvas, x: Float, y: Float) {
        pth.reset(); pth.moveTo(x - 16f, y - 22f); pth.lineTo(x + 16f, y - 22f); pth.lineTo(x + 16f, y - 6f); pth.lineTo(x + 26f, y - 6f)
        pth.lineTo(x, y + 18f); pth.lineTo(x - 26f, y - 6f); pth.lineTo(x - 16f, y - 6f); pth.close()
        Theme.fill.color = 0xFF2A0F55.toInt()
        c.save(); c.translate(0f, 3f); c.drawPath(pth, Theme.fill); c.restore()
        Theme.fill.color = Theme.SUCCESS
        c.drawPath(pth, Theme.fill)
    }

    private fun drawHand(c: Canvas, fx0: Float, fy0: Float, tx: Float, ty: Float) {
        val cyc = (t % 2.2f) / 2.2f
        val k = easeInOut(((cyc - 0.15f) / 0.6f).coerceIn(0f, 1f))
        val x = lerp(fx0, tx, k)
        val y = lerp(fy0, ty, k)
        val a = when { cyc < 0.1f -> cyc / 0.1f; cyc > 0.85f -> (1f - cyc) / 0.15f; else -> 1f }
        hand(c, x + 10f, y + 14f, a)
    }

    private fun drawTapHand(c: Canvas, x: Float, y: Float) {
        val cyc = (t % 1.2f) / 1.2f
        val press = if (cyc < 0.3f) cyc / 0.3f else 1f - ((cyc - 0.3f) / 0.7f).coerceIn(0f, 1f)
        hand(c, x + 10f, y + 14f + press * 8f, 1f)
    }

    private fun hand(c: Canvas, x: Float, y: Float, a: Float) {
        val f = Theme.fill
        f.shader = null
        f.color = Theme.withAlpha(0xFF2A0F55.toInt(), 0.5f * a)
        c.drawCircle(x + 14f, y + 30f, 20f, f)
        f.color = Theme.withAlpha(0xFFFFFFFF.toInt(), a)
        tmpRect.set(x - 6f, y - 4f, x + 6f, y + 30f); c.drawRoundRect(tmpRect, 6f, 6f, f)
        tmpRect.set(x - 6f, y + 16f, x + 30f, y + 48f); c.drawRoundRect(tmpRect, 12f, 12f, f)
        Theme.stroke.strokeWidth = 2.5f
        Theme.stroke.color = Theme.withAlpha(0xFF7A3CFF.toInt(), a)
        tmpRect.set(x - 6f, y - 4f, x + 6f, y + 30f); c.drawRoundRect(tmpRect, 6f, 6f, Theme.stroke)
        tmpRect.set(x - 6f, y + 16f, x + 30f, y + 48f); c.drawRoundRect(tmpRect, 12f, 12f, Theme.stroke)
    }

    private fun drawHud(c: Canvas) {
        val cx = Game.W / 2
        // title plate
        Theme.panel(c, cx - 190f, 14f, cx + 190f, 86f, 22f)
        Theme.drawText(c, if (daily) "Daily Challenge" else "Level ${level.number}", cx, 50f, 34f, Theme.PRIMARY, Theme.Font.TITLE, outline = 0xFF2A0F55.toInt(), outlineW = 5f)
        Theme.drawText(c, level.name, cx, 76f, 20f, Theme.TEXT_DIM, Theme.Font.BODY_BOLD)
        // objective tip
        if (tipT > 0f && introT > 2.4f) {
            val a = (tipT / 0.6f).coerceIn(0f, 1f)
            val tw = Theme.textWidth(level.tip, 21f, Theme.Font.BODY_BOLD) + 50f
            Theme.panel(c, cx - tw / 2, 96f, cx + tw / 2, 136f, 20f, alpha = a * 0.95f, borderW = 2f)
            Theme.drawText(c, level.tip, cx, 123f, 21f, Theme.TEXT, Theme.Font.BODY_BOLD, alpha = a)
        }
        // chips (top-right)
        val r = Game.right - 20f
        var y = 18f
        fun chip(icon: Icon, text: String, color: Int = Theme.TEXT) {
            Theme.panel(c, r - 170f, y, r, y + 46f, 23f, borderW = 2f)
            Icons.draw(c, icon, r - 144f, y + 23f, 26f, Theme.PRIMARY)
            Theme.drawText(c, text, r - 70f, y + 32f, 24f, color, Theme.Font.BODY_BOLD)
            y += 54f
        }
        val mm = (s.time / 60).toInt()
        val ss = (s.time % 60).toInt()
        chip(Icon.CLOCK, "%d:%02d".format(mm, ss))
        val moveRule = level.starRules.filterIsInstance<StarRule.MaxMoves>().firstOrNull()
        chip(Icon.MOVES, if (moveRule != null) "${s.moves} / ${moveRule.moves}" else "${s.moves}", if (moveRule != null && s.moves > moveRule.moves) Theme.ALERT else Theme.TEXT)
        if (level.stars.isNotEmpty()) chip(Icon.STAR, "${s.collected.size} / ${level.stars.size}")
        // hint badge
        hintBtn.badge = if (hintFree) "!" else Game.profile.hints.toString()
        hintBtn.badgeColor = if (hintFree) Theme.SUCCESS else Theme.ACCENT
        undoBtn.enabled = s.canUndo
        if (hintBusy) {
            Theme.stroke.strokeWidth = 4f
            Theme.stroke.color = Theme.PRIMARY
            tmpRect.set(hintBtn.x - 6f, hintBtn.y - 6f, hintBtn.x + hintBtn.w + 6f, hintBtn.y + hintBtn.h + 6f)
            c.drawArc(tmpRect, t * 400f, 90f, false, Theme.stroke)
        }
    }

    private fun drawIntro(c: Canvas) {
        if (introT > 2.6f) return
        val a = when {
            introT < 0.3f -> introT / 0.3f
            introT > 2.2f -> (2.6f - introT) / 0.4f
            else -> 1f
        }
        val cx = Game.W / 2
        val cy = Game.H / 2
        val sc = 0.8f + 0.2f * easeOutBack((introT / 0.4f).coerceAtMost(1f))
        Theme.fill.shader = null
        Theme.fill.color = Theme.withAlpha(0xFF0A0420.toInt(), 0.45f * a)
        c.drawRect(0f, cy - 110f, Game.W, cy + 110f, Theme.fill)
        c.save()
        c.scale(sc, sc, cx, cy)
        Theme.drawTitle(c, if (daily) "Daily Challenge" else "Level ${level.number}", cx, cy - 20f, 78f, alpha = a)
        Theme.drawText(c, level.name, cx, cy + 30f, 34f, Theme.TEXT, Theme.Font.HEAD, outline = 0xFF2A0F55.toInt(), outlineW = 6f, alpha = a)
        Theme.drawText(c, level.tip, cx, cy + 74f, 24f, Theme.TEXT_DIM, Theme.Font.BODY_BOLD, alpha = a)
        c.restore()
    }

    private fun drawToast(c: Canvas) {
        val msg = toast ?: return
        if (toastT <= 0f) return
        val a = (toastT / 0.4f).coerceIn(0f, 1f)
        val w = Theme.textWidth(msg, 24f, Theme.Font.BODY_BOLD) + 60f
        val cx = Game.W / 2
        val y = Game.H - 76f
        Theme.panel(c, cx - w / 2, y - 30f, cx + w / 2, y + 22f, 26f, Theme.PRIMARY, alpha = a * 0.95f, borderW = 2f)
        Theme.drawText(c, msg, cx, y + 4f, 24f, Theme.TEXT, Theme.Font.BODY_BOLD, alpha = a)
    }

    // ---- hooks for automated UI tests
    internal val boardForTest get() = board
    internal val lightForTest get() = Pair(lightX, lightY)
}
