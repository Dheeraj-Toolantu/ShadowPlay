package com.glassbreaker.core

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class RunConfig(
    val seed: Long,
    val tutorial: Boolean = false,
    val ballPower: Int = 0,
    val comboLevel: Int = 0,
    val magnetLevel: Int = 0,
    val shieldLevel: Int = 0,
    val startShield: Boolean = false,
    val startMagnet: Boolean = false,
    val startMulti: Boolean = false,
)

enum class RunnerState { RUN, JUMP, SLIDE, CRASH }

class Obstacle(val id: Int, val kind: ObstacleKind, var lane: Int, var x: Float, var z: Float, val variant: Int) {
    var vz = 0f
    var oncoming = false
    var active = false
    var glass: GlassType? = null
    var hp = 0f
    var maxHp = 0f
    var group = -1
    var moving = false
    var movePhase = 0f
    /** 0 intact, 1 breaking, 2 broken, 3 knocked aside by a shield. */
    var state = 0
    var breakT = 0f
    var hitFlash = 0f
    var hitU = 0.5f
    var hitV = 0.5f
    var passed = false
    var pattern = 0
    var tutorialStep = -1
    var knockT = 0f
    var pendingBreak = -1f
    var crackSeed = id * 7919
    val isGlass get() = kind == ObstacleKind.GLASS
    val blocking get() = state == 0 || (state == 1 && breakT < Tuning.PASS_POINT)
    /** Visible crack stage 0..3 for multi-hit glass. */
    val damageStage get() = if (maxHp <= 1f || hp >= maxHp) 0 else ceil((1f - hp / maxHp) * 3f).toInt().coerceIn(1, 3)
}

class Coin(var x: Float, var y: Float, var z: Float, val phase: Float) {
    var taken = false
    var magnet = false
}

class Pickup(val kind: PowerUp, var x: Float, var y: Float, var z: Float) { var taken = false }

class Ball(var x: Float, var y: Float, var z: Float, val target: Obstacle, val damage: Float, val sx: Float, val sy: Float, val sz: Float, val arc: Float) {
    var alive = true
    var age = 0f
    var hit = false
    val trail = FloatArray(18)
    var trailN = 0
}

enum class EvType {
    COIN, THROW, GLASS_HIT, GLASS_BREAK, JUMP, LAND, SLIDE, LANE, NEAR_MISS, PERFECT, COMBO, COMBO_END, SLOWMO,
    POWERUP, SHIELD_HIT, CRASH, TIER, MILESTONE, MYSTERY, TUTORIAL_DONE, MEGA_SMASH, TUTORIAL_OOPS, BLOCKED,
}

class Ev(val type: EvType, val x: Float = 0f, val y: Float = 0f, val z: Float = 0f, val value: Int = 0, val text: String? = null, val ref: Any? = null)

class RunStats {
    var distance = 0f
    var actionScore = 0
    var coins = 0
    var glass = 0
    var reinforced = 0
    var jumps = 0
    var slides = 0
    var nearMiss = 0
    var perfect = 0
    var bestCombo = 0
    var time = 0f
    val score get() = floor(distance).toInt() + actionScore
}

enum class TutReq { GLASS, LANE, JUMP, SLIDE }

class TutorialStep(val req: TutReq, val lane: Int, val prompt: String, val rows: IntArray)

/**
 * Deterministic endless-run simulation (pure Kotlin). Everything that matters for fairness and
 * scoring happens here; the renderer only reads state and consumes [events].
 */
class RunSim(val cfg: RunConfig) {
    val rng = Random(cfg.seed)
    val director = RunDifficultyDirector(cfg.seed * 31 + 7)
    val obstacles = ArrayList<Obstacle>()
    val coins = ArrayList<Coin>()
    val pickups = ArrayList<Pickup>()
    val balls = ArrayList<Ball>()
    val events = ArrayList<Ev>()
    val stats = RunStats()

    // runner
    var s = 0f; private set
    var speed = Tuning.BASE_SPEED; private set
    var lane = 1; private set
    var x = 0f; private set
    private var xFrom = 0f
    var laneT = 1f; private set
    var y = 0f; private set
    var state = RunnerState.RUN; private set
    var jumpT = 0f; private set
    var slideT = 0f; private set
    private var dropping = false
    private var jumpBuffer = 0f
    var throwT = 9f; private set
    var crashT = 0f; private set
    var over = false; private set
    var crashedInto: Obstacle? = null; private set
    var invulnT = 0f; private set
    private var lastLaneFrom = 1
    private var lastLaneTime = -9f
    private var perfectCandidate: Obstacle? = null

    // power-ups (seconds left)
    var shieldT = 0f; private set
    var magnetT = 0f; private set
    var multiT = 0f; private set
    var slowPowerT = 0f; private set

    // combo / time
    var combo = 0; private set
    var comboT = 0f; private set
    var comboSlowT = 0f; private set
    private var slowCooldown = 0f
    var timeScale = 1f; private set
    /** Seconds of active difficulty time (excludes the tutorial). */
    var clock = 0f; private set
    var tier = 0; private set
    private var fireCooldown = 0f
    private var nextMilestone = 500

    // spawning
    private var nextPatternZ = 30f
    private var nextBossZ = 1000f
    private var patternSeq = 0
    private var groupSeq = 0
    private var idSeq = 0
    var lastPatternName = ""; private set
    var lastGap = 0f; private set

    // tutorial
    var tutorialActive = cfg.tutorial; private set
    val tutorialSteps = listOf(
        TutorialStep(TutReq.GLASS, 1, "TAP THE GLASS TO SMASH IT", intArrayOf(0)),
        TutorialStep(TutReq.LANE, 0, "SWIPE LEFT TO GRAB THE COINS", intArrayOf(2)),
        TutorialStep(TutReq.JUMP, 0, "SWIPE UP TO JUMP", intArrayOf(3)),
        TutorialStep(TutReq.SLIDE, 0, "SWIPE DOWN TO SLIDE", intArrayOf(4)),
        TutorialStep(TutReq.LANE, 2, "SWIPE RIGHT TO DODGE", intArrayOf(5)),
        TutorialStep(TutReq.JUMP, 0, "JUMP THE GAP", intArrayOf(6)),
        TutorialStep(TutReq.GLASS, 0, "SMASH 3 IN A ROW FOR A COMBO!", intArrayOf(7, 8, 9)),
    )
    var tutorialStep = -1; private set
    var tutorialFreeze = 0f; private set
    var tutorialPromptVisible = false; private set

    val damage = Effects.ballDamage(cfg.ballPower)
    private val comboWindow = Effects.comboWindow(cfg.comboLevel)
    private val pickupR = Effects.pickupRadius(cfg.magnetLevel)

    init {
        if (cfg.startShield) shieldT = Effects.shieldDuration(cfg.shieldLevel)
        if (cfg.startMagnet) magnetT = Effects.magnetDuration(cfg.magnetLevel)
        if (cfg.startMulti) multiT = PowerUp.MULTIBALL.baseDuration
        if (tutorialActive) {
            spawnPattern(PatternLibrary.tutorial, 0f, Tuning.BASE_SPEED, tutorial = true)
            nextPatternZ = Float.MAX_VALUE
        }
        spawnAhead()
    }

    val runnerHeight get() = if (state == RunnerState.SLIDE) Tuning.SLIDE_H else Tuning.RUNNER_H
    val airborne get() = y > 0.01f
    val bodyFreeIn get() = when (state) {
        RunnerState.JUMP -> Tuning.JUMP_T - jumpT
        RunnerState.SLIDE -> Tuning.SLIDE_T - slideT
        else -> 0f
    }

    // ------------------------------------------------------------------ input
    fun swipe(g: GestureType) {
        if (over) return
        when (g) {
            GestureType.SWIPE_LEFT -> changeLane(-1)
            GestureType.SWIPE_RIGHT -> changeLane(1)
            GestureType.SWIPE_UP -> jump()
            GestureType.SWIPE_DOWN -> slide()
            else -> {}
        }
    }

    private fun changeLane(d: Int) {
        val nl = lane + d
        if (nl !in 0..2) { events.add(Ev(EvType.BLOCKED, value = d)); return }
        lastLaneFrom = lane
        lastLaneTime = stats.time
        lane = nl
        xFrom = x
        laneT = 0f
        events.add(Ev(EvType.LANE, value = d))
    }

    private fun jump() {
        if (state == RunnerState.JUMP) { jumpBuffer = 0.15f; return }
        state = RunnerState.JUMP
        jumpT = 0f
        dropping = false
        stats.jumps++
        perfectCandidate = findPerfectCandidate(true)
        events.add(Ev(EvType.JUMP, x, 0f, s))
    }

    private fun slide() {
        if (state == RunnerState.JUMP) dropping = true
        val wasSliding = state == RunnerState.SLIDE
        state = RunnerState.SLIDE
        slideT = 0f
        if (!wasSliding) stats.slides++
        perfectCandidate = findPerfectCandidate(false)
        events.add(Ev(EvType.SLIDE, x, 0f, s))
    }

    /** Nearest hazard in the runner's lane that a well-timed jump/slide started now would clear "perfectly". */
    private fun findPerfectCandidate(jump: Boolean): Obstacle? {
        val o = obstacles.firstOrNull { it.lane == lane && it.blocking && !it.passed && it.z > s && it.z - s < speed * 1.2f &&
            it.kind.response == (if (jump) Response.JUMP else Response.SLIDE) } ?: return null
        val h = hazardOf(o, s, speed) ?: return null
        return if (jump) {
            val ph = Tuning.jumpClearPhase(h.clearH) ?: return null
            val lo = h.tExit - ph.second * Tuning.JUMP_T
            val hi = h.tEnter - ph.first * Tuning.JUMP_T
            // perfect = taking off in the later half of the valid window (committed, not panicked early)
            if (0f >= lo + (hi - lo) * 0.45f && 0f <= hi) o else null
        } else {
            if (h.tEnter in 0f..0.32f) o else null
        }
    }

    /** Throws a ball at [target]. Runner keeps running. Returns false if rate/caps/target forbid it. */
    fun shoot(target: Obstacle): Boolean {
        if (over || fireCooldown > 0f || target.state != 0 || !target.isGlass) return false
        val dz = target.z - s
        if (dz < 1.5f || dz > Tuning.TARGET_RANGE) return false
        if (balls.count { it.alive } >= Tuning.MAX_BALLS) return false
        fireCooldown = Tuning.FIRE_INTERVAL
        throwT = 0f
        launch(target, 0f)
        if (multiT > 0f) {
            val others = obstacles.filter { it !== target && it.isGlass && it.state == 0 && it.z - s in 1.5f..Tuning.TARGET_RANGE }
                .sortedBy { it.z }.take(2)
            if (others.isEmpty()) { launch(target, -0.5f, 0.5f); launch(target, 0.5f, 0.5f) }
            else others.forEachIndexed { i, o -> launch(o, if (i == 0) -0.5f else 0.5f, if (o.glass == GlassType.ARMOURED) 0.5f else 1f) }
        }
        events.add(Ev(EvType.THROW, x, 1.3f, s, ref = target))
        return true
    }

    private fun launch(target: Obstacle, side: Float, dmgMul: Float = 1f) {
        val hx = x + 0.35f + side * 0.3f
        val hy = y + 1.35f
        val hz = s + 0.4f
        balls.add(Ball(hx, hy, hz, target, damage * dmgMul, hx, hy, hz, 0.5f + (target.z - s) * 0.012f))
    }

    fun pendingDamage(o: Obstacle): Float {
        // called per glass panel every frame (draw + targeting): plain loop, no temporary lists
        var sum = 0f
        for (i in balls.indices) { val b = balls[i]; if (b.alive && !b.hit && b.target === o) sum += b.damage }
        return sum
    }

    fun canFire() = fireCooldown <= 0f && balls.count { it.alive } < Tuning.MAX_BALLS

    // ------------------------------------------------------------------ update
    fun update(realDt: Float) {
        events.clear()
        // time scale (combo slow motion, slow-mo power-up, tutorial gate)
        if (comboSlowT > 0f) comboSlowT = max(0f, comboSlowT - realDt)
        if (slowPowerT > 0f) slowPowerT = max(0f, slowPowerT - realDt)
        if (slowCooldown > 0f) slowCooldown -= realDt
        var sc = 1f
        if (comboSlowT > 0f) {
            val e = Tuning.SLOWMO_LEN - comboSlowT
            val k = min(smooth(e / 0.1f), smooth(comboSlowT / 0.4f))
            sc = 1f + (Tuning.SLOWMO_SCALE - 1f) * k
        }
        if (slowPowerT > 0f) sc *= 1f + (0.6f - 1f) * min(1f, slowPowerT / 0.4f)
        updateTutorialGate(realDt)
        if (tutorialFreeze > 0f) sc *= 1f - 0.93f * tutorialFreeze
        timeScale = sc
        val dt = realDt * sc
        if (over) { updateCrash(dt); return }

        stats.time += dt
        if (!tutorialActive) clock += dt
        val nt = Difficulty.tier(clock)
        if (nt > tier) { tier = nt; events.add(Ev(EvType.TIER, value = tier, text = Difficulty.tierNames[tier])) }
        speed = if (tutorialActive) Tuning.BASE_SPEED else Tuning.BASE_SPEED * Difficulty.speedMul(clock)
        s += speed * dt
        stats.distance = s
        if (s >= nextMilestone) {
            stats.actionScore += 100
            events.add(Ev(EvType.MILESTONE, value = nextMilestone))
            nextMilestone += 500
        }

        updateRunner(dt)
        // timers
        fireCooldown -= dt
        throwT += dt
        if (invulnT > 0f) invulnT -= dt
        if (shieldT > 0f) shieldT = max(0f, shieldT - dt)
        if (magnetT > 0f) magnetT = max(0f, magnetT - dt)
        if (multiT > 0f) multiT = max(0f, multiT - dt)
        if (combo > 0) {
            comboT -= dt
            if (comboT <= 0f) { events.add(Ev(EvType.COMBO_END, value = combo)); combo = 0 }
        }

        updateObstacles(dt)
        updateBalls(dt)
        collide()
        collectCoins(dt)
        collectPickups()
        passChecks()
        spawnAhead()
        cleanup()
    }

    private fun smooth(v: Float): Float { val k = v.coerceIn(0f, 1f); return k * k * (3f - 2f * k) }

    private fun updateRunner(dt: Float) {
        if (laneT < 1f) {
            laneT = min(1f, laneT + dt / Tuning.LANE_T)
            val k = 1f - (1f - laneT) * (1f - laneT)
            x = xFrom + (Tuning.laneX(lane) - xFrom) * k
        } else x = Tuning.laneX(lane)
        when (state) {
            RunnerState.JUMP -> {
                jumpT += dt
                val u = (jumpT / Tuning.JUMP_T).coerceIn(0f, 1f)
                y = 4f * Tuning.JUMP_H * u * (1f - u)
                if (jumpT >= Tuning.JUMP_T) {
                    y = 0f
                    state = RunnerState.RUN
                    events.add(Ev(EvType.LAND, x, 0f, s))
                    if (jumpBuffer > 0f) { jumpBuffer = 0f; jump() }
                }
            }
            RunnerState.SLIDE -> {
                if (dropping) {
                    y = max(0f, y - 22f * dt)
                    if (y <= 0f) dropping = false
                } else {
                    slideT += dt
                    if (slideT >= Tuning.SLIDE_T) state = RunnerState.RUN
                }
            }
            else -> {}
        }
        if (jumpBuffer > 0f) jumpBuffer -= dt
    }

    private fun updateCrash(dt: Float) {
        crashT += dt
        speed = max(0f, speed - 60f * dt)
        s += speed * dt
        updateBalls(dt)
        for (o in obstacles) if (o.state == 1) o.breakT += dt
    }

    private fun movingLaneX(o: Obstacle): Float {
        // lane sequence 0→1→2→1→… with dwell; one cycle = 4 legs of 1.15 s
        val leg = 1.15f
        val t = o.movePhase
        val cyc = (t / leg).toInt()
        val f = (t - cyc * leg) / leg
        val seq = intArrayOf(0, 1, 2, 1)
        val a = seq[cyc % 4]
        val b = seq[(cyc + 1) % 4]
        val m = smooth(((f - 0.45f) / 0.55f).coerceIn(0f, 1f))
        return Tuning.laneX(a) + (Tuning.laneX(b) - Tuning.laneX(a)) * m
    }

    private fun updateObstacles(dt: Float) {
        for (o in obstacles) {
            if (o.oncoming) {
                if (!o.active && o.z - s <= Tuning.ONCOMING_ACTIVATE) o.active = true
                if (o.active) o.z += o.vz * dt
            }
            if (o.moving && o.state == 0) {
                o.movePhase += dt
                o.x = movingLaneX(o)
                o.lane = ((o.x / Tuning.LANE_W) + 1.5f).toInt().coerceIn(0, 2)
            }
            if (o.state == 1) {
                o.breakT += dt
                if (o.breakT > 0.6f) o.state = 2
            }
            if (o.state == 3) o.knockT += dt
            if (o.hitFlash > 0f) o.hitFlash -= dt
            if (o.pendingBreak >= 0f && o.state == 0) {
                o.pendingBreak -= dt
                if (o.pendingBreak <= 0f) { o.pendingBreak = -1f; breakGlass(o, chained = true) }
            }
        }
    }

    private fun updateBalls(dt: Float) {
        for (b in balls) {
            if (!b.alive) continue
            b.age += dt
            // record trail
            if (b.trailN < 6) b.trailN++
            for (i in (b.trailN - 1) downTo 1) { b.trail[i * 3] = b.trail[(i - 1) * 3]; b.trail[i * 3 + 1] = b.trail[(i - 1) * 3 + 1]; b.trail[i * 3 + 2] = b.trail[(i - 1) * 3 + 2] }
            b.trail[0] = b.x; b.trail[1] = b.y; b.trail[2] = b.z
            val t = b.target
            b.z += (speed + Tuning.BALL_REL_SPEED) * dt
            val tz = t.z
            val p = ((b.z - b.sz) / max(0.5f, tz - b.sz)).coerceIn(0f, 1.2f)
            val tx = t.x + (b.hitOffsetX())
            val ty = 1.45f
            b.x = b.sx + (tx - b.sx) * p
            b.y = b.sy + (ty - b.sy) * p + b.arc * sin(Math.PI.toFloat() * p.coerceAtMost(1f))
            if (!b.hit && b.z >= tz) {
                b.hit = true
                if (t.state == 0) {
                    hitGlass(t, b)
                    b.alive = false
                }
            }
            if (b.age > 3f || b.z > s + Tuning.VIEW_DIST) b.alive = false
        }
        balls.removeAll { !it.alive && it.age > 0.05f }
    }

    private fun Ball.hitOffsetX() = ((target.id * 37 + (sx * 10f).toInt()) % 5 - 2) * 0.12f

    private fun hitGlass(o: Obstacle, b: Ball) {
        o.hp -= b.damage
        o.hitFlash = 0.18f
        o.hitU = 0.5f + (b.x - o.x) / (o.kind.hx * 2f)
        o.hitV = 1f - (b.y / o.kind.y1)
        if (o.hp <= 0.001f) breakGlass(o, chained = false)
        else events.add(Ev(EvType.GLASS_HIT, o.x, b.y, o.z, value = o.damageStage, ref = o))
    }

    private fun breakGlass(o: Obstacle, chained: Boolean) {
        if (o.state != 0) return
        o.state = 1
        o.breakT = 0f
        o.hp = 0f
        val g = o.glass ?: GlassType.STANDARD
        stats.glass++
        if (g == GlassType.REINFORCED || g == GlassType.ARMOURED) stats.reinforced++
        combo++
        comboT = comboWindow
        stats.bestCombo = max(stats.bestCombo, combo)
        val mult = 1f + min(combo, 20) * 0.1f
        val pts = (g.score * mult).toInt()
        stats.actionScore += pts
        events.add(Ev(EvType.GLASS_BREAK, o.x, 1.5f, o.z, value = pts, ref = o))
        if (g.coins > 0) { stats.coins += g.coins; events.add(Ev(EvType.COIN, o.x, 1.5f, o.z, value = g.coins)) }
        if (g == GlassType.MYSTERY) mysteryReward(o)
        val bonus = when (combo) { 3 -> 100; 5 -> 250; 8 -> 500; 12 -> 800; 20 -> 1500; else -> 0 }
        if (bonus > 0) stats.actionScore += bonus
        if (combo >= 2) events.add(Ev(EvType.COMBO, value = combo, text = if (bonus > 0) "+$bonus" else null))
        val milestone = combo == 3 || combo == 5 || combo == 8 || (combo > 8 && combo % 5 == 3)
        if (milestone && slowCooldown <= 0f) {
            comboSlowT = Tuning.SLOWMO_LEN
            slowCooldown = Tuning.SLOWMO_COOLDOWN
            events.add(Ev(EvType.SLOWMO, value = combo))
        }
        // linked walls break as a chain
        if (o.group >= 0 && !chained) {
            var k = 1
            for (other in obstacles.sortedBy { abs(it.x - o.x) }) {
                if (other !== o && other.group == o.group && other.state == 0) { other.pendingBreak = 0.08f * k; k++ }
            }
        }
    }

    private fun mysteryReward(o: Obstacle) {
        val r = rng.nextFloat()
        val text = when {
            r < 0.3f -> { stats.coins += 30; events.add(Ev(EvType.COIN, o.x, 1.5f, o.z, value = 30)); "+30 COINS" }
            r < 0.5f -> { stats.coins += 75; events.add(Ev(EvType.COIN, o.x, 1.5f, o.z, value = 75)); "+75 COINS" }
            r < 0.6f -> { stats.coins += 150; events.add(Ev(EvType.COIN, o.x, 1.5f, o.z, value = 150)); "JACKPOT +150" }
            r < 0.73f -> { activate(PowerUp.MAGNET); "COIN MAGNET" }
            r < 0.86f -> { activate(PowerUp.SHIELD); "SHIELD" }
            else -> { activate(PowerUp.MULTIBALL); "MULTI-BALL" }
        }
        events.add(Ev(EvType.MYSTERY, o.x, 2f, o.z, text = text))
    }

    private fun collide() {
        if (invulnT > 0f) return
        val h = runnerHeight
        for (o in obstacles) {
            if (!o.blocking) continue
            val z0 = o.z + Tuning.FORGIVE_Z
            val z1 = o.z + o.kind.len - Tuning.FORGIVE_Z
            if (z1 < s - Tuning.RUNNER_HZ || z0 > s + Tuning.RUNNER_HZ) continue
            if (abs(o.x - x) >= o.kind.hx + Tuning.RUNNER_HX - 0.05f) continue
            val hit = if (o.kind.ground) y < Tuning.GROUND_CLEAR else {
                val oy0 = if (o.kind.y0 > 0f) o.kind.y0 + Tuning.FORGIVE_Y else 0f
                val oy1 = o.kind.y1 - Tuning.FORGIVE_Y
                y < oy1 && y + h > oy0
            }
            if (!hit) continue
            if (shieldT > 0f || tutorialActive) {
                if (tutorialActive && shieldT <= 0f) events.add(Ev(EvType.TUTORIAL_OOPS, text = o.kind.tip))
                else { shieldT = 0f; events.add(Ev(EvType.SHIELD_HIT, o.x, 1f, o.z)) }
                invulnT = 0.9f
                if (o.isGlass) breakGlass(o, false) else if (!o.kind.ground) { o.state = 3; o.knockT = 0f }
                return
            }
            over = true
            state = RunnerState.CRASH
            crashedInto = o
            crashT = 0f
            events.add(Ev(EvType.CRASH, o.x, 1f, o.z, text = o.kind.tip, ref = o))
            return
        }
    }

    private fun collectCoins(dt: Float) {
        val magnetR = if (magnetT > 0f) 9f + cfg.magnetLevel * 1.2f else 0f
        for (c in coins) {
            if (c.taken) continue
            val dz = c.z - s
            if (dz < -2f || dz > 40f) continue
            if (magnetR > 0f && dz < magnetR + 6f) c.magnet = true
            if (c.magnet) {
                val k = min(1f, dt * 14f)
                c.x += (x - c.x) * k
                c.y += (y + 1f - c.y) * k
                c.z += (s + 0.3f - c.z) * k
            }
            val dx = c.x - x
            val dy = c.y - (y + runnerHeight * 0.5f)
            if (abs(c.z - s) < 0.9f && abs(dx) < pickupR && abs(dy) < 1.3f) {
                c.taken = true
                stats.coins++
                events.add(Ev(EvType.COIN, c.x, c.y, c.z, value = 1))
            }
        }
    }

    private fun collectPickups() {
        for (p in pickups) {
            if (p.taken) continue
            if (abs(p.z - s) < 1.0f && abs(p.x - x) < 1.1f && abs(p.y - (y + 0.9f)) < 1.5f) {
                p.taken = true
                activate(p.kind)
            }
        }
    }

    fun activate(k: PowerUp) {
        when (k) {
            PowerUp.MAGNET -> magnetT = Effects.magnetDuration(cfg.magnetLevel)
            PowerUp.SHIELD -> shieldT = Effects.shieldDuration(cfg.shieldLevel)
            PowerUp.MULTIBALL -> multiT = PowerUp.MULTIBALL.baseDuration
            PowerUp.SLOWMO -> slowPowerT = PowerUp.SLOWMO.baseDuration
            PowerUp.MEGA_SMASH -> {
                var k2 = 0
                for (o in obstacles.filter { it.isGlass && it.state == 0 && it.z - s in 0f..72f }.sortedBy { it.z }) {
                    if (o.glass == GlassType.ARMOURED) { o.hp = max(0.5f, o.hp - 2f); o.hitFlash = 0.2f } else { o.pendingBreak = 0.05f + 0.07f * k2; k2++ }
                }
                events.add(Ev(EvType.MEGA_SMASH))
            }
        }
        events.add(Ev(EvType.POWERUP, x, 1f, s, text = k.label, ref = k))
    }

    private fun passChecks() {
        for (o in obstacles) {
            if (o.passed) continue
            if (o.z + o.kind.len < s - Tuning.RUNNER_HZ) {
                o.passed = true
                if (o.state == 0 || o.state == 1 && o.breakT < Tuning.PASS_POINT) {
                    // perfect jump / slide
                    if (perfectCandidate === o && o.lane == lane) {
                        perfectCandidate = null
                        stats.perfect++
                        stats.actionScore += 40
                        events.add(Ev(EvType.PERFECT, o.x, 1f, o.z, value = 40, text = if (o.kind.response == Response.SLIDE) "PERFECT SLIDE" else "PERFECT JUMP"))
                    }
                    // near miss: dodged out of this obstacle's lane at the last moment
                    if (o.kind.response != Response.SHOOT && o.lane == lastLaneFrom && o.lane != lane && stats.time - lastLaneTime < 0.55f && !o.kind.ground) {
                        stats.nearMiss++
                        stats.actionScore += 30
                        events.add(Ev(EvType.NEAR_MISS, o.x, 1f, o.z, value = 30))
                    }
                }
            }
        }
        if (tutorialActive) {
            val last = obstacles.filter { it.tutorialStep >= 0 }
            if (last.isNotEmpty() && last.all { it.passed }) finishTutorial()
        }
    }

    private fun finishTutorial() {
        tutorialActive = false
        tutorialStep = -1
        tutorialFreeze = 0f
        nextPatternZ = s + speed * 2.5f
        events.add(Ev(EvType.TUTORIAL_DONE))
    }

    private fun cleanup() {
        obstacles.removeAll { it.z + it.kind.len < s - 12f && it.tutorialStep < 0 || it.z + it.kind.len < s - 60f }
        coins.removeAll { it.taken || it.z < s - 6f }
        pickups.removeAll { it.taken || it.z < s - 6f }
    }

    // ------------------------------------------------------------------ tutorial gate
    private fun updateTutorialGate(realDt: Float) {
        if (!tutorialActive) { tutorialFreeze = max(0f, tutorialFreeze - realDt * 6f); return }
        var stepIdx = -1
        for (i in tutorialSteps.indices) {
            val obs = obstacles.filter { it.tutorialStep == i }
            if (obs.isEmpty()) continue
            if (obs.any { !it.passed }) { stepIdx = i; break }
        }
        tutorialStep = stepIdx
        if (stepIdx < 0) { tutorialFreeze = max(0f, tutorialFreeze - realDt * 6f); tutorialPromptVisible = false; return }
        val step = tutorialSteps[stepIdx]
        val obs = obstacles.filter { it.tutorialStep == stepIdx && !it.passed }
        val relevant = when (step.req) {
            TutReq.GLASS -> obs.filter { it.lane == lane && it.isGlass }.minByOrNull { it.z } ?: obs.minByOrNull { it.z }!!
            else -> obs.minByOrNull { it.z }!!
        }
        val h = hazardOf(relevant, s, Tuning.BASE_SPEED, ignoreState = true)
        val ttr = h?.tEnter ?: ((relevant.z - s) / Tuning.BASE_SPEED)
        tutorialPromptVisible = ttr < 2.6f
        val satisfied = when (step.req) {
            TutReq.GLASS -> relevant.state != 0 || pendingDamage(relevant) >= relevant.hp - 0.001f
            TutReq.LANE -> lane == step.lane && laneT > 0.6f
            TutReq.JUMP -> state == RunnerState.JUMP
            TutReq.SLIDE -> state == RunnerState.SLIDE
        }
        val gate = when (step.req) {
            TutReq.GLASS -> ttr < 1.25f
            TutReq.LANE -> ttr < 0.6f
            TutReq.JUMP -> h != null && Tuning.jumpClearPhase(h.clearH)?.let { ph ->
                val lo = h.tExit - ph.second * Tuning.JUMP_T
                val hi = h.tEnter - ph.first * Tuning.JUMP_T
                (lo + hi) / 2f <= 0f
            } == true
            TutReq.SLIDE -> h != null && (h.tExit - Tuning.SLIDE_T + h.tEnter - 0.05f) / 2f <= 0f
        }
        val target = if (gate && !satisfied) 1f else 0f
        tutorialFreeze += (target - tutorialFreeze) * min(1f, realDt * (if (target > tutorialFreeze) 9f else 7f))
    }

    // ------------------------------------------------------------------ spawning
    private fun spawnAhead() {
        if (tutorialActive) return
        while (nextPatternZ < s + Tuning.SPAWN_AHEAD) {
            val v = Tuning.BASE_SPEED * Difficulty.speedMul(clock + (nextPatternZ - s) / max(1f, speed))
            val gap = Difficulty.spawnGap(clock)
            var pat = director.next(tier)
            if (nextPatternZ >= nextBossZ) { pat = PatternLibrary.boss; nextBossZ += 1000f }
            var start = nextPatternZ
            // fairness gate: verify the new pattern together with the previous one; push it back or fall back if needed
            var ok = false
            for (attempt in 0 until 4) {
                val trial = buildEntities(pat, start, v)
                if (checkJunction(trial, v)) { commit(trial); ok = true; break }
                if (attempt == 2) pat = PatternLibrary.recovery[rng.nextInt(PatternLibrary.recovery.size)]
                start += v * 0.3f
            }
            if (!ok) { val trial = buildEntities(PatternLibrary.recovery[0], start, v); commit(trial) }
            lastPatternName = pat.name
            lastGap = gap
            nextPatternZ = start + (pat.duration + gap) * v
        }
    }

    private class Built(val obstacles: List<Obstacle>, val coins: List<Coin>, val pickups: List<Pickup>, val seq: Int)

    private fun commit(b: Built) { obstacles.addAll(b.obstacles); coins.addAll(b.coins); pickups.addAll(b.pickups); patternSeq = b.seq }

    private fun checkJunction(b: Built, v: Float): Boolean {
        val prev = obstacles.filter { it.pattern == patternSeq && it.blocking }
        val all = prev + b.obstacles
        if (all.isEmpty()) return true
        val ref = all.minOf { it.z } - v * 1.6f
        val hz = all.mapNotNull { hazardOf(it, max(ref, s), v) }
        return Fairness.validFromAnyLane(hz, human = true)
    }

    private fun spawnPattern(p: Pattern, startZ: Float, v: Float, tutorial: Boolean) {
        val b = buildEntities(p, startZ, v)
        if (tutorial) {
            for ((i, step) in tutorialSteps.withIndex()) for (o in b.obstacles) {
                val rowIdx = p.rows.indexOfFirst { abs(startZ + it.t * v - o.z) < 0.01f || o.oncoming }
                if (rowIdx in step.rows) o.tutorialStep = i
            }
        }
        commit(b)
    }

    private fun buildEntities(p: Pattern, startZ: Float, v: Float): Built {
        val seq = patternSeq + 1
        val obs = ArrayList<Obstacle>()
        val cs = ArrayList<Coin>()
        val ps = ArrayList<Pickup>()
        val reinforced = Difficulty.reinforcedChance(tier)
        for ((ri, row) in p.rows.withIndex()) {
            val z = startZ + row.t * v
            var wallGroup = -1
            for (l in 0..2) {
                val ch = row.cells[l]
                val lx = Tuning.laneX(l)
                val kind = when (ch) {
                    'b' -> ObstacleKind.BARRIER; 'k' -> ObstacleKind.BARRICADE; 'd' -> ObstacleKind.DAMAGED; 'g' -> ObstacleKind.GAP
                    'v' -> ObstacleKind.VEHICLE; 'V' -> ObstacleKind.ONCOMING; 'o' -> ObstacleKind.OVERHEAD; 'T' -> ObstacleKind.BLOCKER
                    'S', 'R', 'C', 'N', 'A', 'M', 'W', 'm', 'B' -> ObstacleKind.GLASS
                    else -> null
                }
                if (ch == 'p') {
                    val kinds = PowerUp.values()
                    val w = floatArrayOf(3f, 2f, 3f, 2f, 1f)
                    var r = rng.nextFloat() * w.sum()
                    var k = kinds[0]
                    for (i in kinds.indices) { r -= w[i]; if (r <= 0f) { k = kinds[i]; break } }
                    ps.add(Pickup(k, lx, 1.1f, z))
                }
                if (kind == null) continue
                val o = Obstacle(++idSeq, kind, l, lx, z, rng.nextInt(1000))
                o.pattern = seq
                if (kind == ObstacleKind.ONCOMING) {
                    // place so that it meets the runner at the row time: parked until within activation range, then drives
                    o.oncoming = true
                    o.vz = -8f
                    val act = Tuning.ONCOMING_ACTIVATE
                    val meet = z
                    o.z = meet + (-o.vz) * act / (v - o.vz)
                }
                if (kind == ObstacleKind.GLASS) {
                    o.glass = when (ch) {
                        'R' -> GlassType.REINFORCED; 'C' -> GlassType.CRYSTAL; 'N' -> GlassType.NEON; 'A' -> GlassType.ARMOURED; 'M' -> GlassType.MYSTERY
                        else -> if (rng.nextFloat() < reinforced) GlassType.REINFORCED else GlassType.STANDARD
                    }
                    if (ch == 'W' || ch == 'B') {
                        if (wallGroup < 0) wallGroup = ++groupSeq
                        o.group = wallGroup
                        o.glass = if (ch == 'B') GlassType.BOSS else GlassType.STANDARD
                    }
                    if (ch == 'm') { o.moving = true; o.movePhase = rng.nextFloat() * 4.6f; o.x = movingLaneX(o) }
                    o.hp = o.glass!!.hp
                    o.maxHp = o.hp
                }
                obs.add(o)
            }
            // coins
            for (l in 0..2) {
                if (row.coins[l] != 'c') continue
                val endT = p.rows.getOrNull(ri + 1)?.t ?: (row.t + 1.1f)
                val z0 = startZ + row.t * v - 2f
                val z1 = startZ + endT * v - 3f
                var cz = z0
                val lx = Tuning.laneX(l)
                while (cz <= z1) {
                    var cy = 0.9f
                    var skip = false
                    for (o in obs) {
                        if (o.lane != l) continue
                        val oc = o.z + o.kind.len / 2f
                        val half = o.kind.len / 2f + 1.2f
                        when (o.kind.response) {
                            Response.JUMP -> {
                                val span = v * Tuning.JUMP_T * 0.5f
                                val d = (cz - oc) / span
                                if (abs(d) < 1f) cy = max(cy, 0.9f + (Tuning.JUMP_H + o.kind.clearHeight * 0.3f) * (1f - d * d))
                            }
                            Response.SLIDE -> if (abs(cz - oc) < half) cy = 0.45f
                            else -> if (abs(cz - oc) < half + 1f) skip = true
                        }
                    }
                    if (!skip) cs.add(Coin(lx, cy, cz, cz * 0.37f))
                    cz += 2.4f
                }
            }
        }
        return Built(obs, cs, ps, seq)
    }

    // ------------------------------------------------------------------ hazards (shared by bot, validator and tutorial)
    /** Time until the gap between runner centre and [edgeDist] ahead shrinks to [target], accounting for oncoming activation. */
    private fun timeToGap(o: Obstacle, gap0: Float, target: Float, v: Float, edgeOffset: Float, sRef: Float): Float {
        if (!o.oncoming) return (gap0 - target) / v
        val vc = -o.vz
        val frontGap = o.z - sRef  // activation is decided by the car's front
        val activeNow = o.active && sRef == s || frontGap <= Tuning.ONCOMING_ACTIVATE
        if (activeNow) return (gap0 - target) / (v + vc)
        val tA = (frontGap - Tuning.ONCOMING_ACTIVATE) / v
        val gapAtA = gap0 - v * tA
        return if (gapAtA <= target) (gap0 - target) / v else tA + (gapAtA - target) / (v + vc)
    }

    fun hazardOf(o: Obstacle, sRef: Float, v: Float, ignoreState: Boolean = false): Hazard? {
        if (!ignoreState && !o.blocking) return null
        val near = o.z + Tuning.FORGIVE_Z - sRef
        val far = o.z + o.kind.len - Tuning.FORGIVE_Z - sRef
        val tEnter = timeToGap(o, near, Tuning.RUNNER_HZ, v, 0f, sRef)
        val tExit = timeToGap(o, far, -Tuning.RUNNER_HZ, v, 0f, sRef)
        if (tExit < 0f) return null
        val shots = if (o.isGlass) ceil((o.hp.coerceAtLeast(0.01f)) / 1f - 1e-4f).toInt().coerceAtLeast(1) else 0
        val tVis = if (o.isGlass) (o.z - sRef - Tuning.TARGET_RANGE) / v else 0f
        return Hazard(if (o.moving) -1 else o.lane, o.kind.response, tEnter, tExit, o.kind.clearHeight, shots, tVis, o)
    }

    /** All hazards ahead of the runner, for the planner/bot and the QA overlay. */
    fun hazardsAhead(): List<Hazard> = obstacles.mapNotNull { if (it.z - s < Tuning.VIEW_DIST) hazardOf(it, s, speed) else null }

    /** Lane occupancy of the next pattern row ahead (for the debug overlay). */
    fun laneOccupancy(): String {
        val ahead = obstacles.filter { it.blocking && it.z > s }.minByOrNull { it.z } ?: return "..."
        val row = obstacles.filter { it.blocking && abs(it.z - ahead.z) < 1f }
        return (0..2).joinToString("") { l -> if (row.any { it.lane == l || it.moving }) "X" else "." }
    }

    /** Builds the hazards a fresh runner would face for [p] at speed [v] (used by pattern validation tests). */
    fun hazardsForPattern(p: Pattern, v: Float, lead: Float): List<Hazard> {
        val b = buildEntities(p, s + lead * v, v)
        return b.obstacles.mapNotNull { hazardOf(it, s, v, ignoreState = true) }
    }
}
