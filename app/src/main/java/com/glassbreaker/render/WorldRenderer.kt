package com.glassbreaker.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import com.glassbreaker.core.BallDef
import com.glassbreaker.core.CharacterDef
import com.glassbreaker.core.Difficulty
import com.glassbreaker.core.GlassType
import com.glassbreaker.core.Obstacle
import com.glassbreaker.core.ObstacleKind
import com.glassbreaker.core.PowerUp
import com.glassbreaker.core.RunSim
import com.glassbreaker.core.RunnerState
import com.glassbreaker.core.Scenery
import com.glassbreaker.core.Tuning
import com.glassbreaker.core.WorldDef
import com.glassbreaker.engine.Game
import com.glassbreaker.ui.Icon
import com.glassbreaker.ui.Icons
import com.glassbreaker.ui.Theme
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Pseudo-3D renderer for a run: camera director, parallax backdrop, road, per-world scenery,
 * obstacles, glass, coins, pickups, balls and the runner, painted far-to-near.
 */
class WorldRenderer {
    val cam = Camera3D()
    val d = Draw3D(cam)
    val glass = GlassFx(d)
    var world: WorldDef = com.glassbreaker.core.Catalog.worlds[0]
    var character: CharacterDef = com.glassbreaker.core.Catalog.characters[0]
    var ball: BallDef = com.glassbreaker.core.Catalog.balls[0]

    // camera director state
    private var camX = 0f
    private var camYOff = 0f
    private var fovK = 1f
    private var push = 0f
    var shake = 0f
    private var shakeT = 0f
    var tilt = 0f
    var reducedCamera = false
    var reducedFx = false
    /** Lateral offset added to the camera (e.g. menu attract mode). */
    var horizonFrac = 0.3f

    private val mtx = Matrix()
    private val src = FloatArray(8)
    private val dst = FloatArray(8)
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    private val RW = 3.75f // road half width
    private val farZ get() = Tuning.VIEW_DIST

    // ------------------------------------------------------------------ camera
    fun updateCamera(sim: RunSim, dt: Float) {
        val k = min(1f, dt * 7f)
        camX += (sim.x * 0.7f - camX) * k
        val wantY = when (sim.state) {
            RunnerState.JUMP -> sim.y * 0.38f
            RunnerState.SLIDE -> -0.35f
            else -> 0f
        }
        camYOff += (wantY - camYOff) * min(1f, dt * 6f)
        val mul = sim.speed / Tuning.BASE_SPEED
        val wantFov = if (reducedCamera) 1f else 1f / (1f + (mul - 1f) * 0.22f)
        fovK += (wantFov - fovK) * min(1f, dt * 2f)
        val slow = if (sim.comboSlowT > 0f || sim.timeScale < 0.8f) 1f else 0f
        push += ((if (reducedCamera) slow * 0.3f else slow) - push) * min(1f, dt * 5f)
        if (shake > 0f) shake = max(0f, shake - dt * 2.5f)
        shakeT += dt
        val lean = ((Tuning.laneX(sim.lane) - sim.x) / Tuning.LANE_W).coerceIn(-1f, 1f)
        tilt += ((if (reducedCamera) 0f else -lean * 1.6f) - tilt) * min(1f, dt * 8f)
        place(sim.s, sim.speed)
    }

    /** Places the camera behind distance [s]; used directly by menu backdrops. */
    fun place(s: Float, speed: Float = Tuning.BASE_SPEED) {
        cam.x = camX
        cam.y = 5.6f + camYOff
        cam.z = s - 5.0f + push * 1.0f
        cam.f = 660f * fovK * (1f + push * 0.06f)
        cam.cx = Game.W / 2
        cam.horizon = Game.H * horizonFrac - camYOff * 30f
        val sh = if (reducedCamera) shake * 0.25f else shake
        if (sh > 0f) {
            cam.cx += sin(shakeT * 61f) * 14f * sh
            cam.horizon += sin(shakeT * 47f + 1f) * 10f * sh
        }
    }

    // ------------------------------------------------------------------ frame
    private class Item(var z: Float = 0f, var kind: Int = 0, var ref: Any? = null, var i: Int = 0)
    private val pool = ArrayList<Item>()
    private val items = ArrayList<Item>()
    private var used = 0
    private fun item(z: Float, kind: Int, ref: Any?, i: Int = 0) {
        if (used >= pool.size) pool.add(Item())
        val it = pool[used++]
        it.z = z; it.kind = kind; it.ref = ref; it.i = i
        items.add(it)
    }
    private val byZ = Comparator<Item> { a, b -> b.z.compareTo(a.z) }

    private companion object {
        const val K_OBST = 0; const val K_COIN = 1; const val K_PICK = 2; const val K_BALL = 3; const val K_RUNNER = 4
        const val K_SCEN_L = 5; const val K_SCEN_R = 6; const val K_ARCH = 7; const val K_LAMP = 8; const val K_SHARDS = 9
        const val K_TRACK = 10; const val K_TRAIN = 11
        // constant loop tables, hoisted so the per-frame draw loops do not allocate arrays
        val SIDES = intArrayOf(-1, 1)
        val LANE_LINES = floatArrayOf(-Tuning.LANE_W / 2, Tuning.LANE_W / 2)
        val X085 = floatArrayOf(-0.85f, 0.85f)
        val X090 = floatArrayOf(-0.9f, 0.9f)
        val X122 = floatArrayOf(-1.22f, 1.22f)
        /** Runner art is drawn a little larger than its 1.8 m hitbox so the hero reads clearly. */
        const val RUNNER_SCALE = 1.15f
        val ROAD_STOPS = floatArrayOf(0f, 0.25f, 1f)
        val HOLO_WORDS = arrayOf("SMASH", "GLASS", "RUN", "NEON", "FAST", "BREAK")
    }

    /**
     * Draws the world. [targetable] marks glass in tap range; [t] is wall time for animation.
     */
    fun draw(c: Canvas, sim: RunSim?, s: Float, t: Float, targetable: (Obstacle) -> Boolean = { false }, runnerVisible: Boolean = true) {
        trainClock = t
        c.save()
        if (tilt != 0f) c.rotate(tilt, Game.W / 2, Game.H * 0.7f)
        backdrop(c, s)
        road(c, s, t)
        if (sim != null) for (o in sim.obstacles) if (o.kind.ground) groundHazard(c, o, t)

        items.clear(); used = 0
        sceneryItems(s)
        if (sim != null) {
            for (o in sim.obstacles) if (!o.kind.ground && o.z + o.kind.len > cam.z + cam.near && o.z - s < farZ) item(o.z, K_OBST, o)
            for (cn in sim.coins) if (!cn.taken && cn.z > cam.z + 1f && cn.z - s < farZ) item(cn.z, K_COIN, cn)
            for (p in sim.pickups) if (!p.taken && p.z > cam.z + 1f && p.z - s < farZ) item(p.z, K_PICK, p)
            for (b in sim.balls) if (b.alive) item(b.z, K_BALL, b)
            if (runnerVisible) item(sim.s, K_RUNNER, sim)
        }
        item(s + 0.5f, K_SHARDS, null, 0) // marker: shards behind runner drawn before this
        items.sortWith(byZ)
        var shardsFarDone = false
        for (it in items) {
            if (!shardsFarDone && it.z <= s + 0.5f) { glass.drawShards(c, s + 0.5f, true); shardsFarDone = true }
            when (it.kind) {
                K_OBST -> obstacle(c, it.ref as Obstacle, sim!!, t, targetable)
                K_COIN -> coin(c, it.ref as com.glassbreaker.core.Coin, t)
                K_PICK -> pickup(c, it.ref as com.glassbreaker.core.Pickup, t)
                K_BALL -> ballDraw(c, it.ref as com.glassbreaker.core.Ball)
                K_RUNNER -> runner(c, it.ref as RunSim, t)
                K_SCEN_L, K_SCEN_R -> scenery(c, it.i, if (it.kind == K_SCEN_L) -1 else 1, t)
                K_ARCH -> arch(c, it.i, t)
                K_LAMP -> lamp(c, it.i, t)
                K_TRACK -> track(c, it.i)
                K_TRAIN -> trainCar(c, it.i, s)
            }
        }
        if (!shardsFarDone) glass.drawShards(c, s + 0.5f, true)
        glass.drawShards(c, s + 0.5f, false)
        weather(c, t)
        c.restore()
    }

    private fun fog(z: Float): Float {
        val dz = z - cam.z
        return (1f - ((dz - farZ * 0.62f) / (farZ * 0.38f)).coerceIn(0f, 1f)).let { it * it }
    }

    // ------------------------------------------------------------------ backdrop & road
    private fun backdrop(c: Canvas, s: Float) {
        // The backdrop is painted once for the resting horizon and then shifted with the camera.
        // Keying it on the live horizon (which moves every frame during jumps, slides and shake)
        // re-painted and re-uploaded a full-width bitmap per frame: the main source of stutter.
        val baseHz = (Game.H * horizonFrac).coerceAtLeast(200f)
        val bmp = Textures.backdrop(world, Game.W, baseHz, 1f)
        val par = (-camX * 9f).coerceIn(-80f, 80f)
        val dy = cam.horizon - baseHz
        rect.set(-80f + par, dy, Game.W + 80f + par, dy + bmp.height)
        if (dy > 0f) {
            Theme.fill.shader = null
            Theme.fill.color = world.skyTop
            c.drawRect(-80f, -80f, Game.W + 80f, dy + 1f, Theme.fill)
        }
        c.drawBitmap(bmp, null, rect, Textures.bmpPaint)
        if (rect.bottom < Game.H) {
            Theme.fill.shader = null
            Theme.fill.color = world.fog
            c.drawRect(-80f, rect.bottom - 2f, Game.W + 80f, Game.H + 80f, Theme.fill)
        }
        @Suppress("UNUSED_EXPRESSION") s
    }

    private fun road(c: Canvas, s: Float, t: Float) {
        val zn = cam.z + cam.near + 0.05f
        val zf = cam.z + farZ
        val yN = cam.sy(0f, zn); val yF = cam.sy(0f, zf)
        val side = when (world.scenery) {
            Scenery.CITY -> 0xFF232846.toInt(); Scenery.TEMPLE -> 0xFF5A4636.toInt(); Scenery.FROZEN -> 0xFFE6F2FF.toInt()
            Scenery.SPACE -> 0xFF2E354C.toInt(); Scenery.BRIDGE -> 0xFF22163A.toInt()
        }
        // ground beyond road (sidewalks / snow / deck)
        d.quad(-RW - 9f, 0f, zn, RW + 9f, 0f, zn, RW + 9f, 0f, zf, -RW - 9f, 0f, zf)
        Theme.linear(d.fill, 0f, yF, 0f, yN, Theme.lerpColor(side, world.fog, 0.6f), side)
        c.drawPath(d.path, d.fill)
        Theme.endLinear(d.fill)
        // raised sidewalks with paving seams beside the road
        val walk = world.scenery == Scenery.CITY || world.scenery == Scenery.TEMPLE || world.scenery == Scenery.FROZEN
        if (walk) sidewalks(c, zn, zf, yN, yF, side)
        // road: wet asphalt, tinted by the world
        val asphalt = world.scenery == Scenery.CITY || world.scenery == Scenery.TEMPLE
        val roadNear = if (asphalt) Theme.lerpColor(world.road, 0xFF2C3040.toInt(), 0.55f) else world.road
        val roadFar = if (asphalt) Theme.lerpColor(world.roadFar, 0xFF3A3A4A.toInt(), 0.35f) else world.roadFar
        d.quad(-RW, 0f, zn, RW, 0f, zn, RW, 0f, zf, -RW, 0f, zf)
        roadColors[0] = roadFar; roadColors[1] = Theme.lerpColor(roadFar, roadNear, 0.6f); roadColors[2] = roadNear
        d.fill.shader = LinearGradient(0f, yF, 0f, yN, roadColors, ROAD_STOPS, Shader.TileMode.CLAMP)
        c.drawPath(d.path, d.fill)
        d.fill.shader = null
        // wet sheen / centre glow
        if (world.scenery == Scenery.CITY || world.scenery == Scenery.BRIDGE) {
            d.quad(-1.6f, 0f, zn, 1.6f, 0f, zn, 0.4f, 0f, zf, -0.4f, 0f, zf)
            Theme.linear(d.fill, 0f, yF, 0f, yN, Theme.withAlpha(world.neonB, 0.22f), Theme.withAlpha(world.neonA, 0.02f))
            c.drawPath(d.path, d.fill)
            Theme.endLinear(d.fill)
        }
        // transverse seams (sell the speed)
        val seam = 7f
        var z = floor(zn / seam) * seam
        while (z < zf) {
            if (z > zn) {
                val a = fog(z) * 0.28f
                if (a > 0.01f) d.fillQuad(c, Theme.withAlpha(0xFF000000.toInt(), a), -RW, 0f, z, RW, 0f, z, RW, 0f, z + 0.18f, -RW, 0f, z + 0.18f)
            }
            z += seam
        }
        // dashed lane lines
        val dash = 6f
        z = floor(zn / dash) * dash
        while (z < zf) {
            val z0 = max(z, zn); val z1 = z + 3.8f
            if (z1 > zn) {
                val a = fog(z0)
                for (lx in LANE_LINES) {
                    d.fillQuad(c, Theme.withAlpha(world.line, 0.22f * a), lx - 0.3f, 0f, z0, lx + 0.3f, 0f, z0, lx + 0.3f, 0f, z1 + 0.4f, lx - 0.3f, 0f, z1 + 0.4f)
                    d.fillQuad(c, Theme.withAlpha(world.line, 0.95f * a), lx - 0.09f, 0f, z0, lx + 0.09f, 0f, z0, lx + 0.09f, 0f, z1, lx - 0.09f, 0f, z1)
                    d.fillQuad(c, Theme.withAlpha(0xFFFFF4C8.toInt(), 0.8f * a), lx - 0.03f, 0f, z0, lx + 0.03f, 0f, z0, lx + 0.03f, 0f, z1, lx - 0.03f, 0f, z1)
                }
            }
            z += dash
        }
        // solid edge lines
        if (asphalt) for (sx in SIDES) {
            val ex = sx * (RW - 0.5f)
            d.fillQuad(c, 0xDDF2F4FA.toInt(), ex - 0.07f, 0f, zn, ex + 0.07f, 0f, zn, ex + 0.07f, 0f, zf, ex - 0.07f, 0f, zf)
        }
        // glowing chevrons painted in the middle lane
        if (world.scenery != Scenery.SPACE) {
            val gap = 34f
            var cz = floor(zn / gap) * gap + 12f
            while (cz < zf) {
                val near = cz - cam.z
                if (near > 3f) {
                    // fade out before the chevrons reach the camera, where their shape would distort
                    val a = fog(cz) * ((near - 3f) / 4f).coerceIn(0f, 1f)
                    for (q in 0..2) chevron(c, cz + q * 1.3f, Theme.withAlpha(world.neonA, a * (0.85f - q * 0.2f)))
                }
                cz += gap
            }
        }
        // neon edges
        for (sx in SIDES) {
            val ex = sx * (RW - 0.08f)
            d.quad(ex - 0.28f, 0f, zn, ex + 0.28f, 0f, zn, ex + 0.28f, 0f, zf, ex - 0.28f, 0f, zf)
            Theme.linear(d.fill, 0f, yF, 0f, yN, Theme.withAlpha(world.neonA, 0.05f), Theme.withAlpha(world.neonA, 0.35f))
            c.drawPath(d.path, d.fill)
            Theme.endLinear(d.fill)
            d.quad(ex - 0.07f, 0f, zn, ex + 0.07f, 0f, zn, ex + 0.07f, 0f, zf, ex - 0.07f, 0f, zf)
            Theme.linear(d.fill, 0f, yF, 0f, yN, Theme.withAlpha(world.neonA, 0.3f), Theme.lerpColor(world.neonA, 0xFFFFFFFF.toInt(), 0.5f))
            c.drawPath(d.path, d.fill)
            Theme.endLinear(d.fill)
            // curb
            d.quad(sx * RW, 0f, zn, sx * RW, 0.22f, zn, sx * RW, 0.22f, zf, sx * RW, 0f, zf)
            d.fill.color = Theme.withAlpha(Theme.shade(side, 0.6f), 0.9f)
            c.drawPath(d.path, d.fill)
        }
        // horizon haze
        val hz = cam.horizon
        d.fill.shader = LinearGradient(0f, hz - 70f, 0f, hz + 40f, intArrayOf(0x00000000, Theme.withAlpha(world.fog, 0.85f), 0x00000000), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, hz - 70f, Game.W, hz + 40f, d.fill)
        d.fill.shader = null
        @Suppress("UNUSED_EXPRESSION") t; @Suppress("UNUSED_EXPRESSION") s
    }

    private fun groundHazard(c: Canvas, o: Obstacle, t: Float) {
        val z0 = max(o.z, cam.z + cam.near + 0.05f)
        val z1 = o.z + o.kind.len
        if (z1 <= z0 || o.z - cam.z > farZ) return
        val a = fog(o.z)
        val x0 = o.x - o.kind.hx; val x1 = o.x + o.kind.hx
        if (o.kind == ObstacleKind.GAP) {
            // void with depth: far wall lit, abyss gradient
            d.quad(x0, 0f, z0, x1, 0f, z0, x1, 0f, z1, x0, 0f, z1)
            Theme.linear(d.fill, 0f, cam.sy(0f, z1), 0f, cam.sy(0f, z0), 0xFF000000.toInt(), 0xFF0A0418.toInt(), a)
            c.drawPath(d.path, d.fill)
            Theme.endLinear(d.fill)
            if (z1 > cam.z + cam.near) {
                val r = d.faceRect(x0, -1.2f, x1, 0f, z1)
                Theme.linear(d.fill, 0f, r.top, 0f, r.bottom, Theme.shade(world.road, 1.4f), 0xFF000000.toInt(), a)
                c.drawRect(r, d.fill)
                Theme.endLinear(d.fill)
            }
            // hazard edge lights
            for (ez in floatArrayOf(o.z, z1)) if (ez > cam.z + cam.near) {
                d.line(c, x0, 0.02f, ez, x1, 0.02f, ez, Theme.withAlpha(Theme.ORANGE, a), max(2f, cam.scale(ez) * 0.08f))
                val blink = if (((t * 3f).toInt() % 2) == 0) 1f else 0.4f
                Textures.drawGlow(c, cam.sx(x0, ez), cam.sy(0.05f, ez), cam.scale(ez) * 0.35f, Theme.ORANGE, blink * a)
                Textures.drawGlow(c, cam.sx(x1, ez), cam.sy(0.05f, ez), cam.scale(ez) * 0.35f, Theme.ORANGE, blink * a)
            }
        } else {
            // damaged road: a molten crack field with broken, tilted slabs
            d.quad(x0, 0f, z0, x1, 0f, z0, x1, 0f, z1, x0, 0f, z1)
            Theme.linear(d.fill, 0f, cam.sy(0f, z1), 0f, cam.sy(0f, z0), 0xFF3A0A00.toInt(), 0xFF1A0500.toInt(), a)
            c.drawPath(d.path, d.fill)
            Theme.endLinear(d.fill)
            val pulse = 0.75f + 0.25f * sin(t * 5f + o.id)
            Textures.drawGlow(c, cam.sx(o.x, o.z + o.kind.len / 2), cam.sy(0.1f, o.z + o.kind.len / 2), cam.scale(o.z + 1.5f) * 2.2f, 0xFFFF5A10.toInt(), 0.55f * a * pulse)
            val rr = kotlin.random.Random(o.id)
            val cols = 3; val rows = 3
            val cw = (x1 - x0) / cols; val rl = o.kind.len / rows
            for (q in 0 until rows) for (k in 0 until cols) {
                val sz0 = o.z + q * rl + 0.12f; val sz1 = sz0 + rl - 0.24f
                if (sz0 < cam.z + cam.near + 0.1f) continue
                val sx0 = x0 + k * cw + 0.1f; val sx1 = sx0 + cw - 0.2f
                val lift = rr.nextFloat() * 0.28f
                val tiltL = rr.nextFloat() * 0.2f
                // lava seam (glowing gap around each slab)
                d.fillQuad(c, Theme.withAlpha(Theme.lerpColor(0xFFFF3A00.toInt(), 0xFFFFD040.toInt(), rr.nextFloat()), a * pulse), sx0 - 0.08f, 0.01f, sz0 - 0.08f, sx1 + 0.08f, 0.01f, sz0 - 0.08f, sx1 + 0.08f, 0.01f, sz1 + 0.08f, sx0 - 0.08f, 0.01f, sz1 + 0.08f)
                // slab top
                d.fillQuad(c, Theme.withAlpha(Theme.shade(world.road, 1.15f + rr.nextFloat() * 0.25f), a), sx0, lift + tiltL, sz0, sx1, lift, sz0, sx1, lift * 0.5f, sz1, sx0, lift * 0.5f + tiltL, sz1)
                // slab front edge
                if (lift > 0.05f) d.fillQuad(c, Theme.withAlpha(Theme.shade(world.road, 0.6f), a), sx0, 0f, sz0, sx1, 0f, sz0, sx1, lift, sz0, sx0, lift + tiltL, sz0)
            }
            for (sx in floatArrayOf(x0 + 0.15f, x1 - 0.15f)) if (o.z > cam.z + cam.near) cone(c, sx, o.z, a)
        }
    }

    private fun cone(c: Canvas, x: Float, z: Float, a: Float) {
        d.path.reset()
        d.moveTo(x - 0.22f, 0f, z); d.lineTo(x + 0.22f, 0f, z); d.lineTo(x + 0.03f, 0.62f, z); d.lineTo(x - 0.03f, 0.62f, z); d.path.close()
        d.fill.color = Theme.withAlpha(Theme.ORANGE, a)
        c.drawPath(d.path, d.fill)
        d.fill.color = Theme.withAlpha(0xFFFFFFFF.toInt(), a)
        val r = d.faceRect(x - 0.12f, 0.25f, x + 0.12f, 0.36f, z)
        c.drawRect(r, d.fill)
    }

    // ------------------------------------------------------------------ scenery
    private fun hash(k: Int, side: Int): Int {
        var h = k * 374761393 + side * 668265263 + world.id.hashCode() * 2246822519L.toInt()
        h = (h xor (h ushr 13)) * 1274126177
        return h xor (h ushr 16)
    }
    private fun rnd01(h: Int, salt: Int) = (((h * 31 + salt * 977) ushr 1) % 10000) / 10000f

    private val slot get() = when (world.scenery) { Scenery.CITY -> 15f; Scenery.TEMPLE -> 11f; Scenery.FROZEN -> 13f; Scenery.SPACE -> 12f; Scenery.BRIDGE -> 16f }

    private val roadColors = IntArray(3)

    /** Raised paving strips on both sides of the road, with seams every few metres. */
    private fun sidewalks(c: Canvas, zn: Float, zf: Float, yN: Float, yF: Float, ground: Int) {
        val paver = when (world.scenery) {
            Scenery.TEMPLE -> 0xFF8A7058.toInt(); Scenery.FROZEN -> 0xFFC8DAF0.toInt(); else -> 0xFF4A4E66.toInt()
        }
        val x0 = RW + 0.2f; val x1 = RW + 2.4f
        for (sx in SIDES) {
            val a = if (sx < 0) -x1 else x0
            val b = if (sx < 0) -x0 else x1
            d.quad(a, 0.22f, zn, b, 0.22f, zn, b, 0.22f, zf, a, 0.22f, zf)
            d.fill.color = paver
            Theme.linear(d.fill, 0f, yF, 0f, yN, Theme.lerpColor(paver, world.fog, 0.6f), paver)
            c.drawPath(d.path, d.fill)
            Theme.endLinear(d.fill)
        }
        val seam = 2.5f
        var z = floor(zn / seam) * seam + seam
        val col = Theme.shade(paver, 0.6f)
        while (z < min(zf, cam.z + 70f)) {
            val a = fog(z) * 0.6f
            for (sx in SIDES) d.line(c, sx * x0, 0.22f, z, sx * x1, 0.22f, z, Theme.withAlpha(col, a), max(1f, cam.scale(z) * 0.04f))
            z += seam
        }
        @Suppress("UNUSED_EXPRESSION") ground
    }

    /** One forward-pointing chevron on the road surface starting at depth [z]. */
    private fun chevron(c: Canvas, z: Float, col: Int) {
        d.begin()
        d.moveTo(-0.95f, 0.02f, z); d.lineTo(0f, 0.02f, z + 0.8f); d.lineTo(0.95f, 0.02f, z)
        d.lineTo(0.95f, 0.02f, z + 0.45f); d.lineTo(0f, 0.02f, z + 1.25f); d.lineTo(-0.95f, 0.02f, z + 0.45f)
        d.path.close()
        d.fill.shader = null
        d.fill.color = col
        c.drawPath(d.path, d.fill)
    }

    private fun sceneryItems(s: Float) {
        val sp = slot
        val k0 = floor((cam.z - sp) / sp).toInt()
        val k1 = floor((cam.z + farZ) / sp).toInt()
        for (k in k0..k1) {
            val z = k * sp
            item(z + 0.01f, K_SCEN_L, null, k)
            item(z + 0.02f, K_SCEN_R, null, k)
            if (world.scenery == Scenery.SPACE && k % 2 == 0) item(z + 6f, K_ARCH, null, k)
            if (world.scenery == Scenery.TEMPLE && k % 6 == 0) item(z + 5f, K_ARCH, null, k)
            if (world.scenery == Scenery.BRIDGE && k % 4 == 0) item(z + 8f, K_ARCH, null, k)
            if (world.scenery == Scenery.CITY && k % 2 == 1) item(z + 7f, K_LAMP, null, k)
            if (world.scenery == Scenery.CITY) item(z + 0.03f, K_TRACK, null, k)
        }
        if (world.scenery == Scenery.CITY) for (j in 0 until TRAIN_CARS) {
            val z0 = carZ0(s, j)
            if (z0 + CAR_LEN > cam.z + 2f && z0 - cam.z < farZ) item(z0, K_TRAIN, null, j)
        }
    }

    private fun scenery(c: Canvas, k: Int, side: Int, t: Float) {
        val sp = slot
        val z0 = k * sp
        val h = hash(k, side)
        val a = fog(z0)
        if (a <= 0.01f) return
        when (world.scenery) {
            Scenery.CITY -> {
                val gap = 1.5f + rnd01(h, 1) * 2f
                val len = sp - gap
                val ht = 9f + rnd01(h, 2) * 22f
                val inner = if (side > 0) 12.6f + rnd01(h, 3) * 1.4f else 6.0f + rnd01(h, 3) * 1.6f
                building(c, side, inner, inner + 9f, ht, z0, z0 + len, Textures.facades(world)[(h ushr 3) % 4], a)
                if (rnd01(h, 4) < 0.55f) neonSign(c, side, inner, ht, z0 + len * 0.3f, h, t, a)
                // street trees on the sidewalk, a guard rail and the odd roadwork barricade
                for (q in 0..1) tree(c, side * (RW + 1.7f), z0 + 3f + q * sp * 0.5f, 3.6f + rnd01(h, 7 + q) * 1.4f, h + q, a)
                rail(c, side, z0, z0 + sp, a)
                if (rnd01(h, 11) < 0.4f) roadBarricade(c, side * (RW + 0.9f), z0 + 9f, a)
            }
            Scenery.BRIDGE -> {
                // distant towers + guard rail
                val ht = 14f + rnd01(h, 2) * 30f
                if (rnd01(h, 5) < 0.7f) building(c, side, 15f + rnd01(h, 3) * 6f, 24f, ht, z0, z0 + sp * 0.7f, Textures.facades(world)[(h ushr 3) % 4], a * 0.9f)
                rail(c, side, z0, z0 + sp, a)
                if (rnd01(h, 4) < 0.45f) holo(c, side, z0 + sp * 0.5f, h, t, a)
            }
            Scenery.TEMPLE -> {
                // stone wall with carved facade, pillars and lanterns
                building(c, side, 7.2f, 12f, 6.5f + rnd01(h, 2) * 3f, z0, z0 + sp, Textures.facades(world)[(h ushr 3) % 4], a)
                val px = side * 4.6f
                d.box(c, px - 0.4f, px + 0.4f, 0f, 5.2f, z0 + 2f, z0 + 2.8f, 0xFF8A6A54.toInt(), 0xFF3A2820.toInt(), 0xFF5A4232.toInt(), 0xFFA88870.toInt(), a, 0xFF2A1C14.toInt())
                d.box(c, px - 0.55f, px + 0.55f, 5.2f, 5.6f, z0 + 1.85f, z0 + 2.95f, 0xFFB09078.toInt(), 0xFF6A5040.toInt(), 0xFF6A5040.toInt(), 0xFFC8A890.toInt(), a)
                if (z0 + 2f > cam.z + cam.near) {
                    val lx = px - side * 0.7f
                    val ly = 4.2f + sin(t * 2f + k) * 0.05f
                    val r = d.faceRect(lx - 0.22f, ly - 0.45f, lx + 0.22f, ly + 0.2f, z0 + 2f)
                    Textures.drawGlow(c, r.centerX(), r.centerY(), r.width() * 3f, 0xFFFFA040.toInt(), 0.8f * a)
                    Theme.roundRect(c, r.left, r.top, r.right, r.bottom, r.width() * 0.4f, Theme.withAlpha(0xFFFF5A2A.toInt(), a))
                    d.fill.color = Theme.withAlpha(0xFFFFE0A0.toInt(), a)
                    c.drawRect(r.left + r.width() * 0.3f, r.top + r.height() * 0.2f, r.right - r.width() * 0.3f, r.bottom - r.height() * 0.2f, d.fill)
                }
            }
            Scenery.FROZEN -> {
                building(c, side, 8f + rnd01(h, 3) * 2f, 20f, 7f + rnd01(h, 2) * 12f, z0, z0 + sp * (0.6f + rnd01(h, 6) * 0.4f), Textures.facades(world)[(h ushr 3) % 4], a)
                for (q in 0..1) {
                    val tx = side * (4.8f + rnd01(h, 7 + q) * 2f)
                    pine(c, tx, z0 + 2f + q * sp * 0.5f, 2.6f + rnd01(h, 9 + q) * 2.4f, a)
                }
            }
            Scenery.SPACE -> {
                building(c, side, 5.4f, 9f, 8f, z0, z0 + sp, Textures.facades(world)[(h ushr 3) % 4], a)
                if (z0 > cam.z + cam.near) {
                    val x = side * 5.38f
                    val r = d.faceRect(x - 0.04f, 0.3f, x + 0.04f, 7.5f, z0)
                    Textures.drawGlow(c, r.centerX(), cam.sy(0.4f, z0), cam.scale(z0) * 0.8f, world.neonA, 0.6f * a)
                }
            }
        }
    }

    /** A building block along the road whose inner side wall faces the road, textured with a facade. */
    private fun building(c: Canvas, side: Int, inner: Float, outer: Float, ht: Float, z0: Float, z1: Float, bmp: Bitmap, a: Float) {
        if (z1 <= cam.z + cam.near) return
        val x0 = if (side < 0) -outer else inner
        val x1 = if (side < 0) -inner else outer
        val zc = max(z0, cam.z + cam.near + 0.02f)
        val uCrop = ((zc - z0) / (z1 - z0)).coerceIn(0f, 0.98f)
        val ix = if (side < 0) x1 else x0
        // inner face: quad (ix, 0..ht, zc..z1)
        setSrc(bmp, uCrop)
        // texture: u along z (near→far), v from top to bottom
        dst[0] = cam.sx(ix, zc); dst[1] = cam.sy(ht, zc)
        dst[2] = cam.sx(ix, z1); dst[3] = cam.sy(ht, z1)
        dst[4] = cam.sx(ix, z1); dst[5] = cam.sy(0f, z1)
        dst[6] = cam.sx(ix, zc); dst[7] = cam.sy(0f, zc)
        drawMapped(c, bmp, a * 0.92f)
        // front face (towards the camera)
        if (z0 >= cam.z + cam.near) {
            setSrc(bmp, 0f)
            dst[0] = cam.sx(x0, z0); dst[1] = cam.sy(ht, z0)
            dst[2] = cam.sx(x1, z0); dst[3] = cam.sy(ht, z0)
            dst[4] = cam.sx(x1, z0); dst[5] = cam.sy(0f, z0)
            dst[6] = cam.sx(x0, z0); dst[7] = cam.sy(0f, z0)
            drawMapped(c, bmp, a)
            val r = d.faceRect(x0, 0f, x1, ht, z0)
            d.fill.shader = null
            d.fill.color = Theme.withAlpha(0xFF000000.toInt(), 0.35f * a)
            c.drawRect(r, d.fill)
            // rim light
            d.stroke.shader = null
            d.stroke.color = Theme.withAlpha(world.neonA, 0.5f * a)
            d.stroke.strokeWidth = 1.5f
            c.drawLine(cam.sx(ix, z0), cam.sy(ht, z0), cam.sx(ix, z0), cam.sy(0f, z0), d.stroke)
        }
        // fog tint over far buildings
        val fa = 1f - a
        if (fa > 0.02f) {
            d.quad(ix, ht, zc, ix, ht, z1, ix, 0f, z1, ix, 0f, zc)
            d.fill.color = Theme.withAlpha(world.fog, fa * 0.6f)
            c.drawPath(d.path, d.fill)
        }
    }

    // ------------------------------------------------------------------ elevated rail line (city)
    private val TRAIN_CARS = 5
    private val CAR_LEN = 13f
    private var trainClock = 0f
    private fun carZ0(s: Float, j: Int): Float {
        val head = s + 190f - ((trainClock * 15f) % 420f)
        return head - (j + 1) * (CAR_LEN + 0.7f)
    }

    private fun track(c: Canvas, k: Int) {
        val sp = slot
        val z0 = max(k * sp, cam.z + 2.5f); val z1 = (k + 1) * sp
        if (z1 <= z0) return
        val a = fog(z0)
        val pz = k * sp + 6f
        if (pz > cam.z + 2f) d.box(c, 9.6f, 10.4f, 0f, 5.2f, pz, pz + 0.8f, 0xFF4A3A5E.toInt(), 0xFF22182E.toInt(), 0xFF2A2036.toInt(), null, a, 0xFF140C1C.toInt())
        d.box(c, 8.2f, 11.8f, 5.2f, 5.9f, z0, z1, 0xFF5A4A6E.toInt(), 0xFF2A2036.toInt(), 0xFF3A2C4A.toInt(), 0xFF6A5A80.toInt(), a)
        d.line(c, 8.25f, 5.92f, z0, 8.25f, 5.92f, z1, Theme.withAlpha(0xFFFFB052.toInt(), 0.7f * a), min(6f, max(1.2f, cam.scale(z0) * 0.04f)))
    }

    private fun trainCar(c: Canvas, j: Int, s: Float) {
        val z0 = carZ0(s, j); val z1 = z0 + CAR_LEN
        val zc = max(z0, cam.z + 2f)
        val a = fog(zc)
        d.box(c, 8.4f, 11.6f, 5.95f, 9.1f, z0, z1, 0xFFE6E8F2.toInt(), 0xFF8A8EA6.toInt(), 0xFFC8CCDA.toInt(), 0xFFD8DCE8.toInt(), a, 0xFF7A7E96.toInt())
        if (z1 <= zc) return
        val x = 8.4f
        // red and gold livery stripes
        d.fillQuad(c, Theme.withAlpha(0xFFD8202A.toInt(), a), x, 6.55f, zc, x, 6.55f, z1, x, 6.95f, z1, x, 6.95f, zc)
        d.fillQuad(c, Theme.withAlpha(0xFFFFC531.toInt(), a), x, 6.95f, zc, x, 6.95f, z1, x, 7.05f, z1, x, 7.05f, zc)
        // lit window band with pillars
        d.quad(x, 7.35f, zc, x, 7.35f, z1, x, 8.45f, z1, x, 8.45f, zc)
        Theme.linear(d.fill, 0f, cam.sy(8.45f, zc), 0f, cam.sy(7.35f, zc), 0xFFFFE2A0.toInt(), 0xFFFF9A40.toInt(), a)
        c.drawPath(d.path, d.fill)
        Theme.endLinear(d.fill)
        var wz = z0 + 1.2f
        while (wz < z1 - 0.5f) {
            if (wz > zc) d.line(c, x, 7.35f, wz, x, 8.45f, wz, Theme.withAlpha(0xFF6A6E86.toInt(), a), min(10f, max(1.5f, cam.scale(wz) * 0.12f)))
            wz += 1.8f
        }
        if (z0 > cam.z + 2f) {
            // rear face: tail lights + door
            val r = d.faceRect(8.4f, 5.95f, 11.6f, 9.1f, z0)
            Textures.drawGlow(c, r.left + r.width() * 0.15f, r.bottom - r.height() * 0.25f, r.width() * 0.18f, 0xFFFF2A3A.toInt(), 0.8f * a)
            Textures.drawGlow(c, r.right - r.width() * 0.15f, r.bottom - r.height() * 0.25f, r.width() * 0.18f, 0xFFFF2A3A.toInt(), 0.8f * a)
            d.fill.color = Theme.withAlpha(0xFF2A2E44.toInt(), a)
            c.drawRect(r.centerX() - r.width() * 0.16f, r.top + r.height() * 0.18f, r.centerX() + r.width() * 0.16f, r.bottom - r.height() * 0.08f, d.fill)
        }
    }

    private fun setSrc(bmp: Bitmap, uCrop: Float) {
        val w = bmp.width.toFloat(); val h = bmp.height.toFloat()
        val u0 = w * uCrop
        src[0] = u0; src[1] = 0f; src[2] = w; src[3] = 0f; src[4] = w; src[5] = h; src[6] = u0; src[7] = h
    }

    private fun drawMapped(c: Canvas, bmp: Bitmap, a: Float) {
        if (!mtx.setPolyToPoly(src, 0, dst, 0, 4)) return
        bmpPaint.alpha = (a.coerceIn(0f, 1f) * 255).toInt()
        c.drawBitmap(bmp, mtx, bmpPaint)
    }

    private fun neonSign(c: Canvas, side: Int, inner: Float, ht: Float, z: Float, h: Int, t: Float, a: Float) {
        if (z <= cam.z + cam.near) return
        val x = side * (inner - 0.05f)
        val y0 = 3.5f + rnd01(h, 11) * min(6f, ht - 5f).coerceAtLeast(0f)
        val col = if (rnd01(h, 12) < 0.5f) world.neonA else world.neonB
        val flick = if (rnd01(h, 13) < 0.2f && sin(t * 23f + h) > 0.6f) 0.3f else 1f
        d.quad(x, y0 + 3.2f, z, x, y0 + 3.2f, z + 1.0f, x, y0, z + 1.0f, x, y0, z)
        d.fill.color = Theme.withAlpha(0xFF0A0820.toInt(), a)
        c.drawPath(d.path, d.fill)
        d.stroke.shader = null
        d.stroke.color = Theme.withAlpha(col, a * flick)
        d.stroke.strokeWidth = max(1.5f, cam.scale(z) * 0.08f)
        c.drawPath(d.path, d.stroke)
        val cx = cam.sx(x, z + 0.5f); val cy = cam.sy(y0 + 1.6f, z + 0.5f)
        Textures.drawGlow(c, cx, cy, cam.scale(z) * 2.6f, col, 0.45f * a * flick)
        // glyph bars
        for (q in 0 until 3) {
            val yy = y0 + 0.6f + q * 0.9f
            d.line(c, x, yy, z + 0.25f, x, yy, z + 0.75f, Theme.withAlpha(Theme.lerpColor(col, 0xFFFFFFFF.toInt(), 0.5f), a * flick), max(1.5f, cam.scale(z) * 0.12f))
        }
    }

    private fun rail(c: Canvas, side: Int, z0: Float, z1: Float, a: Float) {
        val x = side * (RW + 0.6f)
        val zc = max(z0, cam.z + 2.5f)
        if (z1 <= zc) return
        d.line(c, x, 1.0f, zc, x, 1.0f, z1, Theme.withAlpha(world.neonA, a), max(1.5f, cam.scale(zc) * 0.06f))
        d.line(c, x, 0.5f, zc, x, 0.5f, z1, Theme.withAlpha(Theme.shade(world.neonA, 0.6f), a), max(1f, cam.scale(zc) * 0.04f))
        if (z0 > cam.z + cam.near) d.line(c, x, 0f, z0, x, 1.0f, z0, Theme.withAlpha(0xFF6A5A8A.toInt(), a), max(1.5f, cam.scale(z0) * 0.08f))
    }

    private fun holo(c: Canvas, side: Int, z: Float, h: Int, t: Float, a: Float) {
        if (z <= cam.z + cam.near) return
        val x0 = side * 5.2f; val x1 = side * 9.5f
        val y0 = 4.5f + rnd01(h, 14) * 3f
        val r = d.faceRect(min(x0, x1), y0, max(x0, x1), y0 + 2.4f, z)
        val col = if (rnd01(h, 15) < 0.5f) world.neonA else world.neonB
        val flick = 0.75f + 0.25f * sin(t * 9f + h)
        d.fill.color = Theme.withAlpha(col, 0.18f * a * flick)
        c.drawRect(r, d.fill)
        d.stroke.shader = null
        d.stroke.color = Theme.withAlpha(col, 0.9f * a * flick)
        d.stroke.strokeWidth = 2f
        c.drawRect(r, d.stroke)
                Theme.drawText(c, HOLO_WORDS[(h ushr 5) % HOLO_WORDS.size], r.centerX(), r.centerY() + r.height() * 0.2f, r.height() * 0.55f, Theme.withAlpha(0xFFFFFFFF.toInt(), flick), Theme.Font.TITLE, alpha = a)
        // scanlines
        var yy = r.top
        d.stroke.strokeWidth = 1f
        d.stroke.color = Theme.withAlpha(col, 0.3f * a)
        while (yy < r.bottom) { c.drawLine(r.left, yy, r.right, yy, d.stroke); yy += 4f }
    }

    private fun pine(c: Canvas, x: Float, z: Float, ht: Float, a: Float) {
        if (z <= cam.z + cam.near) return
        d.box(c, x - 0.12f, x + 0.12f, 0f, ht * 0.25f, z, z + 0.2f, 0xFF5A3A28.toInt(), 0xFF3A2418.toInt(), 0xFF3A2418.toInt(), null, a)
        for (q in 0 until 3) {
            val yb = ht * (0.2f + q * 0.25f); val w = ht * (0.42f - q * 0.1f)
            d.path.reset()
            d.moveTo(x - w, yb, z); d.lineTo(x + w, yb, z); d.lineTo(x, yb + ht * 0.42f, z); d.path.close()
            d.fill.color = Theme.withAlpha(Theme.lerpColor(0xFF1E5A5A.toInt(), 0xFF2A7A6A.toInt(), q / 2f), a)
            c.drawPath(d.path, d.fill)
            d.path.reset()
            d.moveTo(x - w * 0.55f, yb + ht * 0.18f, z); d.lineTo(x + w * 0.55f, yb + ht * 0.18f, z); d.lineTo(x, yb + ht * 0.42f, z); d.path.close()
            d.fill.color = Theme.withAlpha(0xFFF4FAFF.toInt(), a)
            c.drawPath(d.path, d.fill)
        }
    }

    /** Street tree: trunk and a cluster of leafy blobs, lit from the top. */
    private fun tree(c: Canvas, x: Float, z: Float, ht: Float, h: Int, a: Float) {
        if (z <= cam.z + cam.near) return
        val u = cam.scale(z)
        val bx = cam.sx(x, z)
        d.line(c, x, 0.2f, z, x, ht * 0.6f, z, Theme.withAlpha(0xFF3A2A22.toInt(), a), max(1.5f, u * 0.22f))
        val cy = cam.sy(ht * 0.72f, z)
        val r = u * ht * 0.26f
        if (r < 1f) return
        val leaf = if (h % 3 == 0) 0xFF8A4CC8.toInt() else 0xFF2E8A4A.toInt() // the odd blossom tree
        d.fill.shader = null
        for (q in 0 until 4) {
            val ox = (q - 1.5f) * r * 0.55f
            val oy = if (q % 2 == 0) r * 0.25f else -r * 0.2f
            d.fill.color = Theme.withAlpha(Theme.shade(leaf, 0.55f), a)
            c.drawCircle(bx + ox, cy + oy, r * 0.62f, d.fill)
        }
        d.fill.color = Theme.withAlpha(leaf, a)
        c.drawCircle(bx - r * 0.2f, cy - r * 0.3f, r * 0.55f, d.fill)
        c.drawCircle(bx + r * 0.3f, cy - r * 0.1f, r * 0.45f, d.fill)
        d.fill.color = Theme.withAlpha(Theme.lerpColor(leaf, 0xFFFFE8A0.toInt(), 0.35f), 0.8f * a)
        c.drawCircle(bx - r * 0.3f, cy - r * 0.5f, r * 0.25f, d.fill)
    }

    /** Yellow/black striped roadwork barricade standing on the sidewalk edge. */
    private fun roadBarricade(c: Canvas, x: Float, z: Float, a: Float) {
        if (z <= cam.z + cam.near) return
        d.box(c, x - 0.6f, x + 0.6f, 0.22f, 1.15f, z, z + 0.35f, Theme.GOLD, Theme.GOLD, 0xFF8A6A10.toInt(), 0xFFFFE07A.toInt(), a)
        val r = d.faceRect(x - 0.6f, 0.45f, x + 0.6f, 1.05f, z)
        stripes(c, r, a, 0xFF15161C.toInt())
        Textures.drawGlow(c, cam.sx(x, z), cam.sy(1.3f, z), cam.scale(z) * 0.6f, Theme.ORANGE, 0.7f * a)
    }

    private fun lamp(c: Canvas, k: Int, t: Float) {
        val z = k * slot + 7f
        if (z <= cam.z + cam.near) return
        val a = fog(z)
        for (side in SIDES) {
            val x = side * (RW + 0.9f)
            d.line(c, x, 0f, z, x, 6.2f, z, Theme.withAlpha(0xFF2A3050.toInt(), a), max(2f, cam.scale(z) * 0.12f))
            d.line(c, x, 6.2f, z, x - side * 1.6f, 6.4f, z, Theme.withAlpha(0xFF2A3050.toInt(), a), max(2f, cam.scale(z) * 0.1f))
            val lx = cam.sx(x - side * 1.6f, z); val ly = cam.sy(6.3f, z)
            Textures.drawGlow(c, lx, ly, cam.scale(z) * 1.8f, world.neonA, 0.55f * a)
            Textures.drawGlow(c, cam.sx(x - side * 1.6f, z), cam.sy(0f, z), cam.scale(z) * 2.2f, world.neonA, 0.12f * a)
            // its reflection streaking down the wet road
            val rx = cam.sx(x - side * 1.8f, z); val ry = cam.sy(0f, z + 1.5f)
            c.save()
            c.scale(0.35f, 2.4f, rx, ry)
            Textures.drawGlow(c, rx, ry, cam.scale(z) * 1.4f, 0xFFFFE6B0.toInt(), 0.35f * a)
            c.restore()
        }
        @Suppress("UNUSED_EXPRESSION") t
    }

    /** Overhead structure spanning the road: space ribs, temple gates, bridge pylons. */
    private fun arch(c: Canvas, k: Int, t: Float) {
        val z = k * slot + when (world.scenery) { Scenery.SPACE -> 6f; Scenery.TEMPLE -> 5f; else -> 8f }
        if (z + 0.8f <= cam.z + cam.near) return
        val a = fog(z)
        when (world.scenery) {
            Scenery.SPACE -> {
                val top = 0xFF4A5470.toInt(); val bot = 0xFF1C2236.toInt()
                d.box(c, -5.4f, -4.6f, 0f, 8f, z, z + 0.8f, top, bot, 0xFF2A3048.toInt(), 0xFF6A7490.toInt(), a)
                d.box(c, 4.6f, 5.4f, 0f, 8f, z, z + 0.8f, top, bot, 0xFF2A3048.toInt(), 0xFF6A7490.toInt(), a)
                d.box(c, -5.4f, 5.4f, 7.2f, 8f, z, z + 0.8f, top, bot, 0xFF2A3048.toInt(), 0xFF8A93B0.toInt(), a)
                if (z > cam.z + cam.near) {
                    val glowA = 0.7f + 0.3f * sin(t * 4f + k)
                    d.line(c, -4.6f, 7.15f, z, 4.6f, 7.15f, z, Theme.withAlpha(world.neonA, a * glowA), max(2f, cam.scale(z) * 0.1f))
                    d.line(c, -4.62f, 0.4f, z, -4.62f, 7.1f, z, Theme.withAlpha(world.neonB, a * glowA), max(2f, cam.scale(z) * 0.08f))
                    d.line(c, 4.62f, 0.4f, z, 4.62f, 7.1f, z, Theme.withAlpha(world.neonB, a * glowA), max(2f, cam.scale(z) * 0.08f))
                }
            }
            Scenery.TEMPLE -> {
                val red = 0xFFC8302A.toInt(); val dark = 0xFF7A1A14.toInt()
                d.box(c, -5.2f, -4.5f, 0f, 7.4f, z, z + 0.7f, red, dark, dark, null, a)
                d.box(c, 4.5f, 5.2f, 0f, 7.4f, z, z + 0.7f, red, dark, dark, null, a)
                d.box(c, -6.2f, 6.2f, 7.4f, 8.1f, z - 0.1f, z + 0.8f, 0xFF2A1A14.toInt(), 0xFF140A08.toInt(), 0xFF140A08.toInt(), 0xFF3A2A20.toInt(), a)
                d.box(c, -5.6f, 5.6f, 6.2f, 6.6f, z, z + 0.7f, red, dark, dark, null, a)
            }
            else -> { // bridge pylon + cables
                for (side in SIDES) {
                    val x = side * 5.4f
                    d.box(c, x - 0.5f, x + 0.5f, 0f, 26f, z, z + 1f, 0xFF3A2456.toInt(), 0xFF140A24.toInt(), 0xFF22143A.toInt(), null, a)
                    if (z > cam.z + 6f) {
                        d.line(c, x - side * 0.5f, 25f, z, x - side * 0.5f, 0.5f, z, Theme.withAlpha(world.neonA, 0.8f * a), max(1.5f, cam.scale(z) * 0.08f))
                        for (q in 1..5) d.line(c, x, 24f, z + 0.5f, x, 1.2f, z + 0.5f + q * 6f, Theme.withAlpha(world.neonB, 0.5f * a), max(1f, cam.scale(z) * 0.03f))
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ weather
    private fun weather(c: Canvas, t: Float) {
        if (world.scenery != Scenery.FROZEN || reducedFx) return
        d.fill.shader = null
        for (i in 0 until 60) {
            val px = ((i * 97.3f + t * (20f + i % 7 * 6f) + sin(t + i) * 20f) % (Game.W + 40f)) - 20f
            val py = ((i * 151.7f + t * (90f + i % 5 * 30f)) % (Game.H + 40f)) - 20f
            d.fill.color = Theme.withAlpha(0xFFFFFFFF.toInt(), 0.5f + (i % 3) * 0.15f)
            c.drawCircle(px, py, 1.5f + (i % 4) * 0.9f, d.fill)
        }
    }

    // ------------------------------------------------------------------ obstacles
    private fun obstacle(c: Canvas, o: Obstacle, sim: RunSim, t: Float, targetable: (Obstacle) -> Boolean) {
        var a = fog(o.z)
        if (a <= 0.01f) return
        var xo = 0f
        var yo = 0f
        if (o.state == 3) { // knocked aside by a shield
            val k = min(1f, o.knockT / 0.5f)
            xo = (if (o.x >= sim.x) 1f else -1f) * k * 3f
            yo = sin(k * 3.14f) * 1.2f
            a *= 1f - k * 0.7f
        }
        val x = o.x + xo
        val z = o.z
        val z1 = z + o.kind.len
        when (o.kind) {
            ObstacleKind.GLASS -> glass.drawPanel(c, o, world, t, targetable(o), sim.pendingDamage(o) > 0f, a)
            ObstacleKind.BARRIER -> {
                d.box(c, x - 1.05f, x + 1.05f, yo, 0.85f + yo, z, z1, 0xFFE8EAF2.toInt(), 0xFF8A90A8.toInt(), 0xFF6A7088.toInt(), 0xFFF4F6FF.toInt(), a, 0xFF3A4058.toInt())
                if (z > cam.z + cam.near) {
                    val r = d.faceRect(x - 1.05f, 0.2f + yo, x + 1.05f, 0.62f + yo, z)
                    stripes(c, r, a)
                    d.line(c, x - 1.05f, 0.86f + yo, z, x + 1.05f, 0.86f + yo, z, Theme.withAlpha(world.neonB, a), max(2f, cam.scale(z) * 0.07f))
                    Textures.drawGlow(c, r.centerX(), r.top, r.width() * 0.6f, world.neonB, 0.25f * a)
                }
            }
            ObstacleKind.BARRICADE -> {
                for (lx in X085) d.box(c, x + lx - 0.08f, x + lx + 0.08f, yo, 1.0f + yo, z + 0.2f, z + 0.35f, 0xFF3A4058.toInt(), 0xFF1A1E2E.toInt(), 0xFF22283A.toInt(), null, a)
                d.box(c, x - 1.05f, x + 1.05f, 0.45f + yo, 0.95f + yo, z, z + 0.15f, 0xFFFFD23A.toInt(), 0xFFE8A800.toInt(), 0xFFB07A00.toInt(), 0xFFFFE890.toInt(), a)
                if (z > cam.z + cam.near) {
                    val r = d.faceRect(x - 1.05f, 0.45f + yo, x + 1.05f, 0.95f + yo, z)
                    stripes(c, r, a, 0xFFE8302A.toInt())
                    val blink = if (((t * 2.5f + o.id).toInt() % 2) == 0) 1f else 0.25f
                    for (lx in X085) {
                        val px = cam.sx(x + lx, z); val py = cam.sy(1.08f + yo, z)
                        Textures.drawGlow(c, px, py, cam.scale(z) * 0.45f, 0xFFFFB020.toInt(), blink * a)
                        d.fill.color = Theme.withAlpha(0xFFFFE070.toInt(), a)
                        c.drawCircle(px, py, cam.scale(z) * 0.07f, d.fill)
                    }
                }
            }
            ObstacleKind.VEHICLE, ObstacleKind.ONCOMING -> car(c, o, x, yo, a, t)
            ObstacleKind.OVERHEAD -> {
                // gantry beam with hazard stripes; posts outside the lane
                for (lx in X122) d.box(c, x + lx - 0.07f, x + lx + 0.07f, 0f, 3.4f, z + 0.2f, z + 0.35f, 0xFF4A5470.toInt(), 0xFF1C2236.toInt(), 0xFF2A3048.toInt(), null, a)
                d.box(c, x - 1.25f, x + 1.25f, 1.1f, 1.6f, z, z1, 0xFFFFC531.toInt(), 0xFFB38600.toInt(), 0xFF8A6A00.toInt(), 0xFFFFE080.toInt(), a)
                d.box(c, x - 1.25f, x + 1.25f, 3.0f, 3.4f, z, z1, 0xFF4A5470.toInt(), 0xFF1C2236.toInt(), 0xFF2A3048.toInt(), 0xFF6A7490.toInt(), a)
                if (z > cam.z + cam.near) {
                    val r = d.faceRect(x - 1.25f, 1.1f, x + 1.25f, 1.6f, z)
                    stripes(c, r, a, 0xFF111111.toInt())
                    d.line(c, x - 1.2f, 1.08f, z, x + 1.2f, 1.08f, z, Theme.withAlpha(world.neonA, a), max(2f, cam.scale(z) * 0.06f))
                    Textures.drawGlow(c, r.centerX(), r.bottom, r.width() * 0.5f, world.neonA, 0.4f * a)
                    // warning sign hanging between bars
                    val sr = d.faceRect(x - 0.55f, 1.9f, x + 0.55f, 2.8f, z)
                    Theme.roundRect(c, sr.left, sr.top, sr.right, sr.bottom, sr.width() * 0.12f, Theme.withAlpha(0xFF0A0F2E.toInt(), a))
                    Icons.draw(c, Icon.DOWN, sr.centerX(), sr.centerY(), sr.height() * 0.7f, Theme.withAlpha(Theme.CYAN, a))
                }
            }
            ObstacleKind.BLOCKER -> truck(c, o, x, a)
            else -> {}
        }
    }

    private fun stripes(c: Canvas, r: RectF, a: Float, dark: Int = 0xFFFF5A1A.toInt()) {
        c.save()
        c.clipRect(r)
        val w = r.height() * 0.9f
        var xx = r.left - r.height()
        d.fill.shader = null
        d.fill.color = Theme.withAlpha(dark, a)
        while (xx < r.right) {
            d.path.reset()
            d.path.moveTo(xx, r.bottom); d.path.lineTo(xx + w * 0.5f, r.bottom); d.path.lineTo(xx + w * 0.5f + r.height(), r.top); d.path.lineTo(xx + r.height(), r.top); d.path.close()
            c.drawPath(d.path, d.fill)
            xx += w
        }
        c.restore()
    }

    private val carColors = intArrayOf(0xFFE83A5A.toInt(), 0xFF2A8AFF.toInt(), 0xFFF2F4FF.toInt(), 0xFF2BE38A.toInt(), 0xFFFFB020.toInt(), 0xFF8B5CFF.toInt())

    private fun car(c: Canvas, o: Obstacle, x: Float, yo: Float, a: Float, t: Float) {
        val z = o.z; val z1 = z + o.kind.len
        val body = carColors[o.variant.mod(carColors.size)]
        val dark = Theme.shade(body, 0.45f)
        val wheel = 0xFF0A0A12.toInt()
        // wheels
        for (wz in floatArrayOf(z + 0.6f, z1 - 0.7f)) for (wx in X085)
            d.box(c, x + wx - 0.14f, x + wx + 0.14f, 0f + yo, 0.55f + yo, wz, wz + 0.6f, wheel, wheel, wheel, null, a)
        d.box(c, x - 0.95f, x + 0.95f, 0.25f + yo, 0.78f + yo, z, z1, body, dark, Theme.shade(body, 0.7f), Theme.lerpColor(body, 0xFFFFFFFF.toInt(), 0.2f), a, dark)
        // cabin
        val cz0 = z + (if (o.oncoming) 1.3f else 0.9f); val cz1 = z1 - (if (o.oncoming) 0.8f else 1.2f)
        d.box(c, x - 0.78f, x + 0.78f, 0.78f + yo, 1.2f + yo, cz0, cz1, 0xFF1A2A4A.toInt(), 0xFF0A1428.toInt(), 0xFF142038.toInt(), Theme.shade(body, 0.85f), a)
        if (z > cam.z + cam.near) {
            val r = d.faceRect(x - 0.95f, 0.25f + yo, x + 0.95f, 0.78f + yo, z)
            val lw = r.width() * 0.2f
            if (o.oncoming) {
                // headlights + beams
                val pulse = 0.85f + 0.15f * sin(t * 10f)
                for (lx in floatArrayOf(r.left + lw * 0.7f, r.right - lw * 0.7f)) {
                    Textures.drawGlow(c, lx, r.top + r.height() * 0.35f, r.width() * 0.5f, 0xFFFFF6D0.toInt(), pulse * a)
                    d.fill.color = Theme.withAlpha(0xFFFFFFFF.toInt(), a)
                    c.drawCircle(lx, r.top + r.height() * 0.35f, r.height() * 0.13f, d.fill)
                }
                val gz = z - 6f
                if (gz > cam.z + cam.near) {
                    d.quad(x - 0.9f, 0.01f, z, x + 0.9f, 0.01f, z, x + 1.4f, 0.01f, gz, x - 1.4f, 0.01f, gz)
                    Theme.linear(d.fill, 0f, cam.sy(0f, z), 0f, cam.sy(0f, gz), Theme.withAlpha(0xFFFFF6D0.toInt(), 0.3f), 0x00FFFFFF, a)
                    c.drawPath(d.path, d.fill)
                    Theme.endLinear(d.fill)
                }
                // warning chevron above
                val wy = cam.sy(1.9f + yo + 0.1f * sin(t * 8f), z)
                Icons.draw(c, Icon.DOWN, cam.sx(x, z), wy, cam.scale(z) * 0.7f, Theme.withAlpha(Theme.ALERT, a))
            } else {
                for (lx in floatArrayOf(r.left + lw * 0.6f, r.right - lw * 0.6f)) {
                    Textures.drawGlow(c, lx, r.top + r.height() * 0.3f, r.width() * 0.3f, 0xFFFF2A3A.toInt(), 0.8f * a)
                    d.fill.color = Theme.withAlpha(0xFFFF4A5A.toInt(), a)
                    c.drawRect(lx - lw * 0.45f, r.top + r.height() * 0.18f, lx + lw * 0.45f, r.top + r.height() * 0.42f, d.fill)
                }
                // plate
                d.fill.color = Theme.withAlpha(0xFFF2F4FF.toInt(), a)
                c.drawRect(r.centerX() - lw * 0.6f, r.top + r.height() * 0.55f, r.centerX() + lw * 0.6f, r.top + r.height() * 0.8f, d.fill)
            }
        }
    }

    /** Cargo box colours; the cab itself is always delivery red. */
    private val cargoColors = intArrayOf(0xFFF2F4FA.toInt(), 0xFFD8302E.toInt(), 0xFF2E3442.toInt(), 0xFFF2F4FA.toInt())
    private val truckRect = RectF()

    /**
     * Delivery truck parked across a lane, cab towards the runner: a red cab with windscreen, grille,
     * headlights, bumper and mirrors in front of a tall cargo box.
     */
    private fun truck(c: Canvas, o: Obstacle, x: Float, a: Float) {
        val z = o.z; val z1 = z + o.kind.len
        val cabZ = z + 1.9f
        val red = 0xFFE3262F.toInt()
        val white = 0xFFFFFFFF.toInt()
        val cargo = cargoColors[o.variant.mod(cargoColors.size)]
        val tyre = 0xFF0A0A12.toInt()
        // back to front: rear wheels, cargo box, front wheels, roof deflector, cab
        for (wz in floatArrayOf(z1 - 1.9f, z1 - 1.0f)) for (wx in X090)
            d.box(c, x + wx - 0.19f, x + wx + 0.19f, 0f, 0.8f, wz, wz + 0.8f, tyre, tyre, tyre, null, a)
        d.box(c, x - 1.1f, x + 1.1f, 0.75f, 3.6f, cabZ, z1, Theme.lerpColor(cargo, white, 0.1f), Theme.shade(cargo, 0.78f), Theme.shade(cargo, 0.66f),
            Theme.lerpColor(Theme.shade(cargo, 0.85f), 0xFF8A94B8.toInt(), 0.3f), a, Theme.shade(cargo, 0.38f))
        // livery stripes along the cargo sides so trucks passing alongside read as vehicles
        val zs = max(cabZ, cam.z + 1.5f)
        if (z1 > zs) {
            val stripe = if (cargo == 0xFFD8302E.toInt()) white else red
            val w = min(9f, max(1.5f, cam.scale(zs) * 0.07f))
            for (sx in floatArrayOf(x - 1.1f, x + 1.1f)) if ((sx < cam.x) == (x < cam.x)) {
                d.line(c, sx, 3.3f, zs, sx, 3.3f, z1, Theme.withAlpha(stripe, 0.9f * a), w)
                d.line(c, sx, 1.15f, zs, sx, 1.15f, z1, Theme.withAlpha(stripe, 0.9f * a), w)
                d.line(c, sx, 2.2f, zs, sx, 2.2f, z1, Theme.withAlpha(Theme.ORANGE, 0.55f * a), w * 0.6f)
            }
        }
        for (wx in X090) d.box(c, x + wx - 0.19f, x + wx + 0.19f, 0f, 0.8f, z + 0.35f, z + 1.15f, tyre, tyre, tyre, null, a)
        if (z + 0.8f > cam.z + cam.near) {
            d.quad(x - 0.98f, 2.58f, z + 0.8f, x + 0.98f, 2.58f, z + 0.8f, x + 0.98f, 3.5f, cabZ, x - 0.98f, 3.5f, cabZ)
            d.fill.shader = null
            d.fill.color = Theme.withAlpha(Theme.lerpColor(red, white, 0.08f), a)
            c.drawPath(d.path, d.fill)
        }
        d.box(c, x - 1.05f, x + 1.05f, 0.5f, 2.6f, z, cabZ, Theme.lerpColor(red, white, 0.14f), Theme.shade(red, 0.6f), Theme.shade(red, 0.62f),
            Theme.lerpColor(red, white, 0.25f), a, Theme.shade(red, 0.32f))
        // cab side window on the side facing the camera axis
        val sideX = if (x + 1.05f < cam.x) x + 1.05f else if (x - 1.05f > cam.x) x - 1.05f else Float.NaN
        if (!sideX.isNaN() && z + 1.4f > cam.z + cam.near) {
            val wz0 = max(z + 0.25f, cam.z + cam.near)
            d.quad(sideX, 1.6f, wz0, sideX, 2.4f, wz0, sideX, 2.4f, z + 1.45f, sideX, 1.6f, z + 1.45f)
            d.fill.shader = null
            d.fill.color = Theme.withAlpha(0xFF1A3050.toInt(), a)
            c.drawPath(d.path, d.fill)
        }
        if (z > cam.z + cam.near) truckFront(c, x, z, a, red)
        // side-swipe hint floating over the cab
        val hz = max(z + 0.6f, cam.z + cam.near + 0.2f)
        val hs = cam.scale(hz)
        Icons.draw(c, Icon.LEFT, cam.sx(x - 0.6f, hz), cam.sy(4.1f, hz), hs * 0.75f, Theme.withAlpha(0xDDFFFFFF.toInt(), a))
        Icons.draw(c, Icon.RIGHT, cam.sx(x + 0.6f, hz), cam.sy(4.1f, hz), hs * 0.75f, Theme.withAlpha(0xDDFFFFFF.toInt(), a))
    }

    /** Cab face at depth [z]: windscreen, roof lights, grille, headlights, bumper, plate and mirrors. */
    private fun truckFront(c: Canvas, x: Float, z: Float, a: Float, red: Int) {
        val u = cam.scale(z)
        fun px(v: Float) = cam.sx(x + v, z)
        fun py(v: Float) = cam.sy(v, z)
        val fill = d.fill
        val stroke = d.stroke
        fill.shader = null
        stroke.shader = null
        // mirrors on arms
        stroke.color = Theme.withAlpha(0xFF1A1C24.toInt(), a); stroke.strokeWidth = max(1f, u * 0.05f)
        for (sd in SIDES) {
            c.drawLine(px(sd * 1.02f), py(2.05f), px(sd * 1.24f), py(2.05f), stroke)
            truckRect.set(min(px(sd * 1.18f), px(sd * 1.34f)), py(2.3f), max(px(sd * 1.18f), px(sd * 1.34f)), py(1.72f))
            fill.color = Theme.withAlpha(0xFF1A1C24.toInt(), a)
            c.drawRoundRect(truckRect, u * 0.04f, u * 0.04f, fill)
        }
        // windscreen with a sky reflection and a diagonal sheen
        d.path.reset()
        d.path.moveTo(px(-0.93f), py(1.55f)); d.path.lineTo(px(0.93f), py(1.55f)); d.path.lineTo(px(0.86f), py(2.45f)); d.path.lineTo(px(-0.86f), py(2.45f)); d.path.close()
        fill.color = 0xFF1A3A6A.toInt()
        Theme.linear(fill, 0f, py(2.45f), 0f, py(1.55f), 0xFF9AD8FF.toInt(), 0xFF173058.toInt(), a)
        c.drawPath(d.path, fill)
        Theme.endLinear(fill)
        stroke.color = Theme.withAlpha(0xFF15161C.toInt(), a); stroke.strokeWidth = max(1f, u * 0.07f)
        c.drawPath(d.path, stroke)
        d.path.reset()
        d.path.moveTo(px(-0.55f), py(2.43f)); d.path.lineTo(px(-0.25f), py(2.43f)); d.path.lineTo(px(-0.6f), py(1.57f)); d.path.lineTo(px(-0.9f), py(1.57f)); d.path.close()
        fill.color = Theme.withAlpha(white(), 0.28f * a)
        c.drawPath(d.path, fill)
        stroke.color = Theme.withAlpha(0xFF15161C.toInt(), a); stroke.strokeWidth = max(1f, u * 0.035f)
        c.drawLine(px(-0.1f), py(1.6f), px(-0.55f), py(1.75f), stroke)
        c.drawLine(px(0.7f), py(1.6f), px(0.25f), py(1.75f), stroke)
        // roof marker lights
        for (lx in floatArrayOf(-0.35f, 0f, 0.35f)) {
            fill.color = Theme.withAlpha(0xFFFFB02A.toInt(), a)
            c.drawCircle(px(lx), py(2.53f), u * 0.045f, fill)
        }
        // grille: dark slot, chrome frame and bars, a badge in the middle
        truckRect.set(px(-0.6f), py(1.42f), px(0.6f), py(0.78f))
        fill.color = Theme.withAlpha(0xFF15171F.toInt(), a)
        c.drawRoundRect(truckRect, u * 0.06f, u * 0.06f, fill)
        stroke.color = Theme.withAlpha(0xFFC9D1DE.toInt(), a); stroke.strokeWidth = max(1f, u * 0.05f)
        c.drawRoundRect(truckRect, u * 0.06f, u * 0.06f, stroke)
        stroke.strokeWidth = max(1f, u * 0.035f)
        for (q in 1..4) { val yy = py(0.78f + 0.128f * q); c.drawLine(px(-0.54f), yy, px(0.54f), yy, stroke) }
        fill.color = Theme.withAlpha(white(), a)
        c.drawCircle(px(0f), py(1.1f), u * 0.09f, fill)
        fill.color = Theme.withAlpha(red, a)
        c.drawCircle(px(0f), py(1.1f), u * 0.06f, fill)
        // headlights and indicators
        for (sd in SIDES) {
            val cx = px(sd * 0.83f); val cy = py(1.05f)
            Textures.drawGlow(c, cx, cy, u * 0.55f, 0xFFFFF2C0.toInt(), 0.75f * a)
            truckRect.set(min(px(sd * 0.68f), px(sd * 0.98f)), py(1.22f), max(px(sd * 0.68f), px(sd * 0.98f)), py(0.88f))
            fill.color = Theme.withAlpha(0xFF2A2C34.toInt(), a)
            c.drawRoundRect(truckRect, u * 0.06f, u * 0.06f, fill)
            truckRect.inset(u * 0.035f, u * 0.035f)
            fill.color = Theme.withAlpha(0xFFFFF8E0.toInt(), a)
            c.drawRoundRect(truckRect, u * 0.05f, u * 0.05f, fill)
            fill.color = Theme.withAlpha(0xFFFF9A1A.toInt(), a)
            c.drawRect(min(px(sd * 0.7f), px(sd * 0.96f)), py(0.84f), max(px(sd * 0.7f), px(sd * 0.96f)), py(0.76f), fill)
        }
        // chrome bumper and plate
        truckRect.set(px(-1.12f), py(0.72f), px(1.12f), py(0.42f))
        fill.color = 0xFF5A6070.toInt()
        Theme.linear(fill, 0f, truckRect.top, 0f, truckRect.bottom, 0xFFDDE3EC.toInt(), 0xFF5A6070.toInt(), a)
        c.drawRoundRect(truckRect, u * 0.06f, u * 0.06f, fill)
        Theme.endLinear(fill)
        fill.color = Theme.withAlpha(0xFFF7F4D8.toInt(), a)
        c.drawRect(px(-0.24f), py(0.66f), px(0.24f), py(0.48f), fill)
        stroke.color = Theme.withAlpha(0xFF2A2C34.toInt(), a); stroke.strokeWidth = max(1f, u * 0.025f)
        c.drawLine(px(-0.15f), py(0.57f), px(0.15f), py(0.57f), stroke)
    }

    private fun white() = 0xFFFFFFFF.toInt()

    // ------------------------------------------------------------------ pickups
    private fun coin(c: Canvas, cn: com.glassbreaker.core.Coin, t: Float) {
        if (!cam.visible(cn.z)) return
        val a = fog(cn.z)
        val sc = cam.scale(cn.z)
        val bob = sin(t * 4f + cn.phase) * 0.08f
        val px = cam.sx(cn.x, cn.z); val py = cam.sy(cn.y + 0.55f + bob, cn.z)
        val rad = sc * 0.36f
        if (rad < 1f) return
        Textures.drawGlow(c, px, py, rad * 2.4f, Theme.GOLD, 0.35f * a)
        val frames = Textures.coinFrames()
        val fr = frames[((t * 12f + cn.phase * 4f).toInt()).mod(frames.size)]
        rect.set(px - rad, py - rad, px + rad, py + rad)
        Textures.bmpPaint.alpha = (a * 255).toInt()
        c.drawBitmap(fr, null, rect, Textures.bmpPaint)
        Textures.bmpPaint.alpha = 255
    }

    private fun pickup(c: Canvas, p: com.glassbreaker.core.Pickup, t: Float) {
        if (!cam.visible(p.z)) return
        val a = fog(p.z)
        val sc = cam.scale(p.z)
        val px = cam.sx(p.x, p.z); val py = cam.sy(p.y + 1.0f + sin(t * 3f) * 0.12f, p.z)
        val rad = sc * 0.55f
        val col = powerColor(p.kind)
        Textures.drawGlow(c, px, py, rad * 2.6f, col, 0.6f * a)
        d.fill.shader = android.graphics.RadialGradient(px - rad * 0.3f, py - rad * 0.3f, rad * 1.3f, Theme.withAlpha(Theme.lerpColor(col, 0xFFFFFFFF.toInt(), 0.5f), 0.9f * a), Theme.withAlpha(Theme.shade(col, 0.4f), 0.9f * a), Shader.TileMode.CLAMP)
        c.drawCircle(px, py, rad, d.fill)
        d.fill.shader = null
        d.stroke.shader = null
        d.stroke.color = Theme.withAlpha(0xFFFFFFFF.toInt(), 0.9f * a)
        d.stroke.strokeWidth = max(1.5f, rad * 0.08f)
        c.drawCircle(px, py, rad, d.stroke)
        Icons.draw(c, powerIcon(p.kind), px, py, rad * 1.1f, Theme.withAlpha(0xFFFFFFFF.toInt(), a))
        // rotating ring
        rect.set(px - rad * 1.3f, py - rad * 0.4f, px + rad * 1.3f, py + rad * 0.4f)
        d.stroke.color = Theme.withAlpha(col, 0.8f * a)
        c.drawArc(rect, t * 200f, 250f, false, d.stroke)
    }

    fun powerColor(k: PowerUp) = when (k) {
        PowerUp.MAGNET -> 0xFFFF3B5C.toInt(); PowerUp.SHIELD -> 0xFF29E6FF.toInt(); PowerUp.MULTIBALL -> 0xFFFFC531.toInt()
        PowerUp.SLOWMO -> 0xFF8B5CFF.toInt(); PowerUp.MEGA_SMASH -> 0xFFFF7A1A.toInt()
    }

    fun powerIcon(k: PowerUp) = when (k) {
        PowerUp.MAGNET -> Icon.MAGNET; PowerUp.SHIELD -> Icon.SHIELD; PowerUp.MULTIBALL -> Icon.MULTI
        PowerUp.SLOWMO -> Icon.HOURGLASS; PowerUp.MEGA_SMASH -> Icon.BOMB
    }

    private fun ballDraw(c: Canvas, b: com.glassbreaker.core.Ball) {
        if (!cam.visible(b.z)) return
        // trail
        d.stroke.shader = null
        var px = cam.sx(b.x, b.z); var py = cam.sy(b.y, b.z)
        val sc = cam.scale(b.z)
        for (i in 1 until b.trailN) {
            val tz = b.trail[i * 3 + 2]
            if (!cam.visible(tz)) break
            val qx = cam.sx(b.trail[i * 3], tz); val qy = cam.sy(b.trail[i * 3 + 1], tz)
            val k = 1f - i / b.trailN.toFloat()
            d.stroke.color = Theme.withAlpha(ball.trail, 0.7f * k)
            d.stroke.strokeWidth = max(1.5f, cam.scale(tz) * 0.24f * k)
            c.drawLine(px, py, qx, qy, d.stroke)
            px = qx; py = qy
        }
        val cx = cam.sx(b.x, b.z); val cy = cam.sy(b.y, b.z)
        val rad = max(3f, sc * 0.17f)
        Textures.drawGlow(c, cx, cy, rad * 3f, ball.trail, 0.5f)
        rect.set(cx - rad, cy - rad, cx + rad, cy + rad)
        c.drawBitmap(Textures.ball(ball), null, rect, Textures.bmpPaint)
    }

    // ------------------------------------------------------------------ runner
    private fun runner(c: Canvas, sim: RunSim, t: Float) {
        val z = sim.s
        val u = cam.scale(z)
        val px = cam.sx(sim.x, z)
        val feet = cam.sy(sim.y, z)
        // ground shadow
        val gy = cam.sy(0f, z)
        val sh = (1f - sim.y / 3f).coerceIn(0.3f, 1f)
        rect.set(px - u * 0.52f * sh, gy - u * 0.11f * sh, px + u * 0.52f * sh, gy + u * 0.11f * sh)
        d.fill.shader = null
        d.fill.color = 0x66000000
        c.drawOval(rect, d.fill)
        val pose = when (sim.state) {
            RunnerState.JUMP -> Pose.JUMP
            RunnerState.SLIDE -> Pose.SLIDE
            RunnerState.CRASH -> Pose.CRASH
            else -> Pose.RUN
        }
        val k = when (sim.state) {
            RunnerState.JUMP -> sim.jumpT / Tuning.JUMP_T
            RunnerState.SLIDE -> sim.slideT / Tuning.SLIDE_T
            RunnerState.CRASH -> sim.crashT
            else -> 0f
        }
        val throwK = (1f - sim.throwT / 0.28f).coerceIn(0f, 1f)
        val lean = ((Tuning.laneX(sim.lane) - sim.x) / Tuning.LANE_W).coerceIn(-1f, 1f)
        val blink = sim.invulnT > 0f && ((t * 16f).toInt() % 2 == 0)
        RunnerArt.drawBack(c, px, feet, u * RUNNER_SCALE, character, pose, sim.s * 1.15f, k, throwK, lean, if (blink) 0.45f else 1f)
        // muzzle flash
        if (throwK > 0.6f) Textures.drawGlow(c, px + u * 0.42f * RUNNER_SCALE, feet - u * 1.35f * RUNNER_SCALE, u * 0.5f * throwK, ball.trail, throwK)
        if (sim.shieldT > 0f) {
            val fade = if (sim.shieldT < 2f) (if ((t * 8f).toInt() % 2 == 0) 0.4f else 1f) else 1f
            val cy = feet - u * 0.9f
            Textures.drawGlow(c, px, cy, u * 1.5f, Theme.CYAN, 0.35f * fade)
            d.stroke.shader = null
            d.stroke.color = Theme.withAlpha(Theme.CYAN, 0.75f * fade)
            d.stroke.strokeWidth = 3f
            rect.set(px - u * 0.9f, cy - u * 1.15f, px + u * 0.9f, cy + u * 1.0f)
            c.drawOval(rect, d.stroke)
            d.stroke.color = Theme.withAlpha(0xFFFFFFFF.toInt(), 0.5f * fade)
            c.drawArc(rect, 200f + t * 90f, 60f, false, d.stroke)
        }
        if (sim.magnetT > 0f) {
            val r0 = u * (0.8f + ((t * 1.5f) % 1f) * 0.9f)
            d.stroke.color = Theme.withAlpha(0xFFFF3B5C.toInt(), 0.5f * (1f - (t * 1.5f) % 1f))
            d.stroke.strokeWidth = 2.5f
            rect.set(px - r0, gy - r0 * 0.25f, px + r0, gy + r0 * 0.25f)
            c.drawOval(rect, d.stroke)
        }
    }

    /** Screen rect of a glass panel, padded for generous tap targets. */
    fun glassRect(o: Obstacle, out: RectF, pad: Float): Boolean {
        if (!cam.visible(o.z)) return false
        val r = d.faceRect(o.x - o.kind.hx, 0f, o.x + o.kind.hx, o.kind.y1, o.z)
        out.set(r.left - pad, r.top - pad, r.right + pad, r.bottom + pad)
        return true
    }

    /** Is [o] a glass panel whose current hp is not already covered by balls in flight? */
    fun needsBall(sim: RunSim, o: Obstacle) = o.isGlass && o.state == 0 && sim.pendingDamage(o) < o.hp - 0.001f

    @Suppress("unused") private fun unusedRefs() = listOf(abs(0f), Difficulty.tierNames, GlassType.STANDARD)
}
