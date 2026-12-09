package com.michaelconaway.sideline.ui.effects

import android.content.Context
import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.PlayItem
import com.michaelconaway.sideline.data.prefs.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The games whose plays are read out loud, picked with the round Read Aloud button on a live game (its card in the list and its
 * game page), like ReadAloudSelection on iOS. "Listen to the Game" in Settings is the master switch: nothing is read unless it's
 * on. The picks last while the app is running (not saved).
 *
 * One voice for the whole app, so a game keeps being read as you move between its card and its page, and a play seen by both
 * is only read once.
 */
class ReadAloud(
    context: Context,
    private val settings: SettingsRepository,
    private val commentator: PlayCommentator,
    private val scope: CoroutineScope,
) {
    private val announcer by lazy { Announcer(context) }

    private val _selected = MutableStateFlow<Set<String>>(emptySet())
    val selected: StateFlow<Set<String>> = _selected.asStateFlow()

    /** Plays already read ("game/play"), newest last, so the card and the page don't both read the same play. */
    private val spoken = LinkedHashSet<String>()
    private val lock = Mutex()

    fun isSelected(gameId: String) = gameId in _selected.value

    /** Turns reading on for a game, or off (which also stops what's being said). */
    fun toggle(gameId: String) {
        val wasOn = isSelected(gameId)
        _selected.update { if (wasOn) it - gameId else it + gameId }
        if (wasOn) announcer.stop() else announcer.warmUp()
    }

    /** Stops what's being said right now (the game stays picked). */
    fun stopSpeaking() = announcer.stop()

    /**
     * Reads a play that just came in, if its game is picked and Listen to the Game is on: Gemini Nano's call of the play when the
     * phone supports it, otherwise the play as ESPN wrote it (plus the score on scoring plays). One at a time, in order.
     */
    fun announce(game: Game, play: PlayItem) {
        if (!game.isLive || !settings.settings.value.announcer || !isSelected(game.id)) return
        val key = "${game.id}/${play.id}"
        synchronized(spoken) {
            if (!spoken.add(key)) return
            if (spoken.size > 200) spoken.remove(spoken.first())
        }
        var line = listOfNotNull(play.typeText, play.text).joinToString(". ")
        if (play.isScoring && play.awayScore != null && play.homeScore != null) {
            line += " ${game.away.team.mascotName} ${play.awayScore}, ${game.home.team.mascotName} ${play.homeScore}."
        }
        scope.launch {
            lock.withLock {
                val spokenLine = commentator.commentary(game, play) ?: line
                // Turned off while Gemini was writing the line: say nothing.
                if (isSelected(game.id) && settings.settings.value.announcer) announcer.speak(spokenLine)
            }
        }
    }
}
