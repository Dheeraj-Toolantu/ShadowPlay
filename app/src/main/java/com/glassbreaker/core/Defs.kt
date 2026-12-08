package com.glassbreaker.core

import kotlin.math.sqrt

/**
 * Data-driven definitions: tuning constants, glass and obstacle catalogues, power-ups, upgrades,
 * cosmetics, worlds and missions. Pure Kotlin (no Android) so the simulation is unit-testable.
 * World units are metres and seconds; +z is forward, +x right, +y up.
 */
object Tuning {
    const val LANE_W = 2.4f
    const val BASE_SPEED = 13.5f
    const val MAX_SPEED_MUL = 1.9f

    // runner
    const val RUNNER_HX = 0.38f
    const val RUNNER_HZ = 0.3f
    const val RUNNER_H = 1.75f
    const val SLIDE_H = 0.8f
    const val JUMP_T = 0.8f
    const val JUMP_H = 2.3f
    const val SLIDE_T = 0.78f
    const val LANE_T = 0.17f
    /** Collision forgiveness: obstacles are shortened at each end and lowered by this much. */
    const val FORGIVE_Z = 0.15f
    const val FORGIVE_Y = 0.08f
    const val GROUND_CLEAR = 0.12f

    // shooting
    const val FIRE_INTERVAL = 0.11f
    const val MAX_BALLS = 8
    const val BALL_REL_SPEED = 72f
    const val TARGET_RANGE = 82f
    /** The blocking collider is removed this long after the final hit (break pass-through point). */
    const val PASS_POINT = 0.07f

    // spawning / view
    const val VIEW_DIST = 125f
    const val SPAWN_AHEAD = 150f
    const val ONCOMING_ACTIVATE = 58f

    // combo
    const val COMBO_WINDOW = 1.9f
    const val SLOWMO_SCALE = 0.32f
    const val SLOWMO_LEN = 0.95f
    const val SLOWMO_COOLDOWN = 4.5f

    // fairness (human budgets used by the validator)
    const val HUMAN_LANE_MARGIN = 0.14f
    const val HUMAN_TIMING_TOL = 0.1f
    const val HUMAN_RECOVERY = 0.15f
    const val HUMAN_TAP_GAP = 0.22f
    const val HUMAN_SHOOT_REACT = 1.0f

    /** Normalised jump phase interval during which the feet are above [h]. */
    fun jumpClearPhase(h: Float): Pair<Float, Float>? {
        if (h >= JUMP_H) return null
        val d = sqrt(1f - h / JUMP_H)
        return Pair((1f - d) / 2f, (1f + d) / 2f)
    }

    fun laneX(lane: Int) = (lane - 1) * LANE_W
}

enum class Response { JUMP, SLIDE, LANE, SHOOT }

/** Physical obstacle catalogue. Heights are metres above the road; [ground] hazards hurt only while grounded. */
enum class ObstacleKind(
    val hx: Float, val y0: Float, val y1: Float, val len: Float, val response: Response,
    val ground: Boolean = false, val label: String, val tip: String,
) {
    BARRIER(1.05f, 0f, 0.85f, 0.5f, Response.JUMP, label = "low wall", tip = "Swipe UP to jump low walls"),
    BARRICADE(1.05f, 0f, 1.0f, 0.7f, Response.JUMP, label = "barricade", tip = "Jump or change lane at barricades"),
    DAMAGED(1.15f, 0f, 0f, 3.0f, Response.JUMP, ground = true, label = "damaged road", tip = "Jump over damaged road"),
    GAP(1.2f, 0f, 0f, 3.6f, Response.JUMP, ground = true, label = "road gap", tip = "Swipe UP to jump gaps"),
    VEHICLE(0.95f, 0f, 1.1f, 3.8f, Response.JUMP, label = "car", tip = "Jump cars or change lane"),
    ONCOMING(0.95f, 0f, 1.1f, 3.8f, Response.JUMP, label = "oncoming car", tip = "Watch for oncoming cars: jump or dodge"),
    OVERHEAD(1.2f, 1.05f, 3.4f, 0.6f, Response.SLIDE, label = "overhead beam", tip = "Swipe DOWN to slide under beams"),
    BLOCKER(1.1f, 0f, 3.6f, 6.0f, Response.LANE, label = "truck", tip = "Swipe LEFT or RIGHT around trucks"),
    GLASS(1.1f, 0f, 3.0f, 0.3f, Response.SHOOT, label = "glass", tip = "TAP glass to smash it before you reach it");

    val effLen get() = (len - 2 * Tuning.FORGIVE_Z).coerceAtLeast(0.2f)
    val clearHeight get() = if (ground) Tuning.GROUND_CLEAR else y1 - Tuning.FORGIVE_Y
}

/** Glass classes: hit points, score and reward behaviour. */
enum class GlassType(val hp: Float, val score: Int, val label: String, val coins: Int = 0) {
    STANDARD(1f, 25, "Standard"),
    REINFORCED(3f, 60, "Reinforced"),
    CRYSTAL(2f, 40, "Crystal", coins = 10),
    NEON(1f, 35, "Neon"),
    ARMOURED(5f, 120, "Armoured"),
    MYSTERY(1f, 30, "Mystery"),
    BOSS(8f, 400, "Boss", coins = 40),
}

enum class PowerUp(val label: String, val baseDuration: Float) {
    MAGNET("Coin Magnet", 9f),
    SHIELD("Shield", 12f),
    MULTIBALL("Multi-Ball", 8f),
    SLOWMO("Slow Motion", 3.2f),
    MEGA_SMASH("Mega Smash", 0f),
}

enum class Upgrade(val label: String, val desc: String, val maxLevel: Int = 5) {
    BALL_POWER("Ball Power", "More damage per throw. Reinforced and armoured glass break faster."),
    COMBO_TIME("Combo Window", "More time between glass breaks to keep your combo alive."),
    MAGNET_RANGE("Magnet Range", "Bigger coin pickup radius and longer magnet power-up."),
    SHIELD_TIME("Shield Duration", "Shield power-up lasts longer before fading.");

    fun cost(level: Int) = intArrayOf(250, 600, 1200, 2200, 3800).getOrElse(level) { Int.MAX_VALUE }
}

object Effects {
    fun ballDamage(level: Int) = 1f + 0.25f * level
    fun comboWindow(level: Int) = Tuning.COMBO_WINDOW + 0.3f * level
    fun pickupRadius(level: Int) = 1.0f + 0.22f * level
    fun magnetDuration(level: Int) = PowerUp.MAGNET.baseDuration + 1.5f * level
    fun shieldDuration(level: Int) = PowerUp.SHIELD.baseDuration + 3f * level
}

class CharacterDef(
    val id: String, val name: String, val desc: String, val price: Int,
    val jacket: Int, val jacketDark: Int, val pants: Int, val hair: Int, val skin: Int, val accent: Int, val shoes: Int, val hairStyle: Int,
)

class BallDef(val id: String, val name: String, val desc: String, val price: Int, val light: Int, val dark: Int, val trail: Int, val impact: Int)

enum class Scenery { CITY, TEMPLE, FROZEN, SPACE, BRIDGE }

class WorldDef(
    val id: String, val name: String, val desc: String, val unlockDistance: Int, val scenery: Scenery,
    val skyTop: Int, val skyMid: Int, val skyLow: Int, val fog: Int, val road: Int, val roadFar: Int,
    val line: Int, val neonA: Int, val neonB: Int, val glass: Int,
)

object Catalog {
    val characters = listOf(
        CharacterDef("blaze", "Blaze", "Street runner in a red hood. Never stops moving.", 0,
            0xFF2A2A36.toInt(), 0xFF101018.toInt(), 0xFF16161E.toInt(), 0xFF3A2216.toInt(), 0xFFE9B08C.toInt(), 0xFFFF2A3A.toInt(), 0xFFFF2A3A.toInt(), 0),
        CharacterDef("nova", "Nova", "Cool-headed glass hunter from the neon district.", 1500,
            0xFF29C8FF.toInt(), 0xFF0E6FA8.toInt(), 0xFF262640.toInt(), 0xFFF4F0FF.toInt(), 0xFFF2C6A6.toInt(), 0xFFFF3DD8.toInt(), 0xFF101426.toInt(), 1),
        CharacterDef("rex", "Rex", "Construction-yard parkour champion.", 3000,
            0xFFFFD02A.toInt(), 0xFFB38600.toInt(), 0xFF3A3F52.toInt(), 0xFF181818.toInt(), 0xFF9A6446.toInt(), 0xFFFF4D1F.toInt(), 0xFFFF4D1F.toInt(), 2),
        CharacterDef("vex", "Vex", "Cyberpunk rebel with a plasma launcher.", 5000,
            0xFF8B5CFF.toInt(), 0xFF4B2AB3.toInt(), 0xFF141428.toInt(), 0xFF2BE38A.toInt(), 0xFFE8B898.toInt(), 0xFF2BE38A.toInt(), 0xFF2A2A40.toInt(), 3),
        CharacterDef("kai", "Kai", "Armoured legend of the Space Station runs.", 8000,
            0xFFEFF3FF.toInt(), 0xFF8C98B8.toInt(), 0xFF2A3350.toInt(), 0xFF3A2A20.toInt(), 0xFFD9A07E.toInt(), 0xFFFFC531.toInt(), 0xFFFFC531.toInt(), 4),
    )
    val balls = listOf(
        BallDef("steel", "Steel", "Classic polished steel.", 0, 0xFFF4F7FF.toInt(), 0xFF59647E.toInt(), 0xFF9FD8FF.toInt(), 0xFFFFFFFF.toInt()),
        BallDef("chrome", "Chrome Blue", "Mirror chrome with a cyan streak.", 800, 0xFFE8FDFF.toInt(), 0xFF1E5A9A.toInt(), 0xFF29E6FF.toInt(), 0xFF29E6FF.toInt()),
        BallDef("gold", "Gold Rush", "Solid gold. Leaves a golden trail.", 1600, 0xFFFFF6C0.toInt(), 0xFFB37800.toInt(), 0xFFFFC531.toInt(), 0xFFFFD45A.toInt()),
        BallDef("plasma", "Plasma", "Charged energy core with a violet trail.", 2600, 0xFFFFE8FF.toInt(), 0xFF7A2AD8.toInt(), 0xFFFF3DD8.toInt(), 0xFFFF3DD8.toInt()),
        BallDef("magma", "Magma", "Obsidian shell, molten core, fire trail.", 3800, 0xFFFFD0A0.toInt(), 0xFF3A1208.toInt(), 0xFFFF5A1A.toInt(), 0xFFFF7A1A.toInt()),
        BallDef("prism", "Prism", "Refracts light into a rainbow trail.", 6000, 0xFFFFFFFF.toInt(), 0xFF5AD0C8.toInt(), 0xFF2BE38A.toInt(), 0xFF2BE38A.toInt()),
    )
    val worlds = listOf(
        WorldDef("neon", "Neon City", "Sunset city streets, electric-blue glass and golden lanes.", 0, Scenery.CITY,
            0xFF1C0B4A.toInt(), 0xFF7A2A8E.toInt(), 0xFFFF8A4A.toInt(), 0xFF8A4A86.toInt(), 0xFF34303F.toInt(), 0xFF6A4E72.toInt(),
            0xFFFFB52A.toInt(), 0xFFFFA62A.toInt(), 0xFF29E6FF.toInt(), 0xFF7FE8FF.toInt()),
        WorldDef("temple", "Ancient Temple", "Stone bridges, lanterns and carved walls.", 1000, Scenery.TEMPLE,
            0xFF140A1E.toInt(), 0xFF5A2A30.toInt(), 0xFFD9783A.toInt(), 0xFF8A4A3A.toInt(), 0xFF4A3A30.toInt(), 0xFF7A5A48.toInt(),
            0xFFFFC56A.toInt(), 0xFFFFB347.toInt(), 0xFF2BE38A.toInt(), 0xFF7DFFD8.toInt()),
        WorldDef("frozen", "Frozen Zone", "Ice roads, snowfall and blue crystal glass.", 2000, Scenery.FROZEN,
            0xFF0A1A3A.toInt(), 0xFF2A5A9A.toInt(), 0xFF9AD8FF.toInt(), 0xFF8AB8E0.toInt(), 0xFFB8D4EE.toInt(), 0xFFD8EEFF.toInt(),
            0xFFFFFFFF.toInt(), 0xFF8AE8FF.toInt(), 0xFFB98CFF.toInt(), 0xFFB8F4FF.toInt()),
        WorldDef("space", "Space Station", "Metal corridors, planets and sci-fi panels.", 3500, Scenery.SPACE,
            0xFF02030A.toInt(), 0xFF0A1030.toInt(), 0xFF1A2A5A.toInt(), 0xFF141E40.toInt(), 0xFF2A3045.toInt(), 0xFF3A4260.toInt(),
            0xFFFF7A1A.toInt(), 0xFFFF7A1A.toInt(), 0xFF29E6FF.toInt(), 0xFF8AFFD0.toInt()),
        WorldDef("bridge", "Cyberpunk Bridge", "Purple skyline, holograms and a glowing road.", 5000, Scenery.BRIDGE,
            0xFF0E0420.toInt(), 0xFF3A0A5A.toInt(), 0xFFB0207A.toInt(), 0xFF5A1A6A.toInt(), 0xFF1A1030.toInt(), 0xFF3A1A50.toInt(),
            0xFFFF3DD8.toInt(), 0xFFFF3DD8.toInt(), 0xFF29E6FF.toInt(), 0xFFFF9AF0.toInt()),
    )

    fun character(id: String) = characters.firstOrNull { it.id == id } ?: characters[0]
    fun ball(id: String) = balls.firstOrNull { it.id == id } ?: balls[0]
    fun world(id: String) = worlds.firstOrNull { it.id == id } ?: worlds[0]
}

// ------------------------------------------------------------------- missions & achievements
enum class Stat(val label: String) {
    GLASS("glass"), COINS("coins"), JUMPS("jumps"), SLIDES("slides"), COMBO("combo"),
    DISTANCE("m"), TIME("s"), NEAR_MISS("near misses"), PERFECT("perfect moves"), REINFORCED("reinforced glass"), RUNS("runs"),
}

/** [perRun] missions need the target within a single run; otherwise progress accumulates. */
class MissionDef(val id: String, val stat: Stat, val target: Int, val reward: Int, val perRun: Boolean, val text: String)

object Missions {
    /** Optional daily pool; three are picked per day with a date seed. Small targets, no pressure. */
    val dailyPool = listOf(
        MissionDef("d_glass30", Stat.GLASS, 30, 150, false, "Break 30 glass panels"),
        MissionDef("d_coins250", Stat.COINS, 250, 150, false, "Collect 250 coins"),
        MissionDef("d_jumps5", Stat.JUMPS, 5, 80, false, "Perform 5 jumps"),
        MissionDef("d_slides8", Stat.SLIDES, 8, 100, false, "Slide 8 times"),
        MissionDef("d_combo3", Stat.COMBO, 3, 120, true, "Achieve a 3x combo"),
        MissionDef("d_near5", Stat.NEAR_MISS, 5, 120, false, "Pull off 5 near misses"),
        MissionDef("d_perfect4", Stat.PERFECT, 4, 120, false, "Land 4 perfect jumps or slides"),
        MissionDef("d_dist800", Stat.DISTANCE, 800, 150, true, "Run 800 m in one run"),
        MissionDef("d_reinf6", Stat.REINFORCED, 6, 140, false, "Break 6 reinforced panels"),
        MissionDef("d_time60", Stat.TIME, 60, 100, true, "Survive 60 seconds"),
    )

    /** Run milestones (single run). */
    val milestones = listOf(
        MissionDef("m_time60", Stat.TIME, 60, 200, true, "Survive 60 seconds"),
        MissionDef("m_dist1000", Stat.DISTANCE, 1000, 400, true, "Reach 1,000 m"),
        MissionDef("m_glass100", Stat.GLASS, 100, 600, true, "Break 100 glass in one run"),
        MissionDef("m_dist3000", Stat.DISTANCE, 3000, 1000, true, "Reach 3,000 m"),
        MissionDef("m_combo12", Stat.COMBO, 12, 600, true, "Reach a 12x combo"),
    )

    /** Lifetime achievements. */
    val achievements = listOf(
        MissionDef("a_first", Stat.GLASS, 1, 100, false, "First Smash"),
        MissionDef("a_perfect", Stat.PERFECT, 25, 300, false, "Perfect Jumper"),
        MissionDef("a_combo", Stat.COMBO, 8, 400, true, "Combo Master"),
        MissionDef("a_coins", Stat.COINS, 5000, 500, false, "Coin Collector"),
        MissionDef("a_glass", Stat.GLASS, 1000, 800, false, "Glass Legend"),
        MissionDef("a_near", Stat.NEAR_MISS, 100, 500, false, "Daredevil"),
        MissionDef("a_marathon", Stat.DISTANCE, 5000, 1000, true, "Marathon Runner"),
        MissionDef("a_runs", Stat.RUNS, 50, 400, false, "Dedicated Runner"),
    )

    fun daily(day: Long): List<MissionDef> {
        val r = kotlin.random.Random(day * 7919 + 17)
        return dailyPool.shuffled(r).take(3)
    }
}
