package com.shadowplay.game

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import com.shadowplay.core.CasterDef
import com.shadowplay.core.CasterKind
import com.shadowplay.core.LevelDef
import com.shadowplay.core.ShadowField
import com.shadowplay.core.Tile
import com.shadowplay.core.V2
import com.shadowplay.ui.Icon
import com.shadowplay.ui.Icons
import com.shadowplay.ui.Theme
import kotlin.math.sin

/** Isometric projection + painter for the puzzle board. */
class Board(val level: LevelDef) {
    var tw = 64f
    var ox = 0f
    var oy = 0f
    val th get() = tw * 0.5f
    val zh get() = tw * 0.62f

    private val p = Path()
    val surface = Path()
    val floorPath = Path()
    private val dash = DashPathEffect(floatArrayOf(8f, 8f), 0f)
    private val seeds = IntArray(level.width * level.height) { (it * 2654435761L % 1000).toInt() }

    fun sx(x: Float, y: Float) = ox + (x - y) * tw * 0.5f
    fun sy(x: Float, y: Float, z: Float = 0f) = oy + (x + y) * th * 0.5f - z * zh

    /** Ground-plane point under a screen position (z = [z]). */
    fun ground(px: Float, py: Float, z: Float = 0f): V2 {
        val u = (px - ox) / (tw * 0.5f)
        val v = (py + z * zh - oy) / (th * 0.5f)
        return V2((u + v) / 2f, (v - u) / 2f)
    }

    /** Fit everything (tiles, tall casters, the light's whole range) into the given screen rect. */
    fun fit(l: Float, t: Float, r: Float, b: Float) {
        tw = 1f; ox = 0f; oy = 0f
        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        fun add(x: Float, y: Float, z: Float) {
            val px = sx(x, y); val py = sy(x, y, z)
            minX = minOf(minX, px); maxX = maxOf(maxX, px); minY = minOf(minY, py); maxY = maxOf(maxY, py)
        }
        for (y in 0..level.height) for (x in 0..level.width) { add(x.toFloat(), y.toFloat(), 0f); add(x.toFloat(), y.toFloat(), -1.1f) }
        for (cst in level.casters) for (s in cst.sockets) add(s.x + 0.5f, s.y + 0.5f, cst.height + 0.6f)
        add(level.goal.x + 0.5f, level.goal.y + 0.5f, 2.3f)
        for (bq in level.boundsQ) {
            for (qx in intArrayOf(bq[0], bq[2])) for (qy in intArrayOf(bq[1], bq[3])) {
                add(qx / 4f, qy / 4f, level.lightHeight + 0.55f)
                add(qx / 4f, qy / 4f, -0.2f)
            }
        }
        val scale = minOf((r - l) / (maxX - minX), (b - t) / (maxY - minY)).coerceAtMost(150f)
        tw = scale
        ox = (l + r) / 2 - (minX + maxX) / 2 * scale
        oy = (t + b) / 2 - (minY + maxY) / 2 * scale
        surface.reset(); floorPath.reset()
        for (y in 0 until level.height) for (x in 0 until level.width) {
            val tile = level.tile(x, y)
            if (tile == Tile.VOID) continue
            rhombus(p, x.toFloat(), y.toFloat(), 0f)
            surface.addPath(p)
            if (tile == Tile.FLOOR) floorPath.addPath(p)
        }
    }

    fun rhombus(path: Path, x: Float, y: Float, z: Float, inset: Float = 0f) {
        path.reset()
        path.moveTo(sx(x + inset, y + inset), sy(x + inset, y + inset, z))
        path.lineTo(sx(x + 1 - inset, y + inset), sy(x + 1 - inset, y + inset, z))
        path.lineTo(sx(x + 1 - inset, y + 1 - inset), sy(x + 1 - inset, y + 1 - inset, z))
        path.lineTo(sx(x + inset, y + 1 - inset), sy(x + inset, y + 1 - inset, z))
        path.close()
    }

    private fun quad(x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float, x3: Float, y3: Float, z3: Float, x4: Float, y4: Float, z4: Float) {
        p.reset()
        p.moveTo(sx(x1, y1), sy(x1, y1, z1)); p.lineTo(sx(x2, y2), sy(x2, y2, z2))
        p.lineTo(sx(x3, y3), sy(x3, y3, z3)); p.lineTo(sx(x4, y4), sy(x4, y4, z4)); p.close()
    }

    // ------------------------------------------------------------------ terrain
    fun drawTerrain(c: Canvas, t: Float, lightX: Float, lightY: Float) {
        val f = Theme.fill
        val st = Theme.stroke
        val order = ArrayList<Int>()
        for (y in 0 until level.height) for (x in 0 until level.width) if (level.tile(x, y) != Tile.VOID) order.add(y * level.width + x)
        order.sortBy { (it % level.width) + it / level.width }
        for (idx in order) {
            val x = idx % level.width
            val y = idx / level.width
            val fx = x.toFloat(); val fy = y.toFloat()
            val tile = level.tile(x, y)
            val seed = seeds[idx]
            if (tile == Tile.FLOOR) {
                val depth = 0.42f
                val frontY = level.tile(x, y + 1) != Tile.FLOOR
                val frontX = level.tile(x + 1, y) != Tile.FLOOR
                // rocky underside for exposed edges (floating-island look)
                if (frontY || frontX) {
                    val drop = 0.9f + (seed % 40) / 60f
                    f.shader = LinearGradient(0f, sy(fx + 1, fy + 1, -depth), 0f, sy(fx + 1, fy + 1, -depth - drop), 0xFF2C1E58.toInt(), 0x00140A30, Shader.TileMode.CLAMP)
                    p.reset()
                    p.moveTo(sx(fx, fy + 1), sy(fx, fy + 1, -depth))
                    p.lineTo(sx(fx + 1, fy + 1), sy(fx + 1, fy + 1, -depth))
                    p.lineTo(sx(fx + 1, fy), sy(fx + 1, fy, -depth))
                    p.lineTo(sx(fx + 0.75f, fy + 0.6f), sy(fx + 0.75f, fy + 0.6f, -depth - drop * 0.6f))
                    p.lineTo(sx(fx + 0.6f, fy + 0.8f), sy(fx + 0.6f, fy + 0.8f, -depth - drop))
                    p.lineTo(sx(fx + 0.35f, fy + 0.85f), sy(fx + 0.35f, fy + 0.85f, -depth - drop * 0.55f))
                    p.close()
                    c.drawPath(p, f)
                    f.shader = null
                }
                if (frontY) {
                    quad(fx, fy + 1, 0f, fx + 1, fy + 1, 0f, fx + 1, fy + 1, -depth, fx, fy + 1, -depth)
                    f.shader = LinearGradient(0f, sy(fx, fy + 1, 0f), 0f, sy(fx, fy + 1, -depth), 0xFF6A5C9E.toInt(), 0xFF3E3170.toInt(), Shader.TileMode.CLAMP)
                    c.drawPath(p, f)
                    f.shader = null
                    st.strokeWidth = tw * 0.012f
                    st.color = 0x55241650
                    c.drawLine(sx(fx + 0.5f, fy + 1), sy(fx + 0.5f, fy + 1, 0f), sx(fx + 0.5f, fy + 1), sy(fx + 0.5f, fy + 1, -depth), st)
                }
                if (frontX) {
                    quad(fx + 1, fy, 0f, fx + 1, fy + 1, 0f, fx + 1, fy + 1, -depth, fx + 1, fy, -depth)
                    f.shader = LinearGradient(0f, sy(fx + 1, fy, 0f), 0f, sy(fx + 1, fy, -depth), 0xFF544784.toInt(), 0xFF30255E.toInt(), Shader.TileMode.CLAMP)
                    c.drawPath(p, f)
                    f.shader = null
                    st.strokeWidth = tw * 0.012f
                    st.color = 0x55241650
                    c.drawLine(sx(fx + 1, fy + 0.5f), sy(fx + 1, fy + 0.5f, 0f), sx(fx + 1, fy + 0.5f), sy(fx + 1, fy + 0.5f, -depth), st)
                }
                // top
                val base = Theme.lerpColor(0xFF7C71AC.toInt(), 0xFF9187C2.toInt(), (seed % 100) / 100f)
                rhombus(p, fx, fy, 0f)
                f.shader = LinearGradient(sx(fx, fy), sy(fx, fy), sx(fx + 1, fy + 1), sy(fx + 1, fy + 1), Theme.lerpColor(base, 0xFFFFFFFF.toInt(), 0.12f), Theme.shade(base, 0.85f), Shader.TileMode.CLAMP)
                c.drawPath(p, f)
                f.shader = null
                // bevel
                rhombus(p, fx, fy, 0f, 0.06f)
                st.strokeWidth = tw * 0.014f
                st.color = 0x40FFFFFF
                c.drawPath(p, st)
                rhombus(p, fx, fy, 0f)
                st.color = 0x66302460
                st.strokeWidth = tw * 0.016f
                c.drawPath(p, st)
                // cracks / moss specks
                if (seed % 3 == 0) {
                    st.strokeWidth = tw * 0.012f
                    st.color = 0x55302460
                    val a = (seed % 7) / 10f + 0.2f
                    c.drawLine(sx(fx + a, fy + 0.2f), sy(fx + a, fy + 0.2f), sx(fx + a + 0.2f, fy + 0.5f), sy(fx + a + 0.2f, fy + 0.5f), st)
                    c.drawLine(sx(fx + a + 0.2f, fy + 0.5f), sy(fx + a + 0.2f, fy + 0.5f), sx(fx + a + 0.1f, fy + 0.75f), sy(fx + a + 0.1f, fy + 0.75f), st)
                }
                if (seed % 5 == 1) {
                    f.color = 0x664FAF7A
                    c.drawCircle(sx(fx + 0.25f, fy + 0.7f), sy(fx + 0.25f, fy + 0.7f), tw * 0.03f, f)
                    c.drawCircle(sx(fx + 0.32f, fy + 0.78f), sy(fx + 0.32f, fy + 0.78f), tw * 0.02f, f)
                }
            } else if (tile == Tile.ZONE) {
                // shadow-receptive mist over the gap
                val z = -0.18f
                rhombus(p, fx, fy, z, 0.04f)
                val shimmer = 0.5f + 0.5f * sin(t * 1.6f + (x * 0.9f + y * 1.3f))
                f.shader = LinearGradient(sx(fx, fy), sy(fx, fy, z), sx(fx + 1, fy + 1), sy(fx + 1, fy + 1, z), Theme.withAlpha(0xFF6F5AC8.toInt(), 0.20f + 0.08f * shimmer), Theme.withAlpha(0xFF3A2A8A.toInt(), 0.10f), Shader.TileMode.CLAMP)
                c.drawPath(p, f)
                f.shader = null
                st.strokeWidth = tw * 0.012f
                st.pathEffect = dash
                st.color = Theme.withAlpha(0xFFB49CFF.toInt(), 0.18f + 0.12f * shimmer)
                c.drawPath(p, st)
                st.pathEffect = null
                // tiny rune dot
                f.color = Theme.withAlpha(0xFFD6C8FF.toInt(), 0.18f * shimmer)
                c.drawCircle(sx(fx + 0.5f, fy + 0.5f), sy(fx + 0.5f, fy + 0.5f, z), tw * 0.025f, f)
            }
        }
        // warm light pooling on the floor
        c.save()
        c.clipPath(floorPath)
        val lx = sx(lightX, lightY)
        val ly = sy(lightX, lightY)
        f.shader = RadialGradient(lx, ly, tw * 4.5f, intArrayOf(0x55FFC86A, 0x22FFB04D, 0), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(lx, ly, tw * 4.5f, f)
        f.shader = null
        c.restore()
    }

    // ------------------------------------------------------------------ shadows
    /**
     * Cast shadows (visual) on floor + zone, then the solid walkable bridges with a luminous edge.
     * [bridge] holds per-cell 0..1 fade-in of solid shadow cells; [preview] dims bridges while dragging.
     */
    fun drawShadows(c: Canvas, fieldNow: ShadowField, bridge: FloatArray, t: Float, preview: Boolean) {
        val f = Theme.fill
        val st = Theme.stroke
        c.save()
        c.clipPath(surface)
        f.shader = null
        f.color = 0x8C0E0626.toInt()
        for (poly in fieldNow.polygons) {
            if (poly.size < 3) continue
            p.reset()
            poly.forEachIndexed { i, v -> if (i == 0) p.moveTo(sx(v.x, v.y), sy(v.x, v.y)) else p.lineTo(sx(v.x, v.y), sy(v.x, v.y)) }
            p.close()
            c.drawPath(p, f)
        }
        c.restore()
        // solid shadow bridges
        val w = level.width
        for (y in 0 until level.height) for (x in 0 until w) {
            val a = bridge[y * w + x]
            if (a <= 0.01f) continue
            val fx = x.toFloat(); val fy = y.toFloat()
            rhombus(p, fx, fy, 0f)
            f.shader = LinearGradient(sx(fx, fy), sy(fx, fy), sx(fx + 1, fy + 1), sy(fx + 1, fy + 1), Theme.withAlpha(0xFF3A2296.toInt(), a * (if (preview) 0.75f else 0.95f)), Theme.withAlpha(0xFF1C0F58.toInt(), a * 0.95f), Shader.TileMode.CLAMP)
            c.drawPath(p, f)
            f.shader = null
            // inner rune shimmer
            val sh = 0.5f + 0.5f * sin(t * 3f + x + y * 0.7f)
            rhombus(p, fx, fy, 0f, 0.22f)
            st.strokeWidth = tw * 0.01f
            st.color = Theme.withAlpha(0xFF9C7BFF.toInt(), a * 0.25f * sh)
            c.drawPath(p, st)
            // glowing outer edges (only where the neighbour is not a bridge)
            val edgeA = a * (0.75f + 0.25f * sin(t * 4f + x * 0.5f))
            fun edge(x1: Float, y1: Float, x2: Float, y2: Float) {
                st.strokeWidth = tw * 0.07f
                st.color = Theme.withAlpha(Theme.SHADOW_EDGE, edgeA * 0.25f)
                c.drawLine(sx(x1, y1), sy(x1, y1), sx(x2, y2), sy(x2, y2), st)
                st.strokeWidth = tw * 0.022f
                st.color = Theme.withAlpha(0xFFE2D0FF.toInt(), edgeA)
                c.drawLine(sx(x1, y1), sy(x1, y1), sx(x2, y2), sy(x2, y2), st)
            }
            fun isB(nx: Int, ny: Int) = nx in 0 until w && ny in 0 until level.height && bridge[ny * w + nx] > 0.5f
            if (!isB(x, y - 1) && level.tile(x, y - 1) != Tile.FLOOR) edge(fx, fy, fx + 1, fy)
            if (!isB(x, y + 1) && level.tile(x, y + 1) != Tile.FLOOR) edge(fx, fy + 1, fx + 1, fy + 1)
            if (!isB(x - 1, y) && level.tile(x - 1, y) != Tile.FLOOR) edge(fx, fy, fx, fy + 1)
            if (!isB(x + 1, y) && level.tile(x + 1, y) != Tile.FLOOR) edge(fx + 1, fy, fx + 1, fy + 1)
        }
    }

    // ------------------------------------------------------------------ casters
    /** Draws a caster box centred at (cx, cy) in grid units. [rot] 0..1 animates a 90° turn. */
    fun drawCaster(c: Canvas, def: CasterDef, cx: Float, cy: Float, rot: Float, lightX: Float, lightY: Float, t: Float, alpha: Float = 1f, selected: Boolean = false) {
        val f = Theme.fill
        val st = Theme.stroke
        val w = def.w + (def.d - def.w) * rot
        val d = def.d + (def.w - def.d) * rot
        val h = def.height
        val x0 = cx - w / 2; val x1 = cx + w / 2
        val y0 = cy - d / 2; val y1 = cy + d / 2
        val litX = lightX > x1
        val litY = lightY > y1
        val (topC, sideC) = when (def.kind) {
            CasterKind.BLOCK -> Pair(0xFF9C8CD0.toInt(), 0xFF6A58A8.toInt())
            CasterKind.WALL -> Pair(0xFFA896C8.toInt(), 0xFF6E5E98.toInt())
            CasterKind.OBELISK -> Pair(0xFF8E86C0.toInt(), 0xFF5A4F90.toInt())
            CasterKind.PILLAR -> Pair(0xFFB0A6D6.toInt(), 0xFF7468A8.toInt())
        }
        val warm = 0xFFFFC27A.toInt()
        // contact shadow
        f.shader = null
        f.color = Theme.withAlpha(0xFF0A0420.toInt(), 0.35f * alpha)
        rhombusCentered(cx, cy, w * 0.62f + 0.1f, d * 0.62f + 0.1f)
        c.drawPath(p, f)

        fun box(bx0: Float, bx1: Float, by0: Float, by1: Float, z0: Float, z1: Float, topCol: Int, sideCol: Int) {
            // +y face (left)
            quad(bx0, by1, z0, bx1, by1, z0, bx1, by1, z1, bx0, by1, z1)
            val lc = if (litY) Theme.lerpColor(sideCol, warm, 0.28f) else Theme.shade(sideCol, 0.92f)
            f.shader = LinearGradient(0f, sy(bx0, by1, z1), 0f, sy(bx0, by1, z0), Theme.withAlpha(Theme.lerpColor(lc, 0xFFFFFFFF.toInt(), 0.08f), alpha), Theme.withAlpha(Theme.shade(lc, 0.7f), alpha), Shader.TileMode.CLAMP)
            c.drawPath(p, f)
            // +x face (right)
            quad(bx1, by0, z0, bx1, by1, z0, bx1, by1, z1, bx1, by0, z1)
            val rc = if (litX) Theme.lerpColor(sideCol, warm, 0.28f) else Theme.shade(sideCol, 0.72f)
            f.shader = LinearGradient(0f, sy(bx1, by0, z1), 0f, sy(bx1, by0, z0), Theme.withAlpha(rc, alpha), Theme.withAlpha(Theme.shade(rc, 0.65f), alpha), Shader.TileMode.CLAMP)
            c.drawPath(p, f)
            // top
            quad(bx0, by0, z1, bx1, by0, z1, bx1, by1, z1, bx0, by1, z1)
            f.shader = LinearGradient(sx(bx0, by0), sy(bx0, by0, z1), sx(bx1, by1), sy(bx1, by1, z1), Theme.withAlpha(Theme.lerpColor(topCol, 0xFFFFFFFF.toInt(), 0.2f), alpha), Theme.withAlpha(topCol, alpha), Shader.TileMode.CLAMP)
            c.drawPath(p, f)
            f.shader = null
            st.strokeWidth = tw * 0.012f
            st.color = Theme.withAlpha(0x88281C50.toInt(), alpha)
            c.drawPath(p, st)
            // rim light on the edge facing the light
            st.strokeWidth = tw * 0.02f
            st.color = Theme.withAlpha(0xFFFFE2A0.toInt(), alpha * 0.8f)
            if (litY) c.drawLine(sx(bx0, by1), sy(bx0, by1, z1), sx(bx1, by1), sy(bx1, by1, z1), st)
            if (litX) c.drawLine(sx(bx1, by0), sy(bx1, by0, z1), sx(bx1, by1), sy(bx1, by1, z1), st)
        }

        when (def.kind) {
            CasterKind.PILLAR -> {
                box(x0 - 0.06f, x1 + 0.06f, y0 - 0.06f, y1 + 0.06f, 0f, 0.18f, topC, sideC)
                box(x0, x1, y0, y1, 0.18f, h - 0.2f, topC, sideC)
                // bands
                st.strokeWidth = tw * 0.014f
                st.color = Theme.withAlpha(0x55281C50, alpha)
                for (k in 1..3) {
                    val z = 0.18f + (h - 0.38f) * k / 4f
                    c.drawLine(sx(x0, y1), sy(x0, y1, z), sx(x1, y1), sy(x1, y1, z), st)
                    c.drawLine(sx(x1, y0), sy(x1, y0, z), sx(x1, y1), sy(x1, y1, z), st)
                }
                box(x0 - 0.08f, x1 + 0.08f, y0 - 0.08f, y1 + 0.08f, h - 0.2f, h, topC, sideC)
            }
            CasterKind.BLOCK -> {
                box(x0, x1, y0, y1, 0f, h, topC, sideC)
                // glowing runes = "movable"
                val g = 0.6f + 0.4f * sin(t * 3f)
                val rx = sx(cx, y1); val ry = sy(cx, y1, h * 0.5f)
                Theme.glow(c, rx, ry, tw * 0.22f, 0xFFB07CFF.toInt(), g * alpha)
                st.strokeWidth = tw * 0.025f
                st.color = Theme.withAlpha(0xFFE6D6FF.toInt(), g * alpha)
                c.drawCircle(rx, ry, tw * 0.09f, st)
                c.drawLine(rx, ry - tw * 0.06f, rx, ry + tw * 0.06f, st)
                val rx2 = sx(x1, cy); val ry2 = sy(x1, cy, h * 0.5f)
                Theme.glow(c, rx2, ry2, tw * 0.2f, 0xFFB07CFF.toInt(), g * alpha * 0.8f)
                c.drawCircle(rx2, ry2, tw * 0.08f, st)
            }
            CasterKind.WALL -> {
                box(x0, x1, y0, y1, 0f, h, topC, sideC)
                st.strokeWidth = tw * 0.012f
                st.color = Theme.withAlpha(0x66281C50, alpha)
                var z = 0.3f
                var row = 0
                while (z < h) {
                    c.drawLine(sx(x0, y1), sy(x0, y1, z), sx(x1, y1), sy(x1, y1, z), st)
                    c.drawLine(sx(x1, y0), sy(x1, y0, z), sx(x1, y1), sy(x1, y1, z), st)
                    val off = if (row % 2 == 0) 0.5f else 0.25f
                    val bx = x0 + w * off
                    c.drawLine(sx(bx, y1), sy(bx, y1, z - 0.3f), sx(bx, y1), sy(bx, y1, z), st)
                    z += 0.3f; row++
                }
                // rotate badge
                val bxs = sx(cx, cy); val bys = sy(cx, cy, h + 0.55f + 0.06f * sin(t * 3f))
                Theme.fill.color = Theme.withAlpha(0xDD2D1B6E.toInt(), alpha)
                c.drawCircle(bxs, bys, tw * 0.17f, Theme.fill)
                Theme.stroke.strokeWidth = tw * 0.02f
                Theme.stroke.color = Theme.withAlpha(Theme.PRIMARY, alpha)
                c.drawCircle(bxs, bys, tw * 0.17f, Theme.stroke)
                Icons.draw(c, Icon.ROTATE, bxs, bys, tw * 0.22f, Theme.PRIMARY, alpha)
            }
            CasterKind.OBELISK -> {
                box(x0 - 0.05f, x1 + 0.05f, y0 - 0.05f, y1 + 0.05f, 0f, 0.15f, topC, sideC)
                box(x0, x1, y0, y1, 0.15f, h - 0.35f, topC, sideC)
                // pyramid cap
                val zt = h - 0.35f
                val apx = sx(cx, cy); val apy = sy(cx, cy, h + 0.1f)
                f.color = Theme.withAlpha(Theme.lerpColor(sideC, 0xFFFFC27A.toInt(), if (litY) 0.3f else 0f), alpha)
                p.reset(); p.moveTo(sx(x0, y1), sy(x0, y1, zt)); p.lineTo(sx(x1, y1), sy(x1, y1, zt)); p.lineTo(apx, apy); p.close(); c.drawPath(p, f)
                f.color = Theme.withAlpha(Theme.shade(sideC, if (litX) 0.95f else 0.7f), alpha)
                p.reset(); p.moveTo(sx(x1, y0), sy(x1, y0, zt)); p.lineTo(sx(x1, y1), sy(x1, y1, zt)); p.lineTo(apx, apy); p.close(); c.drawPath(p, f)
                Theme.glow(c, sx(cx, y1), sy(cx, y1, h * 0.55f), tw * 0.2f, Theme.CYAN, 0.6f * alpha)
                Theme.gem(c, sx(cx, y1), sy(cx, y1, h * 0.55f), tw * 0.07f, alpha)
            }
        }
        if (selected) {
            st.strokeWidth = tw * 0.03f
            st.color = Theme.withAlpha(Theme.PRIMARY, 0.8f + 0.2f * sin(t * 8f))
            rhombusCentered(cx, cy, w / 2 + 0.12f, d / 2 + 0.12f)
            c.drawPath(p, st)
        }
    }

    private fun rhombusCentered(cx: Float, cy: Float, hw: Float, hd: Float) {
        p.reset()
        p.moveTo(sx(cx - hw, cy - hd), sy(cx - hw, cy - hd)); p.lineTo(sx(cx + hw, cy - hd), sy(cx + hw, cy - hd))
        p.lineTo(sx(cx + hw, cy + hd), sy(cx + hw, cy + hd)); p.lineTo(sx(cx - hw, cy + hd), sy(cx - hw, cy + hd)); p.close()
    }

    /** Glowing rune circle marking a socket a movable block can snap to. */
    fun drawSocket(c: Canvas, x: Int, y: Int, t: Float, active: Boolean) {
        val cx = x + 0.5f; val cy = y + 0.5f
        val st = Theme.stroke
        val a = if (active) 0.9f else 0.35f + 0.15f * sin(t * 2.5f)
        st.strokeWidth = tw * 0.022f
        st.color = Theme.withAlpha(0xFFC6A8FF.toInt(), a)
        val rect = android.graphics.RectF(sx(cx, cy) - tw * 0.3f, sy(cx, cy) - th * 0.3f, sx(cx, cy) + tw * 0.3f, sy(cx, cy) + th * 0.3f)
        c.drawOval(rect, st)
        rect.inset(tw * 0.08f, th * 0.08f)
        st.pathEffect = dash
        c.drawOval(rect, st)
        st.pathEffect = null
    }

    /** Ground footprint of the light's allowed area: a dashed glowing rail. */
    fun drawBounds(c: Canvas, alpha: Float) {
        val st = Theme.stroke
        for (b in level.boundsQ) {
            val x0 = b[0] / 4f; val y0 = b[1] / 4f; val x1 = b[2] / 4f; val y1 = b[3] / 4f
            p.reset()
            p.moveTo(sx(x0, y0), sy(x0, y0)); p.lineTo(sx(x1, y0), sy(x1, y0)); p.lineTo(sx(x1, y1), sy(x1, y1)); p.lineTo(sx(x0, y1), sy(x0, y1)); p.close()
            st.strokeWidth = tw * 0.09f
            st.color = Theme.withAlpha(0xFFFFD64D.toInt(), 0.10f * alpha)
            c.drawPath(p, st)
            st.strokeWidth = tw * 0.022f
            st.pathEffect = dash
            st.color = Theme.withAlpha(0xFFFFE28A.toInt(), 0.55f * alpha)
            c.drawPath(p, st)
            st.pathEffect = null
        }
    }
}
