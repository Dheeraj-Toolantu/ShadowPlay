package com.glassbreaker.render

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.glassbreaker.core.CharacterDef
import com.glassbreaker.ui.Theme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

enum class Pose { RUN, JUMP, SLIDE, CRASH, IDLE, CHEER }

/**
 * Procedural runner art. Drawn in a local frame where 1 unit = 1 metre, origin at the feet,
 * y up (the canvas is flipped). Back view is used in gameplay, front view in menus.
 */
object RunnerArt {
    private val f = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val p = Path()
    private val r = RectF()

    private fun rr(l: Float, b: Float, rt: Float, t: Float, rad: Float, col: Int, top: Int? = null) {
        r.set(l, b, rt, t)
        f.shader = if (top != null) LinearGradient(0f, t, 0f, b, top, col, Shader.TileMode.CLAMP) else null
        f.color = col
        canvas.drawRoundRect(r, rad, rad, f)
        f.shader = null
    }

    private lateinit var canvas: Canvas

    /** Limb as a thick rounded stroke from (x0,y0) to (x1,y1). */
    private fun limb(x0: Float, y0: Float, x1: Float, y1: Float, w: Float, col: Int) {
        s.shader = null
        s.color = col
        s.strokeWidth = w
        canvas.drawLine(x0, y0, x1, y1, s)
    }

    /**
     * Back view. [phase] drives the run cycle (radians), [k] is pose progress (jump 0..1, crash time),
     * [throwK] 0..1 raises the launcher arm, [lean] tilts with lane changes.
     */
    fun drawBack(c: Canvas, x: Float, feetY: Float, u: Float, d: CharacterDef, pose: Pose, phase: Float, k: Float, throwK: Float, lean: Float, alpha: Float = 1f) {
        canvas = c
        c.save()
        c.translate(x, feetY)
        c.scale(u, -u)
        if (alpha < 1f) c.saveLayerAlpha(-2f, -1f, 2f, 3f, (alpha * 255).toInt())
        var bob = 0f
        var squash = 1f
        var rot = lean * 9f
        when (pose) {
            Pose.RUN -> bob = abs(sin(phase)) * 0.05f
            Pose.JUMP -> { squash = 1f; rot += (k - 0.5f) * 6f }
            Pose.SLIDE -> squash = 0.55f
            Pose.CRASH -> rot += (k * 220f).coerceAtMost(80f)
            else -> {}
        }
        c.rotate(rot, 0f, 0.6f)
        c.translate(0f, bob)
        if (pose == Pose.SLIDE) c.scale(1.12f, squash)
        val jacket = d.jacket
        val jdark = d.jacketDark
        val pants = d.pants
        // legs
        val legTop = 0.8f
        val tuck = if (pose == Pose.JUMP) sin(PI.toFloat() * k) * 0.32f else 0f
        for (side in intArrayOf(-1, 1)) {
            val lift = when (pose) {
                Pose.RUN -> max(0f, sin(phase + if (side < 0) 0f else PI.toFloat())) * 0.26f
                Pose.JUMP -> tuck + (if (side < 0) 0.06f else 0f)
                else -> 0f
            }
            val hx = side * 0.1f
            val footY = lift
            val kneeY = legTop * 0.5f + lift * 0.9f
            limb(hx, legTop, hx + side * 0.02f, kneeY, 0.15f, Theme.lerpColor(pants, 0xFF000000.toInt(), 0.1f))
            limb(hx + side * 0.02f, kneeY, hx + side * 0.01f, footY + 0.1f, 0.13f, pants)
            // shoe: sole visible when lifted
            rr(hx - 0.085f, footY, hx + 0.085f, footY + 0.13f, 0.05f, d.shoes, Theme.lerpColor(d.shoes, 0xFFFFFFFF.toInt(), 0.3f))
            if (lift > 0.06f) rr(hx - 0.08f, footY - 0.01f, hx + 0.08f, footY + 0.045f, 0.03f, Theme.lerpColor(d.accent, 0xFFFFFFFF.toInt(), 0.3f))
        }
        // arms (behind torso edges)
        val sw = if (pose == Pose.RUN) sin(phase) else 0f
        for (side in intArrayOf(-1, 1)) {
            val raise = if (side > 0) throwK else 0f
            val swing = sw * side * 0.16f
            val sx = side * 0.25f
            val sy = 1.3f
            val (ex, ey) = when {
                pose == Pose.JUMP -> Pair(side * 0.42f, 1.5f + 0.1f * k)
                pose == Pose.CRASH -> Pair(side * 0.5f, 1.55f)
                raise > 0.05f -> Pair(side * (0.33f - 0.1f * raise), 1.05f + 0.55f * raise)
                else -> Pair(side * 0.33f, 1.02f + swing)
            }
            val hx2 = ex + side * 0.02f
            val hy2 = ey - 0.24f + (if (raise > 0.05f) 0.5f * raise else 0f)
            limb(sx, sy, ex, ey, 0.13f, jdark)
            limb(ex, ey, hx2, hy2, 0.115f, jacket)
            if (side > 0) {
                // launcher gauntlet on the throwing arm
                rr(hx2 - 0.075f, hy2 - 0.07f, hx2 + 0.075f, hy2 + 0.09f, 0.04f, 0xFF2A3350.toInt(), 0xFF6A7898.toInt())
                f.color = d.accent
                canvas.drawCircle(hx2, hy2 + 0.01f, 0.03f, f)
            } else {
                f.color = d.skin
                canvas.drawCircle(hx2, hy2, 0.055f, f)
            }
        }
        // torso (hoodie, seen from behind)
        p.reset()
        p.moveTo(-0.2f, 0.78f); p.lineTo(0.2f, 0.78f); p.lineTo(0.26f, 1.3f); p.quadTo(0f, 1.42f, -0.26f, 1.3f); p.close()
        f.shader = LinearGradient(-0.25f, 0f, 0.25f, 0f, Theme.lerpColor(jacket, 0xFFFFFFFF.toInt(), 0.12f), jdark, Shader.TileMode.CLAMP)
        canvas.drawPath(p, f)
        f.shader = null
        // waistband
        rr(-0.21f, 0.76f, 0.21f, 0.84f, 0.03f, jdark)
        // side seams in the accent colour
        s.color = d.accent; s.strokeWidth = 0.03f
        canvas.drawLine(-0.205f, 0.86f, -0.245f, 1.26f, s); canvas.drawLine(0.205f, 0.86f, 0.245f, 1.26f, s)
        // glowing triangle emblem on the back
        p.reset(); p.moveTo(-0.12f, 1.2f); p.lineTo(0.12f, 1.2f); p.lineTo(0f, 0.97f); p.close()
        f.color = Theme.withAlpha(d.accent, 0.35f)
        canvas.drawPath(p, f)
        s.color = d.accent; s.strokeWidth = 0.035f
        canvas.drawPath(p, s)
        p.reset(); p.moveTo(-0.05f, 1.165f); p.lineTo(0.05f, 1.165f); p.lineTo(0f, 1.07f); p.close()
        f.color = Theme.lerpColor(d.accent, 0xFFFFFFFF.toInt(), 0.5f)
        canvas.drawPath(p, f)
        // head
        f.color = d.skin
        canvas.drawCircle(0f, 1.47f, 0.075f, f) // neck
        val hy = 1.6f
        f.color = d.skin
        canvas.drawCircle(-0.19f, hy - 0.01f, 0.045f, f); canvas.drawCircle(0.19f, hy - 0.01f, 0.045f, f) // ears
        hairBack(d, hy)
        // hood draped over the shoulders (accent colour)
        p.reset(); p.moveTo(-0.24f, 1.31f); p.quadTo(-0.2f, 1.52f, 0f, 1.5f); p.quadTo(0.2f, 1.52f, 0.24f, 1.31f); p.quadTo(0f, 1.22f, -0.24f, 1.31f); p.close()
        f.shader = LinearGradient(0f, 1.22f, 0f, 1.52f, Theme.shade(d.accent, 0.7f), d.accent, Shader.TileMode.CLAMP)
        canvas.drawPath(p, f)
        f.shader = null
        if (alpha < 1f) c.restore()
        c.restore()
    }

    private fun hairBack(d: CharacterDef, hy: Float) {
        val hair = d.hair
        f.shader = RadialGradient(-0.05f, hy + 0.08f, 0.3f, Theme.lerpColor(hair, 0xFFFFFFFF.toInt(), 0.18f), hair, Shader.TileMode.CLAMP)
        canvas.drawCircle(0f, hy, 0.2f, f)
        f.shader = null
        f.color = hair
        when (d.hairStyle) {
            0 -> { // spiky
                p.reset(); p.moveTo(-0.2f, hy + 0.05f)
                for (i in 0..5) { val a = -0.2f + i * 0.08f; p.lineTo(a + 0.04f, hy + 0.28f - abs(i - 2.5f) * 0.02f); p.lineTo(a + 0.08f, hy + 0.12f) }
                p.lineTo(0.2f, hy + 0.05f); p.close(); canvas.drawPath(p, f)
            }
            1 -> { // ponytail
                canvas.drawCircle(0f, hy + 0.02f, 0.21f, f)
                p.reset(); p.moveTo(-0.05f, hy - 0.02f); p.quadTo(0.02f, hy - 0.4f, 0.12f, hy - 0.5f); p.quadTo(0.08f, hy - 0.25f, 0.06f, hy - 0.02f); p.close()
                canvas.drawPath(p, f)
                f.color = d.accent; canvas.drawCircle(0f, hy - 0.04f, 0.035f, f)
            }
            2 -> { // cap
                rr(-0.22f, hy + 0.02f, 0.22f, hy + 0.2f, 0.1f, d.accent, Theme.lerpColor(d.accent, 0xFFFFFFFF.toInt(), 0.25f))
                rr(-0.12f, hy - 0.02f, 0.12f, hy + 0.04f, 0.02f, Theme.shade(d.accent, 0.7f))
            }
            3 -> { // mohawk
                p.reset(); p.moveTo(-0.05f, hy + 0.12f); p.lineTo(0f, hy + 0.36f); p.lineTo(0.05f, hy + 0.12f); p.close()
                canvas.drawPath(p, f)
                f.color = Theme.withAlpha(d.accent, 0.7f); canvas.drawCircle(0f, hy + 0.22f, 0.03f, f)
            }
            else -> { // helmet
                rr(-0.23f, hy - 0.16f, 0.23f, hy + 0.22f, 0.2f, 0xFFDDE4F4.toInt(), 0xFFFFFFFF.toInt())
                f.color = d.accent; r.set(-0.23f, hy - 0.02f, 0.23f, hy + 0.02f); canvas.drawRect(r, f)
            }
        }
    }

    /** Front view for menus (idle bounce, holding a metal ball). */
    fun drawFront(c: Canvas, x: Float, feetY: Float, u: Float, d: CharacterDef, t: Float, pose: Pose = Pose.IDLE, ballLight: Int = 0xFFF4F7FF.toInt(), ballDark: Int = 0xFF59647E.toInt(), alpha: Float = 1f) {
        canvas = c
        c.save()
        c.translate(x, feetY)
        c.scale(u, -u)
        val bob = if (pose == Pose.CHEER) abs(sin(t * 6f)) * 0.08f else sin(t * 2.4f) * 0.015f
        c.translate(0f, bob)
        // shadow
        f.color = 0x55000000
        r.set(-0.4f, -0.05f - bob, 0.4f, 0.07f - bob); c.drawOval(r, f)
        val jacket = d.jacket
        // legs
        for (side in intArrayOf(-1, 1)) {
            val hx = side * 0.11f
            limb(hx, 0.8f, hx + side * 0.04f, 0.42f, 0.16f, Theme.lerpColor(d.pants, 0xFFFFFFFF.toInt(), 0.06f))
            limb(hx + side * 0.04f, 0.42f, hx + side * 0.05f, 0.1f, 0.14f, d.pants)
            rr(hx + side * 0.05f - 0.1f, 0f, hx + side * 0.05f + 0.1f, 0.13f, 0.06f, d.shoes, Theme.lerpColor(d.shoes, 0xFFFFFFFF.toInt(), 0.35f))
            rr(hx + side * 0.05f - 0.1f, 0f, hx + side * 0.05f + 0.1f, 0.035f, 0.02f, d.accent)
        }
        // torso
        p.reset()
        p.moveTo(-0.21f, 0.78f); p.lineTo(0.21f, 0.78f); p.lineTo(0.27f, 1.3f); p.quadTo(0f, 1.4f, -0.27f, 1.3f); p.close()
        f.shader = LinearGradient(-0.27f, 1.3f, 0.27f, 0.78f, Theme.lerpColor(jacket, 0xFFFFFFFF.toInt(), 0.2f), d.jacketDark, Shader.TileMode.CLAMP)
        c.drawPath(p, f)
        f.shader = null
        // zipper + chest stripe
        s.color = Theme.shade(d.jacketDark, 0.7f); s.strokeWidth = 0.02f
        c.drawLine(0f, 0.8f, 0f, 1.3f, s)
        s.color = d.accent; s.strokeWidth = 0.035f
        c.drawLine(-0.24f, 1.12f, -0.05f, 1.12f, s)
        rr(-0.22f, 0.76f, 0.22f, 0.84f, 0.03f, d.jacketDark)
        // triangle emblem on the chest
        p.reset(); p.moveTo(0.06f, 1.2f); p.lineTo(0.21f, 1.2f); p.lineTo(0.135f, 1.06f); p.close()
        f.color = Theme.withAlpha(d.accent, 0.4f); c.drawPath(p, f)
        s.color = d.accent; s.strokeWidth = 0.025f; c.drawPath(p, s)
        // hood around the neck
        p.reset(); p.moveTo(-0.25f, 1.3f); p.quadTo(-0.18f, 1.5f, 0f, 1.46f); p.quadTo(0.18f, 1.5f, 0.25f, 1.3f); p.quadTo(0f, 1.4f, -0.25f, 1.3f); p.close()
        f.shader = LinearGradient(0f, 1.3f, 0f, 1.5f, Theme.shade(d.accent, 0.75f), d.accent, Shader.TileMode.CLAMP)
        c.drawPath(p, f); f.shader = null
        // arms
        val cheer = pose == Pose.CHEER
        // left arm relaxed / cheering
        if (cheer) { limb(-0.27f, 1.28f, -0.42f, 1.62f, 0.13f, d.jacketDark); f.color = d.skin; c.drawCircle(-0.46f, 1.72f, 0.06f, f) }
        else { limb(-0.27f, 1.28f, -0.34f, 0.98f, 0.13f, d.jacketDark); limb(-0.34f, 0.98f, -0.32f, 0.8f, 0.115f, jacket); f.color = d.skin; c.drawCircle(-0.32f, 0.76f, 0.055f, f) }
        // right arm holding the ball up with the launcher gauntlet
        limb(0.27f, 1.28f, 0.38f, 1.02f, 0.13f, d.jacketDark)
        limb(0.38f, 1.02f, 0.36f, 1.22f + (if (cheer) 0.3f else 0f), 0.115f, jacket)
        val bx = 0.36f
        val by = 1.36f + (if (cheer) 0.3f else 0f)
        rr(bx - 0.08f, by - 0.22f, bx + 0.08f, by - 0.06f, 0.04f, 0xFF2A3350.toInt(), 0xFF6A7898.toInt())
        f.color = d.accent; c.drawCircle(bx, by - 0.14f, 0.03f, f)
        Theme.glow(c, bx, by, 0.24f, d.accent, 0.35f)
        f.shader = RadialGradient(bx - 0.03f, by + 0.04f, 0.13f, intArrayOf(0xFFFFFFFF.toInt(), ballLight, ballDark), floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(bx, by, 0.095f, f)
        f.shader = null
        // head
        f.color = d.skin
        c.drawCircle(0f, 1.44f, 0.07f, f)
        val hy = 1.6f
        f.shader = RadialGradient(-0.06f, hy + 0.06f, 0.3f, Theme.lerpColor(d.skin, 0xFFFFFFFF.toInt(), 0.15f), Theme.shade(d.skin, 0.88f), Shader.TileMode.CLAMP)
        c.drawCircle(0f, hy, 0.2f, f)
        f.shader = null
        c.drawCircle(-0.195f, hy, 0.045f, f.apply { color = d.skin }); c.drawCircle(0.195f, hy, 0.045f, f)
        // face (eyes are drawn flipped-safe: circles)
        val blink = (t % 3.6f) < 0.12f
        for (side in intArrayOf(-1, 1)) {
            val ex = side * 0.075f
            if (blink) { s.color = 0xFF2A1A12.toInt(); s.strokeWidth = 0.02f; c.drawLine(ex - 0.03f, hy - 0.01f, ex + 0.03f, hy - 0.01f, s) }
            else {
                f.color = 0xFFFFFFFF.toInt(); c.drawCircle(ex, hy - 0.01f, 0.042f, f)
                f.color = 0xFF1A2440.toInt(); c.drawCircle(ex + 0.006f, hy - 0.014f, 0.028f, f)
                f.color = 0xFFFFFFFF.toInt(); c.drawCircle(ex + 0.016f, hy, 0.01f, f)
            }
            s.color = Theme.shade(d.hair, 0.8f); s.strokeWidth = 0.018f
            c.drawLine(ex - 0.035f, hy + 0.06f + (if (side > 0) 0.008f else 0f), ex + 0.035f, hy + 0.07f, s)
        }
        if (d.id == "blaze") { // signature sunglasses
            for (side in intArrayOf(-1, 1)) {
                r.set(side * 0.075f - 0.058f, hy - 0.045f, side * 0.075f + 0.058f, hy + 0.03f)
                f.shader = LinearGradient(0f, hy + 0.03f, 0f, hy - 0.045f, 0xFF3A4A6A.toInt(), 0xFF0A0E1A.toInt(), Shader.TileMode.CLAMP)
                c.drawRoundRect(r, 0.025f, 0.025f, f); f.shader = null
                f.color = 0x88FFFFFF.toInt(); c.drawCircle(side * 0.075f - 0.02f, hy + 0.008f, 0.012f, f)
            }
            s.color = 0xFF0A0E1A.toInt(); s.strokeWidth = 0.02f
            c.drawLine(-0.02f, hy, 0.02f, hy, s)
        }
        // smile
        s.color = 0xFF7A2E22.toInt(); s.strokeWidth = 0.02f
        r.set(-0.05f, hy - 0.13f, 0.05f, hy - 0.05f)
        c.drawArc(r, 200f, 140f, false, s)
        f.color = Theme.withAlpha(0xFFFF7A7A.toInt(), 0.35f)
        c.drawCircle(-0.12f, hy - 0.06f, 0.03f, f); c.drawCircle(0.12f, hy - 0.06f, 0.03f, f)
        hairFront(d, hy)
        c.restore()
    }

    private fun hairFront(d: CharacterDef, hy: Float) {
        f.color = d.hair
        when (d.hairStyle) {
            0 -> {
                p.reset(); p.moveTo(-0.22f, hy + 0.02f)
                p.lineTo(-0.2f, hy + 0.2f); p.lineTo(-0.1f, hy + 0.3f); p.lineTo(0.05f, hy + 0.32f); p.lineTo(0.18f, hy + 0.24f); p.lineTo(0.22f, hy + 0.04f)
                p.lineTo(0.14f, hy + 0.12f); p.lineTo(0.08f, hy + 0.06f); p.lineTo(0.02f, hy + 0.13f); p.lineTo(-0.06f, hy + 0.07f); p.lineTo(-0.12f, hy + 0.14f); p.close()
                canvas.drawPath(p, f)
                // swept fringe
                p.reset(); p.moveTo(-0.2f, hy + 0.16f); p.quadTo(0f, hy + 0.3f, 0.21f, hy + 0.1f); p.quadTo(0.05f, hy + 0.16f, -0.2f, hy + 0.16f); p.close()
                f.color = Theme.lerpColor(d.hair, 0xFFFFFFFF.toInt(), 0.12f); canvas.drawPath(p, f)
            }
            1 -> {
                p.reset(); p.moveTo(-0.23f, hy - 0.05f); p.quadTo(-0.25f, hy + 0.3f, 0f, hy + 0.24f); p.quadTo(0.25f, hy + 0.3f, 0.23f, hy - 0.05f)
                p.quadTo(0.18f, hy + 0.12f, 0.02f, hy + 0.1f); p.quadTo(-0.16f, hy + 0.14f, -0.23f, hy - 0.05f); p.close()
                canvas.drawPath(p, f)
            }
            2 -> {
                rr(-0.22f, hy + 0.06f, 0.22f, hy + 0.24f, 0.1f, d.accent, Theme.lerpColor(d.accent, 0xFFFFFFFF.toInt(), 0.25f))
                rr(-0.06f, hy + 0.06f, 0.3f, hy + 0.1f, 0.02f, Theme.shade(d.accent, 0.7f))
            }
            3 -> {
                p.reset(); p.moveTo(-0.06f, hy + 0.15f); p.lineTo(0f, hy + 0.38f); p.lineTo(0.06f, hy + 0.15f); p.close()
                canvas.drawPath(p, f)
                rr(-0.2f, hy + 0.1f, 0.2f, hy + 0.16f, 0.03f, Theme.shade(d.hair, 0.8f))
            }
            else -> {
                p.reset(); p.moveTo(-0.24f, hy - 0.08f); p.quadTo(-0.26f, hy + 0.32f, 0f, hy + 0.3f); p.quadTo(0.26f, hy + 0.32f, 0.24f, hy - 0.08f)
                p.lineTo(0.17f, hy - 0.08f); p.lineTo(0.17f, hy + 0.1f); p.lineTo(-0.17f, hy + 0.1f); p.lineTo(-0.17f, hy - 0.08f); p.close()
                f.shader = LinearGradient(0f, hy + 0.3f, 0f, hy - 0.1f, 0xFFFFFFFF.toInt(), 0xFFB8C4DE.toInt(), Shader.TileMode.CLAMP)
                canvas.drawPath(p, f)
                f.shader = null
                f.color = d.accent; r.set(-0.24f, hy + 0.1f, 0.24f, hy + 0.13f); canvas.drawRect(r, f)
            }
        }
    }

    @Suppress("unused")
    private fun unused() = cos(0f)
}
