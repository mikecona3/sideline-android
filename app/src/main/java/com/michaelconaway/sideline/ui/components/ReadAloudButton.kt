package com.michaelconaway.sideline.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.michaelconaway.sideline.R
import com.michaelconaway.sideline.appContainer
import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.ui.theme.sportAccent

/** The round buttons' size (like LiveControlButtons.size on iOS). */
val LiveControlSize = 36.dp

/**
 * The small round "read the plays aloud" button on a live game (port of ReadAloudButton on iOS). Plain until it's picked, then
 * filled with the sport's color. Only shows while "Listen to the Game" is on and the game is live; see [showsReadAloud].
 */
@Composable
fun ReadAloudButton(game: Game, modifier: Modifier = Modifier) {
    val readAloud = LocalContext.current.appContainer.readAloud
    val selected by readAloud.selected.collectAsStateWithLifecycle()
    val isOn = game.id in selected
    val fill by animateColorAsState(if (isOn) sportAccent(game.sport) else MaterialTheme.colorScheme.surface, label = "readAloudFill")
    val tint by animateColorAsState(if (isOn) Color.White else MaterialTheme.colorScheme.onSurface, label = "readAloudTint")
    val label = stringResource(if (isOn) R.string.read_aloud_stop else R.string.read_aloud_start)
    Surface(
        onClick = { readAloud.toggle(game.id) },
        modifier = modifier
            .size(LiveControlSize)
            .semantics {
                role = Role.Switch
                stateDescription = label
            },
        shape = CircleShape,
        color = fill.copy(alpha = if (isOn) 1f else 0.92f),
        border = if (isOn) null else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        shadowElevation = 4.dp,
    ) {
        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
        }
    }
}

/** Whether a game gets the Read Aloud button: it's live and "Listen to the Game" is on in Settings. */
@Composable
fun showsReadAloud(game: Game): Boolean {
    val settings by LocalContext.current.appContainer.settings.settings.collectAsStateWithLifecycle()
    return game.isLive && settings.announcer
}
