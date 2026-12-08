package com.shadowplay.game

import com.shadowplay.core.Cell
import com.shadowplay.core.LevelDef
import com.shadowplay.core.PuzzleConfig
import com.shadowplay.core.ShadowField
import com.shadowplay.core.StarRule
import com.shadowplay.core.Tile

/** Mutable state of one level attempt. Pure logic: rendering and animation live in GameScreen. */
class Session(val level: LevelDef) {
    var cfg = PuzzleConfig.initial(level)
        private set
    var field = ShadowField(level, cfg)
        private set
    var player = level.spawn
    var checkpoint = level.spawn
    val collected = HashSet<Int>()
    var moves = 0
    var time = 0f
    var finished = false
    private val undoStack = ArrayDeque<Snapshot>()

    private class Snapshot(val cfg: PuzzleConfig, val player: Cell, val checkpoint: Cell)

    class Change(val newBridgeCells: List<Cell>, val lostSupport: Boolean)

    val canUndo get() = undoStack.isNotEmpty()

    /** Applies a new configuration (light / caster change). Counts a move and records undo. */
    fun apply(next: PuzzleConfig): Change? {
        if (next == cfg) return null
        undoStack.addLast(Snapshot(cfg, player, checkpoint))
        if (undoStack.size > 50) undoStack.removeFirst()
        moves++
        return setConfig(next)
    }

    private fun setConfig(next: PuzzleConfig): Change {
        val before = field
        cfg = next
        field = ShadowField(level, cfg)
        val fresh = ArrayList<Cell>()
        for (y in 0 until level.height) for (x in 0 until level.width) {
            val i = y * level.width + x
            if (field.shadowCells[i] && !before.shadowCells[i]) fresh.add(Cell(x, y))
        }
        return Change(fresh, !field.walkable(player))
    }

    fun undo(): Change? {
        val s = undoStack.removeLastOrNull() ?: return null
        val ch = setConfig(s.cfg)
        if (!field.walkable(player)) { player = s.player; checkpoint = s.checkpoint }
        return Change(ch.newBridgeCells, false)
    }

    /** Explorer arrived on [c] while walking. Returns index of a newly collected star or -1. */
    fun arrive(c: Cell): Int {
        player = c
        if (level.tile(c.x, c.y) == Tile.FLOOR) checkpoint = c
        val idx = level.stars.indexOf(c)
        if (idx >= 0 && collected.add(idx)) return idx
        return -1
    }

    fun respawn() {
        player = if (field.walkable(checkpoint)) checkpoint else level.spawn
    }

    fun atGoal() = player == level.goal

    /** Stars earned: 1 for completion + one per satisfied rule. */
    fun evaluate(): List<Boolean> {
        val res = ArrayList<Boolean>()
        res.add(true)
        for (r in level.starRules) res.add(
            when (r) {
                is StarRule.MaxMoves -> moves <= r.moves
                is StarRule.MaxTime -> time <= r.seconds
                StarRule.AllStars -> collected.size == level.stars.size
            }
        )
        while (res.size < 3) res.add(true)
        return res.take(3)
    }
}
