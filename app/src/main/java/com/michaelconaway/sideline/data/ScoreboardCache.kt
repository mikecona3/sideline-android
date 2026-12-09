package com.michaelconaway.sideline.data

import com.michaelconaway.sideline.data.model.Scoreboard
import com.michaelconaway.sideline.data.model.Sport
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * The last scoreboard downloaded for each week or day, saved in the cache folder. The next launch shows it instantly,
 * then swaps in fresh data when ESPN answers, so the screen is never empty while it waits.
 */
class ScoreboardCache(private val dir: File) {
    private val json = Json { ignoreUnknownKeys = true }

    fun key(sport: Sport, college: Boolean, week: Int?, seasonType: Int?, day: String? = null): String {
        val base = day?.let { "day-$it" } ?: "week-${week ?: "current"}-type-${seasonType ?: "any"}"
        return "${sport.key}${if (college) "-college" else ""}-$base"
    }

    private fun file(key: String) = File(dir, "scoreboard-$key.json")

    suspend fun read(key: String): Scoreboard? = withContext(Dispatchers.IO) {
        runCatching { json.decodeFromString<Scoreboard>(file(key).readText()) }.getOrNull()
    }

    suspend fun write(key: String, board: Scoreboard) = writeText(file(key), json.encodeToString(board))

    // The days a day-by-day league has games on (YYYYMMDD), so basketball and hockey can open from disk like football does.
    private fun daysFile(sport: Sport, college: Boolean) = File(dir, "gamedays-${sport.key}${if (college) "-college" else ""}.json")

    suspend fun readGameDays(sport: Sport, college: Boolean): Set<String>? = withContext(Dispatchers.IO) {
        runCatching { json.decodeFromString<Set<String>>(daysFile(sport, college).readText()) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    suspend fun writeGameDays(sport: Sport, college: Boolean, days: Set<String>) {
        if (days.isNotEmpty()) writeText(daysFile(sport, college), json.encodeToString(days))
    }

    /** Writes to a temporary file first, so a half-written file is never read. */
    private suspend fun writeText(target: File, text: String) = withContext(Dispatchers.IO) {
        runCatching {
            val tmp = File(dir, "${target.name}.tmp")
            tmp.writeText(text)
            tmp.renameTo(target)
        }
    }
}
