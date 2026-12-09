package com.michaelconaway.sideline.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Flare
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.IconButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.michaelconaway.sideline.R
import com.michaelconaway.sideline.data.model.Team
import com.michaelconaway.sideline.data.prefs.AppSettings
import com.michaelconaway.sideline.data.prefs.CelebrationStyle
import com.michaelconaway.sideline.ui.components.SectionCard
import com.michaelconaway.sideline.ui.components.TeamHelmetBubble
import com.michaelconaway.sideline.ui.effects.CommentaryMode
import com.michaelconaway.sideline.ui.theme.LocalSidelineColors

/** What the Settings sheet can change. */
data class SettingsActions(
    val setStadiumMode: (Boolean) -> Unit,
    val setAnnouncer: (Boolean) -> Unit,
    val setMovesExcitingGamesUp: (Boolean) -> Unit,
    val setCelebrationStyle: (CelebrationStyle) -> Unit,
    val previewCelebration: () -> Unit,
)

/**
 * The fan-experience switches, opened from the gear on My Teams. (Widgets, Live Activities and Sign in with Apple are iOS-only
 * for now; see .migration/migration_walkthrough.md.)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: AppSettings,
    primaryTeam: Team?,
    commentaryMode: CommentaryMode,
    actions: SettingsActions,
    onDismiss: () -> Unit,
) {
    // The page colour behind white cards, like every other screen (white cards on a white sheet had no visible edge).
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = LocalSidelineColors.current.pageBase) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) }
            }
            SectionCard(header = stringResource(R.string.app_settings)) {
                Column {
                    ToggleRow(R.string.stadium_mode, R.string.stadium_mode_desc, settings.stadiumMode, actions.setStadiumMode)
                    HorizontalDivider()
                    ToggleRow(R.string.listen_to_game, R.string.listen_to_game_desc, settings.announcer, actions.setAnnouncer)
                    // While it's on: which voice source this phone is using (Gemini Nano, or reading the plays as written).
                    if (settings.announcer && commentaryMode != CommentaryMode.UNKNOWN) {
                        Text(
                            stringResource(
                                when (commentaryMode) {
                                    CommentaryMode.GEMINI_NANO -> R.string.commentary_gemini
                                    CommentaryMode.DOWNLOADING -> R.string.commentary_downloading
                                    else -> R.string.commentary_play_text
                                },
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                    }
                    HorizontalDivider()
                    ToggleRow(R.string.move_exciting_up, R.string.move_exciting_up_desc, settings.movesExcitingGamesUp, actions.setMovesExcitingGamesUp)
                }
            }
            if (primaryTeam != null) {
                SectionCard(header = stringResource(R.string.my_team_heading)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TeamHelmetBubble(primaryTeam, 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(primaryTeam.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        // "Celebration · Fireworks": the icons below are named here, so the row can be icons only.
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.celebration), style = MaterialTheme.typography.labelLarge)
                            Text(
                                " · " + stringResource(settings.celebrationStyle.label()),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        // The four styles as icons in one row, then Preview as a play button at the end.
                        Row(
                            Modifier.fillMaxWidth().selectableGroup(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CelebrationStyle.entries.forEach { style ->
                                CelebrationIcon(style, selected = settings.celebrationStyle == style) { actions.setCelebrationStyle(style) }
                            }
                            VerticalDivider(Modifier.height(32.dp))
                            IconButton(onClick = actions.previewCelebration) {
                                Icon(
                                    Icons.Rounded.PlayCircle,
                                    contentDescription = stringResource(R.string.preview),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }
                    }
                }
                Text(
                    stringResource(R.string.my_team_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 32.dp),
                )
            }
        }
    }
}

private fun CelebrationStyle.icon(): ImageVector = when (this) {
    CelebrationStyle.FIREWORKS -> Icons.Rounded.Flare
    CelebrationStyle.CONFETTI -> Icons.Rounded.Celebration
    CelebrationStyle.SHOCKWAVE -> Icons.Rounded.TrackChanges
    CelebrationStyle.SPOTLIGHT -> Icons.Rounded.Highlight
}

/** One celebration style as a round icon: filled in the team accent when it's the one picked. */
@Composable
private fun CelebrationIcon(style: CelebrationStyle, selected: Boolean, onClick: () -> Unit) {
    val background by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
        label = "celebrationIconBackground",
    )
    val tint by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "celebrationIconTint",
    )
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(background)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(style.icon(), contentDescription = stringResource(style.label()), tint = tint, modifier = Modifier.size(26.dp))
    }
}

fun CelebrationStyle.label(): Int = when (this) {
    CelebrationStyle.FIREWORKS -> R.string.celebration_fireworks
    CelebrationStyle.CONFETTI -> R.string.celebration_confetti
    CelebrationStyle.SHOCKWAVE -> R.string.celebration_shockwave
    CelebrationStyle.SPOTLIGHT -> R.string.celebration_spotlight
}

@Composable
private fun ToggleRow(title: Int, description: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(stringResource(description), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Box { Switch(checked = checked, onCheckedChange = onChange) }
    }
}
