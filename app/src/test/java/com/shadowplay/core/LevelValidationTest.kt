package com.shadowplay.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Automated level validation (spec section 17): every authored level must have a spawn and goal,
 * valid light bounds, no caster inside the light bounds, must NOT be solved by the initial state,
 * must be solvable, and every collectible star must be reachable.
 */
class LevelValidationTest {

    private val levels: List<LevelDef> by lazy {
        val text = java.io.File("src/main/assets/levels.txt").readText()
        LevelParser.parseAll(text)
    }

    @Test
    fun campaignHasTwentyLevels() {
        assertEquals(20, levels.size)
        assertEquals(20, levels.map { it.id }.toSet().size)
    }

    @Test
    fun everyLevelIsWellFormedAndSolvable() {
        val report = StringBuilder()
        val errors = ArrayList<String>()
        for (lv in levels) {
            fun check(ok: Boolean, msg: String) { if (!ok) errors.add("${lv.id}: $msg") }
            check(lv.boundsQ.isNotEmpty(), "no light bounds")
            for (b in lv.boundsQ) check(b[0] <= b[2] && b[1] <= b[3], "bounds inverted")
            val (sx, sy) = lv.lightStartQ
            check(lv.inBoundsQ(sx, sy), "light start outside bounds")
            check(lv.casters.all { it.height < lv.lightHeight - 0.4f }, "caster too tall for light")
            check(lv.tile(lv.spawn.x, lv.spawn.y) == Tile.FLOOR, "spawn not on floor")
            check(lv.tile(lv.goal.x, lv.goal.y) == Tile.FLOOR, "goal not on floor")
            for (c in lv.casters) for (s in c.sockets) {
                check(lv.tile(s.x, s.y) == Tile.FLOOR, "caster socket $s not on floor")
                check(!(s == lv.spawn || s == lv.goal || s in lv.stars), "caster socket $s on spawn/goal/star")
                for (b in lv.boundsQ) {
                    val inBounds = (s.x * 4 + 2) in (b[0] - 2)..(b[2] + 2) && (s.y * 4 + 2) in (b[1] - 2)..(b[3] + 2)
                    check(!inBounds, "caster socket $s inside light bounds")
                }
            }
            val start = PuzzleConfig.initial(lv)
            val f0 = ShadowField(lv, start)
            report.append("${lv.id} ${lv.name}\n").append(render(lv, f0))
            check(f0.walkable(lv.spawn), "spawn not walkable")
            check(f0.component(lv.goal) != f0.component(lv.spawn), "already solved at start")
            val solver = Solver(lv)
            val plan = solver.solve(start, lv.spawn, exploreAll = true)
            check(plan != null, "NOT SOLVABLE (states=${solver.statesExplored})")
            for (s in lv.stars) check(s in solver.reachableCells, "star $s unreachable")
            if (plan == null) continue
            for (r in lv.starRules) if (r is StarRule.MaxMoves) {
                check(r.moves >= plan.estimatedMoves, "move rule ${r.moves} < plan ${plan.estimatedMoves}")
            }
            report.append("    steps=${plan.steps.size} moves~${plan.estimatedMoves} states=${solver.statesExplored}\n")
            for (st in plan.steps) {
                report.append("    at ${st.standAt} -> ${st.action}\n")
            }
        }
        println(report)
        println("ERRORS:\n" + errors.joinToString("\n"))
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }

    private fun render(lv: LevelDef, f: ShadowField): String {
        val sb = StringBuilder()
        for (y in 0 until lv.height) {
            sb.append("    ")
            for (x in 0 until lv.width) {
                val c = Cell(x, y)
                sb.append(
                    when {
                        c == lv.spawn -> 'S'
                        c == lv.goal -> 'G'
                        c in f.casterCells -> 'P'
                        lv.tile(x, y) == Tile.ZONE && f.walkable(x, y) -> '='
                        lv.tile(x, y) == Tile.ZONE -> '~'
                        lv.tile(x, y) == Tile.FLOOR -> '#'
                        else -> '.'
                    }
                )
            }
            sb.append('\n')
        }
        return sb.toString()
    }
}
