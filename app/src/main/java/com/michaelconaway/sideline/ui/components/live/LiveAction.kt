package com.michaelconaway.sideline.ui.components.live

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.michaelconaway.sideline.data.model.PlayItem
import com.michaelconaway.sideline.data.model.Sport

// What the basketball court and the hockey rink show while a game is live (port of LiveAction.swift). Both follow the
// play-by-play: each new play ESPN reports (a shot, a hit, a rebound, a penalty...) becomes a short animation at the spot where
// it happened, played in order. Between plays the players gather around the last spot, on the side of the team with the puck or
// ball.

/** Seconds on a steady clock, for the animations. */
fun nowSeconds(): Double = System.nanoTime() / 1_000_000_000.0

/** The current time in seconds, updated every frame while the composable is on screen (read it inside a Canvas). */
@Composable
fun rememberFrameClock(): State<Double> {
    val time = remember { mutableDoubleStateOf(nowSeconds()) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameMillis { time.doubleValue = nowSeconds() }
        }
    }
    return time
}

/** Starts and ends gently, so movement doesn't look mechanical. */
fun ease(value: Double): Double {
    val x = value.coerceIn(0.0, 1.0)
    return x * x * (3 - 2 * x)
}

/**
 * How far the teams have walked off for a break (halftime, intermission): 0 on the field, 1 gone, easing in and out over about
 * 1.6 seconds. [changedAt] is when the break started or ended (a large negative number if it was already that way).
 */
fun breakExit(isBreak: Boolean, changedAt: Double, now: Double): Double {
    val eased = ease((now - changedAt) / 1.6)
    return if (isBreak) eased else 1 - eased
}

enum class ActionKind { SHOT, MISS, BLOCK, GOAL, HIT, TAKEAWAY, GIVEAWAY, PENALTY, REBOUND, TURNOVER, FOUL, FREE_THROW }

/** One play, turned into something to draw. Positions are in feet on the whole surface (rink 200 x 85, court 94 x 50). */
data class ActionEvent(
    val id: String,
    val kind: ActionKind,
    /** The team that did it (null if ESPN doesn't say). */
    val isAway: Boolean?,
    val point: Offset?,
    /** Who has the puck or ball once this play is over (null leaves it as it was). */
    val possessionAway: Boolean?,
    /** Which way that team is attacking. */
    val attackRight: Boolean,
    val points: Int = 0,
    val made: Boolean = false,
    val duration: Double,
)

/** Where things sit when no play is being shown. */
data class ActionRest(val point: Offset, val possessionAway: Boolean, val attackRight: Boolean)

/** The play being shown right now and how far along it is (0..1). */
data class ActionFrame(val current: ActionEvent?, val progress: Double, val rest: ActionRest)

/** Queues the plays as they arrive and plays them back one after another. */
class ActionPlayer(center: Offset) {
    private val seen = HashSet<String>()
    private var started = false
    private val queue = ArrayDeque<Pair<ActionEvent, Double>>()
    private var lastEnd = 0.0
    private var lastPeriod: Int? = null
    /** Which way each team attacks right now (true = toward the right end), keyed by "is away". */
    private val attacksRight = mutableMapOf(true to true, false to false)
    private var lastShotRight = true

    var rest = ActionRest(center, possessionAway = true, attackRight = true)
        private set

    /** More than this many waiting plays and the oldest are skipped, so the picture never falls far behind. */
    private val maxQueued = 2

    /** Each play is acted out this much faster than its natural length, so the picture keeps up with the feed. */
    private val playbackSpeedUp = 0.65

    /** Pass the latest plays, newest first. Plays already there when the game first opens only set the starting spot. */
    fun ingest(plays: List<PlayItem>, sport: Sport, awayAbbreviation: String, now: Double = nowSeconds()) {
        if (plays.isEmpty()) return
        val fresh = mutableListOf<ActionEvent>()
        for (play in plays.asReversed()) {
            if (!seen.add(play.id)) continue
            val event = when (sport) {
                Sport.HOCKEY -> hockeyEvent(play, awayAbbreviation)
                Sport.BASKETBALL -> basketballEvent(play, awayAbbreviation)
                Sport.FOOTBALL -> null
            } ?: continue
            if (started) fresh += event else apply(event)
        }
        started = true

        // Skip the oldest if too many arrived at once.
        val toQueue = if (fresh.size > maxQueued) {
            fresh.take(fresh.size - maxQueued).forEach(::apply)
            fresh.takeLast(maxQueued)
        } else fresh
        for (event in toQueue) {
            val sped = event.copy(duration = event.duration * playbackSpeedUp)
            val start = maxOf(now, lastEnd)
            queue.addLast(sped to start)
            lastEnd = start + sped.duration
        }
    }

    private fun apply(event: ActionEvent) {
        rest = ActionRest(event.point ?: rest.point, event.possessionAway ?: rest.possessionAway, event.attackRight)
    }

    /** Which way a team is attacking as far as the plays so far show. */
    fun attackRight(away: Boolean): Boolean = attacksRight[away] ?: away

    fun frame(now: Double): ActionFrame {
        while (queue.isNotEmpty() && now >= queue.first().second + queue.first().first.duration) {
            apply(queue.removeFirst().first)
        }
        val first = queue.firstOrNull()
        if (first != null && now >= first.second) {
            return ActionFrame(first.first, (now - first.second) / first.first.duration, rest)
        }
        return ActionFrame(null, 0.0, rest)
    }

    // region Hockey

    private val penalties = listOf(
        "tripping", "holding", "hooking", "roughing", "fighting", "interference", "high-sticking", "delaying", "embellishment",
        "slashing", "cross", "too many", "misconduct", "penalty", "boarding", "charging", "elbowing", "kneeing", "unsportsmanlike",
    )

    private fun hockeyEvent(play: PlayItem, awayAbbreviation: String): ActionEvent? {
        val type = (play.typeText ?: "").lowercase()
        val isAway = play.teamAbbreviation?.let { it == awayAbbreviation }
        // Teams change ends every period.
        val period = play.period
        if (period != null && period != lastPeriod) {
            if (lastPeriod != null) {
                attacksRight[true] = !(attacksRight[true] ?: true)
                attacksRight[false] = !(attacksRight[false] ?: false)
            }
            lastPeriod = period
        }
        // The rink is 200 ft by 85 ft; ESPN's origin is the center.
        val point = if (play.x != null && play.y != null) Offset((100 + play.x).toFloat(), (42.5 + play.y).toFloat()) else null
        val team = isAway ?: true
        val kind = when (type) {
            "goal" -> ActionKind.GOAL
            "shot" -> ActionKind.SHOT
            "missed" -> ActionKind.MISS
            "blocked" -> ActionKind.BLOCK
            "hit" -> ActionKind.HIT
            "takeaway" -> ActionKind.TAKEAWAY
            "giveaway" -> ActionKind.GIVEAWAY
            else -> if (penalties.any { it in type }) ActionKind.PENALTY else return null
        }
        // A shot shows which end is being attacked.
        val shotLike = kind in setOf(ActionKind.GOAL, ActionKind.SHOT, ActionKind.MISS, ActionKind.BLOCK)
        if (shotLike && point != null) {
            attacksRight[team] = point.x > 100
            attacksRight[!team] = point.x <= 100
        }
        val possession = when (kind) {
            ActionKind.GOAL, ActionKind.SHOT, ActionKind.MISS, ActionKind.BLOCK, ActionKind.TAKEAWAY -> team
            ActionKind.HIT, ActionKind.GIVEAWAY -> !team
            else -> null
        }
        val duration = when (kind) {
            ActionKind.GOAL -> 2.0
            ActionKind.SHOT -> 1.4
            ActionKind.MISS, ActionKind.BLOCK -> 1.3
            ActionKind.PENALTY -> 1.5
            else -> 0.9
        }
        return ActionEvent(play.id, kind, isAway, point, possession, attacksRight[team] ?: true, made = kind == ActionKind.GOAL, duration = duration)
    }

    // endregion

    // region Basketball

    /** In the first half the home team attacks the left hoop, then the teams swap (an arbitrary but steady choice). */
    private fun homeAttacksRight(period: Int?): Boolean = (period ?: 1) in 3..4

    private fun basketballEvent(play: PlayItem, awayAbbreviation: String): ActionEvent? {
        val type = (play.typeText ?: "").lowercase()
        val isAway = play.teamAbbreviation?.let { it == awayAbbreviation }
        val team = isAway ?: true
        // College basketball swaps ends for the second half; the NBA does for the third quarter.
        val homeRight = if (play.isHalves) (play.period ?: 1) == 2 else homeAttacksRight(play.period)
        val teamAttacksRight = if (team) !homeRight else homeRight
        attacksRight[true] = !homeRight
        attacksRight[false] = homeRight

        /** ESPN's position is half a court: x across (0..50), y out from the hoop. Put it on the full court at an end. */
        fun courtPoint(attackRight: Boolean): Offset? {
            val x = play.x ?: return null
            val y = play.y ?: return null
            val hoopX = if (attackRight) 87.5 else 6.5
            val along = if (attackRight) hoopX - y else hoopX + y
            return Offset(along.coerceIn(2.0, 92.0).toFloat(), x.coerceIn(2.0, 48.0).toFloat())
        }

        var possession: Boolean? = null
        var end = teamAttacksRight
        var duration = 1.4
        val kind: ActionKind
        when {
            "free throw" in type -> {
                kind = ActionKind.FREE_THROW
                duration = 1.2
            }
            play.isShot -> {
                kind = if ("blocks" in play.text.lowercase()) ActionKind.BLOCK else if (play.isScoring) ActionKind.SHOT else ActionKind.MISS
                lastShotRight = teamAttacksRight
            }
            "rebound" in type -> {
                kind = ActionKind.REBOUND
                duration = 0.9
                // An offensive rebound keeps attacking the same hoop.
                possession = team
                end = if ("offensive" in type) lastShotRight else !lastShotRight
            }
            "turnover" in type -> {
                kind = ActionKind.TURNOVER
                possession = !team
                end = !teamAttacksRight
                duration = 0.9
            }
            "foul" in type -> {
                kind = ActionKind.FOUL
                duration = 1.0
            }
            else -> return null
        }
        // Where the play was: rebounds at the end of the last shot; the rest at the acting team's end.
        val pointEnd = if (kind == ActionKind.REBOUND) lastShotRight else teamAttacksRight
        var point = courtPoint(pointEnd)
        if (kind == ActionKind.FREE_THROW && point == null) point = Offset(if (pointEnd) 87.5f - 15 else 6.5f + 15, 25f)
        if ((kind == ActionKind.SHOT || kind == ActionKind.FREE_THROW) && play.isScoring) possession = !team
        else if (kind in setOf(ActionKind.SHOT, ActionKind.MISS, ActionKind.BLOCK, ActionKind.FREE_THROW)) possession = team
        val points = play.pointsAttempted ?: if (kind == ActionKind.FREE_THROW) 1 else 2
        return ActionEvent(
            play.id, kind, isAway, point, possession,
            attackRight = if (kind == ActionKind.SHOT || kind == ActionKind.FREE_THROW) teamAttacksRight else end,
            points = points, made = play.isScoring, duration = duration,
        )
    }

    // endregion
}

object ActionLayout {
    /**
     * Spreads five players of the team with the puck or ball around the action, in front of it toward the goal they attack,
     * and five defenders between the action and their own goal.
     */
    fun positions(
        focus: Offset, attackRight: Boolean, offense: List<Offset>, defense: List<Offset>,
        minX: Float, minY: Float, maxX: Float, maxY: Float,
    ): Pair<List<Offset>, List<Offset>> {
        val d = if (attackRight) 1f else -1f
        fun place(offsets: List<Offset>) = offsets.map { Offset((focus.x + it.x * d).coerceIn(minX, maxX), (focus.y + it.y).coerceIn(minY, maxY)) }
        return place(offense) to place(defense)
    }

    /** The spot the action is centered on: it slides from where it was to where the play happened. */
    fun focus(frame: ActionFrame): Offset {
        val event = frame.current
        val point = event?.point ?: return frame.rest.point
        val k = ease(frame.progress / 0.3).toFloat()
        return Offset(frame.rest.point.x + (point.x - frame.rest.point.x) * k, frame.rest.point.y + (point.y - frame.rest.point.y) * k)
    }
}

/** A small label on a coloured pill, e.g. "MISS" or "REBOUND". */
fun DrawScope.drawActionBadge(measurer: TextMeasurer, text: String, at: Offset, color: Color, opacity: Float) {
    if (opacity <= 0f) return
    val layout = measurer.measure(text, TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black))
    val padding = px(6f)
    val width = layout.size.width + padding * 2
    val height = layout.size.height + px(2f)
    drawRoundRect(
        color = color.copy(alpha = 0.92f * opacity),
        topLeft = Offset(at.x - width / 2, at.y - height / 2),
        size = Size(width, height),
        cornerRadius = CornerRadius(height / 2),
    )
    drawText(layout, topLeft = Offset(at.x - layout.size.width / 2f, at.y - layout.size.height / 2f), alpha = opacity)
}

/** A design size (in dp, like the iOS points it came from) in pixels. */
fun DrawScope.px(value: Float): Float = value * density

fun DrawScope.px(value: Double): Float = (value * density).toFloat()
