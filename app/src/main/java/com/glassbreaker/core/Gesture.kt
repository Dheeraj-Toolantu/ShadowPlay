package com.glassbreaker.core

import kotlin.math.abs
import kotlin.math.hypot

enum class GestureType { NONE, TAP, SWIPE_UP, SWIPE_DOWN, SWIPE_LEFT, SWIPE_RIGHT }

/**
 * Centralised tap / swipe classifier. A gesture triggers at most one action:
 *  - a swipe fires as soon as the finger travels past [swipeThreshold] (classified by dominant axis),
 *    even if it started on a glass panel;
 *  - a tap fires on release only when movement stayed under [tapSlop] and the touch was short.
 * Thresholds are in design units (the screen is 720 units wide), i.e. screen-relative.
 */
class GestureRecognizer(
    var swipeThreshold: Float = 46f,
    var tapSlop: Float = 26f,
    var tapMaxTime: Float = 0.35f,
) {
    var startX = 0f; private set
    var startY = 0f; private set
    private var startT = 0f
    private var active = false
    private var consumed = false
    private var maxMove = 0f
    /** Last classification, for the QA debug overlay. */
    var last = GestureType.NONE; private set

    fun down(x: Float, y: Float, t: Float) {
        startX = x; startY = y; startT = t
        active = true; consumed = false; maxMove = 0f
    }

    /** Returns a swipe the moment it is recognised, otherwise NONE. */
    fun move(x: Float, y: Float, t: Float): GestureType {
        if (!active || consumed) return GestureType.NONE
        val dx = x - startX
        val dy = y - startY
        maxMove = maxOf(maxMove, hypot(dx, dy))
        if (maxMove >= swipeThreshold) {
            consumed = true
            last = classify(dx, dy)
            return last
        }
        return GestureType.NONE
    }

    /** Finishes the gesture: TAP, a fast flick missed by move events, or NONE. */
    fun up(x: Float, y: Float, t: Float): GestureType {
        if (!active) return GestureType.NONE
        active = false
        if (consumed) return GestureType.NONE
        val dx = x - startX
        val dy = y - startY
        val dist = maxOf(maxMove, hypot(dx, dy))
        last = when {
            dist >= swipeThreshold -> classify(dx, dy)
            dist <= tapSlop && t - startT <= tapMaxTime -> GestureType.TAP
            else -> GestureType.NONE
        }
        return last
    }

    fun cancel() { active = false }

    private fun classify(dx: Float, dy: Float) = if (abs(dx) > abs(dy)) {
        if (dx > 0) GestureType.SWIPE_RIGHT else GestureType.SWIPE_LEFT
    } else {
        if (dy > 0) GestureType.SWIPE_DOWN else GestureType.SWIPE_UP
    }
}
