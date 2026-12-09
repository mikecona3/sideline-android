package com.michaelconaway.sideline.ui.teams

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.michaelconaway.sideline.AppContainer
import com.michaelconaway.sideline.data.model.Player
import com.michaelconaway.sideline.data.model.Sport
import com.michaelconaway.sideline.data.model.Team
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TeamPickerState(
    val sport: Sport,
    /** The sports whose NCAA teams are showing (football and basketball each remember their own choice). */
    val collegeSports: Set<Sport> = emptySet(),
    val loaded: Map<String, List<Team>> = emptyMap(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val search: String = "",
) {
    val college: Boolean get() = sport.hasCollege && sport in collegeSports
    val leagueKey: String get() = "${sport.key}-${if (college) "ncaa" else "pro"}"
    val teams: List<Team> get() = loaded[leagueKey].orEmpty()
    val filtered: List<Team>
        get() = if (search.isBlank()) teams else teams.filter {
            it.displayName.contains(search, true) || it.abbreviation.contains(search, true) ||
                it.locationName.contains(search, true) || it.mascotName.contains(search, true)
        }
}

/** The sheet opened by + on My Teams: every team of every league, to follow or unfollow. */
class TeamPickerViewModel(private val container: AppContainer, initialSport: Sport) : ViewModel() {
    private val _state = MutableStateFlow(TeamPickerState(sport = initialSport))
    val state: StateFlow<TeamPickerState> = _state.asStateFlow()

    init {
        loadIfNeeded()
    }

    fun selectSport(sport: Sport) {
        _state.update { it.copy(sport = sport) }
        loadIfNeeded()
    }

    fun setCollege(college: Boolean) {
        _state.update { s -> s.copy(collegeSports = if (college) s.collegeSports + s.sport else s.collegeSports - s.sport) }
        loadIfNeeded()
    }

    fun setSearch(text: String) = _state.update { it.copy(search = text) }

    fun retry() = loadIfNeeded(force = true)

    private fun loadIfNeeded(force: Boolean = false) {
        val s = _state.value
        if (!force && s.teams.isNotEmpty()) return
        val key = s.leagueKey
        _state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val teams = container.sports.client(s.sport, s.college).fetchTeams()
                _state.update { it.copy(loaded = it.loaded + (key to teams), isLoading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false, error = e.message ?: "Network error") }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer, sport: Sport): ViewModelProvider.Factory = viewModelFactory {
            initializer { TeamPickerViewModel(container = container, initialSport = sport) }
        }
    }
}

data class RosterState(val players: List<Player> = emptyList(), val isLoading: Boolean = false, val error: String? = null, val search: String = "")

class RosterViewModel(private val container: AppContainer, private val team: Team) : ViewModel() {
    private val _state = MutableStateFlow(RosterState())
    val state: StateFlow<RosterState> = _state.asStateFlow()

    init {
        load()
    }

    fun setSearch(text: String) = _state.update { it.copy(search = text) }

    fun load() {
        _state.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            try {
                val players = container.sports.client(team).fetchRoster(team.id)
                _state.update { it.copy(players = players, isLoading = false, error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false, error = e.message ?: "Network error") }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer, team: Team): ViewModelProvider.Factory = viewModelFactory {
            initializer { RosterViewModel(container = container, team = team) }
        }
    }
}
