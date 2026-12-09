package com.michaelconaway.sideline.data

import com.michaelconaway.sideline.data.model.Sport
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Warms the disk cache for the sports that aren't showing, a moment after launch, so switching to one opens instantly from
 * saved games (then refreshes) instead of waiting on the network. A handful of small requests (about 10–60 KB each).
 */
class Prefetcher(
    private val sports: SportsRepository,
    private val cache: ScoreboardCache,
    private val scope: CoroutineScope,
) {
    private var job: Job? = null

    /** Warms every pro league except [showing]. Runs once per launch, after the screen showing has had its turn. */
    fun warmOthers(showing: Sport) {
        if (job != null) return
        job = scope.launch {
            delay(2.seconds)
            for (sport in Sport.entries) {
                if (sport != showing) launch { warm(sport) }
            }
        }
    }

    private suspend fun warm(sport: Sport) {
        try {
            val client = sports.client(sport)
            if (sport.schedulesByDay) {
                val today = LeagueDay.today()
                scope.launch {
                    runCatching { cache.writeGameDays(sport, false, client.fetchGameDays()) }
                }
                cache.write(cache.key(sport, false, null, null, LeagueDay.dayKey(today)), client.fetchScoreboard(today))
            } else {
                cache.write(cache.key(sport, false, null, null), client.fetchScoreboard(week = null, seasonType = null))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Best effort: the screen loads it normally when it's opened.
        }
    }
}
