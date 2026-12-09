package com.michaelconaway.sideline.ui.teams

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.SubcomposeAsyncImage
import com.michaelconaway.sideline.R
import com.michaelconaway.sideline.appContainer
import com.michaelconaway.sideline.data.model.Player
import com.michaelconaway.sideline.data.model.RosterGroup
import com.michaelconaway.sideline.data.model.Sport
import com.michaelconaway.sideline.data.model.Team
import com.michaelconaway.sideline.ui.components.ErrorState
import com.michaelconaway.sideline.ui.components.LoadingState
import com.michaelconaway.sideline.ui.components.MessageState
import com.michaelconaway.sideline.ui.components.PageBackdrop
import com.michaelconaway.sideline.ui.components.SectionCard
import com.michaelconaway.sideline.ui.components.StatusTag
import com.michaelconaway.sideline.ui.components.TeamBadge

/** A team's roster by unit and position, with a star to follow or unfollow. The system back swipe goes back (no arrow). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamRosterScreen(team: Team, isFollowing: Boolean, onToggleFollow: () -> Unit, onOpenPlayer: (Player) -> Unit) {
    val vm: RosterViewModel = viewModel(key = "roster-${team.leagueKey}-${team.id}", factory = RosterViewModel.factory(LocalContext.current.appContainer, team))
    val state by vm.state.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(team.displayName, maxLines = 1) },
                actions = {
                    IconButton(onClick = onToggleFollow) {
                        Icon(
                            if (isFollowing) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = stringResource(if (isFollowing) R.string.unfollow_team else R.string.follow_team),
                            tint = if (isFollowing) Color(0xFFFFC107) else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            PageBackdrop()
            Column(Modifier.padding(padding)) {
                OutlinedTextField(
                    value = state.search, onValueChange = vm::setSearch, singleLine = true,
                    placeholder = { Text(stringResource(R.string.search_roster)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
                val filtered = state.players.filter {
                    state.search.isBlank() || it.name.contains(state.search, true) || it.positionAbbr.contains(state.search, true) ||
                        (it.jersey ?: "").contains(state.search, true)
                }
                when {
                    state.players.isEmpty() && state.isLoading -> LoadingState(stringResource(R.string.loading_roster))
                    state.players.isEmpty() && state.error != null -> ErrorState(stringResource(R.string.couldnt_load_roster), state.error, onRetry = vm::load)
                    state.search.isNotBlank() && filtered.isEmpty() -> MessageState(stringResource(R.string.no_results, state.search), icon = Icons.Rounded.Search)
                    else -> PullToRefreshBox(isRefreshing = state.isLoading, onRefresh = vm::load) {
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                            RosterGroup.entries.forEach { group ->
                                val players = filtered.filter { it.group == group }.sortedWith(
                                    compareBy<Player> { group.positionOrder.indexOf(it.positionAbbr).let { i -> if (i < 0) Int.MAX_VALUE else i } }.thenBy { it.name },
                                )
                                if (players.isNotEmpty()) item(key = group.name) {
                                    SectionCard(header = groupTitle(group, team.sportOrDefault), contentPadding = PaddingValues(vertical = 4.dp)) {
                                        Column {
                                            players.forEachIndexed { i, p ->
                                                if (i > 0) HorizontalDivider(Modifier.padding(start = 68.dp))
                                                PlayerRow(p) { onOpenPlayer(p) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun groupTitle(group: RosterGroup, sport: Sport): String = stringResource(
    if (sport != Sport.FOOTBALL) R.string.group_players else when (group) {
        RosterGroup.OFFENSE -> R.string.group_offense
        RosterGroup.DEFENSE -> R.string.group_defense
        RosterGroup.SPECIAL_TEAMS -> R.string.group_special_teams
    },
)

@Composable
private fun PlayerRow(player: Player, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerAvatar(player, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(player.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(player.jerseyAndPosition, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        StatusTag(player.injuryStatus)
    }
}

@Composable
fun PlayerAvatar(player: Player, size: Dp) {
    val fallback = @Composable { TeamBadge(player.jersey ?: player.positionAbbr, player.teamColorHex, size) }
    if (player.headshotUrl == null) fallback()
    else SubcomposeAsyncImage(
        model = player.headshotUrl, contentDescription = null, contentScale = ContentScale.Crop,
        modifier = Modifier.size(size).clip(CircleShape),
        loading = { fallback() }, error = { fallback() },
    )
}

/** A player's details: headshot, team, jersey and position, injury status and bio. The system back swipe goes back (no arrow). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerDetailScreen(player: Player) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(player.shortName, maxLines = 1) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            PageBackdrop()
            LazyColumn(Modifier.padding(padding)) {
                item {
                    SectionCard {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            PlayerAvatar(player, 84.dp)
                            Text(player.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TeamBadge(player.teamAbbreviation, player.teamColorHex, 24.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(player.jerseyAndPosition, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusTag(player.injuryStatus, compact = false)
                        }
                    }
                }
                item {
                    val rows = buildList {
                        add(R.string.position to stringResource(R.string.position_value, player.positionName, player.positionAbbr))
                        add(R.string.team to player.teamAbbreviation)
                        player.jersey?.takeIf { it.isNotEmpty() }?.let { add(R.string.jersey to stringResource(R.string.jersey_value, it)) }
                        player.experienceYears?.let {
                            add(R.string.experience to if (it == 0) stringResource(R.string.rookie) else pluralStringResource(R.plurals.years_experience, it, it))
                        }
                        player.age?.let { add(R.string.age to it.toString()) }
                        player.height?.let { add(R.string.height to it) }
                        player.weight?.let { add(R.string.weight to it) }
                        player.college?.takeIf { it.isNotEmpty() }?.let { add(R.string.college to it) }
                        player.rosterStatus?.takeIf { it.isNotEmpty() }?.let { add(R.string.roster_status to it) }
                    }
                    SectionCard(header = stringResource(R.string.player_info)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            rows.forEach { (label, value) ->
                                Row {
                                    Text(stringResource(label), Modifier.weight(1f))
                                    Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
