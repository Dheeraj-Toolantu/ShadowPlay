package com.glassbreaker.core

import kotlin.math.ceil

/**
 * Perfect-information bot that drives a [RunSim] through the same input API as a player
 * (swipes + glass shots). It replans with [Fairness.plan] every few frames. Used by the automated
 * survival tests to prove that generated runs stay survivable, and usable as an attract-mode demo.
 */
class AutoPilot(private val sim: RunSim) {
    private var replanT = 0f
    private var steps: MutableList<PlanStep> = ArrayList()
    private var clock = 0f
    var planFailures = 0; private set
    /** When false the pilot still steers but never fires (used for screenshots). */
    var fire = true

    fun update(dt: Float) {
        val scaled = dt * sim.timeScale
        clock += scaled
        replanT -= scaled
        if (replanT <= 0f) { replan(); replanT = 0.08f }
        val due = steps.filter { it.time <= clock + 1e-4f }
        for (st in due) sim.swipe(st.action)
        steps.removeAll(due)
        if (fire) shoot()
    }

    private fun replan() {
        val hz = sim.hazardsAhead()
        val curJump = if (sim.state == RunnerState.JUMP) -sim.jumpT else null
        val curSlide = if (sim.state == RunnerState.SLIDE) -sim.slideT else null
        val laneFree = (1f - sim.laneT) * Tuning.LANE_T
        val p = Fairness.plan(hz, sim.lane, laneFree, sim.bodyFreeIn, human = false, curJumpStart = curJump, curSlideStart = curSlide)
        if (p == null) { planFailures++; steps.clear(); return }
        steps = p.steps.map { PlanStep(it.time + clock, it.action) }.toMutableList()
    }

    private fun shoot() {
        if (!sim.canFire()) return
        val target = sim.obstacles.filter { it.isGlass && it.state == 0 && it.z - sim.s in 1.5f..Tuning.TARGET_RANGE }
            .filter { sim.pendingDamage(it) < it.hp - 1e-3f }
            .minWithOrNull(compareBy({ it.z }, { kotlin.math.abs(it.lane - sim.lane) })) ?: return
        sim.shoot(target)
    }

    companion object {
        fun shotsNeeded(o: Obstacle, damage: Float) = ceil(o.hp / damage - 1e-4f).toInt()
    }
}
