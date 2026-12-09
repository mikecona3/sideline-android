package com.michaelconaway.sideline.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.michaelconaway.sideline.data.model.FieldPosition
import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.PlayItem
import com.michaelconaway.sideline.data.model.fieldPosition
import com.michaelconaway.sideline.ui.components.live.FootballPlayKind
import com.michaelconaway.sideline.ui.components.live.ScoreBannerOverlay
import com.michaelconaway.sideline.ui.components.live.TouchdownWord
import com.michaelconaway.sideline.ui.components.live.isTouchdown
import com.michaelconaway.sideline.ui.components.live.breakExit
import com.michaelconaway.sideline.ui.components.live.drawFootballPlayers
import com.michaelconaway.sideline.ui.components.live.nowSeconds
import com.michaelconaway.sideline.ui.components.live.rememberFrameClock
import androidx.compose.runtime.mutableDoubleStateOf
import com.michaelconaway.sideline.ui.theme.colorFromHex
import com.michaelconaway.sideline.ui.theme.readableTextOn

private val TurfDark = Color(0.16f, 0.45f, 0.22f)
private val TurfLight = Color(0.19f, 0.50f, 0.25f)
private val ScrimmageBlue = Color(0.25f, 0.55f, 1f)

/**
 * A drawn field for live games: end zones in team colors, yard lines and numbers, the line of scrimmage (blue), the line to
 * gain (yellow), the 22 players as dots acting out each new play, and a down-and-distance bubble. Between plays ESPN sends
 * nothing, so the last known spot stays on the field. [plays] are the latest plays, newest first.
 */
@Composable
fun FootballField(game: Game, modifier: Modifier = Modifier, fieldHeight: Dp = 126.dp, plays: List<PlayItem> = emptyList()) {
    val position = game.situation?.fieldPosition(game.away.team, game.home.team)
    var lastPosition by remember { mutableStateOf<FieldPosition?>(null) }
    var lastLines by remember { mutableStateOf<List<String>>(emptyList()) }
    val lines = game.situation?.downDistanceText?.split(" at ")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
    LaunchedEffect(position) { if (position != null) lastPosition = position }
    LaunchedEffect(lines) { if (lines.isNotEmpty()) lastLines = lines }
    val shown = position ?: lastPosition
    val shownLines = lines.ifEmpty { lastLines }

    // The ball glides to its new spot after each play.
    val ball = remember { Animatable(shown?.ball?.toFloat() ?: 50f) }
    LaunchedEffect(shown?.ball) { shown?.let { ball.animateTo(it.ball.toFloat(), spring(dampingRatio = 0.8f, stiffness = 120f)) } }

    val textMeasurer = rememberTextMeasurer()
    val away = game.away.team
    val home = game.home.team

    // A new play among the latest ones: the players act it out (not for the plays already there when it opens).
    val clock = rememberFrameClock()
    var playKind by remember { mutableStateOf<FootballPlayKind?>(null) }
    var playStart by remember { mutableDoubleStateOf(0.0) }
    var lastPlayId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(plays.firstOrNull()?.id) {
        val newest = plays.firstOrNull() ?: return@LaunchedEffect
        if (lastPlayId != null && lastPlayId != newest.id) {
            playKind = FootballPlayKind.of(newest)
            playStart = nowSeconds()
        }
        lastPlayId = newest.id
    }
    // Halftime: the teams walk off to their own sides and come back the same way.
    var breakChangedAt by remember { mutableDoubleStateOf(-1e9) }
    var lastBreak by remember { mutableStateOf(game.isBreak) }
    LaunchedEffect(game.isBreak) {
        if (game.isBreak != lastBreak) breakChangedAt = nowSeconds()
        lastBreak = game.isBreak
    }

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(fieldHeight)
            .clip(RoundedCornerShape(12.dp))
            .border(1.5.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .semantics { contentDescription = game.situation?.downDistanceText ?: "Football field" },
    ) {
        val widthPx = constraints.maxWidth.toFloat()
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val yard = w / 120f
            // Mowing stripes
            val stripe = w / 12f
            for (i in 0 until 12) drawRect(if (i % 2 == 0) TurfDark else TurfLight, Offset(i * stripe, 0f), Size(stripe + 1, h))
            // Yard lines every 5 yards, stronger every 10
            for (step in 0..20) {
                val x = (10 + step * 5) * yard
                drawLine(Color.White.copy(alpha = if (step % 2 == 0) 0.55f else 0.22f), Offset(x, 0f), Offset(x, h), strokeWidth = 1.dp.toPx())
            }
            // Yard numbers
            for (line in 10..90 step 10) {
                drawCenteredText(textMeasurer, minOf(line, 100 - line).toString(), Offset((10 + line) * yard, h - 9.dp.toPx()),
                    TextStyle(color = Color.White.copy(alpha = 0.65f), fontSize = 9.sp, fontWeight = FontWeight.Bold))
            }
            // End zones
            drawRect(colorFromHex(away.colorHex), Offset.Zero, Size(10 * yard, h))
            drawRect(colorFromHex(home.colorHex), Offset(110 * yard, 0f), Size(10 * yard, h))

            if (shown != null) {
                shown.firstDown?.let { fd ->
                    val x = (10 + fd.toFloat()) * yard
                    drawLine(Color.Yellow, Offset(x, 0f), Offset(x, h), strokeWidth = 3.dp.toPx())
                }
                val bx = (10 + ball.value) * yard
                drawLine(ScrimmageBlue, Offset(bx, 0f), Offset(bx, h), strokeWidth = 3.dp.toPx())
                // The 22 players and the football (read the clock here, so only this drawing redraws each frame).
                val now = clock.value
                val offense = if (shown.attacksRight) away else home
                val defense = if (shown.attacksRight) home else away
                drawFootballPlayers(
                    ball = ball.value.toDouble(),
                    attacksRight = shown.attacksRight,
                    offenseColor = colorFromHex(offense.colorHex),
                    defenseColor = colorFromHex(defense.colorHex),
                    playKind = playKind,
                    playStart = playStart,
                    now = now,
                    breakExit = breakExit(game.isBreak, breakChangedAt, now),
                )
            }
        }
        // End zone abbreviations, turned to read up the end zone.
        val endZoneWidth = with(LocalDensity.current) { (widthPx / 12f).toDp() }
        EndZoneLabel(away.abbreviation, away.colorHex, -90f, Modifier.align(Alignment.CenterStart).size(endZoneWidth, fieldHeight))
        EndZoneLabel(home.abbreviation, home.colorHex, 90f, Modifier.align(Alignment.CenterEnd).size(endZoneWidth, fieldHeight))

        // The down and distance bubble sits behind the line of scrimmage, clear of the blue and yellow lines.
        if (shown != null && shownLines.isNotEmpty()) {
            val density = LocalDensity.current
            val bubbleW = 92.dp
            val bubbleWpx = with(density) { bubbleW.toPx() }
            val yardPx = widthPx / 120f
            val dir = if (shown.attacksRight) 1 else -1
            val ballX = (10 + ball.value) * yardPx
            val frontX = (10 + (shown.firstDown ?: shown.ball).toFloat()) * yardPx
            val gap = bubbleWpx / 2 + with(density) { 8.dp.toPx() } + 12 * yardPx
            var cx = ballX - dir * gap
            if (cx - bubbleWpx / 2 < 0 || cx + bubbleWpx / 2 > widthPx) cx = frontX + dir * gap
            cx = cx.coerceIn(bubbleWpx / 2, widthPx - bubbleWpx / 2)
            Column(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = with(density) { (cx - bubbleWpx / 2).toDp() })
                    .size(bubbleW, 46.dp)
                    .clip(RoundedCornerShape(23.dp))
                    .background(Color.White.copy(alpha = if (position == null) 0.85f else 1f))
                    .border(2.dp, Color.Black.copy(alpha = 0.55f), RoundedCornerShape(23.dp))
                    .padding(horizontal = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
                shownLines.take(2).forEach {
                    Text(it, color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1)
                }
            }
        }
        // The touchdown banner scrolls across the top of the field.
        ScoreBannerOverlay(game, plays, TouchdownWord, Modifier.align(Alignment.TopCenter)) { it.isTouchdown() }
    }
}

@Composable
private fun EndZoneLabel(text: String, colorHex: String, rotation: Float, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Text(text, color = readableTextOn(colorHex), fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1, modifier = Modifier.rotate(rotation))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCenteredText(
    measurer: TextMeasurer, text: String, center: Offset, style: TextStyle,
) {
    val layout = measurer.measure(text, style)
    drawText(layout, topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f))
}
