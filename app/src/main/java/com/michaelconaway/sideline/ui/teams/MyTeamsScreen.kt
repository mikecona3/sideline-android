package com.michaelconaway.sideline.ui.teams

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.michaelconaway.sideline.R
import com.michaelconaway.sideline.data.model.Sport
import com.michaelconaway.sideline.data.model.Team
import com.michaelconaway.sideline.data.prefs.WatchlistState
import com.michaelconaway.sideline.ui.components.MessageState
import com.michaelconaway.sideline.ui.components.PageBackdrop
import com.michaelconaway.sideline.ui.components.PreviewGames
import com.michaelconaway.sideline.ui.components.TeamHelmetBubble
import com.michaelconaway.sideline.ui.games.BottomBarClearance
import com.michaelconaway.sideline.ui.theme.LocalSidelineColors
import com.michaelconaway.sideline.ui.theme.SidelineTheme
import com.michaelconaway.sideline.ui.theme.readableTextOn

/** The followed teams of every league, in groups (NFL, NCAA Football, NBA, NCAA Basketball, NHL). */
@Composable
fun MyTeamsScreen(
    watchlist: WatchlistState,
    onOpenTeam: (Team) -> Unit,
    onRemove: (Team) -> Unit,
    onMakePrimary: (Team) -> Unit,
    onAddTeams: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val groups = listOf(
        R.string.league_nfl to { t: Team -> t.sportOrDefault == Sport.FOOTBALL && !t.college },
        R.string.league_ncaa_football to { t: Team -> t.sportOrDefault == Sport.FOOTBALL && t.college },
        R.string.league_nba to { t: Team -> t.sportOrDefault == Sport.BASKETBALL && !t.college },
        R.string.league_ncaa_basketball to { t: Team -> t.sportOrDefault == Sport.BASKETBALL && t.college },
        R.string.league_nhl to { t: Team -> t.sportOrDefault == Sport.HOCKEY },
    ).map { (title, filter) -> title to watchlist.teams.filter(filter) }.filter { it.second.isNotEmpty() }

    Box(Modifier.fillMaxSize()) {
        PageBackdrop()
        if (watchlist.teams.isEmpty()) {
            MessageState(
                title = stringResource(R.string.no_followed_teams),
                icon = Icons.Rounded.StarBorder,
                modifier = Modifier.align(Alignment.Center),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.add_a_team), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    SmallFloatingActionButton(onClick = onAddTeams, shape = CircleShape, containerColor = LocalSidelineColors.current.accent,
                        contentColor = Color.White) {
                        Icon(Icons.Rounded.Add, stringResource(R.string.add_teams))
                    }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BottomBarClearance + 80.dp)) {
                item(key = "top") { Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars).height(8.dp)) }
                item(key = "title") {
                    Text(stringResource(R.string.my_teams), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                }
                groups.forEach { (title, teams) ->
                    item(key = "h-$title") {
                        Text(stringResource(title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 6.dp))
                    }
                    items(teams, key = { "${it.leagueKey}-${it.id}" }) { team ->
                        TeamRow(team, watchlist.isPrimary(team), onOpenTeam, onRemove, onMakePrimary)
                    }
                }
            }
        }

        // The gear above the + button, on the right, clear of the menu bar at the bottom.
        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = BottomBarClearance),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val accent = LocalSidelineColors.current.accent
            SmallFloatingActionButton(onClick = onOpenSettings, shape = CircleShape, containerColor = accent, contentColor = Color.White) {
                Icon(Icons.Rounded.Settings, stringResource(R.string.settings))
            }
            if (watchlist.teams.isNotEmpty()) {
                FloatingActionButton(onClick = onAddTeams, shape = CircleShape, containerColor = accent, contentColor = Color.White) {
                    Icon(Icons.Rounded.Add, stringResource(R.string.add_teams))
                }
            }
        }
    }
}

/** One followed team. Swipe left to unfollow; touch and hold to make it "my team". */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TeamRow(team: Team, isPrimary: Boolean, onOpen: (Team) -> Unit, onRemove: (Team) -> Unit, onMakePrimary: (Team) -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    val dismissState = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        onDismiss = { if (it == SwipeToDismissBoxValue.EndToStart) onRemove(team) },
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 3.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFE53935)),
                contentAlignment = Alignment.CenterEnd,
            ) { Icon(Icons.Rounded.Delete, stringResource(R.string.unfollow), tint = Color.White, modifier = Modifier.padding(end = 20.dp)) }
        },
    ) {
        Box {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 3.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(LocalSidelineColors.current.card)
                    .combinedClickable(onClick = { onOpen(team) }, onLongClick = { menuOpen = true })
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TeamHelmetBubble(team, 56.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(team.locationName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(team.mascotName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                if (isPrimary) {
                    Text(
                        stringResource(R.string.my_team_tag),
                        fontSize = 10.sp, fontWeight = FontWeight.Black, color = readableTextOn(team.colorHex), maxLines = 1,
                        modifier = Modifier.clip(CircleShape).background(LocalSidelineColors.current.accent).padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                if (!isPrimary) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.make_my_team)) },
                        leadingIcon = { Icon(Icons.Rounded.Favorite, null, Modifier.size(20.dp)) },
                        onClick = { menuOpen = false; onMakePrimary(team) },
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.unfollow)) },
                    leadingIcon = { Icon(Icons.Rounded.Delete, null, Modifier.size(20.dp)) },
                    onClick = { menuOpen = false; onRemove(team) },
                )
            }
        }
    }
}

@Preview
@Composable
private fun MyTeamsPreview() {
    SidelineTheme(primaryTeam = PreviewGames.kc) {
        MyTeamsScreen(WatchlistState(listOf(PreviewGames.kc, PreviewGames.buf)), {}, {}, {}, {}, {})
    }
}

@Preview
@Composable
private fun MyTeamsEmptyPreview() {
    SidelineTheme { MyTeamsScreen(WatchlistState(), {}, {}, {}, {}, {}) }
}
