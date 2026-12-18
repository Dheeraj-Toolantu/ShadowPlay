package com.glassbreaker.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.glassbreaker.core.CharacterDef
import com.glassbreaker.ui.Theme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

enum class Pose { RUN, JUMP, SLIDE, CRASH, IDLE, CHEER, THROW }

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
        f.shader = null
        f.color = col
        if (top != null) Theme.linear(f, 0f, t, 0f, b, top, col)
        canvas.drawRoundRect(r, rad, rad, f)
        Theme.endLinear(f)
    }

    private lateinit var canvas: Canvas

    /** Limb as a thick rounded stroke from (x0,y0) to (x1,y1). */
    private fun limb(x0: Float, y0: Float, x1: Float, y1: Float, w: Float, col: Int) {
        s.shader = null
        s.color = col
        s.strokeWidth = w
        canvas.drawLine(x0, y0, x1, y1, s)
    }

    private fun light(col: Int, k: Float) = Theme.lerpColor(col, 0xFFFFFFFF.toInt(), k)
    private fun dark(col: Int, k: Float) = Theme.lerpColor(col, 0xFF000000.toInt(), k)

    /**
     * The crew's triangle logo: a glowing outer triangle with a dark cut-out and a bright core.
     * ([cx], [cy]) is the centre, [w] the base width; the apex points up.
     */
    private fun emblem(cx: Float, cy: Float, w: Float, accent: Int) {
        val h = w * 0.9f
        tri(cx, cy, w * 1.45f, h * 1.45f)
        f.shader = null
        f.color = Theme.withAlpha(accent, 0.22f)
        canvas.drawPath(p, f)
        tri(cx, cy, w, h)
        f.color = accent
        Theme.linear(f, 0f, cy + h * 0.6f, 0f, cy - h * 0.4f, light(accent, 0.45f), accent)
        canvas.drawPath(p, f)
        Theme.endLinear(f)
        tri(cx, cy - h * 0.04f, w * 0.5f, h * 0.5f)
        f.color = 0xFF121218.toInt()
        canvas.drawPath(p, f)
        tri(cx, cy - h * 0.06f, w * 0.18f, h * 0.18f)
        f.color = light(accent, 0.7f)
        canvas.drawPath(p, f)
    }

    private fun tri(cx: Float, cy: Float, w: Float, h: Float) {
        p.reset()
        p.moveTo(cx - w * 0.5f, cy - h * 0.4f)
        p.lineTo(cx + w * 0.5f, cy - h * 0.4f)
        p.lineTo(cx, cy + h * 0.6f)
        p.close()
    }

    /** Back-view hoodie torso outline. */
    private fun torsoBack() {
        p.reset()
        p.moveTo(-0.21f, 0.8f); p.lineTo(0.21f, 0.8f)
        p.quadTo(0.31f, 1.04f, 0.29f, 1.31f); p.quadTo(0f, 1.43f, -0.29f, 1.31f)
        p.quadTo(-0.31f, 1.04f, -0.21f, 0.8f); p.close()
    }

    /** Sneaker seen from behind; [sole] shows the tread when the foot kicks up. */
    private fun shoeBack(x: Float, y: Float, sole: Boolean, d: CharacterDef) {
        rr(x - 0.095f, y + 0.03f, x + 0.095f, y + 0.17f, 0.065f, d.shoes, light(d.shoes, 0.3f))
        rr(x - 0.032f, y + 0.1f, x + 0.032f, y + 0.2f, 0.022f, 0xFFF4F6FA.toInt())
        val st = if (sole) 0.095f else 0.05f
        rr(x - 0.1f, y - 0.005f, x + 0.1f, y + st, 0.035f, 0xFFDCE1EA.toInt(), 0xFFFFFFFF.toInt())
        if (sole) {
            s.shader = null; s.color = 0xFFAAB2C4.toInt(); s.strokeWidth = 0.014f
            canvas.drawLine(x - 0.06f, y + 0.025f, x + 0.06f, y + 0.025f, s)
            canvas.drawLine(x - 0.06f, y + 0.06f, x + 0.06f, y + 0.06f, s)
            f.color = d.accent; canvas.drawCircle(x, y + 0.043f, 0.018f, f)
        }
    }

    /** One sleeve: upper arm, forearm with an accent stripe, cuff, then a fist or the launcher gauntlet. */
    private fun arm(sx: Float, sy: Float, ex: Float, ey: Float, hx: Float, hy: Float, d: CharacterDef, gauntlet: Boolean) {
        limb(sx, sy, ex, ey, 0.15f, d.jacket)
        limb(sx, sy, ex, ey, 0.035f, d.accent)
        limb(ex, ey, hx, hy, 0.13f, dark(d.jacket, 0.15f))
        val cx = ex + (hx - ex) * 0.82f
        val cy = ey + (hy - ey) * 0.82f
        f.shader = null
        f.color = d.accent; canvas.drawCircle(cx, cy, 0.075f, f)
        if (gauntlet) {
            rr(hx - 0.08f, hy - 0.075f, hx + 0.08f, hy + 0.09f, 0.04f, 0xFF2A3350.toInt(), 0xFF6A7898.toInt())
            f.color = d.accent; canvas.drawCircle(hx, hy + 0.01f, 0.032f, f)
        } else {
            f.color = d.skin; canvas.drawCircle(hx, hy, 0.062f, f)
            f.color = dark(d.skin, 0.15f); canvas.drawCircle(hx, hy - 0.02f, 0.035f, f)
        }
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
        val sp = sin(phase)
        val moving = pose == Pose.RUN || pose == Pose.JUMP
        // motion streaks trailing back toward the camera
        if (moving) {
            s.shader = null; s.strokeWidth = 0.035f
            for (j in 0..2) for (side in SIDES) {
                var q = (phase * 0.22f + j * 0.37f + (if (side > 0) 0.5f else 0f)) % 1f
                if (q < 0f) q += 1f
                val x0 = side * (0.44f + 0.06f * j) + side * 0.12f * q
                val y0 = 0.4f + j * 0.42f - 0.3f * q
                s.color = Theme.withAlpha(light(d.accent, 0.3f), 0.5f * (1f - q))
                canvas.drawLine(x0, y0, x0 + side * 0.07f, y0 - 0.32f, s)
            }
        }
        var bob = 0f
        var squash = 1f
        var rot = lean * 9f
        when (pose) {
            Pose.RUN -> { bob = abs(sp) * 0.07f; rot += sp * 3f }
            Pose.JUMP -> rot += (k - 0.5f) * 6f
            Pose.SLIDE -> squash = 0.55f
            Pose.CRASH -> rot += (k * 220f).coerceAtMost(80f)
            else -> {}
        }
        // motion shadow: a faint afterimage of the body, a step behind the runner
        if (moving) {
            c.save()
            c.translate(-lean * 0.2f - sp * 0.03f, bob * 0.4f - 0.1f)
            c.rotate(rot * 0.5f, 0f, 0.6f)
            c.scale(1.08f, 1.08f)
            f.shader = null
            f.color = Theme.withAlpha(d.accent, 0.2f)
            torsoBack(); canvas.drawPath(p, f)
            canvas.drawCircle(0f, 1.58f, 0.21f, f)
            c.restore()
        }
        c.rotate(rot, 0f, 0.6f)
        c.translate(0f, bob)
        if (pose == Pose.SLIDE) c.scale(1.12f, squash)
        val pants = d.pants
        // legs: the planted leg first, the kicking leg (nearer the camera) on top
        val legTop = 0.82f
        val tuck = if (pose == Pose.JUMP) sin(PI.toFloat() * k) * 0.34f else 0f
        val liftL = legLift(pose, phase, -1, tuck)
        val liftR = legLift(pose, phase, 1, tuck)
        for (pass in 0..1) {
            val side = if ((liftL <= liftR) == (pass == 0)) -1 else 1
            val lift = if (side < 0) liftL else liftR
            val hx = side * 0.105f
            val kx = hx + side * 0.035f
            val ky = 0.44f + lift * 0.4f
            val fx = hx + side * 0.015f
            val fy = lift * 0.55f
            limb(hx, legTop, kx, ky, 0.175f, dark(pants, 0.1f))
            limb(kx, ky, fx, fy + 0.12f, 0.15f, pants)
            limb(kx + side * 0.07f, ky + 0.05f, kx + side * 0.07f, ky + 0.22f, 0.02f, Theme.withAlpha(d.accent, 0.7f))
            shoeBack(fx, fy, lift > 0.08f, d)
        }
        // arms: an arm swung forward sits behind the torso, one swung back sits in front of it
        for (pass in 0..1) {
            if (pass == 1) torso(d)
            for (side in SIDES) {
                val raise = if (side > 0) throwK else 0f
                val sw = if (pose == Pose.RUN) -sp * side else 0f
                val front = sw < 0f || raise > 0.05f || pose != Pose.RUN
                if (front != (pass == 1)) continue
                val sx = side * 0.27f
                val sy = 1.3f
                var ex: Float; var ey: Float; var hx: Float; var hy: Float
                when {
                    pose == Pose.JUMP -> { ex = side * 0.46f; ey = 1.48f + 0.08f * k; hx = side * 0.52f; hy = 1.74f }
                    pose == Pose.CRASH -> { ex = side * 0.5f; ey = 1.5f; hx = side * 0.64f; hy = 1.7f }
                    pose == Pose.SLIDE -> { ex = side * 0.42f; ey = 1.06f; hx = side * 0.56f; hy = 0.9f }
                    raise > 0.05f -> { ex = side * (0.38f - 0.08f * raise); ey = 1.08f + 0.4f * raise; hx = ex + side * 0.02f; hy = ey - 0.2f + 0.5f * raise }
                    else -> { ex = side * 0.38f; ey = 1.07f + 0.06f * sw; hx = side * (0.32f - 0.08f * sw); hy = 0.93f + 0.32f * max(0f, sw) }
                }
                arm(sx, sy, ex, ey, hx, hy, d, side > 0)
            }
        }
        // head
        val hy = 1.58f
        f.shader = null
        f.color = dark(d.skin, 0.1f)
        canvas.drawCircle(0f, 1.45f, 0.08f, f) // neck
        f.color = d.skin
        canvas.drawCircle(-0.19f, hy - 0.01f, 0.045f, f); canvas.drawCircle(0.19f, hy - 0.01f, 0.045f, f) // ears
        hairBack(d, hy)
        // hood collar round the neck
        p.reset(); p.moveTo(-0.2f, 1.36f); p.quadTo(0f, 1.5f, 0.2f, 1.36f); p.quadTo(0f, 1.42f, -0.2f, 1.36f); p.close()
        f.color = dark(d.accent, 0.2f); canvas.drawPath(p, f)
        if (alpha < 1f) c.restore()
        c.restore()
    }

    private fun legLift(pose: Pose, phase: Float, side: Int, tuck: Float) = when (pose) {
        Pose.RUN -> max(0f, sin(phase + if (side < 0) 0f else PI.toFloat())) * 0.44f
        Pose.JUMP -> tuck + (if (side < 0) 0.08f else 0f)
        else -> 0f
    }

    /** Back of the hoodie: body, hem, seams, the hood lying across the shoulders and the triangle logo. */
    private fun torso(d: CharacterDef) {
        val jacket = d.jacket
        torsoBack()
        f.color = jacket
        Theme.linear(f, -0.3f, 0f, 0.3f, 0f, light(jacket, 0.16f), d.jacketDark)
        canvas.drawPath(p, f)
        Theme.endLinear(f)
        // shoulder yoke in the accent colour
        p.reset(); p.moveTo(-0.29f, 1.31f); p.quadTo(-0.3f, 1.2f, -0.24f, 1.17f); p.lineTo(0.24f, 1.17f); p.quadTo(0.3f, 1.2f, 0.29f, 1.31f); p.quadTo(0f, 1.43f, -0.29f, 1.31f); p.close()
        f.color = dark(d.accent, 0.15f); canvas.drawPath(p, f)
        // hem band with an accent stripe
        rr(-0.22f, 0.76f, 0.22f, 0.87f, 0.035f, d.jacketDark)
        s.shader = null; s.color = d.accent; s.strokeWidth = 0.022f
        canvas.drawLine(-0.21f, 0.835f, 0.21f, 0.835f, s)
        // side seams
        s.strokeWidth = 0.03f
        canvas.drawLine(-0.215f, 0.88f, -0.27f, 1.18f, s); canvas.drawLine(0.215f, 0.88f, 0.27f, 1.18f, s)
        // the hood, lying down the upper back
        p.reset(); p.moveTo(-0.21f, 1.37f); p.quadTo(-0.24f, 1.16f, 0f, 1.12f); p.quadTo(0.24f, 1.16f, 0.21f, 1.37f); p.close()
        f.color = d.accent
        Theme.linear(f, 0f, 1.12f, 0f, 1.37f, dark(d.accent, 0.3f), light(d.accent, 0.12f))
        canvas.drawPath(p, f)
        Theme.endLinear(f)
        s.color = dark(d.accent, 0.5f); s.strokeWidth = 0.022f
        p.reset(); p.moveTo(-0.12f, 1.35f); p.quadTo(0f, 1.2f, 0.12f, 1.35f)
        canvas.drawPath(p, s)
        emblem(0f, 0.98f, 0.24f, d.accent)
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

    /** Front view for menus: a hero stance in shades, holding a metal ball up on the launcher. */
    fun drawFront(c: Canvas, x: Float, feetY: Float, u: Float, d: CharacterDef, t: Float, pose: Pose = Pose.IDLE, ballLight: Int = 0xFFF4F7FF.toInt(), ballDark: Int = 0xFF59647E.toInt(), alpha: Float = 1f) {
        canvas = c
        c.save()
        c.translate(x, feetY)
        c.scale(u, -u)
        if (alpha < 1f) c.saveLayerAlpha(-1.2f, -0.3f, 1.2f, 2.4f, (alpha * 255).toInt())
        val cheer = pose == Pose.CHEER
        val bob = if (cheer) abs(sin(t * 6f)) * 0.08f else sin(t * 2.4f) * 0.015f
        // shadow
        f.shader = null
        f.color = 0x55000000
        r.set(-0.45f, -0.05f, 0.45f, 0.07f); c.drawOval(r, f)
        c.translate(0f, bob)
        val jacket = d.jacket
        // legs in a wide, planted stance
        for (side in SIDES) {
            val hx = side * 0.11f
            val kx = side * 0.16f
            val fx = side * 0.19f
            limb(hx, 0.82f, kx, 0.44f, 0.17f, light(d.pants, 0.06f))
            limb(kx, 0.44f, fx, 0.11f, 0.15f, d.pants)
            s.color = Theme.withAlpha(0xFF000000.toInt(), 0.35f); s.strokeWidth = 0.014f
            c.drawLine(kx - side * 0.02f, 0.5f, kx + side * 0.03f, 0.4f, s)
            // sneaker: upper, white toe cap, sole and laces
            rr(fx - 0.12f, 0.02f, fx + 0.12f, 0.16f, 0.07f, d.shoes, light(d.shoes, 0.35f))
            rr(fx - 0.11f, 0.02f, fx + 0.11f, 0.07f, 0.03f, 0xFFF4F6FA.toInt())
            rr(fx - 0.125f, -0.005f, fx + 0.125f, 0.035f, 0.02f, 0xFFDCE1EA.toInt(), 0xFFFFFFFF.toInt())
            s.color = 0xFFFFFFFF.toInt(); s.strokeWidth = 0.014f
            c.drawLine(fx - 0.04f, 0.11f, fx + 0.04f, 0.11f, s); c.drawLine(fx - 0.04f, 0.135f, fx + 0.04f, 0.135f, s)
        }
        // hood up behind the head and shoulders
        p.reset(); p.moveTo(-0.3f, 1.3f); p.quadTo(-0.36f, 1.86f, 0f, 1.88f); p.quadTo(0.36f, 1.86f, 0.3f, 1.3f); p.close()
        f.color = d.accent
        Theme.linear(f, 0f, 1.88f, 0f, 1.3f, light(d.accent, 0.12f), dark(d.accent, 0.4f))
        c.drawPath(p, f)
        Theme.endLinear(f)
        p.reset(); p.moveTo(-0.24f, 1.36f); p.quadTo(-0.28f, 1.8f, 0f, 1.81f); p.quadTo(0.28f, 1.8f, 0.24f, 1.36f); p.close()
        f.color = dark(d.accent, 0.6f); c.drawPath(p, f)
        // torso
        p.reset()
        p.moveTo(-0.22f, 0.79f); p.lineTo(0.22f, 0.79f)
        p.quadTo(0.31f, 1.04f, 0.3f, 1.32f); p.quadTo(0f, 1.42f, -0.3f, 1.32f)
        p.quadTo(-0.31f, 1.04f, -0.22f, 0.79f); p.close()
        f.color = jacket
        Theme.linear(f, -0.3f, 1.32f, 0.3f, 0.79f, light(jacket, 0.2f), d.jacketDark)
        c.drawPath(p, f)
        Theme.endLinear(f)
        // kangaroo pocket
        p.reset(); p.moveTo(-0.17f, 0.86f); p.lineTo(0.17f, 0.86f); p.lineTo(0.13f, 1.0f); p.lineTo(-0.13f, 1.0f); p.close()
        f.color = Theme.withAlpha(d.jacketDark, 0.7f); c.drawPath(p, f)
        s.color = Theme.withAlpha(light(jacket, 0.3f), 0.5f); s.strokeWidth = 0.012f; c.drawPath(p, s)
        // hem band, zipper and pull
        rr(-0.23f, 0.76f, 0.23f, 0.85f, 0.035f, d.jacketDark)
        s.color = d.accent; s.strokeWidth = 0.02f
        c.drawLine(-0.22f, 0.815f, 0.22f, 0.815f, s)
        s.color = dark(d.jacketDark, 0.5f); s.strokeWidth = 0.022f
        c.drawLine(0f, 0.8f, 0f, 1.33f, s)
        rr(-0.018f, 1.2f, 0.018f, 1.27f, 0.01f, 0xFFC8D0E0.toInt())
        // drawstrings with aglets
        s.color = light(d.accent, 0.2f); s.strokeWidth = 0.018f
        c.drawLine(-0.06f, 1.36f, -0.075f, 1.14f, s); c.drawLine(0.06f, 1.36f, 0.08f, 1.12f, s)
        f.color = 0xFFF4F6FA.toInt(); c.drawCircle(-0.075f, 1.13f, 0.018f, f); c.drawCircle(0.08f, 1.11f, 0.018f, f)
        // triangle logo on the chest
        emblem(0.17f, 1.13f, 0.12f, d.accent)
        // hood rim round the neck
        p.reset(); p.moveTo(-0.27f, 1.3f); p.quadTo(-0.2f, 1.52f, 0f, 1.44f); p.quadTo(0.2f, 1.52f, 0.27f, 1.3f); p.quadTo(0f, 1.4f, -0.27f, 1.3f); p.close()
        f.color = d.accent
        Theme.linear(f, 0f, 1.3f, 0f, 1.5f, dark(d.accent, 0.25f), light(d.accent, 0.1f))
        c.drawPath(p, f)
        Theme.endLinear(f)
        // left arm: fist on the hip, or punching the air when cheering
        if (cheer) arm(-0.29f, 1.28f, -0.44f, 1.52f, -0.48f, 1.76f, d, false)
        else arm(-0.29f, 1.28f, -0.46f, 1.02f, -0.27f, 0.88f, d, false)
        if (pose == Pose.THROW) {
            // throwing arm flung out towards the upper right; the ball has already left the hand
            arm(0.29f, 1.3f, 0.52f, 1.42f, 0.74f, 1.62f, d, true)
            f.shader = null
            f.color = d.skin; c.drawCircle(0.79f, 1.67f, 0.06f, f)
        } else throwFree(c, d, cheer, ballLight, ballDark)
        // head
        f.color = dark(d.skin, 0.12f)
        c.drawCircle(0f, 1.44f, 0.075f, f)
        val hy = 1.62f
        f.shader = RadialGradient(-0.06f, hy + 0.06f, 0.3f, light(d.skin, 0.15f), Theme.shade(d.skin, 0.86f), Shader.TileMode.CLAMP)
        c.drawCircle(0f, hy, 0.205f, f)
        f.shader = null
        f.color = d.skin
        c.drawCircle(-0.2f, hy - 0.01f, 0.045f, f); c.drawCircle(0.2f, hy - 0.01f, 0.045f, f)
        // brows set above the shades
        s.color = dark(d.hair, 0.2f); s.strokeWidth = 0.026f
        c.drawLine(-0.15f, hy + 0.075f, -0.04f, hy + 0.055f, s); c.drawLine(0.04f, hy + 0.055f, 0.15f, hy + 0.075f, s)
        shades(hy, t, d.accent)
        // nose and a confident grin
        s.color = Theme.shade(d.skin, 0.75f); s.strokeWidth = 0.016f
        c.drawLine(0f, hy - 0.04f, 0.015f, hy - 0.07f, s)
        s.color = 0xFF7A2E22.toInt(); s.strokeWidth = 0.022f
        r.set(-0.06f, hy - 0.15f, 0.07f, hy - 0.06f)
        c.drawArc(r, 195f, 120f, false, s)
        hairFront(d, hy)
        if (alpha < 1f) c.restore()
        c.restore()
    }

    /** Right arm holding the ball up on the launcher gauntlet. */
    private fun throwFree(c: Canvas, d: CharacterDef, cheer: Boolean, ballLight: Int, ballDark: Int) {
        val lift = if (cheer) 0.3f else 0f
        arm(0.29f, 1.28f, 0.44f, 1.04f, 0.42f, 1.18f + lift, d, true)
        val bx = 0.42f
        val by = 1.36f + lift
        Theme.glow(c, bx, by, 0.24f, d.accent, 0.35f)
        f.shader = RadialGradient(bx - 0.03f, by + 0.04f, 0.13f, intArrayOf(0xFFFFFFFF.toInt(), ballLight, ballDark), floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(bx, by, 0.095f, f)
        f.shader = null
    }

    /** Wraparound sunglasses with a reflection and a glint that sweeps across every few seconds. */
    private fun shades(hy: Float, t: Float, accent: Int) {
        // temple arms back to the ears
        s.shader = null; s.color = 0xFF0A0C14.toInt(); s.strokeWidth = 0.022f
        canvas.drawLine(-0.165f, hy + 0.02f, -0.2f, hy + 0.01f, s); canvas.drawLine(0.165f, hy + 0.02f, 0.2f, hy + 0.01f, s)
        for (side in SIDES) {
            p.reset()
            p.moveTo(side * 0.012f, hy + 0.035f)
            p.lineTo(side * 0.17f, hy + 0.04f)
            p.quadTo(side * 0.175f, hy - 0.06f, side * 0.09f, hy - 0.06f)
            p.quadTo(side * 0.02f, hy - 0.055f, side * 0.012f, hy + 0.035f)
            p.close()
            f.color = 0xFF0A0E1A.toInt()
            Theme.linear(f, 0f, hy + 0.04f, 0f, hy - 0.06f, 0xFF3A4C72.toInt(), 0xFF05070D.toInt())
            canvas.drawPath(p, f)
            Theme.endLinear(f)
            s.color = 0xFF05060A.toInt(); s.strokeWidth = 0.016f
            canvas.drawPath(p, s)
            // tinted reflection streak
            s.color = Theme.withAlpha(accent, 0.55f); s.strokeWidth = 0.014f
            canvas.drawLine(side * 0.05f, hy - 0.035f, side * 0.12f, hy + 0.015f, s)
        }
        s.color = 0xFF0A0C14.toInt(); s.strokeWidth = 0.02f
        canvas.drawLine(-0.02f, hy + 0.025f, 0.02f, hy + 0.025f, s)
        // glint
        val g = (t % 3.2f) / 0.45f
        if (g < 1f) {
            val gx = -0.17f + 0.34f * g
            s.color = Theme.withAlpha(0xFFFFFFFF.toInt(), 0.85f * sin(PI.toFloat() * g)); s.strokeWidth = 0.022f
            canvas.drawLine(gx - 0.02f, hy - 0.05f, gx + 0.03f, hy + 0.03f, s)
        }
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
                f.color = 0xFFB8C4DE.toInt()
                Theme.linear(f, 0f, hy + 0.3f, 0f, hy - 0.1f, 0xFFFFFFFF.toInt(), 0xFFB8C4DE.toInt())
                canvas.drawPath(p, f)
                Theme.endLinear(f)
                f.color = d.accent; r.set(-0.24f, hy + 0.1f, 0.24f, hy + 0.13f); canvas.drawRect(r, f)
            }
        }
    }

    private val SIDES = intArrayOf(-1, 1)
}
