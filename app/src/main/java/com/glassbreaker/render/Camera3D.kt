package com.glassbreaker.render

import kotlin.math.min

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import com.glassbreaker.ui.Theme

/**
 * Pinhole camera looking down +z with a fixed horizon (no pitch), giving a cinematic third-person
 * runner view on a plain Canvas: screen x = cx + (x - camX)·f / dz, screen y = horizon + (camY - y)·f / dz.
 */
class Camera3D {
    var x = 0f
    var y = 4.3f
    var z = 0f
    var f = 640f
    var cx = 360f
    var horizon = 560f
    var near = 0.8f

    fun dz(pz: Float) = (pz - z).coerceAtLeast(near)
    fun sx(px: Float, pz: Float) = cx + (px - x) * f / dz(pz)
    fun sy(py: Float, pz: Float) = horizon + (y - py) * f / dz(pz)
    fun scale(pz: Float) = f / dz(pz)
    fun visible(pz: Float) = pz - z > near
}

/** Shared 3D drawing primitives on top of [Camera3D]. */
class Draw3D(val cam: Camera3D) {
    val path = Path()
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    val rect = RectF()

    fun begin() = path.reset()
    fun moveTo(x: Float, y: Float, z: Float) = path.moveTo(cam.sx(x, z), cam.sy(y, z))
    fun lineTo(x: Float, y: Float, z: Float) = path.lineTo(cam.sx(x, z), cam.sy(y, z))

    fun quad(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float, x3: Float, y3: Float, z3: Float): Path {
        path.reset()
        moveTo(x0, y0, z0); lineTo(x1, y1, z1); lineTo(x2, y2, z2); lineTo(x3, y3, z3); path.close()
        return path
    }

    fun fillQuad(c: Canvas, color: Int, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float, x3: Float, y3: Float, z3: Float) {
        quad(x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3)
        fill.shader = null
        fill.color = color
        c.drawPath(path, fill)
    }

    /** Front-face rectangle (facing the camera) at depth z. */
    fun faceRect(x0: Float, y0: Float, x1: Float, y1: Float, z: Float): RectF {
        rect.set(cam.sx(x0, z), cam.sy(y1, z), cam.sx(x1, z), cam.sy(y0, z))
        return rect
    }

    /**
     * Axis-aligned box. Draws the visible top, inner side and front faces. Colours may be null to skip.
     * [frontTop]/[frontBottom] give the front face a vertical gradient.
     */
    fun box(
        c: Canvas, x0: Float, x1: Float, y0: Float, y1: Float, z0: Float, z1: Float,
        frontTop: Int, frontBottom: Int, side: Int, top: Int?, alpha: Float = 1f, sideDark: Int? = null,
    ) {
        if (!cam.visible(z1)) return
        val zf = maxOf(z0, cam.z + cam.near)
        // top
        if (top != null && y1 < cam.y) {
            fill.shader = null
            fill.color = Theme.withAlpha(top, alpha)
            c.drawPath(quad(x0, y1, zf, x1, y1, zf, x1, y1, z1, x0, y1, z1), fill)
        }
        // side facing the camera axis
        if (x1 < cam.x) {
            quad(x1, y0, zf, x1, y1, zf, x1, y1, z1, x1, y0, z1)
            fill.shader = if (sideDark != null) LinearGradient(cam.sx(x1, zf), 0f, cam.sx(x1, z1), 0f, Theme.withAlpha(side, alpha), Theme.withAlpha(sideDark, alpha), Shader.TileMode.CLAMP) else null
            fill.color = Theme.withAlpha(side, alpha)
            c.drawPath(path, fill)
            fill.shader = null
        } else if (x0 > cam.x) {
            quad(x0, y0, zf, x0, y1, zf, x0, y1, z1, x0, y0, z1)
            fill.shader = if (sideDark != null) LinearGradient(cam.sx(x0, zf), 0f, cam.sx(x0, z1), 0f, Theme.withAlpha(side, alpha), Theme.withAlpha(sideDark, alpha), Shader.TileMode.CLAMP) else null
            fill.color = Theme.withAlpha(side, alpha)
            c.drawPath(path, fill)
            fill.shader = null
        }
        // front
        if (z0 >= cam.z + cam.near) {
            val r = faceRect(x0, y0, x1, y1, z0)
            fill.shader = if (frontTop != frontBottom) LinearGradient(0f, r.top, 0f, r.bottom, Theme.withAlpha(frontTop, alpha), Theme.withAlpha(frontBottom, alpha), Shader.TileMode.CLAMP) else null
            fill.color = Theme.withAlpha(frontTop, alpha)
            c.drawRect(r, fill)
            fill.shader = null
        }
    }

    fun line(c: Canvas, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, color: Int, width: Float) {
        if (!cam.visible(z0) && !cam.visible(z1)) return
        stroke.shader = null
        stroke.color = color
        stroke.strokeWidth = min(width, 26f)
        c.drawLine(cam.sx(x0, z0), cam.sy(y0, z0), cam.sx(x1, z1), cam.sy(y1, z1), stroke)
    }
}
