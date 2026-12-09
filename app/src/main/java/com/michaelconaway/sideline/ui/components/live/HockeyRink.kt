package com.michaelconaway.sideline.ui.components.live

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.PlayItem
import com.michaelconaway.sideline.data.model.Sport
import com.michaelconaway.sideline.ui.theme.colorFromHex
import kotlin.math.sin
import kotlin.math.sqrt

internal val HockeyBlue = Color(0.04f, 0.23f, 0.55f)
internal val HockeyRed = Color(0.78f, 0.06f, 0.18f)
private val HockeyIce = Color(0.93f, 0.97f, 1.0f)
private val HockeyIceDeep = Color(0.80f, 0.90f, 0.98f)
private val PenaltyOrange = Color(0.85f, 0.55f, 0.0f)

private val RinkOffense = listOf(Offset(0f, 0f), Offset(14f, -16f), Offset(14f, 16f), Offset(-11f, -10f), Offset(-11f, 10f))
private val RinkDefense = listOf(Offset(15f, -8f), Offset(15f, 8f), Offset(27f, -20f), Offset(27f, 20f), Offset(31f, 0f))

/** The two jersey colours, kept apart so the teams never look alike. */
private fun rinkColors(game: Game): Pair<Color, Color> {
    fun rgb(hex: String) = colorFromHex(hex, Color(0.3f, 0.3f, 0.3f))
    fun distance(a: Color, b: Color): Float {
        val dr = a.red - b.red
        val dg = a.green - b.green
        val db = a.blue - b.blue
        return sqrt(dr * dr + dg * dg + db * db)
    }
    val away = rgb(game.away.team.colorHex)
    val home = listOf(game.home.team.colorHex, game.home.team.altColorHex).map(::rgb).firstOrNull { distance(it, away) > 0.4f }
        ?: rgb(game.home.team.altColorHex)
    return away to home
}

/**
 * A top-down hockey rink for live hockey games (port of HockeyRink.swift). It follows the play-by-play: every shot, save,
 * miss, block, hit, takeaway, giveaway and penalty ESPN reports is shown where it happened, with five skaters and a goalie per
 * team gathering around the puck. A goal also rings the net red. The ice is stretched to fill the width while the skaters, puck
 * and circles stay round. [plays] are the latest plays, newest first.
 */
@Composable
fun HockeyRink(game: Game, plays: List<PlayItem>, modifier: Modifier = Modifier, height: Dp = 126.dp) {
    val player = remember(game.id) { ActionPlayer(Offset(100f, 42.5f)) }
    LaunchedEffect(game.id, plays.firstOrNull()?.id) { player.ingest(plays, Sport.HOCKEY, game.away.team.abbreviation) }

    // A goal that just went in: which end and when (the scoring team's net is the end it was attacking).
    var goalAwayScored by remember { mutableStateOf(true) }
    var goalStart by remember { mutableDoubleStateOf(-1e9) }
    val awayGoals = game.away.score?.toIntOrNull() ?: 0
    val homeGoals = game.home.score?.toIntOrNull() ?: 0
    var lastAway by remember(game.id) { mutableIntStateOf(awayGoals) }
    var lastHome by remember(game.id) { mutableIntStateOf(homeGoals) }
    LaunchedEffect(awayGoals, homeGoals) {
        if (awayGoals > lastAway) { goalAwayScored = true; goalStart = nowSeconds() }
        if (homeGoals > lastHome) { goalAwayScored = false; goalStart = nowSeconds() }
        lastAway = awayGoals
        lastHome = homeGoals
    }
    var breakChangedAt by remember { mutableDoubleStateOf(-1e9) }
    var lastBreak by remember { mutableStateOf(game.isBreak) }
    LaunchedEffect(game.isBreak) {
        if (game.isBreak != lastBreak) breakChangedAt = nowSeconds()
        lastBreak = game.isBreak
    }

    val colors = remember(game.away.team.colorHex, game.home.team.colorHex) { rinkColors(game) }
    val measurer = rememberTextMeasurer()
    val clock = rememberFrameClock()
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .border(2.dp, HockeyBlue.copy(alpha = 0.6f), shape)
            .semantics { contentDescription = "Hockey rink" },
    ) {
        Canvas(Modifier.matchParentSize()) {
            val now = clock.value
            drawRink(
                player = player, now = now, away = colors.first, home = colors.second, measurer = measurer,
                breakExit = breakExit(game.isBreak, breakChangedAt, now),
                goalAge = now - goalStart, goalAtRightNet = player.attackRight(goalAwayScored),
            )
        }
        // The GOAL banner scrolls across the top of the rink when a new goal arrives.
        ScoreBannerOverlay(game, plays, GoalWord, Modifier.align(Alignment.TopCenter)) { it.isGoal() }
    }
}

private fun DrawScope.drawRink(
    player: ActionPlayer, now: Double, away: Color, home: Color, measurer: TextMeasurer, breakExit: Double,
    goalAge: Double, goalAtRightNet: Boolean,
) {
    // The rink is 200 ft by 85 ft. The ice is drawn at the height's scale in a narrower space and stretched sideways to fill the
    // width; the skaters, puck and circles are drawn on the real canvas so they stay round.
    val s = size.height / 85f
    val stretch = size.width / (200f * s)
    fun p(x: Float, y: Float) = Offset(x * s, y * s)
    fun pa(x: Float, y: Float) = Offset(x * s * stretch, y * s)

    withTransform({ scale(stretch, 1f, pivot = Offset.Zero) }) {
        // Ice, with a soft sheen sliding across it.
        drawRect(HockeyBlue.copy(alpha = 0.75f))
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color.White, HockeyIce, HockeyIceDeep), start = p(0f, 0f), end = p(200f, 85f)),
            topLeft = Offset.Zero, size = Size(200 * s, 85 * s), cornerRadius = CornerRadius(28 * s),
        )
        val shine = ((now * 0.2) % 1.6 - 0.3).toFloat()
        drawRect(
            brush = Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.5f), Color.Transparent),
                startX = p(shine * 200 - 20, 0f).x, endX = p(shine * 200 + 20, 0f).x),
            topLeft = p(shine * 200 - 20, 0f), size = Size(40 * s, 85 * s),
        )
        // Red centre line, blue lines and red goal lines.
        drawRect(HockeyRed.copy(alpha = 0.85f), p(99f, 0f), Size(2 * s, 85 * s))
        for (x in listOf(75f, 125f)) drawRect(HockeyBlue.copy(alpha = 0.85f), p(x - 0.5f, 0f), Size(1.6f * s, 85 * s))
        for (x in listOf(11f, 189f)) drawRect(HockeyRed.copy(alpha = 0.85f), p(x, 6f), Size(0.9f * s, 73 * s))
    }

    // Faceoff circles and dots, creases and nets (round, on the real canvas).
    fun circle(x: Float, y: Float, r: Float, color: Color) = drawCircle(color, r * s, pa(x, y), style = Stroke(px(1.1f)))
    circle(100f, 42.5f, 15f, HockeyBlue.copy(alpha = 0.7f))
    for ((x, y) in listOf(31f to 20.5f, 31f to 64.5f, 169f to 20.5f, 169f to 64.5f)) circle(x, y, 15f, HockeyRed.copy(alpha = 0.7f))
    for ((x, y) in listOf(80f to 20.5f, 80f to 64.5f, 120f to 20.5f, 120f to 64.5f)) drawCircle(HockeyRed.copy(alpha = 0.8f), s, pa(x, y))
    for (isRight in listOf(false, true)) {
        val goalX = if (isRight) 189f else 11f
        val c = pa(goalX, 42.5f)
        val r = 6 * s
        val crease = Path().apply {
            moveTo(c.x, c.y - r)
            arcTo(androidx.compose.ui.geometry.Rect(c.x - r, c.y - r, c.x + r, c.y + r), if (isRight) 270f else -90f, if (isRight) -180f else 180f, false)
            close()
        }
        drawPath(crease, HockeyBlue.copy(alpha = 0.25f))
        drawPath(crease, HockeyRed.copy(alpha = 0.9f), style = Stroke(px(1.2f)))
        drawRect(HockeyRed, Offset(pa(if (isRight) goalX else goalX - 4, 0f).x, pa(0f, 40.5f).y), Size(4 * s, 4 * s))
    }

    drawRinkAction(player.frame(now), ::pa, away, home, now, breakExit, measurer)

    // A real goal: a red ring spreads from the net.
    if (goalAge in 0.0..2.2) {
        val k = (goalAge / 2.2).toFloat()
        val center = pa(if (goalAtRightNet) 189f else 11f, 42.5f)
        drawCircle(HockeyRed.copy(alpha = 1 - k), px(8f) + k * px(40f), center, style = Stroke(px(3f)))
    }
}

private fun DrawScope.drawRinkAction(
    frame: ActionFrame, p: (Float, Float) -> Offset, away: Color, home: Color, t: Double, breakExit: Double, measurer: TextMeasurer,
) {
    val focus = ActionLayout.focus(frame)
    val event = frame.current
    val toPossession = event?.possessionAway ?: frame.rest.possessionAway
    val toAttack = event?.attackRight ?: frame.rest.attackRight
    // Skaters ease from the old arrangement to the new one in the first part of a play.
    val k = (if (event == null) 1.0 else ease(frame.progress / 0.45)).toFloat()
    fun layout(possessionAway: Boolean, attackRight: Boolean): Pair<List<Offset>, List<Offset>> {
        val (offense, defense) = ActionLayout.positions(focus, attackRight, RinkOffense, RinkDefense, 8f, 6f, 192f, 79f)
        return if (possessionAway) offense to defense else defense to offense
    }
    val from = layout(frame.rest.possessionAway, frame.rest.attackRight)
    val to = layout(toPossession, toAttack)

    fun skater(isAway: Boolean, i: Int): Offset {
        val a = if (isAway) from.first[i] else from.second[i]
        val b = if (isAway) to.first[i] else to.second[i]
        val wx = (sin(t * 1.6 + i * 1.7 + if (isAway) 0.0 else 1.1) * 2.5).toFloat()
        val wy = (kotlin.math.cos(t * 1.3 + i * 1.1) * 2.2).toFloat()
        return Offset(a.x + (b.x - a.x) * k + wx, a.y + (b.y - a.y) * k + wy)
    }
    val exit = breakExit.toFloat()
    for (isAway in listOf(false, true)) {
        val color = if (isAway) away else home
        for (i in 0 until 5) {
            val q = skater(isAway, i)
            var c = p(q.x, q.y)
            c = Offset(c.x + (p(if (isAway) -10f else 210f, 0f).x - c.x) * exit, c.y)
            drawCircle(color, px(5f), c)
            drawCircle(Color.White, px(5f), c, style = Stroke(px(1.6f)))
        }
    }

    // The puck carrier is ringed.
    val carrierAway = if (k > 0.5f) toPossession else frame.rest.possessionAway
    val carrier = skater(carrierAway, 0)
    var puck = Offset(carrier.x + if (toAttack) 3f else -3f, carrier.y + 1.5f)

    val goalieOffset = HashMap<Boolean, Float>()
    fun netX(right: Boolean) = if (right) 189f else 11f
    data class Badge(val text: String, val at: Offset, val color: Color, val opacity: Float)
    val badges = mutableListOf<Badge>()
    data class Ring(val center: Offset, val radius: Float, val color: Color)
    val rings = mutableListOf<Ring>()
    var shotLine: Pair<Offset, Offset>? = null
    var redLight: Offset? = null

    if (event != null) {
        val point = event.point ?: focus
        val attackRight = event.attackRight
        val net = Offset(netX(attackRight), 42.5f + ((point.y - 42.5f) * 0.08f).coerceIn(-3f, 3f))
        val shotLike = event.kind in setOf(ActionKind.GOAL, ActionKind.SHOT, ActionKind.MISS, ActionKind.BLOCK)
        if (shotLike) {
            val flight = ease((frame.progress - 0.3) / 0.4).toFloat()
            val target = when (event.kind) {
                ActionKind.MISS -> Offset(net.x + if (attackRight) 6f else -6f, net.y + if (point.y >= 42.5f) 14f else -14f)
                ActionKind.BLOCK -> Offset(point.x + (net.x - point.x) * 0.5f, point.y + (net.y - point.y) * 0.5f)
                else -> net
            }
            puck = Offset(point.x + (target.x - point.x) * flight, point.y + (target.y - point.y) * flight)
            if (event.kind == ActionKind.SHOT) goalieOffset[attackRight] = (puck.y - 42.5f) * 0.5f * flight
            val label = when (event.kind) {
                ActionKind.MISS -> "MISS"
                ActionKind.BLOCK -> "BLOCKED"
                else -> null
            }
            if (label != null && frame.progress > 0.65) {
                val fade = (minOf(1.0, (frame.progress - 0.65) / 0.1) * if (frame.progress > 0.88) (1 - frame.progress) / 0.12 else 1.0).toFloat()
                badges += Badge(label, p(target.x + if (attackRight) -34f else 34f, target.y + 16f), HockeyBlue, fade)
            }
            // A shot's path is a dashed line while it's on its way.
            if (flight > 0f && flight < 1f) shotLine = p(point.x, point.y) to p(puck.x, puck.y)
            if (event.kind == ActionKind.GOAL && flight >= 1f) redLight = p(net.x, net.y)
        } else {
            val label = when (event.kind) {
                ActionKind.HIT -> "HIT"
                ActionKind.TAKEAWAY -> "TAKEAWAY"
                ActionKind.GIVEAWAY -> "GIVEAWAY"
                ActionKind.PENALTY -> "PENALTY"
                else -> null
            }
            val c = p(point.x, point.y)
            val team = when (event.isAway) {
                true -> away
                false -> home
                null -> HockeyRed
            }
            if (event.kind in setOf(ActionKind.HIT, ActionKind.TAKEAWAY, ActionKind.GIVEAWAY)) {
                rings += Ring(c, (frame.progress * px(20f) + px(4f)).toFloat(), team.copy(alpha = (1 - frame.progress).toFloat().coerceIn(0f, 1f)))
            }
            if (label != null) {
                val fade = (minOf(1.0, frame.progress / 0.15) * if (frame.progress > 0.85) (1 - frame.progress) / 0.15 else 1.0).toFloat()
                badges += Badge(label, Offset(c.x, c.y - px(14f)), if (event.kind == ActionKind.PENALTY) PenaltyOrange else HockeyBlue, fade)
            }
        }
    }

    // Goalies at the two nets: they track the action a little, and dive on a save. The away team defends the left net.
    for (isAway in listOf(false, true)) {
        val right = !isAway
        val wander = ((focus.y - 42.5f) * 0.2f).coerceIn(-6f, 6f)
        val dive = goalieOffset[right] ?: 0f
        var g = p(if (right) 195f else 5f, 42.5f + wander + dive + (sin(t * 2) * 1.5).toFloat())
        g = Offset(g.x + (p(if (isAway) -10f else 210f, 0f).x - g.x) * exit, g.y)
        drawCircle(if (isAway) away else home, px(5f), g)
        drawCircle(Color.Black.copy(alpha = 0.7f), px(5f), g, style = Stroke(px(1.4f)))
    }

    // During a break the puck, ring and labels fade out with the players.
    val alpha = 1f - exit
    if (alpha <= 0f) return
    shotLine?.let { (a, b) ->
        drawLine(
            HockeyBlue.copy(alpha = 0.6f * alpha), a, b, strokeWidth = px(1.4f), cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(px(3f), px(4f)), (-t * 14).toFloat()),
        )
    }
    redLight?.let {
        val pulse = (0.5 + 0.5 * sin(t * 14)).toFloat()
        drawCircle(HockeyRed.copy(alpha = (0.35f + 0.4f * pulse) * alpha), px(9f), it)
    }
    val c = p(carrier.x, carrier.y)
    drawCircle(Color.Yellow.copy(alpha = 0.85f * alpha), px(8f) + (sin(t * 6) * px(1.2f)).toFloat(), c, style = Stroke(px(1.5f)))
    drawCircle(Color.Black.copy(alpha = alpha), px(3.5f), p(puck.x, puck.y))
    rings.forEach { drawCircle(it.color.copy(alpha = it.color.alpha * alpha), it.radius, it.center, style = Stroke(px(3f))) }
    badges.forEach { drawActionBadge(measurer, it.text, it.at, it.color, it.opacity.coerceIn(0f, 1f) * alpha) }
}
