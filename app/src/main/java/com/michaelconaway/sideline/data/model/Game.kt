package com.michaelconaway.sideline.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class GameState {
    @SerialName("pre") PRE,
    @SerialName("in") LIVE,
    @SerialName("post") POST;

    companion object {
        fun fromEspn(raw: String?): GameState = when (raw) {
            "in" -> LIVE
            "post" -> POST
            else -> PRE
        }
    }
}

@Serializable
data class GameTeam(
    val team: Team,
    val score: String? = null,
    val record: String? = null,
    val isWinner: Boolean = false,
)

/** The live "situation" ESPN sends while a football game is in progress. */
@Serializable
data class GameSituation(
    /** "3rd & 4 at BUF 32" */
    val downDistanceText: String? = null,
    val possessionTeamId: String? = null,
    val isRedZone: Boolean = false,
)

@Serializable
data class Game(
    val id: String,
    /** Kickoff, epoch milliseconds. */
    val dateMillis: Long,
    /** "DAL @ PHI" */
    val shortName: String,
    val state: GameState,
    /** "Final", "4:12 - 3rd", "11/2 - 1:00 PM EST" */
    val statusDetail: String,
    val away: GameTeam,
    val home: GameTeam,
    val broadcast: String? = null,
    val situation: GameSituation? = null,
) {
    val isLive: Boolean get() = state == GameState.LIVE
    val sport: Sport get() = home.team.sportOrDefault

    /** Halftime, or the break between hockey periods. */
    val isBreak: Boolean
        get() {
            if (state != GameState.LIVE) return false
            val text = statusDetail.lowercase()
            if ("halftime" in text || "half time" in text) return true
            if (sport == Sport.HOCKEY && ("intermission" in text || text.startsWith("end of"))) return true
            return false
        }

    /** ESPN writes live status as "9:58 - 3rd". Returns ("3rd", "9:58"), or (statusDetail, null). */
    val periodAndClock: Pair<String, String?>
        get() {
            val pieces = statusDetail.split(" - ")
            return if (pieces.size == 2) pieces[1] to pieces[0] else statusDetail to null
        }
}

/** One week (or one day) of the schedule. */
@Serializable
data class Scoreboard(
    val week: Int? = null,
    /** 1 = preseason, 2 = regular season, 3 = postseason */
    val seasonType: Int? = null,
    val year: Int? = null,
    val games: List<Game> = emptyList(),
)

/** Where the ball sits on a drawn field. `ball` and `firstDown` run 0..100 from the away goal line (left) to home (right). */
data class FieldPosition(val ball: Double, val firstDown: Double?, val attacksRight: Boolean)

private val fieldRegex = Regex("""&\s*(\d+|Goal)\s+at\s+(?:([A-Za-z]{2,4})\s+)?(\d+)""", RegexOption.IGNORE_CASE)

/** Parses "3rd & 4 at BUF 32" or "1st & Goal at KC 5" into a field position. null between plays. */
fun GameSituation.fieldPosition(away: Team, home: Team): FieldPosition? {
    val text = downDistanceText ?: return null
    val possession = possessionTeamId ?: return null
    val match = fieldRegex.find(text) ?: return null
    val yard = match.groupValues[3].toDoubleOrNull() ?: return null
    val attacksRight = possession == away.id
    val side = match.groups[2]?.value?.uppercase()
    val ball = when {
        side == null -> yard
        side == away.abbreviation.uppercase() -> yard
        side == home.abbreviation.uppercase() -> 100 - yard
        else -> return null
    }
    val toGoText = match.groupValues[1]
    val firstDown = if (toGoText.equals("goal", ignoreCase = true)) {
        if (attacksRight) 100.0 else 0.0
    } else {
        toGoText.toDoubleOrNull()?.let { toGo -> (if (attacksRight) ball + toGo else ball - toGo).coerceIn(0.0, 100.0) }
    }
    return FieldPosition(ball, firstDown, attacksRight)
}
