package com.shadowplay.core

/** Minimal 2D vector on the ground plane (grid units). */
data class V2(val x: Float, val y: Float) {
    operator fun plus(o: V2) = V2(x + o.x, y + o.y)
    operator fun minus(o: V2) = V2(x - o.x, y - o.y)
    operator fun times(s: Float) = V2(x * s, y * s)
}

object Geometry {

    /** Andrew's monotone chain convex hull. Returns counter-clockwise polygon without duplicates. */
    fun convexHull(points: List<V2>): List<V2> {
        if (points.size < 3) return points
        val pts = points.sortedWith(compareBy<V2>({ it.x }, { it.y }))
        val lower = ArrayList<V2>()
        for (p in pts) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower[lower.size - 1], p) <= 0f) lower.removeAt(lower.size - 1)
            lower.add(p)
        }
        val upper = ArrayList<V2>()
        for (p in pts.asReversed()) {
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper[upper.size - 1], p) <= 0f) upper.removeAt(upper.size - 1)
            upper.add(p)
        }
        lower.removeAt(lower.size - 1)
        upper.removeAt(upper.size - 1)
        return lower + upper
    }

    private fun cross(o: V2, a: V2, b: V2): Float = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)

    /** Point inside convex CCW polygon (inclusive of edges, small epsilon). */
    fun insideConvex(poly: List<V2>, px: Float, py: Float): Boolean {
        if (poly.size < 3) return false
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[(i + 1) % poly.size]
            val c = (b.x - a.x) * (py - a.y) - (b.y - a.y) * (px - a.x)
            if (c < -1e-4f) return false
        }
        return true
    }

    fun polygonArea(poly: List<V2>): Float {
        var a = 0f
        for (i in poly.indices) {
            val p = poly[i]
            val q = poly[(i + 1) % poly.size]
            a += p.x * q.y - q.x * p.y
        }
        return kotlin.math.abs(a) * 0.5f
    }
}
