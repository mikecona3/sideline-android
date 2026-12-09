package com.michaelconaway.sideline.ui.components.live

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.PlayItem
import com.michaelconaway.sideline.data.model.Sport
import com.michaelconaway.sideline.ui.theme.colorFromHex
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private val Hardwood = Color(0.82f, 0.62f, 0.38f)
private val BallOrange = Color(0.96f, 0.46f, 0.10f)
private val RimOrange = Color(1.0f, 0.42f, 0.1f)
private val BasketballNavy = Color(0.078f, 0.129f, 0.239f)
private val BasketballSky = Color(0.357f, 0.655f, 0.898f)
private val TurnoverRed = Color(0.75f, 0.15f, 0.15f)
private val FoulOrange = Color(0.85f, 0.55f, 0.0f)

private val CourtOffense = listOf(Offset(0f, 0f), Offset(9f, -12f), Offset(9f, 12f), Offset(-8f, -9f), Offset(-8f, 9f))
private val CourtDefense = listOf(Offset(6f, -6f), Offset(6f, 6f), Offset(13f, -14f), Offset(13f, 14f), Offset(15f, 0f))

private fun Color.luminance() = 0.299f * red + 0.587f * green + 0.114f * blue
private fun Color.distanceTo(o: Color): Float {
    val dr = red - o.red
    val dg = green - o.green
    val db = blue - o.blue
    return sqrt(dr * dr + dg * dg + db * db)
}
private fun Color.mix(other: Color, amount: Float) = lerp(this, other, amount)

/** The two floor colours, picked so they don't look alike and aren't too pale or too dark for the white lines. */
private fun courtColors(game: Game): Pair<Color, Color> {
    fun usableFloor(c: Color) = c.luminance() in 0.16f..0.72f
    fun usable(primary: Color, alternate: Color): Color = when {
        usableFloor(primary) -> primary
        usableFloor(alternate) -> alternate
        primary.luminance() > 0.5f -> primary.mix(Color.Black, 0.4f)
        else -> primary.mix(Color.White, 0.35f)
    }
    val grey = Color(0.3f, 0.3f, 0.3f)
    val awayPick = usable(colorFromHex(game.away.team.colorHex, grey), colorFromHex(game.away.team.altColorHex, grey))
    val primary = colorFromHex(game.home.team.colorHex, grey)
    val alternate = colorFromHex(game.home.team.altColorHex, grey)
    val options = listOf(
        usable(primary, alternate), alternate, primary.mix(Color.White, 0.45f), primary.mix(Color.Black, 0.45f), awayPick.mix(Color.White, 0.5f),
    )
    val homePick = options.firstOrNull { it.distanceTo(awayPick) > 0.4f } ?: options.maxBy { it.distanceTo(awayPick) }
    return awayPick to homePick
}

/**
 * A top-down basketball court for live basketball games (port of BasketballCourt.swift). Each half is painted in its team's
 * colour, and it follows the play-by-play: players gather around the ball, the handler is ringed, shots arc at the rim (with
 * sparks when they drop, or a MISS / BLOCK label), and a "+2" or "+3" pops out of the rim on a real score. The floor is stretched
 * to fill the width while the players, ball, hoops and circles stay round. [plays] are the latest plays, newest first.
 */
@Composable
fun BasketballCourt(game: Game, plays: List<PlayItem>, modifier: Modifier = Modifier, height: Dp = 126.dp) {
    val player = remember(game.id) { ActionPlayer(Offset(47f, 25f)) }
    LaunchedEffect(game.id, plays.firstOrNull()?.id) { player.ingest(plays, Sport.BASKETBALL, game.away.team.abbreviation) }

    // A basket that just went in: which end, how many points, and when.
    var scoreAtRight by remember { mutableStateOf(true) }
    var scorePoints by remember { mutableIntStateOf(2) }
    var scoreStart by remember { mutableDoubleStateOf(-1e9) }
    val awayPoints = game.away.score?.toIntOrNull() ?: 0
    val homePoints = game.home.score?.toIntOrNull() ?: 0
    var lastAway by remember(game.id) { mutableIntStateOf(awayPoints) }
    var lastHome by remember(game.id) { mutableIntStateOf(homePoints) }
    LaunchedEffect(awayPoints, homePoints) {
        if (awayPoints > lastAway) { scoreAtRight = player.attackRight(true); scorePoints = awayPoints - lastAway; scoreStart = nowSeconds() }
        if (homePoints > lastHome) { scoreAtRight = player.attackRight(false); scorePoints = homePoints - lastHome; scoreStart = nowSeconds() }
        lastAway = awayPoints
        lastHome = homePoints
    }
    var breakChangedAt by remember { mutableDoubleStateOf(-1e9) }
    var lastBreak by remember { mutableStateOf(game.isBreak) }
    LaunchedEffect(game.isBreak) {
        if (game.isBreak != lastBreak) breakChangedAt = nowSeconds()
        lastBreak = game.isBreak
    }

    val colors = remember(game.away.team.colorHex, game.home.team.colorHex) { courtColors(game) }
    val measurer = rememberTextMeasurer()
    val clock = rememberFrameClock()
    val shape = RoundedCornerShape(12.dp)

    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .border(1.5.dp, Color.White.copy(alpha = 0.5f), shape)
            .semantics { contentDescription = "Basketball court" },
    ) {
        val now = clock.value
        val court = CourtScene(this, colors.first, colors.second)
        court.drawSurface(now)
        court.drawRoundLines()
        court.drawHoops()
        court.drawAction(player.frame(now), now, breakExit(game.isBreak, breakChangedAt, now), measurer)
        court.drawScoreBurst(now - scoreStart, scoreAtRight, scorePoints, measurer)
    }
}

/** One frame of the court. Feet on a 94 x 50 ft court; the floor is drawn unstretched and scaled sideways to fill the width. */
private class CourtScene(val ds: DrawScope, val away: Color, val home: Color) {
    private val margin = with(ds) { px(5f) }
    private val s = (ds.size.height - margin * 2) / 50f
    private val stretch = ds.size.width / (94 * s + margin * 2)
    private val spaceWidth = ds.size.width / stretch
    private val originX = (spaceWidth - 94 * s) / 2
    private val originY = (ds.size.height - 50 * s) / 2
    private val leftRimX = 6.5f
    private val rightRimX = 87.5f

    /** A point in feet: in the unstretched floor space ([surface]) or on the real canvas (players, ball, hoops, circles). */
    fun p(x: Float, y: Float, surface: Boolean = false) = Offset((originX + x * s) * if (surface) 1f else stretch, originY + y * s)
    private fun box(x: Float, y: Float, w: Float, h: Float) = Rect(originX + x * s, originY + y * s, originX + (x + w) * s, originY + (y + h) * s)

    fun drawSurface(t: Double) = with(ds) {
        withTransform({ scale(stretch, 1f, pivot = Offset.Zero) }) {
            // The arena floor behind each baseline in the team's colour.
            val half = spaceWidth / 2
            drawRect(Brush.horizontalGradient(listOf(away.mix(Color.Black, 0.3f), away), 0f, half), Offset.Zero, Size(half, size.height))
            drawRect(Brush.horizontalGradient(listOf(home, home.mix(Color.Black, 0.3f)), half, spaceWidth), Offset(half, 0f), Size(half, size.height))
            // The hardwood: planks running the length of the court, each a slightly different tone, with grain.
            val court = box(0f, 0f, 94f, 50f)
            drawRect(Hardwood, court.topLeft, court.size)
            val planks = 12
            val plankH = court.height / planks
            val tones = listOf(0f, 0.05f, 0.02f, 0.07f, 0.03f, 0.06f)
            for (i in 0 until planks) {
                val top = court.top + i * plankH
                drawRect(Color.Black.copy(alpha = tones[i % tones.size]), Offset(court.left, top), Size(court.width, plankH))
                drawLine(Color.Black.copy(alpha = 0.10f), Offset(court.left, top + plankH), Offset(court.right, top + plankH), px(0.6f))
                for (g in 0 until 4) {
                    val gx = court.left + ((i * 37 + g * 61) % 100) / 100f * (court.width - px(40f))
                    drawLine(Color.Black.copy(alpha = 0.06f), Offset(gx, top + plankH / 2), Offset(gx + px(28f), top + plankH / 2 + 0.4f), px(0.6f))
                }
            }
            // A hint of each team's colour across its half, and the painted keys.
            box(0f, 0f, 47f, 50f).let { drawRect(away.copy(alpha = 0.14f), it.topLeft, it.size) }
            box(47f, 0f, 47f, 50f).let { drawRect(home.copy(alpha = 0.14f), it.topLeft, it.size) }
            box(0f, 17f, 19f, 16f).let { drawRect(away.mix(Color.Black, 0.12f), it.topLeft, it.size) }
            box(75f, 17f, 19f, 16f).let { drawRect(home.mix(Color.Black, 0.12f), it.topLeft, it.size) }
            // A soft slanted glare.
            drawRect(
                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.12f), Color.Transparent, Color.White.copy(alpha = 0.05f)),
                    start = court.topLeft, end = Offset(court.center.x, court.bottom)),
                court.topLeft, court.size,
            )
            // Straight lines: the boundary, half-court line, keys and the marks along them.
            val white = Color.White.copy(alpha = 0.95f)
            val line = Stroke(px(1.4f))
            drawRect(white, court.topLeft, court.size, style = line)
            drawLine(white, p(47f, 0f, true), p(47f, 50f, true), px(1.4f))
            for (mirror in listOf(false, true)) {
                fun x(feet: Float) = if (mirror) 94 - feet else feet
                box(minOf(x(0f), x(19f)), 17f, 19f, 16f).let { drawRect(white, it.topLeft, it.size, style = line) }
                for (feet in listOf(7f, 8f, 11f, 14f)) for (sideY in listOf(17f, 33f)) {
                    val inward = if (sideY == 17f) 1.2f else -1.2f
                    drawLine(white, p(x(feet), sideY, true), p(x(feet), sideY + inward, true), px(1.4f))
                }
            }
            // A soft band of light sweeping across.
            val center = (((t * 0.22) % 1.6) - 0.3).toFloat() * spaceWidth
            drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.13f), Color.Transparent), center - px(40f), center + px(40f)),
                Offset(center - px(40f), 0f), Size(px(80f), size.height),
            )
        }
    }

    /** The centre circle, three-point arcs, free-throw circles and the arcs under the rims, drawn round on the real canvas. */
    fun drawRoundLines() = with(ds) {
        val center = p(47f, 25f)
        val r6 = 6 * s
        drawArc(away.copy(alpha = 0.85f), 90f, 180f, true, Offset(center.x - r6, center.y - r6), Size(r6 * 2, r6 * 2))
        drawArc(home.copy(alpha = 0.85f), -90f, 180f, true, Offset(center.x - r6, center.y - r6), Size(r6 * 2, r6 * 2))
        val white = Color.White.copy(alpha = 0.95f)
        val line = Stroke(px(1.4f))
        drawCircle(white, r6, center, style = line)
        drawCircle(white, 2 * s, center, style = line)
        val solid = Path()
        val dashed = Path()
        for (mirror in listOf(false, true)) {
            fun x(feet: Float) = if (mirror) 94 - feet else feet
            val dir = if (mirror) -1f else 1f
            // Three-point line: straight in the corners, then an arc around the rim.
            val threeRadius = 23.75f * s
            val angle = asin(22f / 23.75f)
            val rim = p(x(5.25f), 25f)
            val arcEndX = rim.x + dir * threeRadius * cos(angle)
            solid.moveTo(p(x(0f), 3f).x, p(0f, 3f).y); solid.lineTo(arcEndX, p(0f, 3f).y)
            solid.moveTo(p(x(0f), 47f).x, p(0f, 47f).y); solid.lineTo(arcEndX, p(0f, 47f).y)
            for (i in 0..28) {
                val a = -angle + 2 * angle * i / 28f
                val pt = Offset(rim.x + dir * threeRadius * cos(a), rim.y + threeRadius * sin(a))
                if (i == 0) solid.moveTo(pt.x, pt.y) else solid.lineTo(pt.x, pt.y)
            }
            // Free-throw circle: a solid half toward centre court, a dashed half under the key.
            val ft = p(x(19f), 25f)
            val ftRect = Rect(ft.x - r6, ft.y - r6, ft.x + r6, ft.y + r6)
            val outward = if (mirror) 180f else 0f
            solid.arcTo(ftRect, outward - 90f, 180f, true)
            dashed.arcTo(ftRect, outward + 90f, 180f, true)
            // The little arc under the rim.
            val r4 = 4 * s
            solid.arcTo(Rect(rim.x - r4, rim.y - r4, rim.x + r4, rim.y + r4), -90f, if (mirror) -180f else 180f, true)
        }
        drawPath(solid, white, style = line)
        drawPath(dashed, Color.White.copy(alpha = 0.9f), style = Stroke(px(1.4f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(px(3f), px(3f)))))
    }

    /** Big, easy-to-see hoops: a backboard line and an orange rim with a net, at each end. */
    fun drawHoops() = with(ds) {
        for (isRight in listOf(false, true)) {
            val boardX = if (isRight) 90f else 4f
            val rim = p(if (isRight) rightRimX else leftRimX, 25f)
            drawLine(Color.White, p(boardX, 20f), p(boardX, 30f), px(3.5f), cap = StrokeCap.Round)
            drawLine(Color.White.copy(alpha = 0.9f), p(boardX, 25f), Offset(rim.x + if (isRight) px(7f) else -px(7f), rim.y), px(1.6f))
            val radius = px(7f)
            drawCircle(Color.White.copy(alpha = 0.18f), radius, rim)
            for (i in -1..1) {
                drawLine(Color.White.copy(alpha = 0.55f), Offset(rim.x + i * px(3.5f), rim.y - radius + px(1f)), Offset(rim.x + i * px(1.5f), rim.y + radius - px(1f)), px(0.8f))
            }
            drawCircle(RimOrange, radius, rim, style = Stroke(px(2.8f)))
        }
    }

    fun drawAction(frame: ActionFrame, t: Double, breakExit: Double, measurer: TextMeasurer) = with(ds) {
        val focus = ActionLayout.focus(frame)
        val event = frame.current
        val toPossession = event?.possessionAway ?: frame.rest.possessionAway
        val toAttack = event?.attackRight ?: frame.rest.attackRight
        val k = (if (event == null) 1.0 else ease(frame.progress / 0.45)).toFloat()
        fun layout(possessionAway: Boolean, attackRight: Boolean): Pair<List<Offset>, List<Offset>> {
            val (offense, defense) = ActionLayout.positions(focus, attackRight, CourtOffense, CourtDefense, 4f, 4f, 90f, 46f)
            return if (possessionAway) offense to defense else defense to offense
        }
        val from = layout(frame.rest.possessionAway, frame.rest.attackRight)
        val to = layout(toPossession, toAttack)
        val exit = breakExit.toFloat()
        fun player(isAway: Boolean, i: Int): Offset {
            val a = if (isAway) from.first[i] else from.second[i]
            val b = if (isAway) to.first[i] else to.second[i]
            val phase = i * 1.3 + if (isAway) 0.0 else 2.1
            val x = a.x + (b.x - a.x) * k + (sin(t * 1.9 + phase) * 1.8).toFloat()
            // Halftime: toward their own end of the court and back the same way.
            val exitX = if (isAway) -8f else 102f
            return Offset(x + (exitX - x) * exit, a.y + (b.y - a.y) * k + (cos(t * 1.5 + phase) * 1.6).toFloat())
        }
        val alpha = 1f - exit

        // The rim being attacked glows.
        val pulse = (0.5 + 0.5 * sin(t * 6)).toFloat()
        val attackedRim = p(if (toAttack) rightRimX else leftRimX, 25f)
        drawCircle(BasketballSky.copy(alpha = (0.4f + 0.5f * pulse) * alpha), px(7f) + px(3f) * pulse, attackedRim, style = Stroke(px(2.4f)))

        // Players: a white disc with a dot in the team's colour, so they stand out on either half.
        for (isAway in listOf(false, true)) {
            val color = (if (isAway) away else home).mix(Color.Black, 0.1f)
            for (i in 0 until 5) {
                val c = p(player(isAway, i).x, player(isAway, i).y)
                drawCircle(Color.White, px(6f), c)
                drawCircle(color, px(3.6f), c)
                drawCircle(Color.Black.copy(alpha = 0.35f), px(6f), c, style = Stroke(px(0.8f)))
            }
        }
        if (alpha <= 0f) return@with

        // The ball handler is ringed.
        val handlerAway = if (k > 0.5f) toPossession else frame.rest.possessionAway
        val hp = player(handlerAway, 0).let { p(it.x, it.y) }
        drawCircle(Color.Yellow.copy(alpha = 0.9f * alpha), px(8f) + px(2f) * pulse, hp, style = Stroke(px(1.6f)))

        // The ball is dribbled by the handler, unless the play moves it.
        var ball = Offset(hp.x + px(5f), hp.y + px(3f))
        var lift = (abs(sin(t * 9)) * px(2.5f)).toFloat()
        var badge: Triple<String, Offset, Color>? = null
        var badgeFade = 0f
        var sparks: Pair<Offset, Double>? = null
        if (event != null) {
            val spot = event.point ?: focus
            val sp = p(spot.x, spot.y)
            val hoop = p(if (event.attackRight) rightRimX else leftRimX, 25f)
            badgeFade = (minOf(1.0, maxOf(0.0, frame.progress - 0.55) / 0.1) * if (frame.progress > 0.88) (1 - frame.progress) / 0.12 else 1.0).toFloat()
            when (event.kind) {
                ActionKind.SHOT, ActionKind.MISS, ActionKind.BLOCK, ActionKind.FREE_THROW -> {
                    // Up in an arc at the rim.
                    val flight = ease((frame.progress - 0.3) / 0.35).toFloat()
                    val target = when {
                        event.kind == ActionKind.MISS || (event.kind == ActionKind.FREE_THROW && !event.made) ->
                            Offset(hoop.x + if (event.attackRight) -px(9f) else px(9f), hoop.y + if (spot.y >= 25f) px(9f) else -px(9f))
                        event.kind == ActionKind.BLOCK -> Offset(sp.x + (hoop.x - sp.x) * 0.35f, sp.y + (hoop.y - sp.y) * 0.35f - px(6f))
                        else -> hoop
                    }
                    ball = Offset(sp.x + (target.x - sp.x) * flight, sp.y + (target.y - sp.y) * flight - (sin(PI * flight) * px(26f)).toFloat())
                    lift = (sin(PI * flight) * px(3.5f)).toFloat()
                    if (event.made && event.kind != ActionKind.MISS && event.kind != ActionKind.BLOCK && frame.progress > 0.65) {
                        sparks = hoop to (frame.progress - 0.65) / 0.3
                    }
                    val text = when (event.kind) {
                        ActionKind.MISS -> "MISS"
                        ActionKind.BLOCK -> "BLOCK"
                        ActionKind.FREE_THROW -> if (event.made) "FT" else "FT MISS"
                        else -> null
                    }
                    if (text != null) badge = Triple(text, Offset(sp.x, sp.y - px(24f)), BasketballNavy)
                }
                ActionKind.REBOUND -> {
                    ball = Offset(sp.x, sp.y + px(2f))
                    badge = Triple("REBOUND", Offset(sp.x, sp.y - px(24f)), BasketballNavy)
                }
                ActionKind.TURNOVER -> badge = Triple("TURNOVER", Offset(hp.x, hp.y - px(24f)), TurnoverRed)
                ActionKind.FOUL -> badge = Triple("FOUL", Offset(sp.x, sp.y - px(24f)), FoulOrange)
                else -> Unit
            }
        }

        // Shadow, then the ball with a seam.
        drawOval(Color.Black.copy(alpha = 0.28f * alpha), Offset(ball.x - px(4f), ball.y + px(2f)), Size(px(8f), px(3f)))
        val radius = px(4f) + lift * 0.5f
        val bc = Offset(ball.x, ball.y - lift)
        drawCircle(BallOrange.copy(alpha = alpha), radius, bc)
        drawCircle(Color.Black.copy(alpha = 0.75f * alpha), radius, bc, style = Stroke(px(1f)))
        drawLine(Color.Black.copy(alpha = 0.6f * alpha), Offset(bc.x - radius, bc.y), Offset(bc.x + radius, bc.y), px(0.8f))

        // A shot that drops: the rim flashes and throws sparks in the shooting team's colour.
        sparks?.let { (at, progress) ->
            if (progress < 1) {
                val color = (if (event?.isAway != false) away else home).mix(Color.White, 0.5f)
                val fade = (1 - progress).toFloat()
                for (i in 0 until 10) {
                    val a = i / 10.0 * 2 * PI
                    val dist = progress.toFloat() * px(20f)
                    drawCircle(color.copy(alpha = fade * alpha), px(2f), Offset(at.x + cos(a).toFloat() * dist, at.y + sin(a).toFloat() * dist))
                }
                drawCircle(Color.White.copy(alpha = fade * alpha), px(6f) + progress.toFloat() * px(14f), at, style = Stroke(px(2.5f)))
            }
        }
        badge?.let { (text, at, color) -> drawActionBadge(measurer, text, at, color, badgeFade.coerceIn(0f, 1f) * alpha) }
    }

    /** A real score: a basketball with "+2" or "+3" on it pops out of the rim, floats up and fades. */
    fun drawScoreBurst(age: Double, atRightHoop: Boolean, points: Int, measurer: TextMeasurer) = with(ds) {
        if (age < 0 || age >= 2.2) return@with
        val progress = age / 2.2
        val rim = p(if (atRightHoop) rightRimX else leftRimX, 25f)
        val rise = (ease(progress / 0.35) * px(6f) + progress * px(10f)).toFloat()
        val drift = (progress * px(26f)).toFloat() * if (atRightHoop) -1 else 1
        val center = Offset(rim.x + drift, rim.y - rise)
        val pop = if (progress < 0.2) ease(progress / 0.2) * 1.25 else 1.25 - 0.25 * ease((progress - 0.2) / 0.2)
        val radius = px(18f) * pop.toFloat()
        val alpha = (if (progress < 0.7) 1.0 else 1 - (progress - 0.7) / 0.3).toFloat()
        drawCircle(Color.Black.copy(alpha = 0.25f * alpha), radius, center + Offset(0f, px(2f)))
        drawCircle(BallOrange.copy(alpha = alpha), radius, center)
        drawLine(Color.Black.copy(alpha = 0.55f * alpha), Offset(center.x - radius, center.y), Offset(center.x + radius, center.y), px(1.2f))
        drawLine(Color.Black.copy(alpha = 0.55f * alpha), Offset(center.x, center.y - radius), Offset(center.x, center.y + radius), px(1.2f))
        drawCircle(Color.Black.copy(alpha = 0.8f * alpha), radius, center, style = Stroke(px(1.5f)))
        // "+2" / "+3", white with a dark edge so it reads on the orange.
        val text = "+$points"
        val fontSize = (radius * 0.95f).toSp()
        val outline = measurer.measure(text, TextStyle(color = Color.Black.copy(alpha = 0.85f), fontSize = fontSize, fontWeight = FontWeight.Black))
        val label = measurer.measure(text, TextStyle(color = Color.White, fontSize = fontSize, fontWeight = FontWeight.Black))
        val topLeft = Offset(center.x - label.size.width / 2f, center.y - label.size.height / 2f)
        for (o in listOf(Offset(-1f, 0f), Offset(1f, 0f), Offset(0f, -1f), Offset(0f, 1f))) drawText(outline, topLeft = topLeft + o * px(1f), alpha = alpha)
        drawText(label, topLeft = topLeft, alpha = alpha)
    }
}
