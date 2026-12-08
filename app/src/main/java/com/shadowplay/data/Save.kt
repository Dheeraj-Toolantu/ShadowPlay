package com.shadowplay.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class LevelProgress(
    var completed: Boolean = false,
    var bestStars: Int = 0,
    var bestTime: Float = 0f,
    var bestMoves: Int = 0,
    /** Indices of collectible stars ever collected in this level. */
    val collected: MutableSet<Int> = HashSet(),
)

/** Everything persisted locally. Versioned JSON, written atomically with a backup copy. */
class Profile {
    var version = SCHEMA
    val levels = HashMap<String, LevelProgress>()
    var coins = 250
    var gems = 10
    var hints = 3
    val ownedCharacters = mutableSetOf("explorer")
    val ownedOrbs = mutableSetOf("sun")
    var character = "explorer"
    var orb = "sun"
    var music = true
    var sfx = true
    var haptics = true
    var introSeen = false
    var tutorialSeen = false
    var lastLevel = 0
    var bridgesFormed = 0
    var fastClears = 0
    val claimed = mutableSetOf<String>()
    var dailyClaimedDay = -1L

    fun progress(id: String) = levels.getOrPut(id) { LevelProgress() }
    fun totalStars() = levels.values.sumOf { it.bestStars }
    fun completedCount() = levels.values.count { it.completed }
    fun threeStarCount() = levels.values.count { it.bestStars >= 3 }
    fun collectiblesFound() = levels.values.sumOf { it.collected.size }
    fun playerLevel() = 1 + totalStars() / 4

    fun toJson(): JSONObject = JSONObject().apply {
        put("version", version)
        put("levels", JSONObject().apply {
            for ((k, v) in levels) put(k, JSONObject().apply {
                put("completed", v.completed); put("stars", v.bestStars); put("time", v.bestTime.toDouble()); put("moves", v.bestMoves)
                put("collected", JSONArray(v.collected.toList()))
            })
        })
        put("coins", coins); put("gems", gems); put("hints", hints)
        put("ownedCharacters", JSONArray(ownedCharacters.toList())); put("ownedOrbs", JSONArray(ownedOrbs.toList()))
        put("character", character); put("orb", orb)
        put("music", music); put("sfx", sfx); put("haptics", haptics)
        put("introSeen", introSeen); put("tutorialSeen", tutorialSeen); put("lastLevel", lastLevel)
        put("bridgesFormed", bridgesFormed); put("fastClears", fastClears)
        put("claimed", JSONArray(claimed.toList())); put("dailyClaimedDay", dailyClaimedDay)
    }

    companion object {
        const val SCHEMA = 1

        fun fromJson(o: JSONObject): Profile {
            val p = Profile()
            p.version = o.optInt("version", SCHEMA)
            o.optJSONObject("levels")?.let { lv ->
                for (k in lv.keys()) {
                    val e = lv.getJSONObject(k)
                    val col = HashSet<Int>()
                    e.optJSONArray("collected")?.let { a -> for (i in 0 until a.length()) col.add(a.getInt(i)) }
                    p.levels[k] = LevelProgress(e.optBoolean("completed"), e.optInt("stars"), e.optDouble("time", 0.0).toFloat(), e.optInt("moves"), col)
                }
            }
            p.coins = o.optInt("coins", p.coins); p.gems = o.optInt("gems", p.gems); p.hints = o.optInt("hints", p.hints)
            o.optJSONArray("ownedCharacters")?.let { a -> for (i in 0 until a.length()) p.ownedCharacters.add(a.getString(i)) }
            o.optJSONArray("ownedOrbs")?.let { a -> for (i in 0 until a.length()) p.ownedOrbs.add(a.getString(i)) }
            p.character = o.optString("character", p.character).takeIf { it in p.ownedCharacters } ?: "explorer"
            p.orb = o.optString("orb", p.orb).takeIf { it in p.ownedOrbs } ?: "sun"
            p.music = o.optBoolean("music", true); p.sfx = o.optBoolean("sfx", true); p.haptics = o.optBoolean("haptics", true)
            p.introSeen = o.optBoolean("introSeen"); p.tutorialSeen = o.optBoolean("tutorialSeen"); p.lastLevel = o.optInt("lastLevel")
            p.bridgesFormed = o.optInt("bridgesFormed"); p.fastClears = o.optInt("fastClears")
            o.optJSONArray("claimed")?.let { a -> for (i in 0 until a.length()) p.claimed.add(a.getString(i)) }
            p.dailyClaimedDay = o.optLong("dailyClaimedDay", -1L)
            return p
        }
    }
}

class SaveManager(ctx: Context) {
    private val file = File(ctx.filesDir, "profile.json")
    private val backup = File(ctx.filesDir, "profile.bak.json")

    /** Loads the profile; falls back to the backup, then to a fresh profile. Never throws. */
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

    fun wipe() {
        file.delete(); backup.delete()
    }
}
