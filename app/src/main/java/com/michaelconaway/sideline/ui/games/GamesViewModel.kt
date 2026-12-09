package com.michaelconaway.sideline.ui.games

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.michaelconaway.sideline.AppContainer
import com.michaelconaway.sideline.data.GameOrdering
import com.michaelconaway.sideline.data.LeagueDay
import com.michaelconaway.sideline.data.LiveHeat
import com.michaelconaway.sideline.data.model.PlayItem
import com.michaelconaway.sideline.data.model.Scoreboard
import com.michaelconaway.sideline.data.model.Sport
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** One page of the pager: a week's or a day's games, or why there aren't any. */
data class PageState(val board: Scoreboard? = null, val isLoading: Boolean = false, val error: String? = null)

/** One slot on the week / day scroller. */
data class PeriodItem(val slot: Int, val number: Int, val caption: String?, val isCurrent: Boolean)

data class GamesUiState(
    /** False until the schedule is known (the current week, or the days with games). */
    val isReady: Boolean = false,
    val bootstrapError: String? = null,
    val byDay: Boolean = false,
    /** 1-based slots. */
    val items: List<PeriodItem> = emptyList(),
    val selectedSlot: Int = 1,
    val currentSlot: Int? = null,
    /** 1 = preseason, 2 = regular season, 3 = playoffs (football). */
    val seasonType: Int = 2,
    /** Days on the bar (day-by-day sports), index = slot - 1. */
    val days: List<LocalDate> = emptyList(),
)

/**
 * The Games screen for one sport and league. Football pages through weeks; basketball and hockey through days (only the
 * days with games). Each page shows its saved copy first, then fresh games, and the page showing refreshes every 5 seconds
 * while a game is live, about to start, or just finished.
 *
 * Load order is tuned for speed: the schedule opens from disk when it can, today's games are requested alongside the season
 * calendar (not after it), and the page showing loads before its neighbours.
 */
class GamesViewModel(
    private val container: AppContainer,
    val sport: Sport,
    val college: Boolean,
) : ViewModel() {
    private val client = container.sports.client(sport, college)
    private val cache = container.scoreboardCache

    private val _state = MutableStateFlow(GamesUiState(byDay = sport.schedulesByDay))
    val state: StateFlow<GamesUiState> = _state.asStateFlow()

    /** Pages by their cache key (a week, or a date), so they stay right when the list of days is refreshed. */
    private val pages = HashMap<String, MutableStateFlow<PageState>>()
    private var pollJob: Job? = null

    /** Completes once the page showing has fresh games (or failed), so the neighbouring pages wait their turn. */
    private val currentPageReady = CompletableDeferred<Unit>()

    /** Recent plays (newest first) for each live game on the page showing, for the live cards. */
    private val _livePlays = MutableStateFlow<Map<String, List<PlayItem>>>(emptyMap())
    val livePlays: StateFlow<Map<String, List<PlayItem>>> = _livePlays.asStateFlow()

    init {
        bootstrap()
    }

    fun bootstrap() {
        _state.update { it.copy(bootstrapError = null) }
        viewModelScope.launch {
            try {
                if (sport.schedulesByDay) bootstrapDays() else bootstrapWeeks()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                currentPageReady.complete(Unit)
                if (!_state.value.isReady) _state.update { it.copy(bootstrapError = e.message ?: "Network error") }
            }
        }
    }

    // region Weeks (football)

    private suspend fun bootstrapWeeks() {
        val currentKey = cache.key(sport, college, null, null)
        cache.read(currentKey)?.let { adoptWeeks(it, fresh = false) }
        val board = client.fetchScoreboard(week = null, seasonType = null)
        cache.write(currentKey, board)
        adoptWeeks(board, fresh = true)
    }

    private fun adoptWeeks(board: Scoreboard, fresh: Boolean) {
        val seasonType = if (college) 2 else board.seasonType ?: 2
        val count = when {
            college -> 15
            seasonType == 1 -> 4
            seasonType == 3 -> 5
            else -> 18
        }
        val current = (board.week ?: 1).coerceIn(1, count)
        val wasReady = _state.value.isReady
        _state.update { s ->
            s.copy(
                isReady = true,
                seasonType = seasonType,
                currentSlot = current,
                selectedSlot = if (wasReady) s.selectedSlot.coerceIn(1, count) else current,
                items = (1..count).map { PeriodItem(it, it, null, it == current) },
            )
        }
        // The current week's page shows this board right away: the saved one first, then the fresh one replaces it.
        val page = pageFlow(cache.key(sport, college, current, seasonType))
        if (fresh || page.value.board == null) page.update { it.copy(board = board) }
        if (fresh) {
            GameOrdering.observe(board.games)
            LiveHeat.observe(board.games)
            currentPageReady.complete(Unit)
            fillMissingLivePlays(current, board)
        }
    }

    // endregion

    // region Days (basketball, hockey)

    private suspend fun bootstrapDays() = coroutineScope {
        val today = LeagueDay.today()
        // Ask for today's games now, alongside the calendar. The client shares this request with the page when it asks a moment
        // later, so the games arrive in one round trip instead of two.
        launch { runCatching { client.fetchScoreboard(today) } }

        // Open straight away from the calendar saved last time, then refresh it.
        val saved = cache.readGameDays(sport, college)
        if (saved != null) adoptDays(saved)
        val fresh = runCatching { client.fetchGameDays() }.getOrDefault(emptySet())
        if (fresh.isNotEmpty()) {
            cache.writeGameDays(sport, college, fresh)
            if (fresh != saved) adoptDays(fresh)
        } else if (saved == null) {
            adoptDays(emptySet()) // Unknown calendar: show every day around today.
        }
    }

    /** Builds the day bar: the two weeks either side of today, only the days with games. Keeps the picked day if it's still there. */
    private fun adoptDays(gameDays: Set<String>) {
        val today = LeagueDay.today()
        val window = (-14L..14L).map { today.plusDays(it) }
        val withGames = if (gameDays.isEmpty()) window
        else window.filter { day -> LeagueDay.easternKeys(day).any { it in gameDays } }.ifEmpty { window }
        val todaySlot = (withGames.indexOfFirst { !it.isBefore(today) }.takeIf { it >= 0 } ?: withGames.lastIndex) + 1
        _state.update { s ->
            val pickedDay = if (s.isReady) s.days.getOrNull(s.selectedSlot - 1) else null
            val keptSlot = pickedDay?.let { withGames.indexOf(it) }?.takeIf { it >= 0 }?.plus(1)
            s.copy(
                isReady = true,
                days = withGames,
                currentSlot = todaySlot,
                selectedSlot = keptSlot ?: todaySlot,
                items = withGames.mapIndexed { i, d ->
                    PeriodItem(i + 1, d.dayOfMonth, d.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()).uppercase(), i + 1 == todaySlot)
                },
            )
        }
    }

    // endregion

    // region Pages

    fun page(slot: Int): StateFlow<PageState> = pageFlow(cacheKey(slot))

    private fun pageFlow(key: String) = pages.getOrPut(key) { MutableStateFlow(PageState()) }

    private fun cacheKey(slot: Int, s: GamesUiState = _state.value): String =
        if (s.byDay) cache.key(sport, college, null, null, s.days.getOrNull(slot - 1)?.let(LeagueDay::dayKey) ?: "none")
        else cache.key(sport, college, slot, s.seasonType)

    /** Called when a page appears: shows its saved copy, then loads it (neighbours wait for the page showing first). */
    fun ensureLoaded(slot: Int) {
        val key = cacheKey(slot)
        val flow = pageFlow(key)
        if (flow.value.board != null || flow.value.isLoading) return
        flow.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            cache.read(key)?.let { saved -> if (flow.value.board == null) flow.update { it.copy(board = saved) } }
            if (slot != _state.value.selectedSlot) withTimeoutOrNull(2.seconds) { currentPageReady.await() }
            load(slot)
        }
    }

    fun refresh(slot: Int) {
        viewModelScope.launch { load(slot) }
    }

    private suspend fun load(slot: Int) {
        val s = _state.value
        if (!s.isReady) return
        // Captured now, so a calendar refresh mid-load can't file these games under another day.
        val key = cacheKey(slot, s)
        val day = s.days.getOrNull(slot - 1)
        val flow = pageFlow(key)
        flow.update { it.copy(isLoading = true) }
        try {
            val board = if (s.byDay && day != null) client.fetchScoreboard(day) else client.fetchScoreboard(slot, s.seasonType)
            // On screen first; saving the copy for next launch happens in the background.
            flow.update { PageState(board = board) }
            GameOrdering.observe(board.games)
            LiveHeat.observe(board.games)
            viewModelScope.launch { cache.write(key, board) }
            if (slot == s.currentSlot) fillMissingLivePlays(slot, board)
        } catch (e: CancellationException) {
            flow.update { it.copy(isLoading = false) }
            throw e
        } catch (e: Exception) {
            flow.update { it.copy(isLoading = false, error = e.message ?: "Network error") }
        } finally {
            if (slot == s.selectedSlot) currentPageReady.complete(Unit)
        }
    }

    // endregion

    // region Selection & polling

    fun select(slot: Int) {
        val count = _state.value.items.size
        if (count == 0) return
        _state.update { it.copy(selectedSlot = slot.coerceIn(1, count)) }
    }

    fun goToCurrent() {
        _state.value.currentSlot?.let(::select)
    }

    /** Starts the 5-second refresh for the page showing (call while the Games screen is on screen). */
    fun startPolling() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (isActive) {
                val slot = _state.value.selectedSlot
                val games = pageFlow(cacheKey(slot)).value.board?.games.orEmpty()
                if (_state.value.isReady && GameOrdering.needsPolling(games)) {
                    load(slot)
                    refreshLivePlays(slot)
                }
                delay(5.seconds)
            }
        }
    }

    fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    /** Live cards show their plays as soon as the games arrive, instead of waiting for the next 5-second refresh. */
    private fun fillMissingLivePlays(slot: Int, board: Scoreboard) {
        if (board.games.any { it.isLive && it.id !in _livePlays.value }) viewModelScope.launch { refreshLivePlays(slot) }
    }

    /** The latest plays for every live game on the page, fetched in parallel. */
    private suspend fun refreshLivePlays(slot: Int) {
        if (slot != _state.value.currentSlot) return
        val live = pageFlow(cacheKey(slot)).value.board?.games.orEmpty().filter { it.isLive }
        if (live.isEmpty()) {
            _livePlays.value = emptyMap()
            return
        }
        val previous = _livePlays.value
        val updated = coroutineScope {
            live.map { game ->
                async {
                    val detail = runCatching { container.sports.client(game).fetchGameDetail(game.id) }.getOrNull()
                    // Big plays and swings in who's likely to win heat the game up (flame tag, and it moves up the cards).
                    detail?.let { LiveHeat.note(game, it.newestFirstPlays, it.extras.winProbability) }
                    game.id to (detail?.newestFirstPlays?.take(40) ?: previous[game.id].orEmpty())
                }
            }.awaitAll()
        }
        _livePlays.value = updated.toMap()
    }

    // endregion

    companion object {
        fun factory(container: AppContainer, sport: Sport, college: Boolean): ViewModelProvider.Factory = viewModelFactory {
            initializer { GamesViewModel(container = container, sport = sport, college = college) }
        }
    }
}
