package com.shadowplay.core

/**
 * Puzzle configuration that affects shadows: light position (quarter-cell units, snapped),
 * current socket index of every caster and rotation (0/1) of every caster.
 */
data class PuzzleConfig(val lqx: Int, val lqy: Int, val socket: List<Int>, val rot: List<Int>) {
    val lightX get() = lqx / 4f
    val lightY get() = lqy / 4f

    companion object {
        fun initial(level: LevelDef) = PuzzleConfig(
            level.lightStartQ.first, level.lightStartQ.second,
            level.casters.map { c -> c.sockets.indexOf(Cell(c.x, c.y)) }, level.casters.map { 0 },
        )
    }
}

/**
 * Deterministic shadow projection + walkability for one configuration.
 *
 * Each caster is a box (footprint w x d, height h). Its 4 top corners are projected from the
 * point light onto the ground plane with a ray-plane intersection; the shadow silhouette is the
 * convex hull of footprint + projected corners. A shadow-zone cell becomes a solid platform only
 * when its centre and at least 7 of 9 sample points are covered (minimum-width threshold), so
 * slivers never become walkable.
 */
class ShadowField(val level: LevelDef, val lightX: Float, val lightY: Float, val socket: List<Int>, val rot: List<Int>) {

    constructor(level: LevelDef, cfg: PuzzleConfig) : this(level, cfg.lightX, cfg.lightY, cfg.socket, cfg.rot)

    val casterCells: List<Cell> = level.casters.mapIndexed { i, c -> c.sockets[socket[i]] }
    val polygons: List<List<V2>>
    private val walk = BooleanArray(level.width * level.height)
    /** Zone cells that are currently solid shadow. */
    val shadowCells = BooleanArray(level.width * level.height)
    private var comp: IntArray? = null

    init {
        val hl = level.lightHeight
        polygons = level.casters.mapIndexed { i, c ->
            val cell = casterCells[i]
            val cx = cell.x + 0.5f
            val cy = cell.y + 0.5f
            val (w, d) = if (rot[i] == 1) Pair(c.d, c.w) else Pair(c.w, c.d)
            val pts = ArrayList<V2>(8)
            val k = hl / (hl - c.height).coerceAtLeast(0.05f)
            for (sx in floatArrayOf(-0.5f, 0.5f)) for (sy in floatArrayOf(-0.5f, 0.5f)) {
                val bx = cx + sx * w
                val by = cy + sy * d
                pts.add(V2(bx, by))
                pts.add(V2(lightX + (bx - lightX) * k, lightY + (by - lightY) * k))
            }
            Geometry.convexHull(pts)
        }
        val occupied = HashSet(casterCells)
        for (y in 0 until level.height) for (x in 0 until level.width) {
            val t = level.tile(x, y)
            val idx = y * level.width + x
            when (t) {
                Tile.FLOOR -> walk[idx] = Cell(x, y) !in occupied
                Tile.ZONE -> {
                    val solid = coveredEnough(x, y)
                    shadowCells[idx] = solid
                    walk[idx] = solid
                }
                Tile.VOID -> {}
            }
        }
    }

    private fun covered(px: Float, py: Float) = polygons.any { Geometry.insideConvex(it, px, py) }

    private fun coveredEnough(x: Int, y: Int): Boolean {
        if (!covered(x + 0.5f, y + 0.5f)) return false
        var n = 0
        for (sx in SAMPLES) for (sy in SAMPLES) if (covered(x + sx, y + sy)) n++
        return n >= 7
    }

    fun walkable(x: Int, y: Int) = level.inside(x, y) && walk[y * level.width + x]
    fun walkable(c: Cell) = walkable(c.x, c.y)

    /** Connected-component label per cell (-1 when not walkable). */
    fun components(): IntArray {
        comp?.let { return it }
        val w = level.width
        val labels = IntArray(w * level.height) { -1 }
        var next = 0
        val queue = IntArray(w * level.height)
        for (start in labels.indices) {
            if (!walk[start] || labels[start] >= 0) continue
            var head = 0
            var tail = 0
            queue[tail++] = start
            labels[start] = next
            while (head < tail) {
                val cur = queue[head++]
                val cx = cur % w
                val cy = cur / w
                for (dir in DIRS) {
                    val nx = cx + dir[0]
                    val ny = cy + dir[1]
                    if (!level.inside(nx, ny)) continue
                    val ni = ny * w + nx
                    if (walk[ni] && labels[ni] < 0) { labels[ni] = next; queue[tail++] = ni }
                }
            }
            next++
        }
        comp = labels
        return labels
    }

    fun component(c: Cell): Int = if (!level.inside(c.x, c.y)) -1 else components()[c.y * level.width + c.x]

    /** Shortest 4-connected path over walkable cells, including start and end, or null. */
    fun path(from: Cell, to: Cell): List<Cell>? {
        if (!walkable(to) || !walkable(from)) return null
        if (from == to) return listOf(from)
        val w = level.width
        val prev = IntArray(w * level.height) { -2 }
        val queue = IntArray(w * level.height)
        var head = 0
        var tail = 0
        val s = from.y * w + from.x
        val t = to.y * w + to.x
        queue[tail++] = s
        prev[s] = -1
        while (head < tail) {
            val cur = queue[head++]
            if (cur == t) break
            val cx = cur % w
            val cy = cur / w
            for (dir in DIRS) {
                val nx = cx + dir[0]
                val ny = cy + dir[1]
                if (!walkable(nx, ny)) continue
                val ni = ny * w + nx
                if (prev[ni] == -2) { prev[ni] = cur; queue[tail++] = ni }
            }
        }
        if (prev[t] == -2) return null
        val out = ArrayList<Cell>()
        var c = t
        while (c != -1) { out.add(Cell(c % w, c / w)); c = prev[c] }
        return out.asReversed()
    }

    companion object {
        private val SAMPLES = floatArrayOf(0.15f, 0.5f, 0.85f)
        val DIRS = arrayOf(intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1))
    }
}
