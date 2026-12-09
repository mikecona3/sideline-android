package com.michaelconaway.sideline.ui.components.live

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import com.michaelconaway.sideline.data.model.PlayItem
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** What a football play looks like, for the players' movement. */
enum class FootballPlayKind {
    RUN, PASS, SACK, KICKOFF, PUNT, FIELD_GOAL, OTHER;

    companion object {
        fun of(play: PlayItem): FootballPlayKind {
            val type = (play.typeText ?: "").lowercase()
            val text = "$type ${play.text}".lowercase()
            // A touchdown's text mentions the extra point, so only the play's own type counts for kicks at the goal posts.
            return when {
                "kicks off" in text || "kickoff" in text -> KICKOFF
                "punt" in text -> PUNT
                "field goal" in type || "extra point" in type -> FIELD_GOAL
                "sack" in text -> SACK
                "pass" in text || "incomplete" in text -> PASS
                "rush" in text || " run " in text || "scramble" in text -> RUN
                else -> OTHER
            }
        }
    }
}

private class Spot(val depth: Double, val lane: Double)

// Offense, in order: 5 linemen, tight end, 2 wide receivers (the first is the target), slot, QB, RB.
private val OffenseSpots = listOf(
    Spot(0.8, -0.30), Spot(0.8, -0.15), Spot(0.8, 0.0), Spot(0.8, 0.15), Spot(0.8, 0.30), Spot(0.8, 0.46),
    Spot(0.8, -0.88), Spot(0.8, 0.88), Spot(2.0, -0.64), Spot(5.0, 0.0), Spot(7.5, 0.2),
)

// Defense: 4 linemen, 3 linebackers, 2 corners, 2 safeties.
private val DefenseSpots = listOf(
    Spot(1.2, -0.225), Spot(1.2, -0.075), Spot(1.2, 0.075), Spot(1.2, 0.225),
    Spot(4.0, -0.3), Spot(4.0, 0.0), Spot(4.0, 0.3),
    Spot(2.5, -0.88), Spot(2.5, 0.88),
    Spot(9.0, -0.35), Spot(9.0, 0.35),
)

private val FootballBrown = Color(0.55f, 0.29f, 0.11f)

/**
 * The 22 players on the field as dots in team colours (port of FootballPlayers.swift). ESPN doesn't track players, so this is a
 * believable formation around the ball: the offense behind the line of scrimmage, the defense in front. When a play comes in the
 * players act it out (a run, a pass with the ball in the air, a sack, a kick) and settle back.
 *
 * [ball] runs 0..100 from the away goal line. [playStart] and [now] are seconds on [nowSeconds]'s clock.
 */
fun DrawScope.drawFootballPlayers(
    ball: Double,
    attacksRight: Boolean,
    offenseColor: Color,
    defenseColor: Color,
    playKind: FootballPlayKind?,
    playStart: Double,
    now: Double,
    breakExit: Double,
) {
    val yard = size.width / 120f
    val d = if (attacksRight) 1.0 else -1.0
    val ballX = (10 + ball) * yard
    val midY = size.height / 2f
    val kind = playKind ?: FootballPlayKind.OTHER

    // How far into the play it is: (amount 0..1 that eases back to 0 as it settles, progress 0..1 through the play).
    val (amount, progress) = run {
        val t = now - playStart
        if (playKind == null || t < 0) return@run 0.0 to 0.0
        // Passes and kicks take a little longer, so the ball's flight reads smoothly.
        val length = if (kind in setOf(FootballPlayKind.PASS, FootballPlayKind.PUNT, FootballPlayKind.KICKOFF, FootballPlayKind.FIELD_GOAL)) 2.2 else 1.6
        val settle = 0.9
        when {
            t < length -> 1.0 to t / length
            t < length + settle -> (1 - (t - length) / settle) to 1.0
            else -> 0.0 to 1.0
        }
    }

    /** Where a player is at moment [at] in the play (0..1); defaults to now. */
    fun point(spot: Spot, offense: Boolean, index: Int, at: Double = progress): Offset {
        val p = ease(at)
        // Yards along the direction of play. The formation is spread out (2x) so the dots don't pile up on a small field.
        var along = (if (offense) -spot.depth else spot.depth) * 2
        var lane = spot.lane
        // A little life while they wait for the snap.
        val phase = index * 1.7 + if (offense) 0.0 else 2.3
        val dy = sin(now * 1.6 + phase) * 0.9
        val dx = cos(now * 1.3 + phase) * 0.5
        when {
            kind == FootballPlayKind.PASS && offense -> {
                if (index == 9) along -= 2.5 * ease(p * 2) * amount // QB drops back
                if (index == 6 || index == 7 || index == 8) along += 14 * p * amount // receivers run routes
                if (index == 6) lane += 0.25 * p * amount
            }
            kind == FootballPlayKind.PASS -> {
                if (index >= 7) along += 10 * p * amount // coverage follows
                if (index in 4..6) along += 3 * p * amount
            }
            kind == FootballPlayKind.RUN && offense -> {
                if (index == 10) { along += 13.5 * max(0.0, p - 0.15) * amount; lane -= 0.2 * p * amount } // back takes it
                if (index <= 5) along += 1.8 * p * amount
            }
            kind == FootballPlayKind.RUN -> if (index <= 6) along -= 2.0 * p * amount // defense closes in
            kind == FootballPlayKind.SACK && offense -> if (index == 9) along -= 3 * p * amount
            kind == FootballPlayKind.SACK -> if (index <= 3) along -= 6 * p * amount
            else -> Unit
        }
        // Keep everyone on the field, even near a goal line.
        val x = (ballX + d * along * yard + px(dx)).toFloat().coerceIn(px(5f), size.width - px(5f))
        return Offset(x, (midY + lane * (size.height / 2) + px(dy)).toFloat())
    }

    /** A dot, walked toward its team's side of the field during a break. */
    fun dot(at: Offset, color: Color, isAway: Boolean) {
        val exitX = if (isAway) -px(10f) else size.width + px(10f)
        val c = Offset(at.x + (exitX - at.x) * breakExit.toFloat(), at.y)
        val r = px(3.6f)
        drawCircle(color, r, c)
        drawCircle(Color.White, r, c, style = Stroke(px(1.3f)))
    }

    DefenseSpots.forEachIndexed { i, spot -> dot(point(spot, offense = false, index = i), defenseColor, isAway = !attacksRight) }
    OffenseSpots.forEachIndexed { i, spot -> dot(point(spot, offense = true, index = i), offenseColor, isAway = attacksRight) }

    // The football. At rest it sits just ahead of the line of scrimmage, tilted toward the end zone being attacked. During a
    // play it goes to whoever has it: the QB and then the receiver on a pass (spinning through the air), the back on a run,
    // and up and over the field on a kick.
    val r = progress
    val spin = if (attacksRight) 1.0 else -1.0
    val restAngle = 18.0 * -spin
    val rest = Offset((ballX + d * px(18f)).toFloat().coerceIn(px(8f), size.width - px(8f)), midY)
    var ballPoint = rest
    var ballAngle = restAngle
    if (amount > 0) {
        fun pickedUp(target: Offset): Offset {
            val k = ease(r / 0.2).toFloat()
            return Offset(rest.x + (target.x - rest.x) * k, rest.y + (target.y - rest.y) * k)
        }
        val path: Offset? = when (kind) {
            FootballPlayKind.PASS -> {
                // Picked up by the QB, released at 25% and thrown to the (moving) receiver.
                val qbNow = point(OffenseSpots[9], true, 9, r)
                val held = if (r < 0.25) qbNow else point(OffenseSpots[9], true, 9, 0.25)
                val receiver = point(OffenseSpots[6], true, 6, r)
                val flight = ease((r - 0.25) / 0.5)
                val thrown = Offset(
                    held.x + (receiver.x - held.x) * flight.toFloat(),
                    held.y + (receiver.y - held.y) * flight.toFloat() - (sin(flight * PI) * px(14f)).toFloat(),
                )
                ballAngle = restAngle + flight * 360 * 3 * spin
                pickedUp(thrown)
            }
            FootballPlayKind.RUN -> pickedUp(point(OffenseSpots[10], true, 10, r))
            FootballPlayKind.SACK -> pickedUp(point(OffenseSpots[9], true, 9, r))
            FootballPlayKind.PUNT, FootballPlayKind.KICKOFF, FootballPlayKind.FIELD_GOAL -> {
                // Up and over: along the field while the height rises and falls, tumbling as it goes.
                val distance = if (kind == FootballPlayKind.KICKOFF) 55 else 38
                val endX = if (kind == FootballPlayKind.FIELD_GOAL) {
                    if (attacksRight) 113 * yard else 7 * yard
                } else {
                    (rest.x + d * distance * yard).toFloat().coerceIn(px(8f), size.width - px(8f))
                }
                val height = px(if (kind == FootballPlayKind.FIELD_GOAL) 26f else if (kind == FootballPlayKind.KICKOFF) 36f else 32f)
                val t = ((r - 0.05) / 0.8).coerceIn(0.0, 1.0)
                val eased = 1 - (1 - t).pow(1.4)
                ballAngle = restAngle + t * 360 * 2 * spin
                Offset(rest.x + (endX - rest.x) * eased.toFloat(), midY - (sin(t * PI) * height).toFloat())
            }
            FootballPlayKind.OTHER -> null
        }
        if (path != null) {
            // As the play settles, the ball returns to rest.
            val a = amount.toFloat()
            ballPoint = Offset(rest.x + (path.x - rest.x) * a, rest.y + (path.y - rest.y) * a)
        }
    }
    drawFootball(ballPoint, ballAngle.toFloat(), alpha = (1 - breakExit).toFloat())
}

/** The football: brown, with white laces and stripes, rotated to [degrees]. */
private fun DrawScope.drawFootball(center: Offset, degrees: Float, alpha: Float) {
    if (alpha <= 0f) return
    val w = px(14f)
    translate(center.x, center.y) {
        rotate(degrees, pivot = Offset.Zero) {
            val shape = Path().apply {
                moveTo(-w, 0f)
                quadraticTo(0f, -w, w, 0f)
                quadraticTo(0f, w, -w, 0f)
                close()
            }
            // Soft shadow under the ball.
            translate(0f, px(1f)) { drawPath(shape, Color.Black.copy(alpha = 0.3f * alpha)) }
            drawPath(shape, FootballBrown.copy(alpha = alpha))
            drawPath(shape, Color.White.copy(alpha = 0.9f * alpha), style = Stroke(px(1f)))
            val marks = Color.White.copy(alpha = 0.95f * alpha)
            val stroke = px(0.9f)
            for (x in listOf(-8f, 8f)) drawLine(marks, Offset(px(x), -px(3.2f)), Offset(px(x), px(3.2f)), stroke)
            drawLine(marks, Offset(-px(4.5f), 0f), Offset(px(4.5f), 0f), stroke)
            for (x in listOf(-2.5f, 0f, 2.5f)) drawLine(marks, Offset(px(x), -px(1.6f)), Offset(px(x), px(1.6f)), stroke)
        }
    }
}
