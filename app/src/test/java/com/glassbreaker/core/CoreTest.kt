package com.glassbreaker.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {

    // ---------------------------------------------------------------- gestures (GB-06)
    @Test
    fun tapAndSwipesAreDistinguished() {
        val g = GestureRecognizer()
        g.down(100f, 500f, 0f)
        assertEquals(GestureType.NONE, g.move(105f, 503f, 0.05f))
        assertEquals(GestureType.TAP, g.up(106f, 502f, 0.12f))

        // swipe that starts on a glass panel stays a swipe and never also fires a tap
        g.down(360f, 600f, 1f)
        assertEquals(GestureType.NONE, g.move(360f, 580f, 1.02f))
        assertEquals(GestureType.SWIPE_UP, g.move(362f, 540f, 1.05f))
        assertEquals(GestureType.NONE, g.move(362f, 400f, 1.08f))
        assertEquals(GestureType.NONE, g.up(362f, 380f, 1.1f))

        // fast flick missed by move events is classified on release by dominant axis
        g.down(300f, 600f, 2f)
        assertEquals(GestureType.SWIPE_LEFT, g.up(220f, 630f, 2.06f))
        g.down(300f, 600f, 3f)
        assertEquals(GestureType.SWIPE_DOWN, g.up(320f, 700f, 3.06f))
        // long press without movement is not a tap
        g.down(300f, 600f, 4f)
        assertEquals(GestureType.NONE, g.up(301f, 601f, 4.9f))
    }

    // ---------------------------------------------------------------- difficulty (GB-08)
    @Test
    fun difficultyRisesSmoothlyWithinCaps() {
        var prev = 0f
        var t = 0f
        while (t < 900f) {
            val m = Difficulty.speedMul(t)
            assertTrue("speed must not decrease", m >= prev - 1e-5f)
            assertTrue("speed capped", m <= Tuning.MAX_SPEED_MUL + 1e-5f)
            assertTrue("gap above safe minimum", Difficulty.spawnGap(t) >= Difficulty.MIN_GAP)
            prev = m
            t += 0.5f
        }
        assertEquals(1.0f, Difficulty.speedMul(10f), 0.03f)
        assertTrue(Difficulty.speedMul(45f) in 1.05f..1.2f)
        assertTrue(Difficulty.speedMul(180f) in 1.5f..1.65f)
        assertEquals(5, Difficulty.tier(400f))
    }

    // ---------------------------------------------------------------- fairness (GB-09)
    @Test
    fun everyPatternIsHumanlyFairAtEverySpeed() {
        val sim = RunSim(RunConfig(seed = 1))
        val failures = ArrayList<String>()
        for (p in PatternLibrary.all) {
            var mul = Difficulty.speedMul(Difficulty.tierStarts[if (p.tier < Difficulty.tierStarts.size) p.tier else 0])
            while (mul <= Tuning.MAX_SPEED_MUL + 1e-4f) {
                val v = Tuning.BASE_SPEED * mul
                val hz = sim.hazardsForPattern(p, v, lead = 1.6f)
                for (lane in 0..2) if (Fairness.plan(hz, lane, human = true) == null) failures.add("${p.name} lane=$lane speed=${"%.2f".format(mul)}x")
                mul += 0.05f
            }
        }
        assertTrue("Unfair patterns:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun validatorRejectsImpossibleRows() {
        val sim = RunSim(RunConfig(seed = 2))
        val wall = Pattern("x", 0, 3, listOf(Row(0f, "TTT")))
        assertFalse(Fairness.validFromAnyLane(sim.hazardsForPattern(wall, 14f, 1.6f)))
        val tight = Pattern("y", 0, 3, listOf(Row(0f, "bbb"), Row(0.35f, "ooo")))
        assertFalse(Fairness.validFromAnyLane(sim.hazardsForPattern(tight, 14f, 1.6f)))
    }

    // ---------------------------------------------------------------- glass (GB-04, GB-05, GB-14)
    private fun placeGlass(sim: RunSim, type: GlassType, dz: Float): Obstacle {
        sim.obstacles.removeAll { true }
        sim.coins.clear()
        val o = Obstacle(99999, ObstacleKind.GLASS, sim.lane, Tuning.laneX(sim.lane), sim.s + dz, 0)
        o.glass = type; o.hp = type.hp; o.maxHp = type.hp
        sim.obstacles.add(o)
        return o
    }

    @Test
    fun reinforcedGlassShowsDamageStagesAndBreaksAtHitCount() {
        val sim = RunSim(RunConfig(seed = 3))
        val o = placeGlass(sim, GlassType.REINFORCED, 70f)
        val stages = ArrayList<Int>()
        repeat(3) {
            assertTrue(sim.shoot(o))
            var guard = 0
            while (sim.balls.isNotEmpty() && guard++ < 200) { sim.update(1 / 60f); if (o.z - sim.s < 40f) o.z += 40f }
            stages.add(o.damageStage)
        }
        assertEquals(1, stages[0])
        assertEquals(2, stages[1])
        assertTrue("broken after 3 hits", o.state != 0)
        assertEquals(1, sim.stats.glass)
    }

    @Test
    fun fireRateAndBallCapsAreRespected() {
        val sim = RunSim(RunConfig(seed = 4))
        val o = placeGlass(sim, GlassType.ARMOURED, 75f)
        o.hp = 1000f; o.maxHp = 1000f
        assertTrue(sim.shoot(o))
        assertFalse("fire interval", sim.shoot(o))
        var fired = 1
        repeat(200) { sim.update(1 / 60f); o.z = sim.s + 75f; if (sim.shoot(o)) fired++ ; assertTrue(sim.balls.count { it.alive } <= Tuning.MAX_BALLS) }
        assertTrue(fired in 10..40)
    }

    @Test
    fun runnerKeepsRunningWhileShooting() {
        val sim = RunSim(RunConfig(seed = 5))
        val o = placeGlass(sim, GlassType.STANDARD, 60f)
        val s0 = sim.s
        sim.shoot(o)
        repeat(60) { sim.update(1 / 60f) }
        assertTrue(sim.s - s0 > Tuning.BASE_SPEED * 0.4f)
        assertTrue(o.state != 0)
    }

    // ---------------------------------------------------------------- tutorial + survival (GB-01..03, GB-08..10)
    @Test
    fun tutorialCanBeCompletedWithoutMistakes() {
        val sim = RunSim(RunConfig(seed = 6, tutorial = true))
        val bot = AutoPilot(sim)
        var done = false
        var oops = 0
        var slowmo = 0
        var t = 0f
        while (t < 60f && !done) {
            bot.update(1 / 60f)
            sim.update(1 / 60f)
            for (e in sim.events) when (e.type) {
                EvType.TUTORIAL_DONE -> done = true
                EvType.TUTORIAL_OOPS -> oops++
                EvType.SLOWMO -> slowmo++
                else -> {}
            }
            t += 1 / 60f
        }
        assertTrue("tutorial finished", done)
        assertEquals("no tutorial collisions", 0, oops)
        assertTrue("3-break combo triggers slow motion", slowmo >= 1)
        assertTrue(sim.stats.bestCombo >= 3)
    }

    @Test
    fun botSurvivesLongRunsOnManySeeds() {
        val report = StringBuilder()
        val failures = ArrayList<String>()
        for (seed in 1L..10L) {
            val sim = RunSim(RunConfig(seed = seed))
            val bot = AutoPilot(sim)
            var t = 0f
            var maxSpeed = 0f
            val tiers = HashSet<Int>()
            while (sim.clock < 330f && !sim.over) {
                bot.update(1 / 60f)
                sim.update(1 / 60f)
                maxSpeed = maxOf(maxSpeed, sim.speed)
                tiers.add(sim.tier)
                t += 1 / 60f
            }
            report.append("seed=$seed clock=${"%.0f".format(sim.clock)}s dist=${sim.s.toInt()}m glass=${sim.stats.glass} coins=${sim.stats.coins} combo=${sim.stats.bestCombo} " +
                "near=${sim.stats.nearMiss} perfect=${sim.stats.perfect} score=${sim.stats.score} maxSpeed=${"%.1f".format(maxSpeed)} tiers=$tiers planFail=${bot.planFailures}\n")
            if (sim.over) failures.add("seed $seed crashed into ${sim.crashedInto?.kind} at ${sim.s.toInt()} m (pattern ${sim.lastPatternName})")
            else assertEquals(setOf(0, 1, 2, 3, 4, 5), tiers)
        }
        println(report)
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
}
