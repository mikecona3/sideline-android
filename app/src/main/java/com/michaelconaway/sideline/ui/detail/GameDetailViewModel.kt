package com.michaelconaway.sideline.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.michaelconaway.sideline.AppContainer
import com.michaelconaway.sideline.data.LiveHeat
import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.GameDetail
import com.michaelconaway.sideline.data.model.GameState
import com.michaelconaway.sideline.data.model.InjurySeverity
import com.michaelconaway.sideline.data.model.Moment
import com.michaelconaway.sideline.data.model.MomentDetector
import com.michaelconaway.sideline.data.model.Player
import com.michaelconaway.sideline.data.model.Sport
import com.michaelconaway.sideline.data.model.Team
import com.michaelconaway.sideline.data.prefs.CelebrationStyle
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class DetailTab { TIMELINE, LINEUPS, STATS, BOX }

data class GameDetailUiState(
    /** The freshest copy of the game (the summary header once loaded, the list's copy until then). */
    val game: Game,
    val detail: GameDetail? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val tab: DetailTab,
    val momentsOnly: Boolean = false,
    val boxTeamId: String? = null,
    val leadersTeamId: String? = null,
    /** Injury report per team id; null until the Lineups tab first loads it. */
    val injuries: Map<String, List<Player>>? = null,
) {
    val moments: List<Moment>
        get() = detail?.let { MomentDetector.moments(it.extras.winProbabilityPoints, it.newestFirstPlays, game) } ?: emptyList()
}

/** Things the screen plays once: haptics and a celebration. (Plays read out loud go through [AppContainer.readAloud].) */
sealed interface DetailEffect {
    data object TouchdownHaptic : DetailEffect
    data object TurnoverHaptic : DetailEffect
    data object RedZoneHaptic : DetailEffect
    data class Celebrate(val team: Team?, val style: CelebrationStyle) : DetailEffect
}

class GameDetailViewModel(private val container: AppContainer, initialGame: Game) : ViewModel() {
    private val client = container.sports.client(initialGame)

    private val _state = MutableStateFlow(
        GameDetailUiState(game = initialGame, tab = if (initialGame.state == GameState.PRE) DetailTab.LINEUPS else DetailTab.TIMELINE),
    )
    val state: StateFlow<GameDetailUiState> = _state.asStateFlow()

    private val _effects = Channel<DetailEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    private var pollJob: Job? = null
    private var seenScoringIds: Set<String>? = null
    private var lastPlayId: String? = null
    private var wasRedZone = initialGame.situation?.isRedZone == true

    init {
        viewModelScope.launch { load() }
        if (_state.value.tab == DetailTab.LINEUPS) loadInjuries()
    }

    fun refresh() {
        viewModelScope.launch { load() }
    }

    /** Starts the 5-second refresh while the game is live or kicks off within 15 minutes. */
    fun startPolling() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (isActive) {
                delay(5.seconds)
                val g = _state.value.game
                val startsSoon = g.state == GameState.PRE && g.dateMillis - System.currentTimeMillis() < 15 * 60_000
                if (g.isLive || startsSoon) load()
            }
        }
    }

    fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    fun selectTab(tab: DetailTab) {
        _state.update { it.copy(tab = tab) }
        if (tab == DetailTab.LINEUPS && _state.value.injuries == null) loadInjuries()
    }

    fun setMomentsOnly(on: Boolean) = _state.update { it.copy(momentsOnly = on) }
    fun selectBoxTeam(id: String) = _state.update { it.copy(boxTeamId = id) }
    fun selectLeadersTeam(id: String) = _state.update { it.copy(leadersTeamId = id) }

    private suspend fun load() {
        _state.update { it.copy(isLoading = true) }
        try {
            val detail = client.fetchGameDetail(_state.value.game.id)
            _state.update { s ->
                s.copy(detail = detail, game = detail.game ?: s.game, isLoading = false, error = null)
            }
            LiveHeat.note(_state.value.game, detail.newestFirstPlays, detail.extras.winProbability)
            reactToNewPlays(detail)
        } catch (e: CancellationException) {
            _state.update { it.copy(isLoading = false) }
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(isLoading = false, error = if (it.detail == null) e.message ?: "Network error" else null) }
        }
    }

    private fun loadInjuries() {
        viewModelScope.launch {
            val game = _state.value.game
            try {
                // Both rosters at once.
                val report = coroutineScope {
                    listOf(game.away.team, game.home.team).map { team ->
                        async { team.id to client.fetchRoster(team.id).filter { InjurySeverity.of(it.injuryStatus) != InjurySeverity.NONE } }
                    }.awaitAll().toMap()
                }
                _state.update { it.copy(injuries = report) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Leave injuries null so the next visit to the tab retries.
            }
        }
    }

    /**
     * Haptics, the voice and fireworks for plays that just came in. The first load only records what's on the board, so
     * opening a game mid-way doesn't buzz or talk about old plays.
     */
    private fun reactToNewPlays(detail: GameDetail) {
        val game = _state.value.game
        val settings = container.settings.settings.value
        val watchlist = container.watchlist.state.value

        // Red zone heartbeat
        val redZone = game.situation?.isRedZone == true
        if (redZone && !wasRedZone && game.isLive && settings.stadiumMode) _effects.trySend(DetailEffect.RedZoneHaptic)
        wasRedZone = redZone

        // Newest play: haptics and Read Aloud
        val latest = detail.newestFirstPlays.firstOrNull()
        val previous = lastPlayId
        lastPlayId = latest?.id
        if (latest != null && previous != null && previous != latest.id && game.isLive) {
            if (settings.stadiumMode) {
                val type = (latest.typeText ?: "").lowercase()
                when {
                    "touchdown" in type -> _effects.trySend(DetailEffect.TouchdownHaptic)
                    "sack" in type || "interception" in type || "fumble" in type -> _effects.trySend(DetailEffect.TurnoverHaptic)
                }
            }
            // Read out loud if this game was picked with its Read Aloud button (and Listen to the Game is on).
            container.readAloud.announce(game, latest)
        }

        // Touchdowns (football) or goals (hockey) set off a celebration. With a followed team playing, only its scores count.
        val ids = detail.scoringPlays.map { it.id }.toSet()
        val seen = seenScoringIds
        seenScoringIds = ids
        if (seen == null || !game.isLive || game.sport == Sport.BASKETBALL) return
        val favorites = listOf(game.away.team, game.home.team).filter { watchlist.contains(it) }.map { it.abbreviation }
        val isHockey = game.sport == Sport.HOCKEY
        val newScore = detail.scoringPlays.lastOrNull { play ->
            if (play.id in seen) return@lastOrNull false
            if (!isHockey && !(play.typeText ?: "").contains("touchdown", ignoreCase = true)) return@lastOrNull false
            favorites.isEmpty() || play.teamAbbreviation in favorites
        } ?: return
        val team = listOf(game.away.team, game.home.team).firstOrNull { it.abbreviation == newScore.teamAbbreviation }
        // Fireworks in the scoring team's colours for everyone. Only "my team" uses the style picked in Settings (which is
        // fireworks too until it's changed).
        val style = if (team != null && watchlist.isPrimary(team)) settings.celebrationStyle else CelebrationStyle.FIREWORKS
        _effects.trySend(DetailEffect.Celebrate(team, style))
    }

    companion object {
        fun factory(container: AppContainer, game: Game): ViewModelProvider.Factory = viewModelFactory {
            initializer { GameDetailViewModel(container = container, initialGame = game) }
        }
    }
}
