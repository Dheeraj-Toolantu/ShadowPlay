package com.shadowplay.core

sealed class PuzzleAction {
    data class MoveLight(val qx: Int, val qy: Int) : PuzzleAction()
    data class MoveCaster(val caster: Int, val socket: Int) : PuzzleAction()
    data class RotateCaster(val caster: Int) : PuzzleAction()
}

/** One solution step: walk to [standAt] (if not already there) and then perform [action]. */
data class PlanStep(val standAt: Cell, val action: PuzzleAction)

class Plan(val steps: List<PlanStep>, val estimatedMoves: Int)

/**
 * Breadth-first puzzle solver. Search state = (puzzle configuration, connected walkable region
 * holding the explorer). Walking inside a region is free; every light / caster change is an edge.
 * Used by the automated level validation tests and by the in-game Hint button.
 *
 * The light is searched on a half-cell lattice (a subset of the quarter-cell snap grid the player
 * can reach), so any plan found is executable in game.
 */
class Solver(private val level: LevelDef, private val lightStepQ: Int = 2, private val maxStates: Int = 400_000) {

    private val fields = HashMap<PuzzleConfig, ShadowField>()
    private val compCells = HashMap<PuzzleConfig, Array<List<Cell>>>()

    fun field(cfg: PuzzleConfig): ShadowField = fields.getOrPut(cfg) { ShadowField(level, cfg) }

    private fun cellsOf(cfg: PuzzleConfig, comp: Int): List<Cell> {
        val arr = compCells.getOrPut(cfg) {
            val labels = field(cfg).components()
            val n = (labels.maxOrNull() ?: -1) + 1
            val lists = Array(n) { ArrayList<Cell>() }
            for (i in labels.indices) if (labels[i] >= 0) lists[labels[i]].add(Cell(i % level.width, i / level.width))
            Array(n) { lists[it] as List<Cell> }
        }
        return arr[comp]
    }

    fun lightPositions(): List<Pair<Int, Int>> {
        val out = LinkedHashSet<Pair<Int, Int>>()
        for (b in level.boundsQ) {
            val xs = steps(b[0], b[2])
            val ys = steps(b[1], b[3])
            for (x in xs) for (y in ys) out.add(Pair(x, y))
        }
        return out.toList()
    }

    private fun steps(a: Int, b: Int): List<Int> {
        val out = ArrayList<Int>()
        var v = a
        while (v <= b) { out.add(v); v += lightStepQ }
        if (out.last() != b) out.add(b)
        return out
    }

    private data class Node(val cfg: PuzzleConfig, val comp: Int)
    private class Parent(val node: Node?, val step: PlanStep?)

    /** Everything the explorer can ever stand on from the initial state (for collectible validation). */
    var reachableCells: Set<Cell> = emptySet()
        private set
    var statesExplored = 0
        private set

    fun solve(start: PuzzleConfig, player: Cell, exploreAll: Boolean = false): Plan? {
        val f0 = field(start)
        val c0 = f0.component(player)
        if (c0 < 0) return null
        val startNode = Node(start, c0)
        val parents = HashMap<Node, Parent>()
        parents[startNode] = Parent(null, null)
        val queue = ArrayDeque<Node>()
        queue.add(startNode)
        val lights = lightPositions()
        val reach = HashSet<Cell>()
        var found: Node? = null
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val f = field(node.cfg)
            val cells = cellsOf(node.cfg, node.comp)
            reach.addAll(cells)
            if (f.component(level.goal) == node.comp) {
                if (found == null) found = node
                if (!exploreAll) break
                continue
            }
            if (parents.size > maxStates) break
            // Prefer the cell the explorer is already standing on: makes hints less fussy.
            val anchor = parents[node]?.step?.standAt ?: player
            val ordered = if (anchor in cells) listOf(anchor) + cells.filter { it != anchor } else cells
            for (action in actions(node.cfg, lights)) {
                val cfg2 = apply(node.cfg, action)
                if (cfg2 == node.cfg) continue
                val f2 = field(cfg2)
                val occupiedAfter = if (action is PuzzleAction.MoveLight) null else f2.casterCells.toSet()
                val seen = HashSet<Int>()
                for (c in ordered) {
                    if (occupiedAfter != null && c in occupiedAfter) continue
                    val comp2 = f2.component(c)
                    if (comp2 < 0 || !seen.add(comp2)) continue
                    val n2 = Node(cfg2, comp2)
                    if (n2 !in parents) {
                        parents[n2] = Parent(node, PlanStep(c, action))
                        queue.add(n2)
                    }
                }
            }
        }
        statesExplored = parents.size
        reachableCells = reach
        val end = found ?: return null
        val steps = ArrayList<PlanStep>()
        var n: Node? = end
        while (n != null) {
            val p = parents[n]!!
            p.step?.let { steps.add(it) }
            n = p.node
        }
        steps.reverse()
        var pos = player
        var moves = 0
        for (s in steps) {
            if (s.standAt != pos) { moves++; pos = s.standAt }
            moves++
        }
        moves++ // final walk to the portal
        return Plan(steps, moves)
    }

    private fun actions(cfg: PuzzleConfig, lights: List<Pair<Int, Int>>): List<PuzzleAction> {
        val out = ArrayList<PuzzleAction>()
        for ((x, y) in lights) if (x != cfg.lqx || y != cfg.lqy) out.add(PuzzleAction.MoveLight(x, y))
        val occupied = level.casters.mapIndexed { i, c -> c.sockets[cfg.socket[i]] }
        level.casters.forEachIndexed { i, c ->
            if (c.movable) c.sockets.forEachIndexed { si, cell ->
                if (si != cfg.socket[i] && cell !in occupied) out.add(PuzzleAction.MoveCaster(i, si))
            }
            if (c.rotates) out.add(PuzzleAction.RotateCaster(i))
        }
        return out
    }

    companion object {
        fun apply(cfg: PuzzleConfig, a: PuzzleAction): PuzzleConfig = when (a) {
            is PuzzleAction.MoveLight -> cfg.copy(lqx = a.qx, lqy = a.qy)
            is PuzzleAction.MoveCaster -> cfg.copy(socket = cfg.socket.toMutableList().also { it[a.caster] = a.socket })
            is PuzzleAction.RotateCaster -> cfg.copy(rot = cfg.rot.toMutableList().also { it[a.caster] = 1 - it[a.caster] })
        }
    }
}
