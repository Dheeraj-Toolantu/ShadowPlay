package com.shadowplay.core

/** Terrain of one grid cell. */
enum class Tile {
    /** Empty sky: never walkable. */
    VOID,
    /** Solid stone floor. */
    FLOOR,
    /** Shadow-receptive mist over a gap: walkable only while a shadow covers it. */
    ZONE
}

enum class CasterKind { PILLAR, BLOCK, WALL, OBELISK }

data class Cell(val x: Int, val y: Int)

/**
 * A shadow-casting object. Its footprint is a w x d rectangle centred in its cell.
 * Movable casters snap between [sockets]; rotating casters swap w/d when tapped.
 */
data class CasterDef(
    val x: Int,
    val y: Int,
    val height: Float,
    val w: Float,
    val d: Float,
    val kind: CasterKind,
    val sockets: List<Cell>,
    val rotates: Boolean,
) {
    val movable get() = sockets.size > 1
}

sealed class StarRule {
    abstract val label: String
    data class MaxMoves(val moves: Int) : StarRule() { override val label = "Finish in $moves moves or fewer" }
    data class MaxTime(val seconds: Int) : StarRule() { override val label = "Finish within $seconds seconds" }
    object AllStars : StarRule() { override val label = "Collect every star" }
}

/** Authored, immutable level definition (data-driven, parsed from assets/levels.txt). */
class LevelDef(
    val id: String,
    val number: Int,
    val name: String,
    val tip: String,
    val width: Int,
    val height: Int,
    val tiles: Array<Tile>,
    val spawn: Cell,
    val goal: Cell,
    val stars: List<Cell>,
    val casters: List<CasterDef>,
    val lightHeight: Float,
    val lightStartQ: Pair<Int, Int>,
    /** Light bounds: union of rectangles in quarter-cell units (minX, minY, maxX, maxY). */
    val boundsQ: List<IntArray>,
    val starRules: List<StarRule>,
) {
    fun tile(x: Int, y: Int): Tile = if (x < 0 || y < 0 || x >= width || y >= height) Tile.VOID else tiles[y * width + x]
    fun inside(x: Int, y: Int) = x in 0 until width && y in 0 until height

    /** Clamp a light position (grid units) to the nearest point of the allowed bounds. */
    fun clampLight(x: Float, y: Float): Pair<Float, Float> {
        var best = Pair(x, y)
        var bestD = Float.MAX_VALUE
        for (r in boundsQ) {
            val cx = x.coerceIn(r[0] / 4f, r[2] / 4f)
            val cy = y.coerceIn(r[1] / 4f, r[3] / 4f)
            val d = (cx - x) * (cx - x) + (cy - y) * (cy - y)
            if (d < bestD) { bestD = d; best = Pair(cx, cy) }
        }
        return best
    }

    /** Snap to the quarter-cell grid inside bounds (deterministic shadows after release). */
    fun snapLightQ(x: Float, y: Float): Pair<Int, Int> {
        val (cx, cy) = clampLight(x, y)
        val q = clampLight(Math.round(cx * 4f) / 4f, Math.round(cy * 4f) / 4f)
        return Pair(Math.round(q.first * 4f), Math.round(q.second * 4f))
    }

    fun inBoundsQ(qx: Int, qy: Int) = boundsQ.any { qx in it[0]..it[2] && qy in it[1]..it[3] }
}

/** Parses the plain-text level format. See assets/levels.txt for documentation. */
object LevelParser {

    fun parseAll(text: String): List<LevelDef> {
        val out = ArrayList<LevelDef>()
        val lines = text.lines()
        var i = 0
        while (i < lines.size) {
            val line = lines[i].substringBefore('#').trim()
            if (line.startsWith("level ")) {
                val block = ArrayList<String>()
                block.add(line)
                i++
                while (i < lines.size && lines[i].trim() != "endlevel") {
                    block.add(lines[i]); i++
                }
                out.add(parseLevel(block, out.size + 1))
            }
            i++
        }
        return out
    }

    private fun parseLevel(block: List<String>, number: Int): LevelDef {
        val header = block[0].removePrefix("level ").split("|")
        val id = header[0].trim()
        val name = header.getOrElse(1) { id }.trim()
        var tip = ""
        var lightH = 3f
        var lightStart = Pair(0, 0)
        val bounds = ArrayList<IntArray>()
        val rules = ArrayList<StarRule>()
        val mapRows = ArrayList<String>()
        val casterLines = ArrayList<String>()
        var inMap = false
        for (raw in block.drop(1)) {
            if (inMap) {
                if (raw.trim() == "endmap") { inMap = false; continue }
                mapRows.add(raw.trimEnd()); continue
            }
            val line = raw.substringBefore("//").trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val key = line.substringBefore(' ')
            val rest = line.substringAfter(' ', "").trim()
            when (key) {
                "tip" -> tip = rest
                "height" -> lightH = rest.toFloat()
                "light" -> { val p = rest.split(Regex("\\s+")).map { q(it) }; lightStart = Pair(p[0], p[1]) }
                "bounds" -> bounds.add(rest.split(Regex("\\s+")).map { q(it) }.toIntArray())
                "rule" -> rules.add(parseRule(rest))
                "map" -> inMap = true
                "caster" -> casterLines.add(rest)
                else -> error("Level $id: unknown key '$key'")
            }
        }
        val h = mapRows.size
        val w = mapRows.maxOf { it.length }
        val tiles = Array(w * h) { Tile.VOID }
        var spawn: Cell? = null
        var goal: Cell? = null
        val stars = ArrayList<Cell>()
        for (y in 0 until h) for (x in 0 until w) {
            val c = mapRows[y].getOrElse(x) { '.' }
            tiles[y * w + x] = when (c) {
                '#', 'S', 'G', '*' -> Tile.FLOOR
                '~', '+' -> Tile.ZONE
                else -> Tile.VOID
            }
            when (c) {
                'S' -> spawn = Cell(x, y)
                'G' -> goal = Cell(x, y)
                '*', '+' -> stars.add(Cell(x, y))
            }
        }
        val casters = casterLines.map { parseCaster(it) }
        return LevelDef(
            id = id, number = number, name = name, tip = tip, width = w, height = h, tiles = tiles,
            spawn = spawn ?: error("Level $id: missing spawn S"),
            goal = goal ?: error("Level $id: missing goal G"),
            stars = stars, casters = casters, lightHeight = lightH, lightStartQ = lightStart,
            boundsQ = bounds, starRules = rules,
        )
    }

    /** Grid units -> quarter units. */
    private fun q(s: String): Int = Math.round(s.toFloat() * 4f)

    private fun parseRule(s: String): StarRule {
        val p = s.split(Regex("\\s+"))
        return when (p[0]) {
            "moves" -> StarRule.MaxMoves(p[1].toInt())
            "time" -> StarRule.MaxTime(p[1].toInt())
            "allstars" -> StarRule.AllStars
            else -> error("unknown rule $s")
        }
    }

    private fun parseCaster(s: String): CasterDef {
        val parts = s.split(Regex("\\s+"))
        val x = parts[0].toInt()
        val y = parts[1].toInt()
        var height = 2f
        var kind = CasterKind.PILLAR
        var w = 0.7f
        var d = 0.7f
        var rotates = false
        var sockets = listOf(Cell(x, y))
        for (p in parts.drop(2)) {
            val k = p.substringBefore('=')
            val v = p.substringAfter('=', "")
            when (k) {
                "h" -> height = v.toFloat()
                "w" -> w = v.toFloat()
                "d" -> d = v.toFloat()
                "type" -> kind = CasterKind.valueOf(v.uppercase())
                "rotate" -> rotates = true
                "sockets" -> sockets = v.split(';').map { c -> c.split(',').let { Cell(it[0].toInt(), it[1].toInt()) } }
                else -> error("unknown caster attribute $p")
            }
        }
        if (Cell(x, y) !in sockets) sockets = listOf(Cell(x, y)) + sockets
        return CasterDef(x, y, height, w, d, kind, sockets, rotates)
    }
}
