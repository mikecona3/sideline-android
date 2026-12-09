package com.michaelconaway.sideline.data

import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.GameState
import com.michaelconaway.sideline.data.model.PlayItem
import com.michaelconaway.sideline.data.model.Sport
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min

/** Orders game lists and remembers when games were seen finishing (so a game that just ended keeps refreshing). */
object GameOrdering {
    private const val GRACE_MILLIS = 30 * 60 * 1000L
    private val seenLive = ConcurrentHashMap<String, Long>()
    private val finishedAt = ConcurrentHashMap<String, Long>()

    fun observe(games: List<Game>) {
        val now = System.currentTimeMillis()
        for (game in games) {
            if (game.state == GameState.LIVE) seenLive.putIfAbsent(game.id, now)
            else if (game.state == GameState.POST && seenLive.containsKey(game.id)) finishedAt.putIfAbsent(game.id, now)
        }
    }

    private fun typicalLength(game: Game): Long = when (game.sport) {
        Sport.FOOTBALL -> (3.5 * 3600_000).toLong()
        else -> (2.75 * 3600_000).toLong()
    }

    /** True for a game that ended less than 30 minutes ago. */
    fun isInGrace(game: Game, now: Long = System.currentTimeMillis()): Boolean {
        if (game.state != GameState.POST) return false
        val end = finishedAt[game.id] ?: (game.dateMillis + typicalLength(game))
        return now - end < GRACE_MILLIS
    }

    /** Live games first, then upcoming, then finished; each group in start-time order. */
    fun sorted(games: List<Game>): List<Game> = games.sortedWith(
        compareBy<Game> {
            when (it.state) {
                GameState.LIVE -> 0
                GameState.PRE -> 1
                GameState.POST -> 2
            }
        }.thenBy { it.dateMillis },
    )

    /** Live now, kicking off within 15 minutes, or just finished: the list keeps refreshing on its own. */
    fun needsPolling(games: List<Game>, now: Long = System.currentTimeMillis()): Boolean = games.any {
        it.isLive || (it.state == GameState.PRE && it.dateMillis - now < 15 * 60_000) || isInGrace(it, now)
    }
}

/** How exciting a live game is right now, so the Games screen can bring the best one to the top. */
object Excitement {
    const val HOT_SCORE = 50.0

    private fun unit(game: Game) = when (game.sport) {
        Sport.FOOTBALL -> 8.0
        Sport.BASKETBALL -> 6.0
        Sport.HOCKEY -> 1.0
    }

    private fun closeness(game: Game): Double {
        val away = game.away.score?.toDoubleOrNull() ?: 0.0
        val home = game.home.score?.toDoubleOrNull() ?: 0.0
        return maxOf(0.0, 1 - abs(away - home) / (unit(game) * 2))
    }

    /** How far into the game it is (0..1), and whether it's in overtime. */
    fun lateness(game: Game): Pair<Double, Boolean> {
        val (periodRaw, clockRaw) = game.periodAndClock
        if (clockRaw == null) return 0.5 to false
        val period = periodRaw.uppercase()
        if (period.endsWith("OT")) return 1.0 to true
        val isHalves = game.home.team.college && game.sport == Sport.BASKETBALL
        val total = if (isHalves) 2.0 else if (game.sport == Sport.HOCKEY) 3.0 else 4.0
        val minutes = when (game.sport) {
            Sport.FOOTBALL -> 15.0
            Sport.BASKETBALL -> if (isHalves) 20.0 else 12.0
            Sport.HOCKEY -> 20.0
        }
        val number = mapOf("1ST" to 1.0, "2ND" to 2.0, "3RD" to 3.0, "4TH" to 4.0)[period] ?: return 0.5 to false
        val clock = clockRaw.split(":").mapNotNull { it.toDoubleOrNull() }
        val remaining = if (clock.size == 2) (clock[0] + clock[1] / 60) / minutes else 0.5
        return ((number - 1 + (1 - min(remaining, 1.0))) / total).coerceIn(0.0, 1.0) to false
    }

    fun baseScore(game: Game): Double {
        if (game.state != GameState.LIVE) return 0.0
        val (late, overtime) = lateness(game)
        var score = 40 * closeness(game) * (0.35 + 0.65 * late)
        if (overtime) score += 25
        if (game.situation?.isRedZone == true) score += 15
        return score
    }

    fun weight(game: Game): Double {
        val (late, overtime) = lateness(game)
        return (0.4 + 0.6 * closeness(game)) * (if (overtime) 1.0 else 0.5 + 0.5 * late)
    }

    fun scoreEvent(game: Game) = if (game.sport == Sport.BASKETBALL) 10.0 else 40.0

    /** What a turnover or other big play is worth. */
    fun bigPlayEvent(game: Game) = when (game.sport) {
        Sport.FOOTBALL -> 20.0
        Sport.HOCKEY -> 12.0
        Sport.BASKETBALL -> 6.0
    }

    private val bigPlayWords = listOf(
        "touchdown", "interception", "fumble", "turnover", "safety", "blocked", "power play goal", "shorthanded", "dunk", "buzzer",
    )

    /** Words in a play that make it a big moment. (Scores are counted from the scoreboard instead, scaled by how close it is.) */
    fun isBigPlay(play: PlayItem): Boolean {
        val text = "${play.typeText.orEmpty()} ${play.text}".lowercase()
        return bigPlayWords.any { it in text }
    }
}

/** The small icon tags on a live card that say why a game is worth a look. */
enum class ExcitementTag {
    /** A flame: the game is hot (close and late), or something big just happened (a turnover, a dunk, a swing in who's winning). */
    HOT,

    /** A clock: overtime. */
    OVERTIME,
}

/** The heat of every live game, kept across screens. Heat jumps on events and falls off over about a minute and a half. */
object LiveHeat {
    private data class Entry(val value: Double, val at: Long)

    private const val TAU_MILLIS = 90_000.0
    private const val CAP = 60.0
    private val heat = ConcurrentHashMap<String, Entry>()
    private val lastScores = ConcurrentHashMap<String, String>()
    private val lastRedZone = ConcurrentHashMap.newKeySet<String>()
    private val lastPlayId = ConcurrentHashMap<String, String>()
    private val lastSwing = ConcurrentHashMap<String, Double>()
    /** When a big play (a turnover, a dunk, a big swing in who's likely to win) last happened in each game. */
    private val lastBigPlay = ConcurrentHashMap<String, Long>()

    /** How long the flame stays on a card after a big play. */
    private const val BIG_PLAY_FLAME_MILLIS = 45_000L

    fun heat(gameId: String, now: Long = System.currentTimeMillis()): Double {
        val entry = heat[gameId] ?: return 0.0
        return entry.value * exp(-(now - entry.at) / TAU_MILLIS)
    }

    fun score(game: Game, now: Long = System.currentTimeMillis()) = Excitement.baseScore(game) + heat(game.id, now)

    fun isHot(game: Game) = game.isLive && score(game) >= Excitement.HOT_SCORE

    /** The tags a live card shows right now: the flame when the game is hot or a big play just happened, the clock in overtime. */
    fun tags(game: Game, now: Long = System.currentTimeMillis()): List<ExcitementTag> {
        if (!game.isLive) return emptyList()
        val bigPlay = lastBigPlay[game.id]?.let { now - it < BIG_PLAY_FLAME_MILLIS } == true
        return buildList {
            if (isHot(game) || bigPlay) add(ExcitementTag.HOT)
            if (Excitement.lateness(game).second) add(ExcitementTag.OVERTIME)
        }
    }

    /**
     * Call when a game's plays load (newest first): a new big play, or a big swing in the home team's win probability (0..1, oldest
     * first), heats it. The first look at a game doesn't count; only plays that arrive while it's being watched.
     */
    fun note(game: Game, plays: List<PlayItem>, homeWinProbability: List<Double>) {
        val id = game.id
        val newest = plays.firstOrNull()
        if (newest != null && lastPlayId[id] != newest.id) {
            val seenBefore = lastPlayId.put(id, newest.id) != null
            if (seenBefore && Excitement.isBigPlay(newest)) {
                lastBigPlay[id] = System.currentTimeMillis()
                raise(id, Excitement.bigPlayEvent(game) * Excitement.weight(game))
            }
        }
        if (homeWinProbability.size > 8) {
            // Who was likely to win a few plays ago against now, in percentage points.
            val swing = abs(homeWinProbability.last() - homeWinProbability[homeWinProbability.size - 7]) * 100
            val before = lastSwing.put(id, swing) ?: swing
            // Only a swing that has just grown counts, so the same swing isn't counted again on the next refresh.
            if (swing >= 15 && swing > before + 1) {
                lastBigPlay[id] = System.currentTimeMillis()
                raise(id, min(30.0, swing * 0.8) * Excitement.weight(game))
            }
        }
    }

    private fun raise(gameId: String, amount: Double) {
        val now = System.currentTimeMillis()
        heat[gameId] = Entry(min(heat(gameId, now) + amount, CAP), now)
    }

    /** A change in the score, or a team getting into the red zone, heats a game. */
    fun observe(games: List<Game>) {
        for (game in games.filter { it.isLive }) {
            val scores = "${game.away.score ?: "0"}-${game.home.score ?: "0"}"
            val before = lastScores.put(game.id, scores)
            if (before != null && before != scores) raise(game.id, Excitement.scoreEvent(game) * Excitement.weight(game))
            val inRedZone = game.situation?.isRedZone == true
            if (inRedZone && lastRedZone.add(game.id)) raise(game.id, 20 * Excitement.weight(game))
            if (!inRedZone) lastRedZone.remove(game.id)
        }
    }
}
