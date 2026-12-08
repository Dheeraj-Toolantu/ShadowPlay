package com.glassbreaker.core

import kotlin.math.abs
import kotlin.random.Random

/**
 * RunDifficultyDirector: controlled, staged escalation driven by active-run elapsed time.
 * Speed follows a smooth capped curve; spawn gaps shrink to a safe minimum; new pattern families
 * unlock per tier; reinforced glass becomes more likely late; recovery patterns follow intense ones.
 */
object Difficulty {
    val tierStarts = floatArrayOf(0f, 30f, 60f, 100f, 150f, 210f)
    val tierNames = arrayOf("WARM-UP", "TIER 2", "TIER 3", "TIER 4", "TIER 5", "ENDURANCE")
    private val curveT = floatArrayOf(0f, 30f, 60f, 100f, 150f, 210f, 330f, 480f)
    private val curveV = floatArrayOf(1.0f, 1.02f, 1.16f, 1.30f, 1.46f, 1.63f, 1.78f, Tuning.MAX_SPEED_MUL)
    private val gaps = floatArrayOf(1.75f, 1.55f, 1.4f, 1.3f, 1.2f, 1.12f)
    /** Never spawn patterns closer than this (seconds): covers a full jump + recovery + two lane changes. */
    const val MIN_GAP = 1.1f

    fun tier(t: Float): Int {
        var i = 0
        while (i + 1 < tierStarts.size && t >= tierStarts[i + 1]) i++
        return i
    }

    fun speedMul(t: Float): Float {
        if (t <= 0f) return curveV[0]
        for (i in 0 until curveT.size - 1) {
            if (t < curveT[i + 1]) {
                val k = (t - curveT[i]) / (curveT[i + 1] - curveT[i])
                val s = k * k * (3f - 2f * k)
                return curveV[i] + (curveV[i + 1] - curveV[i]) * s
            }
        }
        return curveV.last()
    }

    fun spawnGap(t: Float): Float = maxOf(MIN_GAP, gaps[tier(t)])

    /** Chance that a standard panel is upgraded to reinforced glass. */
    fun reinforcedChance(tier: Int) = floatArrayOf(0f, 0f, 0f, 0.08f, 0.16f, 0.26f)[tier]
}

class RunDifficultyDirector(seed: Long) {
    val rng = Random(seed)
    private var lastName = ""
    private var heavyStreak = 0
    var lastPattern: Pattern? = null; private set

    /** Picks the next pattern for [tier]; recovery patterns follow intense sequences. */
    fun next(tier: Int): Pattern {
        val forceRecovery = heavyStreak >= 2 || (lastPattern?.intensity ?: 0) >= 3 && rng.nextFloat() < 0.6f
        val pool = if (forceRecovery) PatternLibrary.recovery
        else PatternLibrary.all.filter { it.tier <= tier && it.name != lastName }
        var total = 0f
        val w = FloatArray(pool.size) { i ->
            val p = pool[i]
            val base = when {
                forceRecovery -> 1f
                p.intensity == 0 -> 0.5f
                p.tier == tier -> 3f
                p.tier == tier - 1 -> 1.6f
                else -> 0.8f
            }
            total += base; base
        }
        var r = rng.nextFloat() * total
        var pick = pool.last()
        for (i in pool.indices) { r -= w[i]; if (r <= 0f) { pick = pool[i]; break } }
        heavyStreak = if (pick.intensity >= 2) heavyStreak + 1 else 0
        lastName = pick.name
        lastPattern = pick
        return pick
    }
}

// ------------------------------------------------------------------------------ fairness

/** One obstacle as seen from the runner: times (s from now) at which it overlaps the runner's z extent. */
class Hazard(
    val lane: Int, val response: Response, val tEnter: Float, val tExit: Float, val clearH: Float,
    val shots: Int = 0, val tVisible: Float = 0f, val ref: Any? = null,
)

class PlanStep(val time: Float, val action: GestureType)

class Plan(val steps: List<PlanStep>, val lanes: IntArray)

/**
 * PatternFairnessValidator + planner. Groups body hazards into rows and runs a DP over lanes keeping
 * the earliest time the body is free (no jump/slide in progress). With [human] budgets it demands
 * timing tolerance, lane-change margins and recovery time, so validated sequences are humanly fair.
 * Glass (SHOOT) is handled by a separate shot-time budget because shooting does not occupy the body.
 */
object Fairness {
    private const val INF = Float.MAX_VALUE

    /** Full targeting window (from entering target range to impact) must fit the taps plus reaction and flight time. */
    fun shootBudgetOk(h: Hazard): Boolean = h.tEnter - h.tVisible >= h.shots * Tuning.HUMAN_TAP_GAP + Tuning.HUMAN_SHOOT_REACT

    fun plan(
        hazards: List<Hazard>, startLane: Int, laneFreeAt: Float = 0f, bodyFreeAt: Float = 0f, human: Boolean = false,
        curJumpStart: Float? = null, curSlideStart: Float? = null,
    ): Plan? {
        if (human && hazards.any { it.response == Response.SHOOT && !shootBudgetOk(it) }) return null
        val body = hazards.filter { it.response != Response.SHOOT && it.tExit > 0f }.sortedBy { it.tEnter }
        // group into rows of overlapping time intervals
        val rows = ArrayList<MutableList<Hazard>>()
        val ra = ArrayList<Float>()
        val rb = ArrayList<Float>()
        for (h in body) {
            if (rows.isNotEmpty() && h.tEnter <= rb.last() + 0.05f) {
                rows.last().add(h); rb[rb.size - 1] = maxOf(rb.last(), h.tExit)
            } else { rows.add(mutableListOf(h)); ra.add(h.tEnter); rb.add(h.tExit) }
        }
        val n = rows.size
        var best = FloatArray(3) { INF }
        best[startLane] = bodyFreeAt
        val parent = Array(n) { IntArray(3) { -1 } }
        val actT = Array(n) { FloatArray(3) { -1f } }
        val actK = Array(n) { IntArray(3) }  // 0 none, 1 jump, 2 slide
        val chgT = Array(n) { FloatArray(3) }
        val rec = if (human) Tuning.HUMAN_RECOVERY else 0.02f
        val tol = if (human) Tuning.HUMAN_TIMING_TOL else 0f
        val laneMargin = if (human) Tuning.HUMAN_LANE_MARGIN else 0.03f
        for (r in 0 until n) {
            val next = FloatArray(3) { INF }
            val prevEnd = if (r == 0) 0f else rb[r - 1]
            for (l0 in 0..2) {
                val bf0 = best[l0]
                if (bf0 == INF) continue
                for (l in 0..2) {
                    val changes = abs(l - l0)
                    val start = maxOf(prevEnd, if (r == 0) laneFreeAt else prevEnd)
                    if (changes > 0 && start + changes * Tuning.LANE_T + laneMargin > ra[r]) continue
                    // requirement in lane l
                    var jumpLo = -INF; var jumpHi = INF; var slideLo = -INF; var slideHi = INF
                    var needJump = false; var needSlide = false; var blocked = false
                    for (h in rows[r]) {
                        if (h.lane != l && h.lane != -1) continue
                        when (h.response) {
                            Response.LANE -> blocked = true
                            Response.JUMP -> {
                                val ph = Tuning.jumpClearPhase(h.clearH)
                                if (ph == null) blocked = true else {
                                    needJump = true
                                    jumpLo = maxOf(jumpLo, h.tExit - ph.second * Tuning.JUMP_T)
                                    jumpHi = minOf(jumpHi, h.tEnter - ph.first * Tuning.JUMP_T)
                                }
                            }
                            Response.SLIDE -> {
                                needSlide = true
                                slideLo = maxOf(slideLo, h.tExit - Tuning.SLIDE_T)
                                slideHi = minOf(slideHi, h.tEnter - 0.05f)
                            }
                            Response.SHOOT -> {}
                        }
                    }
                    if (blocked || (needJump && needSlide)) continue
                    var bf = bf0
                    var at = -1f
                    var ak = 0
                    if (needJump) {
                        val cj = curJumpStart
                        if (cj != null && cj >= jumpLo - 1e-4f && cj <= jumpHi + 1e-4f && r == 0) { at = cj; ak = 0 }
                        else {
                            val ts = maxOf(jumpLo, if (bf0 > 0f || r > 0) bf0 + rec else bf0)
                            if (ts > jumpHi - tol) continue
                            at = ts; ak = 1; bf = ts + Tuning.JUMP_T
                        }
                    } else if (needSlide) {
                        val cs = curSlideStart
                        if (cs != null && cs >= slideLo - 1e-4f && cs <= slideHi + 1e-4f && r == 0) { at = cs; ak = 0 }
                        else {
                            val ts = maxOf(slideLo, if (bf0 > 0f || r > 0) bf0 + rec else bf0)
                            if (ts > slideHi - tol) continue
                            at = ts; ak = 2; bf = ts + Tuning.SLIDE_T
                        }
                    }
                    if (bf < next[l]) {
                        next[l] = bf; parent[r][l] = l0; actT[r][l] = at; actK[r][l] = ak
                        chgT[r][l] = start + 0.01f
                    }
                }
            }
            best = next
            if (best.all { it == INF }) return null
        }
        // reconstruct
        var lane = (0..2).minByOrNull { best[it] }!!
        if (n == 0) return Plan(emptyList(), IntArray(0))
        val lanes = IntArray(n)
        val steps = ArrayList<PlanStep>()
        for (r in n - 1 downTo 0) {
            lanes[r] = lane
            val l0 = parent[r][lane]
            when (actK[r][lane]) {
                1 -> steps.add(PlanStep(actT[r][lane], GestureType.SWIPE_UP))
                2 -> steps.add(PlanStep(actT[r][lane], GestureType.SWIPE_DOWN))
            }
            val d = lane - l0
            for (i in 0 until abs(d)) steps.add(PlanStep(chgT[r][lane] + i * Tuning.LANE_T * 1.05f, if (d > 0) GestureType.SWIPE_RIGHT else GestureType.SWIPE_LEFT))
            lane = l0
        }
        steps.sortBy { it.time }
        return Plan(steps, lanes)
    }

    /** True when the hazards can be survived from every starting lane with the body free. */
    fun validFromAnyLane(hazards: List<Hazard>, human: Boolean = true) = (0..2).all { plan(hazards, it, human = human) != null }
}
