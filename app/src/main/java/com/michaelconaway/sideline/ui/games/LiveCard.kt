package com.michaelconaway.sideline.ui.games

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.michaelconaway.sideline.appContainer
import com.michaelconaway.sideline.ui.components.LiveControlSize
import com.michaelconaway.sideline.ui.components.ReadAloudButton
import com.michaelconaway.sideline.ui.components.showsReadAloud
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
import com.michaelconaway.sideline.data.ExcitementTag
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.michaelconaway.sideline.data.LiveHeat
import com.michaelconaway.sideline.data.isSimulated
import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.GameTeam
import com.michaelconaway.sideline.data.model.PlayItem
import com.michaelconaway.sideline.data.model.Sport
import com.michaelconaway.sideline.ui.components.FootballField
import com.michaelconaway.sideline.ui.components.live.BasketballCourt
import com.michaelconaway.sideline.ui.components.live.HockeyRink
import com.michaelconaway.sideline.ui.components.LivePill
import com.michaelconaway.sideline.ui.components.MatchupHelmet
import com.michaelconaway.sideline.ui.components.PossessionBall
import com.michaelconaway.sideline.ui.components.PreviewGames
import com.michaelconaway.sideline.ui.components.SimulatedTag
import com.michaelconaway.sideline.ui.theme.LocalSidelineColors
import com.michaelconaway.sideline.ui.theme.SidelineTheme
import com.michaelconaway.sideline.ui.theme.colorFromHex

/** "3rd" reads "QTR 3" (or "PERIOD 3" in hockey); overtime stays as ESPN writes it. */
@Composable
fun periodLabel(game: Game, raw: String): String {
    val number = mapOf("1ST" to "1", "2ND" to "2", "3RD" to "3", "4TH" to "4")[raw.uppercase()] ?: return raw.uppercase()
    return if (game.sport == Sport.HOCKEY) stringResource(R.string.period_n, number) else stringResource(R.string.qtr_n, number)
}

/**
 * One live game: helmets and score with the quarter and clock between them, the drawn field (football), and the latest
 * plays scrolling underneath. Tapping it opens the full game.
 */
@Composable
fun LiveCard(game: Game, plays: List<PlayItem>, onClick: () -> Unit, modifier: Modifier = Modifier, playsHeight: Int = 240) {
    val isRedZone = game.situation?.isRedZone == true
    Column(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(LocalSidelineColors.current.card)
            .then(if (isRedZone) Modifier.background(Color.Red.copy(alpha = 0.05f)) else Modifier)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Tags(game)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Side(game, game.away, isAway = true)
            val (period, clock) = game.periodAndClock
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(periodLabel(game, period), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                if (clock != null) Text(clock, fontSize = 20.sp, maxLines = 1)
            }
            Side(game, game.home, isAway = false)
        }
        // The live picture: the field, court or rink, with the players acting out each new play.
        when (game.sport) {
            Sport.FOOTBALL -> FootballField(game, plays = plays)
            Sport.BASKETBALL -> BasketballCourt(game, plays)
            Sport.HOCKEY -> HockeyRink(game, plays)
        }

        val listState = rememberLazyListState()
        // When a new play arrives the list scrolls back to the top to show it, unless someone is reading earlier plays.
        LaunchedEffect(plays.firstOrNull()?.id) {
            if (!listState.isScrollInProgress) listState.animateScrollToItem(0)
        }
        // A game picked with the Read Aloud button has its new plays read out loud here too (if Listen to the Game is on). The
        // plays already there when the card appears aren't read.
        val readAloud = LocalContext.current.appContainer.readAloud
        var lastPlayId by remember(game.id) { mutableStateOf<String?>(null) }
        LaunchedEffect(game.id, plays.firstOrNull()?.id) {
            val latest = plays.firstOrNull() ?: return@LaunchedEffect
            if (lastPlayId != null && lastPlayId != latest.id) readAloud.announce(game, latest)
            lastPlayId = latest.id
        }
        // The plays run down to the card's bottom edge, with the round Read Aloud button floating over them in the bottom right
        // corner. The last play can scroll up clear of it.
        val showsButton = showsReadAloud(game)
        val buttonRoom = if (showsButton) LiveControlSize + 10.dp else 0.dp
        Box(Modifier.fillMaxWidth().height(playsHeight.dp + buttonRoom)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = buttonRoom),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (plays.isEmpty()) item { Text(stringResource(R.string.no_plays_yet), style = MaterialTheme.typography.bodySmall) }
                items(plays, key = { it.id }) { CompactPlayRow(it) }
            }
            if (showsButton) ReadAloudButton(game, Modifier.align(Alignment.BottomEnd))
        }
    }
}

/**
 * The row at the top of every live card: the LIVE pill, then SIMULATED on the made-up debug games, the flame (hot, or a big play
 * in the last 45 seconds) and the clock (overtime).
 */
@Composable
private fun Tags(game: Game) {
    // Re-checked every few seconds: heat fades and a big-play flame goes out after 45 seconds, even if the score doesn't change.
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(5.seconds)
            value = System.currentTimeMillis()
        }
    }
    val tags = LiveHeat.tags(game, now)
    val hot = ExcitementTag.HOT in tags
    val overtime = ExcitementTag.OVERTIME in tags
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (game.isLive) LivePill(large = true)
        if (game.isSimulated) SimulatedTag()
        if (hot) Icon(Icons.Rounded.LocalFireDepartment, stringResource(R.string.hot_game), tint = Color(0xFFFF6D00))
        if (overtime) Icon(Icons.Rounded.AccessTime, stringResource(R.string.overtime), tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun Side(game: Game, side: GameTeam, isAway: Boolean) {
    val hasBall = game.situation?.possessionTeamId == side.team.id
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!isAway) {
            if (hasBall) PossessionBall(16)
            Text(side.score ?: "0", fontSize = 30.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.width(6.dp))
        }
        MatchupHelmet(side.team, 72.dp, isHome = !isAway)
        if (isAway) {
            Spacer(Modifier.width(6.dp))
            Text(side.score ?: "0", fontSize = 30.sp, fontWeight = FontWeight.Black)
            if (hasBall) PossessionBall(16)
        }
    }
}

/** A play in a live card: a strip of the team's color, the team and type, the clock, and the text. */
@Composable
fun CompactPlayRow(play: PlayItem, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        Box(Modifier.width(4.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(colorFromHex(play.teamColorHex, Color.Gray)))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                play.teamAbbreviation?.let { Text(it, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(6.dp))
                Text(play.typeText.orEmpty(), style = MaterialTheme.typography.labelMedium, maxLines = 1, modifier = Modifier.weight(1f),
                    color = if (play.isScoring) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant)
                Text(listOfNotNull(play.clock, play.periodText.ifEmpty { null }).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(play.text, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Preview
@Composable
private fun LiveCardPreview() {
    SidelineTheme {
        LiveCard(
            PreviewGames.live,
            plays = listOf(PlayItem("p1", "J.Allen pass short right to K.Coleman for 12 yards", "Pass Reception", 3, "4:12", null, null, false, "BUF", "00338d")),
            onClick = {},
            modifier = Modifier.padding(12.dp),
        )
    }
}
