package com.michaelconaway.sideline.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.michaelconaway.sideline.data.model.Sport
import com.michaelconaway.sideline.data.model.Team
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

val Context.sidelineDataStore: DataStore<Preferences> by preferencesDataStore(name = "sideline")

/**
 * How a touchdown (or goal) is celebrated, always in the scoring team's colours. Every team gets fireworks; "my team" uses the
 * style picked in Settings, which starts as fireworks too.
 */
enum class CelebrationStyle {
    FIREWORKS, CONFETTI, SHOCKWAVE, SPOTLIGHT,
}

data class AppSettings(
    /** Haptics on big plays and a heartbeat in the red zone. */
    val stadiumMode: Boolean = true,
    /** A voice that reads new plays out loud while you're on a live game. */
    val announcer: Boolean = false,
    /** The most exciting live game moves to the top of the Games list. */
    val movesExcitingGamesUp: Boolean = true,
    val celebrationStyle: CelebrationStyle = CelebrationStyle.FIREWORKS,
)

/** Fan-experience switches, saved on the device. */
class SettingsRepository(private val store: DataStore<Preferences>, private val scope: CoroutineScope) {
    private object Keys {
        val stadiumMode = booleanPreferencesKey("settings.stadiumMode")
        val announcer = booleanPreferencesKey("settings.announcer")
        val movesUp = booleanPreferencesKey("settings.movesExcitingGamesUp")
        val celebration = stringPreferencesKey("settings.celebrationStyle")
        val lastSport = stringPreferencesKey("lastSelectedSport")
    }

    val settings: StateFlow<AppSettings> = store.data.map { p ->
        AppSettings(
            stadiumMode = p[Keys.stadiumMode] ?: true,
            announcer = p[Keys.announcer] ?: false,
            movesExcitingGamesUp = p[Keys.movesUp] ?: true,
            celebrationStyle = p[Keys.celebration]?.let { runCatching { CelebrationStyle.valueOf(it) }.getOrNull() } ?: CelebrationStyle.FIREWORKS,
        )
    }.stateIn(scope, SharingStarted.Eagerly, AppSettings())

    /** The sport the app reopens on. null until DataStore has been read. */
    val lastSport: StateFlow<Sport?> = store.data.map { Sport.fromKey(it[Keys.lastSport]) ?: Sport.FOOTBALL }
        .stateIn(scope, SharingStarted.Eagerly, null)

    fun setStadiumMode(on: Boolean) = edit { it[Keys.stadiumMode] = on }
    fun setAnnouncer(on: Boolean) = edit { it[Keys.announcer] = on }
    fun setMovesExcitingGamesUp(on: Boolean) = edit { it[Keys.movesUp] = on }
    fun setCelebrationStyle(style: CelebrationStyle) = edit { it[Keys.celebration] = style.name }
    fun setLastSport(sport: Sport) = edit { it[Keys.lastSport] = sport.key }

    private fun edit(block: (MutablePreferences) -> Unit) {
        scope.launch { store.edit { block(it) } }
    }
}

data class WatchlistState(val teams: List<Team> = emptyList(), val chosenPrimary: Team? = null) {
    fun contains(team: Team) = teams.any { it.isSameTeam(team) }

    /** The team the app takes its colors from: the one picked, if still followed, otherwise the first followed. */
    val primaryTeam: Team?
        get() = chosenPrimary?.let { chosen -> teams.firstOrNull { it.isSameTeam(chosen) } } ?: teams.firstOrNull()

    fun isPrimary(team: Team) = primaryTeam?.isSameTeam(team) == true
}

/** "My Teams": the teams you follow, saved on-device. */
class WatchlistRepository(private val store: DataStore<Preferences>, private val scope: CoroutineScope) {
    private val json = Json { ignoreUnknownKeys = true }
    private val teamsKey = stringPreferencesKey("watchlist.teams.v2")
    private val primaryKey = stringPreferencesKey("watchlist.primary.v1")

    val state: StateFlow<WatchlistState> = store.data.map { p ->
        WatchlistState(
            teams = p[teamsKey]?.let { runCatching { json.decodeFromString<List<Team>>(it) }.getOrNull() } ?: emptyList(),
            chosenPrimary = p[primaryKey]?.let { runCatching { json.decodeFromString<Team>(it) }.getOrNull() },
        )
    }.stateIn(scope, SharingStarted.Eagerly, WatchlistState())

    fun toggle(team: Team) = update { list -> if (list.any { it.isSameTeam(team) }) list.filterNot { it.isSameTeam(team) } else list + team }

    fun remove(team: Team) = update { list -> list.filterNot { it.isSameTeam(team) } }

    fun setPrimary(team: Team) {
        scope.launch { store.edit { it[primaryKey] = json.encodeToString(team) } }
    }

    private fun update(change: (List<Team>) -> List<Team>) {
        scope.launch {
            store.edit { p ->
                val current = p[teamsKey]?.let { runCatching { json.decodeFromString<List<Team>>(it) }.getOrNull() } ?: emptyList()
                p[teamsKey] = json.encodeToString(change(current))
            }
        }
    }

}
