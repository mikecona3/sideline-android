package com.michaelconaway.sideline.ui.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.michaelconaway.sideline.R
import com.michaelconaway.sideline.data.model.BoxCategory
import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.Moment
import com.michaelconaway.sideline.data.model.QuarterScores
import com.michaelconaway.sideline.ui.components.TeamBadge
import com.michaelconaway.sideline.ui.theme.colorFromHex
import kotlin.math.roundToInt

/** A small tag on a play that swung the game ("+23% KC"). */
@Composable
fun MomentBadge(moment: Moment) {
    val color = colorFromHex(moment.teamColorHex, Color(0xFFFF9800))
    Text(
        moment.label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = color,
        modifier = Modifier.clip(CircleShape).background(color.copy(alpha = 0.15f)).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** Points by quarter (or period) for both teams, with the total. */
@Composable
fun QuarterScoreTable(game: Game, scores: QuarterScores) {
    @Composable
    fun Cell(text: String, width: Dp = 32.dp, bold: Boolean = false, muted: Boolean = false) = Text(
        text, modifier = Modifier.width(width), textAlign = TextAlign.Center,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.bodyMedium,
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            scores.labels.forEach { Cell(it, muted = true) }
            Cell("T", width = 40.dp, muted = true)
        }
        listOf(game.away to scores.away, game.home to scores.home).forEach { (side, values) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    TeamBadge(side.team, 24.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(side.team.abbreviation, fontWeight = FontWeight.SemiBold)
                }
                values.forEach { Cell(it) }
                Cell(side.score ?: "-", width = 40.dp, bold = true)
            }
        }
    }
}

/**
 * The home team's chance to win after each play, as a line around the 50% mark: above it the home team is favored, below it
 * the away team. Plays that swung the game are dotted.
 */
@Composable
fun WinProbabilityChart(game: Game, homeWinProbability: List<Double>, moments: List<Moment>) {
    val homeColor = colorFromHex(game.home.team.colorHex)
    val awayColor = colorFromHex(game.away.team.colorHex)
    val last = homeWinProbability.lastOrNull() ?: 0.5
    val homePercent = (last * 100).roundToInt()
    val leader = if (last >= 0.5) game.home.team.abbreviation to homePercent else game.away.team.abbreviation to (100 - homePercent)
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Column {
        Text(stringResource(R.string.win_chance, leader.first, leader.second), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        // Above the dashed 50% line the home team is favored; below it, the away team.
        Text(game.home.team.abbreviation, style = MaterialTheme.typography.labelSmall, color = homeColor)
        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
            val w = size.width
            val h = size.height
            fun point(i: Int, v: Double) = Offset(
                if (homeWinProbability.size > 1) i * w / (homeWinProbability.size - 1) else 0f,
                (h * (1 - v)).toFloat(),
            )
            drawLine(gridColor, Offset(0f, h / 2), Offset(w, h / 2), strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            val path = Path()
            homeWinProbability.forEachIndexed { i, v -> point(i, v).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
            drawPath(path, if (last >= 0.5) homeColor else awayColor, style = Stroke(width = 2.5.dp.toPx()))
            moments.forEach { m ->
                homeWinProbability.getOrNull(m.pointIndex)?.let { v ->
                    drawCircle(colorFromHex(m.teamColorHex), radius = 4.dp.toPx(), center = point(m.pointIndex, v))
                    drawCircle(Color.White, radius = 4.dp.toPx(), center = point(m.pointIndex, v), style = Stroke(1.5.dp.toPx()))
                }
            }
        }
        Text(game.away.team.abbreviation, style = MaterialTheme.typography.labelSmall, color = awayColor)
    }
}

/** One box score category: names stay put on the left while the numbers scroll sideways. */
@Composable
fun BoxCategoryTable(category: BoxCategory) {
    if (category.rows.isEmpty()) {
        Text(stringResource(R.string.no_stats), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val rowHeight = 26.dp
    val hasTotals = category.totals.isNotEmpty()
    Row {
        Column(Modifier.padding(end = 12.dp)) {
            Box(Modifier.height(rowHeight), Alignment.CenterStart) {
                Text(stringResource(R.string.player), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(Modifier.width(80.dp))
            category.rows.forEach { row ->
                Box(Modifier.height(rowHeight), Alignment.CenterStart) { Text(row.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1) }
            }
            if (hasTotals) {
                HorizontalDivider(Modifier.width(80.dp))
                Box(Modifier.height(rowHeight), Alignment.CenterStart) { Text(stringResource(R.string.team), fontWeight = FontWeight.SemiBold) }
            }
        }
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            val columnWidth = 52.dp
            @Composable
            fun StatRow(values: List<String>, header: Boolean = false, bold: Boolean = false) = Row(Modifier.height(rowHeight), verticalAlignment = Alignment.CenterVertically) {
                values.forEach {
                    Text(
                        it, modifier = Modifier.width(columnWidth), textAlign = TextAlign.End, maxLines = 1,
                        style = if (header) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium,
                        fontWeight = if (bold || header) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (header) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            StatRow(category.labels, header = true)
            HorizontalDivider(Modifier.width(columnWidth * category.labels.size))
            category.rows.forEach { StatRow(it.stats) }
            if (hasTotals) {
                HorizontalDivider(Modifier.width(columnWidth * category.labels.size))
                StatRow(category.totals, bold = true)
            }
        }
    }
}
