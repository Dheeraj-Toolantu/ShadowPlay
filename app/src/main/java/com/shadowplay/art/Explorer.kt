package com.shadowplay.art

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.shadowplay.data.CharacterDef
import com.shadowplay.ui.Theme
import kotlin.math.abs
import kotlin.math.sin

enum class Pose { IDLE, WALK, CELEBRATE, FALL, HOLD }

/** Procedurally drawn chibi explorer: goggles, scarf, backpack, expressive face. */
object Explorer {
    private val p = Path()
    private val r = RectF()

    /**
     * Draws the explorer with feet at (x, y). One unit = [s] px; full height is about 112 units.
     * [phase] drives the walk cycle; [t] is global time for breathing/blinking/scarf.
     */
    fun draw(c: Canvas, x: Float, y: Float, s: Float, def: CharacterDef, pose: Pose, t: Float, phase: Float = 0f, facingRight: Boolean = true, alpha: Float = 1f, silhouette: Boolean = false) {
        val f = Theme.fill
        val st = Theme.stroke
        f.shader = null
        c.save()
        c.translate(x, y)
        // Ground shadow.
        f.color = Theme.withAlpha(0xFF0A0420.toInt(), 0.45f * alpha)
        r.set(-24f * s, -6f * s, 24f * s, 6f * s)
        if (pose != Pose.FALL) c.drawOval(r, f)
        if (!facingRight) c.scale(-1f, 1f)
        c.scale(s, s)

        val walk = pose == Pose.WALK
        val bob = when (pose) {
            Pose.WALK -> -abs(sin(phase * Math.PI.toFloat())) * 4f
            Pose.CELEBRATE -> -abs(sin(t * 7f)) * 14f
            Pose.IDLE, Pose.HOLD -> sin(t * 2.2f) * 1.2f
            Pose.FALL -> 0f
        }
        val sil = silhouette
        fun col(cv: Int) = if (sil) Theme.withAlpha(0xFF140A30.toInt(), alpha) else Theme.withAlpha(cv, alpha)
        val outline = Theme.withAlpha(0xFF2A1030.toInt(), alpha * 0.85f)
        st.shader = null

        // ---- legs
        val swing = if (walk) sin(phase * Math.PI.toFloat()) else 0f
        for (side in intArrayOf(-1, 1)) {
            val legSwing = swing * side
            val lift = if (walk) maxOf(0f, legSwing) * 5f else 0f
            val lx = side * 8f + legSwing * 4f
            val ly = bob - lift
            f.color = col(def.pants)
            r.set(lx - 5.5f, ly - 32f, lx + 5.5f, ly - 6f)
            c.drawRoundRect(r, 4f, 4f, f)
            f.color = col(0xFF4A2A14.toInt())
            r.set(lx - 7.5f, ly - 10f, lx + 8.5f, ly)
            c.drawRoundRect(r, 5f, 5f, f)
            f.color = col(0xFF6B4226.toInt())
            r.set(lx - 7.5f, ly - 10f, lx + 8.5f, ly - 6f)
            c.drawRoundRect(r, 3f, 3f, f)
        }

        val by = bob
        // ---- scarf tail (behind body)
        val wave = sin(t * 5f) * 3f + if (walk) 3f else 0f
        f.color = col(Theme.shade(def.scarf, 0.8f))
        p.reset()
        p.moveTo(-8f, by - 62f)
        p.cubicTo(-22f, by - 64f + wave, -30f, by - 52f - wave, -40f, by - 56f + wave)
        p.lineTo(-38f, by - 48f + wave)
        p.cubicTo(-28f, by - 44f - wave, -20f, by - 52f + wave, -6f, by - 54f)
        p.close()
        c.drawPath(p, f)

        // ---- backpack + bedroll
        f.color = col(def.pack)
        r.set(-24f, by - 66f, 22f, by - 30f); c.drawRoundRect(r, 9f, 9f, f)
        f.color = col(Theme.shade(def.pack, 0.75f))
        r.set(-24f, by - 44f, 22f, by - 30f); c.drawRoundRect(r, 7f, 7f, f)
        f.color = col(0xFFD9B07A.toInt())
        r.set(-22f, by - 74f, 20f, by - 63f); c.drawRoundRect(r, 6f, 6f, f)
        st.strokeWidth = 1.6f
        st.color = col(0xFF9A6B3A.toInt())
        c.drawLine(-12f, by - 74f, -12f, by - 63f, st)
        c.drawLine(10f, by - 74f, 10f, by - 63f, st)

        // ---- arms (back arm first)
        val armSwing = if (walk) swing * 10f else 0f
        drawArm(c, def, -1, by, pose, armSwing, t, ::col)

        // ---- body / tunic
        f.shader = if (sil) null else LinearGradient(0f, by - 62f, 0f, by - 26f, Theme.withAlpha(Theme.lerpColor(def.tunic, 0xFFFFFFFF.toInt(), 0.15f), alpha), Theme.withAlpha(Theme.shade(def.tunic, 0.75f), alpha), Shader.TileMode.CLAMP)
        if (sil) f.color = col(0)
        p.reset()
        p.moveTo(-14f, by - 62f)
        p.lineTo(14f, by - 62f)
        p.quadTo(19f, by - 44f, 19f, by - 28f)
        p.quadTo(0f, by - 22f, -19f, by - 28f)
        p.quadTo(-19f, by - 44f, -14f, by - 62f)
        p.close()
        c.drawPath(p, f)
        f.shader = null
        // belt
        f.color = col(0xFF5A3418.toInt())
        r.set(-18.5f, by - 37f, 18.5f, by - 31f); c.drawRect(r, f)
        f.color = col(0xFFFFC94D.toInt())
        r.set(-3.5f, by - 38f, 3.5f, by - 30f); c.drawRoundRect(r, 1.5f, 1.5f, f)
        // straps
        st.strokeWidth = 3.5f
        st.color = col(Theme.shade(def.pack, 0.7f))
        c.drawLine(-10f, by - 62f, -12f, by - 38f, st)
        c.drawLine(10f, by - 62f, 12f, by - 38f, st)

        // ---- scarf wrap
        f.color = col(def.scarf)
        r.set(-16f, by - 67f, 16f, by - 56f); c.drawRoundRect(r, 6f, 6f, f)
        f.color = col(Theme.lerpColor(def.scarf, 0xFFFFFFFF.toInt(), 0.3f))
        r.set(-12f, by - 66f, 6f, by - 63f); c.drawRoundRect(r, 2f, 2f, f)

        // ---- head
        val hy = by - 88f
        if (def.hood != 0) {
            f.color = col(Theme.shade(def.hood, 0.8f))
            c.drawCircle(-2f, hy + 2f, 29f, f)
            p.reset(); p.moveTo(-26f, hy - 6f); p.quadTo(-30f, hy - 34f, -2f, hy - 40f); p.quadTo(14f, hy - 30f, 10f, hy - 20f); p.close()
            c.drawPath(p, f)
        }
        // ears
        f.color = col(Theme.shade(def.skin, 0.92f))
        c.drawCircle(-23f, hy + 2f, 5f, f)
        c.drawCircle(23f, hy + 2f, 5f, f)
        // face
        f.shader = if (sil) null else RadialGradient(4f, hy - 4f, 30f, Theme.withAlpha(Theme.lerpColor(def.skin, 0xFFFFFFFF.toInt(), 0.18f), alpha), Theme.withAlpha(Theme.shade(def.skin, 0.88f), alpha), Shader.TileMode.CLAMP)
        if (sil) f.color = col(0)
        c.drawCircle(0f, hy, 24f, f)
        f.shader = null

        if (!sil) {
            // eyes (blink every few seconds)
            val blink = ((t * 0.7f) % 4f) > 3.88f
            val eh = if (blink) 1.5f else 11f
            f.color = Theme.withAlpha(0xFF2A1640.toInt(), alpha)
            for (ex in floatArrayOf(-7.5f, 10.5f)) {
                r.set(ex - 4.2f, hy + 2f - eh / 2, ex + 4.2f, hy + 2f + eh / 2); c.drawOval(r, f)
            }
            if (!blink) {
                f.color = Theme.withAlpha(0xFFFFFFFF.toInt(), alpha)
                c.drawCircle(-6f, hy - 0.5f, 1.9f, f); c.drawCircle(12f, hy - 0.5f, 1.9f, f)
                c.drawCircle(-8.5f, hy + 4.5f, 0.9f, f); c.drawCircle(9.5f, hy + 4.5f, 0.9f, f)
            }
            // cheeks
            f.color = Theme.withAlpha(0xFFFF7A8A.toInt(), alpha * 0.45f)
            c.drawCircle(-14f, hy + 9f, 4.5f, f); c.drawCircle(18f, hy + 9f, 4f, f)
            // mouth
            st.strokeWidth = 2f
            st.color = Theme.withAlpha(0xFF6A2A2A.toInt(), alpha)
            r.set(-1f, hy + 6f, 9f, hy + 14f)
            if (pose == Pose.CELEBRATE || pose == Pose.FALL) {
                f.color = Theme.withAlpha(0xFF8A2A3A.toInt(), alpha)
                c.drawArc(r, 0f, 180f, true, f)
            } else c.drawArc(r, 20f, 140f, false, st)
        }

        // hair
        if (def.hood == 0) {
            f.color = col(def.hair)
            p.reset()
            p.moveTo(-25f, hy + 2f)
            p.quadTo(-27f, hy - 26f, -4f, hy - 27f)
            p.quadTo(22f, hy - 28f, 25f, hy - 4f)
            p.lineTo(20f, hy - 8f); p.lineTo(17f, hy - 2f); p.lineTo(13f, hy - 11f)
            p.lineTo(7f, hy - 6f); p.lineTo(3f, hy - 13f); p.lineTo(-3f, hy - 7f)
            p.lineTo(-8f, hy - 13f); p.lineTo(-13f, hy - 5f); p.lineTo(-18f, hy - 10f); p.lineTo(-21f, hy - 1f)
            p.close()
            c.drawPath(p, f)
            // cowlick
            p.reset(); p.moveTo(-4f, hy - 26f); p.quadTo(-2f, hy - 38f, 8f, hy - 36f); p.quadTo(2f, hy - 32f, 4f, hy - 26f); p.close()
            c.drawPath(p, f)
            if (!sil) {
                f.color = Theme.withAlpha(Theme.lerpColor(def.hair, 0xFFFFFFFF.toInt(), 0.25f), alpha)
                p.reset(); p.moveTo(-14f, hy - 20f); p.quadTo(-6f, hy - 25f, 4f, hy - 24f); p.quadTo(-6f, hy - 22f, -12f, hy - 16f); p.close()
                c.drawPath(p, f)
            }
        } else {
            // hood rim framing the face
            st.strokeWidth = 7f
            st.color = col(def.hood)
            r.set(-26f, hy - 27f, 26f, hy + 25f)
            c.drawArc(r, 160f, 220f, false, st)
            f.color = col(def.hair)
            p.reset(); p.moveTo(-20f, hy - 8f); p.quadTo(-10f, hy - 22f, 8f, hy - 20f); p.quadTo(18f, hy - 16f, 21f, hy - 8f)
            p.lineTo(12f, hy - 12f); p.lineTo(4f, hy - 8f); p.lineTo(-4f, hy - 13f); p.lineTo(-12f, hy - 7f); p.close()
            c.drawPath(p, f)
        }
        // goggles
        if (def.goggles && !sil) {
            st.strokeWidth = 3f
            st.color = Theme.withAlpha(0xFF5A3418.toInt(), alpha)
            c.drawLine(-24f, hy - 15f, 24f, hy - 17f, st)
            for (gx in floatArrayOf(-8f, 9f)) {
                f.color = Theme.withAlpha(0xFFC98A2E.toInt(), alpha)
                c.drawCircle(gx, hy - 18f, 7.5f, f)
                f.shader = RadialGradient(gx - 2f, hy - 20f, 7f, Theme.withAlpha(0xFFFFF3C4.toInt(), alpha), Theme.withAlpha(0xFF4FA9D8.toInt(), alpha), Shader.TileMode.CLAMP)
                c.drawCircle(gx, hy - 18f, 5.2f, f)
                f.shader = null
            }
        }
        // front arm
        drawArm(c, def, 1, by, pose, -armSwing, t, ::col)
        st.color = outline
        c.restore()
    }

    private fun drawArm(c: Canvas, def: CharacterDef, side: Int, by: Float, pose: Pose, swing: Float, t: Float, col: (Int) -> Int) {
        val f = Theme.fill
        val st = Theme.stroke
        val sx = side * 15f
        val sy = by - 56f
        val (hx, hy) = when (pose) {
            Pose.CELEBRATE -> Pair(side * 22f + sin(t * 9f + side) * 3f, by - 92f)
            Pose.FALL -> Pair(side * 26f + sin(t * 20f + side) * 4f, by - 84f)
            Pose.HOLD -> if (side == 1) Pair(24f, by - 62f) else Pair(-20f + swing * 0.2f, by - 34f)
            else -> Pair(side * 20f + swing * 0.6f, by - 34f)
        }
        st.shader = null
        st.strokeWidth = 8f
        st.color = col(Theme.shade(def.tunic, 0.9f))
        c.drawLine(sx, sy, (sx + hx) / 2, (sy + hy) / 2, st)
        st.color = col(def.skin)
        st.strokeWidth = 6.5f
        c.drawLine((sx + hx) / 2, (sy + hy) / 2, hx, hy, st)
        f.color = col(def.skin)
        c.drawCircle(hx, hy, 4.6f, f)
    }
}
