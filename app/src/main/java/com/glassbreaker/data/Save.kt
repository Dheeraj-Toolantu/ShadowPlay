package com.glassbreaker.data

import android.content.Context
import com.glassbreaker.core.Catalog
import com.glassbreaker.core.MissionDef
import com.glassbreaker.core.Missions
import com.glassbreaker.core.RunStats
import com.glassbreaker.core.Stat
import com.glassbreaker.core.Upgrade
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Result of recording a finished run, for the Game Over / Results screens. */
class RunRecord(
    val stats: RunStats,
    val newBestDistance: Boolean,
    val newBestScore: Boolean,
    val newBestCombo: Boolean,
    val prevBestDistance: Int,
    val prevBestScore: Int,
    val missionsCompleted: List<MissionDef>,
    val unlockedWorlds: List<String>,
)

/** Everything persisted locally: versioned JSON, atomic writes, backup copy, safe defaults. */
class Profile {
    var version = SCHEMA
    var coins = 200
        set(v) { field = v.coerceIn(0, MAX_COINS) }
    var bestDistance = 0
    var bestScore = 0
    var bestCombo = 0
    var bestGlass = 0
    var totalGlass = 0
    var totalCoins = 0
    var totalRuns = 0
    var totalJumps = 0
    var totalSlides = 0
    var totalDistance = 0L
    var totalNearMiss = 0
    var totalPerfect = 0
    var totalReinforced = 0
    val upgrades = HashMap<String, Int>()
    val ownedCharacters = mutableSetOf("blaze")
    var character = "blaze"
    val ownedBalls = mutableSetOf("steel")
    var ball = "steel"
    var world = "neon"
    /** Consumable boosts bought in the shop and armed for the next run. */
    val boosts = HashMap<String, Int>()
    var dailyDay = -1L
    val dailyProgress = HashMap<String, Int>()
    val dailyClaimed = mutableSetOf<String>()
    val claimed = mutableSetOf<String>()
    var giftDay = -1L
    var music = true
    var sfx = true
    var haptics = true
    var reducedFx = false
    var reducedCamera = false
    var debug = false
    var tutorialDone = false

    fun level(u: Upgrade) = (upgrades[u.name] ?: 0).coerceIn(0, u.maxLevel)
    fun worldUnlocked(id: String) = bestDistance >= Catalog.world(id).unlockDistance
    fun playerLevel() = 1 + (totalDistance / 2500L).toInt().coerceAtMost(98)
    fun levelProgress() = (totalDistance % 2500L) / 2500f

    /** Rolls the optional daily missions over when the date changes. */
    fun ensureDaily(day: Long) {
        if (dailyDay != day) { dailyDay = day; dailyProgress.clear(); dailyClaimed.clear() }
    }

    fun statValue(stat: Stat, s: RunStats?): Int = if (s != null) when (stat) {
        Stat.GLASS -> s.glass; Stat.COINS -> s.coins; Stat.JUMPS -> s.jumps; Stat.SLIDES -> s.slides; Stat.COMBO -> s.bestCombo
        Stat.DISTANCE -> s.distance.toInt(); Stat.TIME -> s.time.toInt(); Stat.NEAR_MISS -> s.nearMiss; Stat.PERFECT -> s.perfect
        Stat.REINFORCED -> s.reinforced; Stat.RUNS -> 1
    } else when (stat) {
        Stat.GLASS -> totalGlass; Stat.COINS -> totalCoins; Stat.JUMPS -> totalJumps; Stat.SLIDES -> totalSlides; Stat.COMBO -> bestCombo
        Stat.DISTANCE -> bestDistance; Stat.TIME -> 0; Stat.NEAR_MISS -> totalNearMiss; Stat.PERFECT -> totalPerfect
        Stat.REINFORCED -> totalReinforced; Stat.RUNS -> totalRuns
    }

    fun dailyValue(m: MissionDef) = dailyProgress[m.id] ?: 0
    fun milestoneValue(m: MissionDef) = when (m.stat) {
        Stat.TIME -> bestTime; Stat.GLASS -> bestGlass; Stat.COMBO -> bestCombo; Stat.DISTANCE -> bestDistance; else -> statValue(m.stat, null)
    }
    var bestTime = 0

    /** Merges a finished run into records, lifetime stats and mission progress. */
    fun record(s: RunStats, day: Long): RunRecord {
        ensureDaily(day)
        val beforeDone = (Missions.daily(day).filter { dailyValue(it) >= it.target } + Missions.milestones.filter { milestoneValue(it) >= it.target } +
            Missions.achievements.filter { achievementValue(it) >= it.target }).map { it.id }.toSet()
        val prevD = bestDistance
        val prevS = bestScore
        val d = s.distance.toInt()
        val nbD = d > bestDistance
        val nbS = s.score > bestScore
        val nbC = s.bestCombo > bestCombo
        val worldsBefore = Catalog.worlds.filter { worldUnlocked(it.id) }.map { it.id }.toSet()
        bestDistance = maxOf(bestDistance, d)
        bestScore = maxOf(bestScore, s.score)
        bestCombo = maxOf(bestCombo, s.bestCombo)
        bestGlass = maxOf(bestGlass, s.glass)
        bestTime = maxOf(bestTime, s.time.toInt())
        totalGlass += s.glass; totalCoins += s.coins; totalRuns++; totalJumps += s.jumps; totalSlides += s.slides
        totalDistance += d; totalNearMiss += s.nearMiss; totalPerfect += s.perfect; totalReinforced += s.reinforced
        coins += s.coins
        for (m in Missions.daily(day)) {
            val v = statValue(m.stat, s)
            dailyProgress[m.id] = if (m.perRun) maxOf(dailyValue(m), v) else dailyValue(m) + v
        }
        val after = Missions.daily(day).filter { dailyValue(it) >= it.target } + Missions.milestones.filter { milestoneValue(it) >= it.target } +
            Missions.achievements.filter { achievementValue(it) >= it.target }
        val newly = after.filter { it.id !in beforeDone }
        val worlds = Catalog.worlds.filter { worldUnlocked(it.id) && it.id !in worldsBefore }.map { it.name }
        return RunRecord(s, nbD, nbS, nbC, prevD, prevS, newly, worlds)
    }

    fun achievementValue(m: MissionDef) = if (m.perRun) milestoneValue(m) else statValue(m.stat, null)

    fun claimableCount(day: Long): Int {
        ensureDaily(day)
        return Missions.daily(day).count { dailyValue(it) >= it.target && it.id !in dailyClaimed } +
            Missions.milestones.count { milestoneValue(it) >= it.target && it.id !in claimed } +
            Missions.achievements.count { achievementValue(it) >= it.target && it.id !in claimed }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("version", version)
        put("coins", coins)
        put("bestDistance", bestDistance); put("bestScore", bestScore); put("bestCombo", bestCombo); put("bestGlass", bestGlass); put("bestTime", bestTime)
        put("totalGlass", totalGlass); put("totalCoins", totalCoins); put("totalRuns", totalRuns); put("totalJumps", totalJumps)
        put("totalSlides", totalSlides); put("totalDistance", totalDistance); put("totalNearMiss", totalNearMiss); put("totalPerfect", totalPerfect)
        put("totalReinforced", totalReinforced)
        put("upgrades", JSONObject(upgrades as Map<*, *>))
        put("ownedCharacters", JSONArray(ownedCharacters.toList())); put("character", character)
        put("ownedBalls", JSONArray(ownedBalls.toList())); put("ball", ball)
        put("world", world)
        put("boosts", JSONObject(boosts as Map<*, *>))
        put("dailyDay", dailyDay); put("dailyProgress", JSONObject(dailyProgress as Map<*, *>)); put("dailyClaimed", JSONArray(dailyClaimed.toList()))
        put("claimed", JSONArray(claimed.toList())); put("giftDay", giftDay)
        put("music", music); put("sfx", sfx); put("haptics", haptics); put("reducedFx", reducedFx); put("reducedCamera", reducedCamera); put("debug", debug)
        put("tutorialDone", tutorialDone)
    }

    companion object {
        const val SCHEMA = 1
        const val MAX_COINS = 999_999_999

        private fun ints(o: JSONObject?, into: HashMap<String, Int>) { o?.keys()?.forEach { k -> into[k] = o.optInt(k).coerceAtLeast(0) } }
        private fun strs(a: JSONArray?, into: MutableSet<String>) { if (a != null) for (i in 0 until a.length()) into.add(a.optString(i)) }

        /** Parses a save; unknown/missing fields fall back to defaults (forward/backward compatible). */
        fun fromJson(o: JSONObject): Profile {
            val p = Profile()
            p.version = o.optInt("version", SCHEMA)
            p.coins = o.optInt("coins", p.coins)
            p.bestDistance = o.optInt("bestDistance").coerceAtLeast(0); p.bestScore = o.optInt("bestScore").coerceAtLeast(0)
            p.bestCombo = o.optInt("bestCombo").coerceAtLeast(0); p.bestGlass = o.optInt("bestGlass").coerceAtLeast(0); p.bestTime = o.optInt("bestTime")
            p.totalGlass = o.optInt("totalGlass"); p.totalCoins = o.optInt("totalCoins"); p.totalRuns = o.optInt("totalRuns")
            p.totalJumps = o.optInt("totalJumps"); p.totalSlides = o.optInt("totalSlides"); p.totalDistance = o.optLong("totalDistance")
            p.totalNearMiss = o.optInt("totalNearMiss"); p.totalPerfect = o.optInt("totalPerfect"); p.totalReinforced = o.optInt("totalReinforced")
            ints(o.optJSONObject("upgrades"), p.upgrades)
            strs(o.optJSONArray("ownedCharacters"), p.ownedCharacters)
            p.character = o.optString("character", p.character).takeIf { it in p.ownedCharacters } ?: "blaze"
            strs(o.optJSONArray("ownedBalls"), p.ownedBalls)
            p.ball = o.optString("ball", p.ball).takeIf { it in p.ownedBalls } ?: "steel"
            p.world = o.optString("world", p.world).takeIf { id -> Catalog.worlds.any { it.id == id } } ?: "neon"
            ints(o.optJSONObject("boosts"), p.boosts)
            p.dailyDay = o.optLong("dailyDay", -1L)
            ints(o.optJSONObject("dailyProgress"), p.dailyProgress)
            strs(o.optJSONArray("dailyClaimed"), p.dailyClaimed)
            strs(o.optJSONArray("claimed"), p.claimed)
            p.giftDay = o.optLong("giftDay", -1L)
            p.music = o.optBoolean("music", true); p.sfx = o.optBoolean("sfx", true); p.haptics = o.optBoolean("haptics", true)
            p.reducedFx = o.optBoolean("reducedFx"); p.reducedCamera = o.optBoolean("reducedCamera"); p.debug = o.optBoolean("debug")
            p.tutorialDone = o.optBoolean("tutorialDone")
            if (!p.worldUnlocked(p.world)) p.world = "neon"
            return p
        }
    }
}

class SaveManager(ctx: Context) {
    private val file = File(ctx.filesDir, "glassbreaker_profile.json")
    private val backup = File(ctx.filesDir, "glassbreaker_profile.bak.json")

    /** Loads the profile; falls back to the backup, then to a fresh default profile. Never throws. */
    fun load(): Profile {
        for (f in listOf(file, backup)) {
            try {
                if (f.exists()) return Profile.fromJson(JSONObject(f.readText()))
            } catch (_: Exception) {}
        }
        return Profile()
    }

    /** Atomic write: temp file then rename; previous good file kept as backup. */
    fun save(p: Profile) {
        try {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(p.toJson().toString())
            if (file.exists()) file.copyTo(backup, overwrite = true)
            if (!tmp.renameTo(file)) { file.writeText(tmp.readText()); tmp.delete() }
        } catch (_: Exception) {}
    }

    fun wipe() { file.delete(); backup.delete() }
}

/** Local calendar day number (used for daily missions and the free gift). */
fun today(): Long {
    val now = System.currentTimeMillis()
    return (now + java.util.TimeZone.getDefault().getOffset(now)) / 86_400_000L
}
