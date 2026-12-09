package com.michaelconaway.sideline.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SportsFootball
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.michaelconaway.sideline.R
import com.michaelconaway.sideline.data.isSimulated
import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.GameSituation
import com.michaelconaway.sideline.data.model.GameState
import com.michaelconaway.sideline.data.model.GameTeam
import com.michaelconaway.sideline.data.model.Team
import com.michaelconaway.sideline.ui.theme.LocalSidelineColors
import com.michaelconaway.sideline.ui.theme.SidelineTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val shortTime: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
private val weekdayDate: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE M/d")

fun Game.kickoffTime(): String = Instant.ofEpochMilli(dateMillis).atZone(ZoneId.systemDefault()).format(shortTime)
fun Game.kickoffDay(): String = Instant.ofEpochMilli(dateMillis).atZone(ZoneId.systemDefault()).format(weekdayDate)

/** One game card in the list: helmets pinned to each side with records, scores in the middle, names and status under them. */
@Composable
fun GameRow(game: Game, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val slim = game.isLive
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(LocalSidelineColors.current.card)
            .clickable(onClick = onClick)
            // Even breathing room above the helmets and below the team names.
            .padding(start = 14.dp, end = 14.dp, top = if (slim) 10.dp else 12.dp, bottom = if (slim) 12.dp else 14.dp),
        // The record, city and team name read as one group under each helmet.
        verticalArrangement = Arrangement.spacedBy(if (slim) 4.dp else 6.dp),
    ) {
        Box(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                HelmetColumn(game, game.away, isAway = true)
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Score(game, game.away)
                    Text("/", fontSize = 28.sp, color = MaterialTheme.colorScheme.outline)
                    Score(game, game.home)
                }
                Spacer(Modifier.weight(1f))
                HelmetColumn(game, game.home, isAway = false)
            }
            if (game.isLive) LivePill(Modifier.align(Alignment.TopCenter), large = true)
            if (game.isSimulated) SimulatedTag(Modifier.align(Alignment.BottomCenter))
        }

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(game.away.team.locationName, style = nameSmall(), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                MiddleText(listOfNotNull(game.broadcast), live = game.isLive)
                Text(
                    game.home.team.locationName, style = nameSmall(), modifier = Modifier.weight(1f), maxLines = 1,
                    overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Mascot(game, game.away, isAway = true, modifier = Modifier.weight(1f))
                MiddleText(statusLines(game), live = game.isLive)
                Mascot(game, game.home, isAway = false, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun nameSmall() = MaterialTheme.typography.bodyMedium.copy(
    fontWeight = FontWeight.Medium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

private fun isDimmed(game: Game, side: GameTeam) = game.state == GameState.POST && !side.isWinner

@Composable
private fun HelmetColumn(game: Game, side: GameTeam, isAway: Boolean) {
    Column(Modifier.width(86.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        MatchupHelmet(side.team, 86.dp, isHome = !isAway, modifier = Modifier.alpha(if (isDimmed(game, side)) 0.55f else 1f))
        Spacer(Modifier.height(2.dp))
        Text(side.record ?: " ", style = nameSmall(), maxLines = 1)
    }
}

@Composable
private fun Score(game: Game, side: GameTeam) {
    if (game.state != GameState.PRE && side.score != null) {
        Text(
            side.score,
            fontSize = 34.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            color = if (isDimmed(game, side)) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
    } else {
        Text("—", fontSize = 26.sp, color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun Mascot(game: Game, side: GameTeam, isAway: Boolean, modifier: Modifier) {
    val hasBall = game.isLive && game.situation?.possessionTeamId == side.team.id
    Row(
        modifier,
        horizontalArrangement = if (isAway) Arrangement.Start else Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!isAway && hasBall) PossessionBall()
        Text(
            side.team.mascotName,
            fontSize = 21.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
            color = if (isDimmed(game, side)) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
        if (isAway && hasBall) PossessionBall()
    }
}

@Composable
fun PossessionBall(size: Int = 18) {
    Icon(
        Icons.Rounded.SportsFootball,
        contentDescription = stringResource(R.string.has_possession),
        tint = LocalSidelineColors.current.possession,
        modifier = Modifier.padding(horizontal = 4.dp).size(size.dp),
    )
}

@Composable
private fun MiddleText(lines: List<String>, live: Boolean) {
    Column(Modifier.widthIn(min = 8.dp).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        lines.filter { it.isNotBlank() }.forEach {
            Text(
                it.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                color = if (live) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Live: "3rd • 9:58". Otherwise the date and then the kickoff time or result. */
private fun statusLines(game: Game): List<String> {
    if (game.isLive) {
        val (period, clock) = game.periodAndClock
        return listOf(listOfNotNull(period, clock).filter { it.isNotEmpty() }.joinToString(" • "))
    }
    val status = if (game.state == GameState.PRE) game.kickoffTime() else game.statusDetail
    return listOf(game.kickoffDay(), status).filter { it.isNotEmpty() }
}

internal object PreviewGames {
    val kc = Team("12", "KC", "Kansas City Chiefs", "Chiefs", "e31837", "ffb81c")
    val buf = Team("2", "BUF", "Buffalo Bills", "Bills", "00338d", "c60c30")
    val live = Game(
        id = "1", dateMillis = System.currentTimeMillis(), shortName = "KC @ BUF", state = GameState.LIVE,
        statusDetail = "4:12 - 3rd", away = GameTeam(kc, "24", "9-1"), home = GameTeam(buf, "30", "9-2"),
        broadcast = "CBS", situation = GameSituation("2nd & 6 at BUF 45", "12", false),
    )
    val upcoming = live.copy(id = "2", state = GameState.PRE, statusDetail = "", situation = null,
        away = GameTeam(kc, null, "9-1"), home = GameTeam(buf, null, "9-2"))
}

@Preview
@Composable
private fun GameRowPreview() {
    SidelineTheme {
        Column(Modifier.background(LocalSidelineColors.current.pageBase).padding(vertical = 8.dp)) {
            GameRow(PreviewGames.live, onClick = {})
            GameRow(PreviewGames.upcoming, onClick = {})
        }
    }
}
