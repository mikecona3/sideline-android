package com.michaelconaway.sideline.ui.detail

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.michaelconaway.sideline.R
import com.michaelconaway.sideline.appContainer
import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.GameDetail
import com.michaelconaway.sideline.data.model.GameState
import com.michaelconaway.sideline.data.model.GameTeam
import com.michaelconaway.sideline.data.model.Moment
import com.michaelconaway.sideline.data.model.Player
import com.michaelconaway.sideline.data.model.PlayItem
import com.michaelconaway.sideline.data.model.Sport
import com.michaelconaway.sideline.data.model.Team
import com.michaelconaway.sideline.ui.components.ErrorState
import com.michaelconaway.sideline.ui.components.FootballField
import com.michaelconaway.sideline.ui.components.live.BasketballCourt
import com.michaelconaway.sideline.ui.components.live.HockeyRink
import com.michaelconaway.sideline.ui.components.LivePill
import com.michaelconaway.sideline.ui.components.MatchupHelmet
import com.michaelconaway.sideline.ui.components.PageBackdrop
import com.michaelconaway.sideline.ui.components.PossessionBall
import com.michaelconaway.sideline.ui.components.LiveControlSize
import com.michaelconaway.sideline.ui.components.ReadAloudButton
import com.michaelconaway.sideline.ui.components.showsReadAloud
import com.michaelconaway.sideline.ui.components.SectionCard
import com.michaelconaway.sideline.ui.components.SimulatedTag
import com.michaelconaway.sideline.data.isSimulated
import com.michaelconaway.sideline.ui.components.StatusTag
import com.michaelconaway.sideline.ui.components.TeamBadge
import com.michaelconaway.sideline.ui.components.kickoffDay
import com.michaelconaway.sideline.ui.components.kickoffTime
import com.michaelconaway.sideline.ui.effects.CelebrationOverlay
import com.michaelconaway.sideline.ui.effects.CelebrationShow
import com.michaelconaway.sideline.ui.effects.StadiumHaptics
import com.michaelconaway.sideline.ui.games.periodLabel
import com.michaelconaway.sideline.ui.theme.colorFromHex

/**
 * A game page: the scorebug on top, then Timeline (by quarter) / Lineups / Stats / Box. Refreshes every 5 seconds while live.
 * No back button: the system back swipe (from either edge) goes back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameDetailScreen(game: Game, onOpenTeam: (Team) -> Unit, onOpenPlayer: (Player) -> Unit) {
    val context = LocalContext.current
    val vm: GameDetailViewModel = viewModel(key = "game-${game.id}", factory = GameDetailViewModel.factory(context.appContainer, game))
    val state by vm.state.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.startPolling() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.stopPolling() }

    // One-shot effects: Stadium Mode haptics and celebrations.
    val haptics = remember { StadiumHaptics(context) }
    // Leaving the game page cuts off the play being read (like iOS); the game stays picked, so its card keeps reading new plays.
    val readAloud = context.appContainer.readAloud
    DisposableEffect(Unit) { onDispose { readAloud.stopSpeaking() } }
    var celebration by remember { mutableStateOf<CelebrationShow?>(null) }
    LaunchedEffect(vm) {
        vm.effects.collect { effect ->
            when (effect) {
                DetailEffect.TouchdownHaptic -> haptics.touchdown()
                DetailEffect.TurnoverHaptic -> haptics.turnover()
                DetailEffect.RedZoneHaptic -> haptics.redZone()
                is DetailEffect.Celebrate -> celebration = CelebrationShow(
                    colors = effect.team?.let { listOf(colorFromHex(it.colorHex), colorFromHex(it.altColorHex)) } ?: listOf(Color.Red, Color.Blue),
                    style = effect.style,
                )
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        PageBackdrop()
        PullToRefreshBox(isRefreshing = false, onRefresh = vm::refresh) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp),
            ) {
                item(key = "top") { Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars).height(8.dp)) }
                item(key = "scorebug") { Scorebug(state.game, original = game, recentPlays = state.detail?.newestFirstPlays?.take(3).orEmpty()) }
                item(key = "tabs") { TabPicker(state.tab, vm::selectTab) }
                tabContent(state, vm, onOpenTeam, onOpenPlayer)
            }
        }
        celebration?.let { show ->
            CelebrationOverlay(show, onFinished = { if (celebration?.id == show.id) celebration = null })
        }
    }
}

@Composable
private fun TabPicker(selected: DetailTab, onSelect: (DetailTab) -> Unit) {
    val labels = mapOf(
        DetailTab.TIMELINE to R.string.tab_timeline, DetailTab.LINEUPS to R.string.tab_lineups,
        DetailTab.STATS to R.string.tab_stats, DetailTab.BOX to R.string.tab_box,
    )
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        DetailTab.entries.forEachIndexed { i, tab ->
            SegmentedButton(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                shape = SegmentedButtonDefaults.itemShape(i, DetailTab.entries.size),
                icon = {},
            ) { Text(stringResource(labels.getValue(tab)), maxLines = 1) }
        }
    }
}

// region Scorebug

@Composable
private fun Scorebug(game: Game, original: Game, recentPlays: List<PlayItem>) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (game.isLive || game.isSimulated) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (game.isLive) LivePill(large = true)
                if (game.isSimulated) SimulatedTag()
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScorebugTeam(game, game.away, original.away.record, isAway = true, modifier = Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(96.dp)) {
                when (game.state) {
                    GameState.LIVE -> {
                        val (period, clock) = game.periodAndClock
                        Text(periodLabel(game, period), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        clock?.let { Text(it, fontSize = 22.sp) }
                    }
                    GameState.PRE -> {
                        Text(original.kickoffDay(), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        Text(original.kickoffTime(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    GameState.POST -> Text(game.statusDetail, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
                (game.broadcast ?: original.broadcast)?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            ScorebugTeam(game, game.home, original.home.record, isAway = false, modifier = Modifier.weight(1f))
        }
        // The live picture: the field, court or rink, with the players acting out each new play.
        if (game.isLive) {
            when (game.sport) {
                Sport.FOOTBALL -> FootballField(game, plays = recentPlays)
                Sport.BASKETBALL -> BasketballCourt(game, recentPlays)
                Sport.HOCKEY -> HockeyRink(game, recentPlays)
            }
        }
        if (game.isLive && recentPlays.isNotEmpty()) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                recentPlays.forEach { com.michaelconaway.sideline.ui.games.CompactPlayRow(it) }
            }
        }
        // The round Read Aloud button sits in its own row at the bottom right, under the plays (like iOS).
        if (showsReadAloud(game)) {
            Box(Modifier.fillMaxWidth().height(LiveControlSize), contentAlignment = Alignment.CenterEnd) {
                ReadAloudButton(game)
            }
        }
    }
}

@Composable
private fun ScorebugTeam(game: Game, side: GameTeam, fallbackRecord: String?, isAway: Boolean, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        MatchupHelmet(side.team, 104.dp, isHome = !isAway)
        if (game.state != GameState.PRE) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val hasBall = game.isLive && game.situation?.possessionTeamId == side.team.id
                if (!isAway && hasBall) PossessionBall(22)
                Text(side.score ?: "0", fontSize = 40.sp, fontWeight = FontWeight.Black)
                if (isAway && hasBall) PossessionBall(22)
            }
        }
        (side.record ?: fallbackRecord)?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

// endregion

// region Tabs

private fun LazyListScope.tabContent(
    state: GameDetailUiState,
    vm: GameDetailViewModel,
    onOpenTeam: (Team) -> Unit,
    onOpenPlayer: (Player) -> Unit,
) {
    val detail = state.detail
    if (state.tab == DetailTab.LINEUPS) {
        lineups(state.game, state.injuries, onOpenTeam, onOpenPlayer)
        return
    }
    when {
        detail == null && state.error != null -> item(key = "error") {
            ErrorState(stringResource(R.string.couldnt_load_game), state.error, onRetry = vm::refresh)
        }
        detail == null -> item(key = "loading") {
            Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() }
        }
        else -> when (state.tab) {
            DetailTab.TIMELINE -> timeline(state, detail, vm)
            DetailTab.STATS -> stats(state, detail, vm)
            DetailTab.BOX -> box(state, detail, vm)
            DetailTab.LINEUPS -> Unit
        }
    }
}

private fun LazyListScope.lineups(game: Game, injuries: Map<String, List<Player>>?, onOpenTeam: (Team) -> Unit, onOpenPlayer: (Player) -> Unit) {
    item(key = "rosters") {
        SectionCard(header = stringResource(R.string.rosters), contentPadding = PaddingValues(vertical = 4.dp)) {
            Column {
                listOf(game.away.team, game.home.team).forEachIndexed { i, team ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 64.dp))
                    TeamLinkRow(team, stringResource(R.string.full_roster)) { onOpenTeam(team) }
                }
            }
        }
    }
    item(key = "injuries") {
        SectionCard(header = stringResource(R.string.injuries), contentPadding = PaddingValues(vertical = 4.dp)) {
            Column {
                listOf(game.away.team, game.home.team).forEachIndexed { i, team ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 64.dp))
                    InjuryRow(team, injuries?.get(team.id), loading = injuries == null, onOpenPlayer = onOpenPlayer)
                }
            }
        }
    }
}

@Composable
private fun TeamLinkRow(team: Team, subtitle: String, trailing: @Composable () -> Unit = {}, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TeamBadge(team, 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(team.displayName, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

/** One team's injury report: tap to show the listed players. */
@Composable
private fun InjuryRow(team: Team, players: List<Player>?, loading: Boolean, onOpenPlayer: (Player) -> Unit) {
    var expanded by rememberSaveable(team.id) { mutableStateOf(false) }
    val subtitle = when {
        players == null -> ""
        players.isEmpty() -> stringResource(R.string.no_players_listed)
        else -> pluralStringResource(R.plurals.players_listed, players.size, players.size)
    }
    TeamLinkRow(
        team, subtitle,
        trailing = {
            when {
                loading -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                !players.isNullOrEmpty() -> Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
            }
        },
        onClick = { if (!players.isNullOrEmpty()) expanded = !expanded },
    )
    if (expanded && players != null) {
        players.forEach { p ->
            Row(
                Modifier.fillMaxWidth().clickable { onOpenPlayer(p) }.padding(start = 64.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(p.name, fontWeight = FontWeight.Medium)
                    Text(p.jerseyAndPosition, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusTag(p.injuryStatus)
            }
        }
    }
}

private data class PeriodGroup(val period: Int, val plays: List<PlayItem>)

private fun LazyListScope.timeline(state: GameDetailUiState, detail: GameDetail, vm: GameDetailViewModel) {
    val all = detail.newestFirstPlays
    val game = state.game
    if (all.isEmpty()) {
        item(key = "empty") {
            SectionCard {
                Text(stringResource(if (game.state == GameState.PRE) R.string.game_not_started else R.string.no_plays_yet),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }
    val moments = state.moments
    val byPlay = moments.associateBy { it.playId }
    val onlyMoments = state.momentsOnly && moments.isNotEmpty()
    val shown = if (onlyMoments) all.filter { it.id in byPlay } else all
    if (moments.isNotEmpty()) {
        item(key = "moments-toggle") {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 48.dp, vertical = 4.dp)) {
                listOf(false to R.string.all_plays, true to R.string.key_moments).forEachIndexed { i, (value, label) ->
                    SegmentedButton(
                        selected = state.momentsOnly == value, onClick = { vm.setMomentsOnly(value) },
                        shape = SegmentedButtonDefaults.itemShape(i, 2), icon = {},
                    ) { Text(stringResource(label), maxLines = 1) }
                }
            }
        }
    }
    val groups = shown.groupBy { it.period ?: 0 }.toSortedMap(compareByDescending { it }).map { PeriodGroup(it.key, it.value) }
    groups.forEach { group ->
        item(key = "period-${group.period}") {
            SectionCard(header = periodHeading(game, group.period)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    group.plays.forEach { PlayRow(it, game, byPlay[it.id]) }
                }
            }
        }
    }
}

@Composable
private fun periodHeading(game: Game, period: Int): String {
    val hockey = game.sport == Sport.HOCKEY
    return stringResource(
        when (period) {
            1 -> if (hockey) R.string.period_1 else R.string.quarter_1
            2 -> if (hockey) R.string.period_2 else R.string.quarter_2
            3 -> if (hockey) R.string.period_3 else R.string.quarter_3
            4 -> if (hockey) R.string.overtime_heading else R.string.quarter_4
            0 -> R.string.other
            else -> R.string.overtime_heading
        },
    )
}

/** A play: the team's color strip, team and type, clock and period, the text, and the running score on scoring plays. Long-press to share. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlayRow(play: PlayItem, game: Game, moment: Moment?) {
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.share_play)
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .combinedClickable(onClick = {}, onLongClick = {
                val text = buildString {
                    append("${game.away.team.abbreviation} @ ${game.home.team.abbreviation} — ")
                    play.typeText?.let { append("$it: ") }
                    append(play.text)
                    if (play.awayScore != null && play.homeScore != null) {
                        append(" (${game.away.team.abbreviation} ${play.awayScore} – ${game.home.team.abbreviation} ${play.homeScore})")
                    }
                }
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                context.startActivity(Intent.createChooser(send, shareTitle))
            }),
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(colorFromHex(play.teamColorHex, Color.Gray)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                play.teamAbbreviation?.let { Text(it, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) }
                Text(play.typeText.orEmpty(), style = MaterialTheme.typography.labelMedium, maxLines = 1, modifier = Modifier.weight(1f),
                    color = if (play.isScoring) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant)
                moment?.let { MomentBadge(it) }
                Text(listOfNotNull(play.clock, play.periodText.ifEmpty { null }).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(play.text, style = MaterialTheme.typography.bodyMedium)
            if (play.isScoring && play.awayScore != null && play.homeScore != null) {
                Text("${game.away.team.abbreviation} ${play.awayScore} – ${game.home.team.abbreviation} ${play.homeScore}",
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun LazyListScope.stats(state: GameDetailUiState, detail: GameDetail, vm: GameDetailViewModel) {
    val game = state.game
    val extras = detail.extras
    val hockey = game.sport == Sport.HOCKEY
    if (detail.teamStats.isEmpty() && extras.isEmpty) {
        item(key = "stats-empty") { SectionCard { Text(stringResource(R.string.stats_after_start), color = MaterialTheme.colorScheme.onSurfaceVariant) } }
    }
    extras.quarterScores?.let { q ->
        item(key = "quarters") {
            SectionCard(header = stringResource(if (hockey) R.string.score_by_period else R.string.score_by_quarter)) { QuarterScoreTable(game, q) }
        }
    }
    if (extras.winProbability.size > 1) {
        item(key = "winprob") {
            SectionCard(header = stringResource(R.string.win_probability)) { WinProbabilityChart(game, extras.winProbability, state.moments) }
        }
    }
    if (detail.teamStats.isNotEmpty()) {
        item(key = "teamstats") {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TeamBadge(game.away.team, 28.dp)
                        Text(stringResource(R.string.team_stats), Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                        TeamBadge(game.home.team, 28.dp)
                    }
                    detail.teamStats.forEach { line ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(line.away, Modifier.width(72.dp), fontWeight = FontWeight.SemiBold)
                            Text(line.label, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(line.home, Modifier.width(72.dp), textAlign = TextAlign.End, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
    if (extras.leaders.isNotEmpty()) {
        item(key = "leaders") {
            val selectedId = state.leadersTeamId ?: extras.leaders.first().id
            SectionCard(header = stringResource(R.string.leaders)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TeamSegments(extras.leaders.map { it.id to it.teamAbbreviation }, selectedId, vm::selectLeadersTeam)
                    extras.leaders.firstOrNull { it.id == selectedId }?.categories?.forEach { line ->
                        Column {
                            Text(line.title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(line.playerName, fontWeight = FontWeight.SemiBold)
                                line.position?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                            Text(line.value, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
    extras.standings?.let { table ->
        item(key = "standings") {
            SectionCard(header = table.title) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row {
                        val style = MaterialTheme.typography.labelMedium
                        val muted = MaterialTheme.colorScheme.onSurfaceVariant
                        Text(stringResource(R.string.team), Modifier.weight(1f), style = style, color = muted)
                        Text(stringResource(if (hockey) R.string.standings_w_l_ot else R.string.standings_w_l), Modifier.width(64.dp), textAlign = TextAlign.End, style = style, color = muted)
                        Text(stringResource(if (hockey) R.string.standings_gf else R.string.standings_pf), Modifier.width(44.dp), textAlign = TextAlign.End, style = style, color = muted)
                        Text(stringResource(if (hockey) R.string.standings_ga else R.string.standings_pa), Modifier.width(44.dp), textAlign = TextAlign.End, style = style, color = muted)
                    }
                    table.rows.forEach { row ->
                        Row {
                            Text(row.team, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(row.record, Modifier.width(64.dp), textAlign = TextAlign.End)
                            Text(row.pointsFor, Modifier.width(44.dp), textAlign = TextAlign.End)
                            Text(row.pointsAgainst, Modifier.width(44.dp), textAlign = TextAlign.End)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamSegments(options: List<Pair<String, String>>, selectedId: String, onSelect: (String) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (id, label) ->
            SegmentedButton(selected = id == selectedId, onClick = { onSelect(id) }, shape = SegmentedButtonDefaults.itemShape(i, options.size), icon = {}) {
                Text(label, maxLines = 1)
            }
        }
    }
}

private fun LazyListScope.box(state: GameDetailUiState, detail: GameDetail, vm: GameDetailViewModel) {
    if (detail.boxScore.isEmpty()) {
        item(key = "box-empty") {
            SectionCard {
                Text(stringResource(if (state.game.state == GameState.PRE) R.string.box_before_start else R.string.box_unavailable),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }
    val selectedId = state.boxTeamId ?: detail.boxScore.first().id
    item(key = "box-teams") {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            TeamSegments(detail.boxScore.map { it.id to it.teamAbbreviation }, selectedId, vm::selectBoxTeam)
        }
    }
    detail.boxScore.firstOrNull { it.id == selectedId }?.categories?.let { categories ->
        items(categories, key = { "box-${selectedId}-${it.id}" }) { category ->
            SectionCard(header = category.title) { BoxCategoryTable(category) }
        }
    }
}

// endregion
