package com.michaelconaway.sideline.ui.effects

import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.PlayItem
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Where the announcer's words come from right now. */
enum class CommentaryMode {
    /** Not checked yet (Listen to the Game hasn't been turned on). */
    UNKNOWN,

    /** On-device Gemini Nano turns each play into a broadcaster-style line. */
    GEMINI_NANO,

    /** Gemini Nano is supported and downloading; plays are read as written until it's ready. */
    DOWNLOADING,

    /** This phone doesn't support Gemini Nano (or it failed): ESPN's play text is read as written. */
    PLAY_TEXT,
}

/**
 * Turns a play into a short line of radio-style commentary with on-device Gemini Nano (ML Kit GenAI Prompt API), for the
 * "Listen to the Game" announcer. The phone's text-to-speech always does the speaking; this only changes the words.
 *
 * Whenever Nano can't help (unsupported phone, still downloading, an error, or a slow reply), [commentary] returns null and the
 * caller reads ESPN's play text instead, so the announcer always works.
 */
class PlayCommentator(private val scope: CoroutineScope) {
    private var model: GenerativeModel? = null
    private var prepareJob: Job? = null

    private val _mode = MutableStateFlow(CommentaryMode.UNKNOWN)
    val mode: StateFlow<CommentaryMode> = _mode.asStateFlow()

    /**
     * Checks whether this phone can run Gemini Nano and gets it ready: downloads it if it's downloadable, and warms it up.
     * Called when Listen to the Game is turned on, so the model is never downloaded for people who don't use it.
     */
    fun prepare() {
        if (prepareJob?.isActive == true || _mode.value == CommentaryMode.GEMINI_NANO) return
        prepareJob = scope.launch {
            try {
                val client = model ?: Generation.getClient().also { model = it }
                when (client.checkStatus()) {
                    FeatureStatus.AVAILABLE -> becomeReady(client)
                    FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING -> {
                        _mode.value = CommentaryMode.DOWNLOADING
                        client.download().collect { status ->
                            when (status) {
                                is DownloadStatus.DownloadCompleted -> becomeReady(client)
                                is DownloadStatus.DownloadFailed -> _mode.value = CommentaryMode.PLAY_TEXT
                                else -> Unit // Started / progress: keep reading play text meanwhile.
                            }
                        }
                    }
                    else -> _mode.value = CommentaryMode.PLAY_TEXT
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // No AICore on this phone, or the check failed: fall back to reading the plays as written.
                _mode.value = CommentaryMode.PLAY_TEXT
            }
        }
    }

    private suspend fun becomeReady(client: GenerativeModel) {
        runCatching { client.warmup() }
        _mode.value = CommentaryMode.GEMINI_NANO
    }

    /**
     * A one-sentence call of [play] in [game], or null when Gemini Nano isn't ready or doesn't answer within a few seconds
     * (the caller then reads the play as written).
     */
    suspend fun commentary(game: Game, play: PlayItem): String? {
        val client = model ?: return null
        if (_mode.value != CommentaryMode.GEMINI_NANO) return null
        return try {
            withTimeoutOrNull(4.seconds) {
                val request = generateContentRequest(TextPart(prompt(game, play))) {
                    temperature = 0.6f
                    maxOutputTokens = 60
                }
                client.generateContent(request).candidates.firstOrNull()?.text
            }?.let(::clean)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun prompt(game: Game, play: PlayItem): String = buildString {
        appendLine("You are a live radio announcer for a ${game.sport.key} game. Rewrite this play as ONE short, energetic sentence")
        appendLine("(at most 25 words) for listeners. Use only the facts below; do not invent names, numbers or results.")
        appendLine("Reply with the sentence only, no quotes.")
        appendLine("Teams: ${game.away.team.displayName} (away) at ${game.home.team.displayName} (home).")
        play.periodText.takeIf { it.isNotEmpty() }?.let { appendLine("Time: ${play.clock.orEmpty()} in the $it.") }
        appendLine("Play: ${listOfNotNull(play.typeText, play.text).joinToString(" - ")}")
        if (play.isScoring && play.awayScore != null && play.homeScore != null) {
            appendLine("Score after the play: ${game.away.team.mascotName} ${play.awayScore}, ${game.home.team.mascotName} ${play.homeScore}.")
        }
    }

    /** First line only, without quotes or stray markup; null if nothing usable came back. */
    private fun clean(raw: String): String? = raw.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
        ?.trim('"', '“', '”', '*', ' ')
        ?.take(240)
        ?.takeIf { it.length > 3 }

    fun close() {
        prepareJob?.cancel()
        model?.close()
        model = null
    }
}
