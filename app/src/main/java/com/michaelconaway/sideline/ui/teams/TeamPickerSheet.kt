package com.michaelconaway.sideline.ui.teams

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.michaelconaway.sideline.R
import com.michaelconaway.sideline.appContainer
import com.michaelconaway.sideline.data.model.Sport
import com.michaelconaway.sideline.data.model.Team
import com.michaelconaway.sideline.data.prefs.WatchlistState
import com.michaelconaway.sideline.ui.components.ErrorState
import com.michaelconaway.sideline.ui.components.LoadingState
import com.michaelconaway.sideline.ui.components.MessageState
import com.michaelconaway.sideline.ui.components.TeamHelmetBubble
import kotlin.math.cos
import kotlin.math.sin

/**
 * Every team of every sport, to follow or unfollow. Tabs pick the sport (NFL, NBA, NHL) and, for football and basketball,
 * Pro or NCAA. Followed teams wear a star on their helmet or logo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamPickerSheet(initialSport: Sport, watchlist: WatchlistState, onToggle: (Team) -> Unit, onDismiss: () -> Unit) {
    val container = LocalContext.current.appContainer
    val vm: TeamPickerViewModel = viewModel(key = "picker", factory = TeamPickerViewModel.factory(container, initialSport))
    val state by vm.state.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.95f)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.add_teams), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) }
            }
            val sports = listOf(Sport.FOOTBALL to R.string.league_nfl, Sport.BASKETBALL to R.string.league_nba, Sport.HOCKEY to R.string.league_nhl)
            SecondaryTabRow(selectedTabIndex = sports.indexOfFirst { it.first == state.sport }) {
                sports.forEach { (sport, label) ->
                    Tab(selected = sport == state.sport, onClick = { vm.selectSport(sport) }, text = { Text(stringResource(label)) })
                }
            }
            if (state.sport.hasCollege) {
                SingleChoiceSegmentedButtonRow(Modifier.padding(horizontal = 64.dp, vertical = 8.dp).fillMaxWidth()) {
                    listOf(false to R.string.pro, true to R.string.ncaa).forEachIndexed { i, (value, label) ->
                        SegmentedButton(selected = state.college == value, onClick = { vm.setCollege(value) },
                            shape = SegmentedButtonDefaults.itemShape(i, 2), icon = {}) { Text(stringResource(label)) }
                    }
                }
            }
            OutlinedTextField(
                value = state.search,
                onValueChange = vm::setSearch,
                placeholder = { Text(stringResource(R.string.search_teams)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
            when {
                state.teams.isEmpty() && state.isLoading -> LoadingState(stringResource(R.string.loading_teams))
                state.teams.isEmpty() && state.error != null ->
                    ErrorState(stringResource(R.string.couldnt_load_teams), state.error, onRetry = vm::retry)
                state.search.isNotBlank() && state.filtered.isEmpty() ->
                    MessageState(stringResource(R.string.no_results, state.search), icon = Icons.Rounded.Search)
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.filtered, key = { "${it.leagueKey}-${it.id}" }) { team ->
                        TeamGridItem(team, watchlist.contains(team)) { onToggle(team) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamGridItem(team: Team, isFollowing: Boolean, onClick: () -> Unit) {
    val helmet = 92.dp
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).semantics { selected = isFollowing },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            TeamHelmetBubble(team, helmet)
            if (isFollowing) {
                // The star's center sits on the rim at the upper right (50° up from horizontal).
                val angle = Math.toRadians(50.0)
                Icon(
                    Icons.Rounded.Star, contentDescription = stringResource(R.string.following), tint = Color(0xFFFFC107),
                    modifier = Modifier
                        .offset(x = helmet / 2 * cos(angle).toFloat(), y = -helmet / 2 * sin(angle).toFloat())
                        .size(28.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(team.locationName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Text(team.mascotName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}
