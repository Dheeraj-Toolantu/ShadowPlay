package com.shadowplay.data

/** Cosmetic explorer outfits (no gameplay advantage). */
class CharacterDef(
    val id: String, val name: String, val desc: String, val cost: Int,
    val skin: Int, val hair: Int, val scarf: Int, val tunic: Int, val pants: Int, val pack: Int,
    val hood: Int = 0, val goggles: Boolean = true,
)

class OrbDef(val id: String, val name: String, val desc: String, val cost: Int, val core: Int, val glow: Int, val ring: Int)

class RelicDef(val id: String, val name: String, val desc: String, val kind: Int, val unlock: (Profile) -> Boolean, val hint: String)

class AchievementDef(val id: String, val name: String, val desc: String, val target: Int, val reward: Int, val gems: Boolean, val icon: Int, val value: (Profile) -> Int)

class EventDef(val id: String, val name: String, val sub: String, val target: Int, val rewardCoins: Int, val rewardGems: Int, val rewardHints: Int, val periodDays: Int, val colorA: Int, val colorB: Int, val value: (Profile) -> Int)

object Catalog {
    val characters = listOf(
        CharacterDef("explorer", "Explorer", "The curious hero of the Lost Ruins.", 0,
            0xFFFFCBA0.toInt(), 0xFF6B3A1E.toInt(), 0xFFE53935.toInt(), 0xFF7A5A3A.toInt(), 0xFF4A3A60.toInt(), 0xFF8D5A2B.toInt()),
        CharacterDef("nomad", "Sky Nomad", "Wanders between floating islands.", 1200,
            0xFFF1C27D.toInt(), 0xFF2B1B10.toInt(), 0xFF29B6F6.toInt(), 0xFF2E5C8A.toInt(), 0xFF2D2D4A.toInt(), 0xFF6D4C41.toInt(), hood = 0xFF1E88E5.toInt(), goggles = false),
        CharacterDef("ranger", "Moss Ranger", "Knows every hidden path of the forest.", 1800,
            0xFFFFD3B0.toInt(), 0xFFD38B3A.toInt(), 0xFF66BB6A.toInt(), 0xFF3E6B3A.toInt(), 0xFF3A3A2A.toInt(), 0xFF795548.toInt(), hood = 0xFF2E7D32.toInt(), goggles = false),
        CharacterDef("mystic", "Star Mystic", "Reads the constellations for guidance.", 2500,
            0xFFE8B896.toInt(), 0xFFEDEDED.toInt(), 0xFFFFD64D.toInt(), 0xFF5E35B1.toInt(), 0xFF311B92.toInt(), 0xFF4527A0.toInt(), hood = 0xFF7E57C2.toInt(), goggles = false),
        CharacterDef("knight", "Shadow Knight", "A friendly guardian made of dusk.", 4000,
            0xFFB0A8D8.toInt(), 0xFF1A1033.toInt(), 0xFFB07CFF.toInt(), 0xFF2A1E4A.toInt(), 0xFF1A1233.toInt(), 0xFF3A2A66.toInt(), hood = 0xFF241640.toInt(), goggles = false),
    )

    val orbs = listOf(
        OrbDef("sun", "Sun Orb", "Basic light source", 0, 0xFFFFF7D6.toInt(), 0xFFFFD64D.toInt(), 0xFFFFA726.toInt()),
        OrbDef("moon", "Moon Orb", "Cool silver moonlight", 1500, 0xFFE8FBFF.toInt(), 0xFF4FC3F7.toInt(), 0xFF1E88E5.toInt()),
        OrbDef("crystal", "Crystal Orb", "Shimmering violet glow", 2000, 0xFFF6E8FF.toInt(), 0xFFB388FF.toInt(), 0xFF7C4DFF.toInt()),
        OrbDef("leaf", "Leaf Orb", "Warm forest light", 2000, 0xFFF1FFE8.toInt(), 0xFF8BE07A.toInt(), 0xFF2E9E4F.toInt()),
    )

    fun character(id: String) = characters.firstOrNull { it.id == id } ?: characters[0]
    fun orb(id: String) = orbs.firstOrNull { it.id == id } ?: orbs[0]

    val relics = listOf(
        RelicDef("prism", "Dawn Prism", "Splits the first light of morning.", 0, { it.completedCount() >= 3 }, "Complete 3 levels"),
        RelicDef("key", "Ruin Key", "Opens doors nobody remembers.", 1, { it.completedCount() >= 6 }, "Complete 6 levels"),
        RelicDef("compass", "Star Compass", "Always points toward light.", 2, { it.completedCount() >= 9 }, "Complete 9 levels"),
        RelicDef("scroll", "Shadow Scroll", "Notes of an ancient shadow-weaver.", 3, { it.completedCount() >= 12 }, "Complete 12 levels"),
        RelicDef("lotus", "Moon Lotus", "Blooms only under moonlight.", 4, { it.completedCount() >= 15 }, "Complete 15 levels"),
        RelicDef("hourglass", "Dusk Hourglass", "Holds a single endless sunset.", 5, { it.completedCount() >= 20 }, "Complete all 20 levels"),
    )

    val artifacts = listOf(
        RelicDef("lantern", "Old Lantern", "The explorer's first light.", 6, { it.totalStars() >= 10 }, "Earn 10 stars"),
        RelicDef("crown", "Gilded Crown", "Worn by the last ruin king.", 7, { it.threeStarCount() >= 5 }, "Get 3 stars on 5 levels"),
        RelicDef("gem", "Heart Gem", "Pulses gently in the dark.", 8, { it.collectiblesFound() >= 5 }, "Collect 5 hidden stars"),
        RelicDef("feather", "Sky Feather", "Light as a cloud.", 9, { it.bridgesFormed >= 25 }, "Form 25 shadow bridges"),
        RelicDef("mask", "Festival Mask", "Worn at the Shadow Festival.", 10, { it.totalStars() >= 40 }, "Earn 40 stars"),
        RelicDef("bell", "Temple Bell", "Rings when puzzles are solved.", 11, { it.threeStarCount() >= 15 }, "Get 3 stars on 15 levels"),
    )

    val achievements = listOf(
        AchievementDef("master", "Puzzle Master", "Complete 20 levels", 20, 500, false, 0) { it.completedCount() },
        AchievementDef("collector", "Light Collector", "Earn 60 stars", 60, 30, true, 1) { it.totalStars() },
        AchievementDef("speed", "Speed Solver", "Complete 10 levels in under 30 s", 10, 300, false, 2) { it.fastClears },
        AchievementDef("builder", "Bridge Builder", "Form 50 shadow bridges", 50, 250, false, 3) { it.bridgesFormed },
        AchievementDef("perfect", "Perfectionist", "Get 3 stars on 10 levels", 10, 20, true, 4) { it.threeStarCount() },
        AchievementDef("hunter", "Star Hunter", "Collect 10 hidden stars", 10, 400, false, 5) { it.collectiblesFound() },
    )

    val events = listOf(
        EventDef("festival", "Shadow Festival", "Complete 5 levels", 5, 300, 0, 0, 3, 0xFFB0408A.toInt(), 0xFF5A1E7A.toInt()) { it.completedCount() },
        EventDef("moonlight", "Moonlight Trials", "Earn 15 stars", 15, 0, 25, 0, 6, 0xFF2B4FB8.toInt(), 0xFF1B1F6A.toInt()) { it.totalStars() },
        EventDef("hunt", "Puzzle Hunt", "Find 5 hidden stars", 5, 0, 0, 5, 7, 0xFF8A5A1E.toInt(), 0xFF4A2A10.toInt()) { it.collectiblesFound() },
    )
}
