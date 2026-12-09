package com.michaelconaway.sideline.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.michaelconaway.sideline.AppContainer
import com.michaelconaway.sideline.data.model.League
import com.michaelconaway.sideline.data.model.Sport
import com.michaelconaway.sideline.data.model.Team
import com.michaelconaway.sideline.data.prefs.AppSettings
import com.michaelconaway.sideline.data.prefs.CelebrationStyle
import com.michaelconaway.sideline.data.prefs.WatchlistState
import com.michaelconaway.sideline.ui.effects.CommentaryMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

enum class AppTab { GAMES, MY_TEAMS }

data class ShellState(
    /** null until the last-used sport has been read from disk (the splash stays up until then). */
    val sport: Sport? = null,
    val tab: AppTab = AppTab.GAMES,
    /** The pro / college choice for football and basketball. */
    val leagues: Map<Sport, League> = emptyMap(),
) {
    fun league(sport: Sport): League = leagues[sport] ?: League.PRO
}

/** The app shell: which sport and tab are showing, plus the settings and followed teams every screen reads. */
class MainViewModel(private val container: AppContainer) : ViewModel() {
    private val tab = MutableStateFlow(AppTab.GAMES)
    private val leagues = MutableStateFlow<Map<Sport, League>>(emptyMap())
    private val chosenSport = MutableStateFlow<Sport?>(null)

    val shell: StateFlow<ShellState> = combine(container.settings.lastSport, chosenSport, tab, leagues) { saved, chosen, t, l ->
        ShellState(sport = chosen ?: saved, tab = t, leagues = l)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ShellState())

    val settings: StateFlow<AppSettings> = container.settings.settings
    val watchlist: StateFlow<WatchlistState> = container.watchlist.state

    /** Where the announcer's words come from (Gemini Nano, downloading, or the play text), shown under the switch in Settings. */
    val commentaryMode: StateFlow<CommentaryMode> = container.commentator.mode

    init {
        // Once the sport showing is known, warm the other sports in the background so switching to them is instant.
        viewModelScope.launch {
            container.prefetcher.warmOthers(shell.filter { it.sport != null }.first().sport!!)
        }
        // Gemini Nano is only checked (and downloaded, if the phone supports it) once Listen to the Game is turned on.
        viewModelScope.launch {
            settings.collect { if (it.announcer) container.commentator.prepare() }
        }
    }

    private val _showSettings = MutableStateFlow(false)
    val showSettings: StateFlow<Boolean> = _showSettings.asStateFlow()
    private val _showTeamPicker = MutableStateFlow(false)
    val showTeamPicker: StateFlow<Boolean> = _showTeamPicker.asStateFlow()

    /** Tapping a sport (even the one already picked) while My Teams is showing goes back to Games, in that sport. */
    fun selectSport(sport: Sport) {
        chosenSport.value = sport
        container.settings.setLastSport(sport)
        tab.value = AppTab.GAMES
    }

    /** The star: opens My Teams, or goes back to Games. */
    fun toggleMyTeams() = tab.update { if (it == AppTab.MY_TEAMS) AppTab.GAMES else AppTab.MY_TEAMS }

    fun selectLeague(sport: Sport, league: League) = leagues.update { it + (sport to league) }

    fun setShowSettings(show: Boolean) { _showSettings.value = show }
    fun setShowTeamPicker(show: Boolean) { _showTeamPicker.value = show }

    // Followed teams
    fun toggleFollow(team: Team) = container.watchlist.toggle(team)
    fun unfollow(team: Team) = container.watchlist.remove(team)
    fun makePrimary(team: Team) = container.watchlist.setPrimary(team)

    // Settings
    fun setStadiumMode(on: Boolean) = container.settings.setStadiumMode(on)
    fun setAnnouncer(on: Boolean) {
        container.settings.setAnnouncer(on)
        // The master switch: turning it off silences whatever is being read (the picked games stay picked for next time).
        if (!on) container.readAloud.stopSpeaking()
    }
    fun setMovesExcitingGamesUp(on: Boolean) = container.settings.setMovesExcitingGamesUp(on)
    fun setCelebrationStyle(style: CelebrationStyle) = container.settings.setCelebrationStyle(style)

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { MainViewModel(container = container) }
        }
    }
}
