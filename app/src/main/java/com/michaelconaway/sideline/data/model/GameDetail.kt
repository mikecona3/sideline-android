package com.michaelconaway.sideline.data.model

import kotlin.math.abs
import kotlin.math.roundToInt

/** Everything shown on a game page, built from ESPN's `summary` endpoint. */
data class GameDetail(
    /** Fresh score/status from the summary header. */
    val game: Game?,
    val scoringPlays: List<PlayItem>,
    /** Most recent drive first. */
    val drives: List<DriveItem>,
    val teamStats: List<TeamStatLine>,
    val boxScore: List<TeamBox>,
    val extras: GameExtras = GameExtras(),
) {
    /** Every play, newest first (falls back to the scoring summary). */
    val newestFirstPlays: List<PlayItem>
        get() {
            val fromDrives = drives.flatMap { it.plays.reversed() }
            return fromDrives.ifEmpty { scoringPlays.reversed() }
        }
}

data class GameExtras(
    val quarterScores: QuarterScores? = null,
    val leaders: List<TeamLeaders> = emptyList(),
    /** Home team's win probability (0..1) after each play, oldest first. */
    val winProbabilityPoints: List<WinProbPoint> = emptyList(),
    val standings: StandingsTable? = null,
) {
    val winProbability: List<Double> get() = winProbabilityPoints.map { it.home }
    val isEmpty: Boolean get() = quarterScores == null && leaders.isEmpty() && winProbability.isEmpty() && standings == null
}

data class WinProbPoint(val playId: String?, val home: Double)

/** A play that swung the game. */
data class Moment(
    val playId: String,
    val pointIndex: Int,
    /** Signed: positive helped the home team. */
    val swing: Double,
    val teamAbbreviation: String,
    val teamColorHex: String,
    val isLeadChange: Boolean,
) {
    /** "+23% KC", or "Lead KC" when the favorite changed without a big jump. */
    val label: String
        get() = if (isLeadChange && abs(swing) < MomentDetector.BIG_SWING) "Lead $teamAbbreviation"
        else "+${(abs(swing) * 100).roundToInt()}% $teamAbbreviation"
}

data class QuarterScores(val labels: List<String>, val away: List<String>, val home: List<String>)

data class TeamLeaders(val id: String, val teamAbbreviation: String, val categories: List<LeaderLine>)

data class LeaderLine(val id: String, val title: String, val playerName: String, val position: String?, val value: String)

data class StandingsTable(val title: String, val rows: List<StandingRow>)

data class StandingRow(val id: String, val team: String, val record: String, val pointsFor: String, val pointsAgainst: String)

data class PlayItem(
    val id: String,
    val text: String,
    /** "Field Goal Good", "Pass Reception" */
    val typeText: String?,
    val period: Int?,
    val clock: String?,
    val awayScore: Int?,
    val homeScore: Int?,
    val isScoring: Boolean,
    val teamAbbreviation: String?,
    val teamColorHex: String?,
    val x: Double? = null,
    val y: Double? = null,
    val isShot: Boolean = false,
    val pointsAttempted: Int? = null,
    /** College basketball has two halves (so period 3 is overtime). */
    val isHalves: Boolean = false,
) {
    val periodText: String
        get() {
            val p = period ?: return ""
            if (isHalves) return when (p) {
                1 -> "1st"
                2 -> "2nd"
                3 -> "OT"
                else -> "${p - 2}OT"
            }
            return when (p) {
                1 -> "1st"
                2 -> "2nd"
                3 -> "3rd"
                4 -> "4th"
                5 -> "OT"
                else -> "${p - 4}OT"
            }
        }
}

data class DriveItem(
    val id: String,
    val teamAbbreviation: String?,
    val teamColorHex: String?,
    /** "Touchdown", "Punt" */
    val result: String?,
    /** "8 plays, 75 yards, 4:12" */
    val summary: String?,
    val plays: List<PlayItem>,
    val isCurrent: Boolean,
)

data class TeamStatLine(val id: String, val label: String, val away: String, val home: String)

data class TeamBox(val id: String, val teamAbbreviation: String, val categories: List<BoxCategory>)

data class BoxCategory(
    val id: String,
    val title: String,
    val labels: List<String>,
    val rows: List<BoxRow>,
    val totals: List<String> = emptyList(),
)

data class BoxRow(val id: String, val name: String, val stats: List<String>)

/** Finds the plays that swung a game: the home team's win probability jumped, or the favorite changed late. */
object MomentDetector {
    const val BIG_SWING = 0.10
    private const val LEAD_CHANGE_SWING = 0.05
    private const val MAX_MOMENTS = 8

    fun moments(points: List<WinProbPoint>, plays: List<PlayItem>, game: Game): List<Moment> {
        if (points.size < 2) return emptyList()
        val playsById = HashMap<String, PlayItem>()
        plays.forEach { playsById.putIfAbsent(it.id, it) }
        val lateFrom = if (game.sport == Sport.BASKETBALL && game.home.team.college) 2 else 3
        val found = mutableListOf<Moment>()
        for (index in 1 until points.size) {
            val swing = points[index].home - points[index - 1].home
            val playId = points[index].playId ?: continue
            val play = playsById[playId] ?: continue
            val isLate = (play.period ?: 0) >= lateFrom
            val flipped = (points[index].home >= 0.5) != (points[index - 1].home >= 0.5)
            val isLeadChange = isLate && flipped && abs(swing) >= LEAD_CHANGE_SWING
            if (abs(swing) < BIG_SWING && !isLeadChange) continue
            val helped = if (swing > 0) game.home.team else game.away.team
            found += Moment(playId, index, swing, helped.abbreviation, helped.colorHex, isLeadChange)
        }
        return found.sortedByDescending { abs(it.swing) }.take(MAX_MOMENTS).sortedBy { it.pointIndex }
    }
}
