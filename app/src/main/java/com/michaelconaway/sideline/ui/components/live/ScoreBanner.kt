package com.michaelconaway.sideline.ui.components.live

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.PlayItem
import com.michaelconaway.sideline.ui.theme.colorFromHex
import com.michaelconaway.sideline.ui.theme.readableTextOn
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

/** 5 x 7 pixel letters, one string per row: 1 is a lit pixel (the letters of TOUCHDOWN and GOAL). */
private val Glyphs: Map<Char, List<String>> = mapOf(
    'T' to listOf("11111", "00100", "00100", "00100", "00100", "00100", "00100"),
    'O' to listOf("01110", "10001", "10001", "10001", "10001", "10001", "01110"),
    'U' to listOf("10001", "10001", "10001", "10001", "10001", "10001", "01110"),
    'C' to listOf("01110", "10001", "10000", "10000", "10000", "10001", "01110"),
    'H' to listOf("10001", "10001", "10001", "11111", "10001", "10001", "10001"),
    'D' to listOf("11110", "10001", "10001", "10001", "10001", "10001", "11110"),
    'W' to listOf("10001", "10001", "10001", "10101", "10101", "11011", "10001"),
    'N' to listOf("10001", "11001", "11001", "10101", "10011", "10011", "10001"),
    'G' to listOf("01110", "10001", "10000", "10111", "10001", "10001", "01111"),
    'A' to listOf("01110", "10001", "10001", "11111", "10001", "10001", "10001"),
    'L' to listOf("10000", "10000", "10000", "10000", "10000", "10000", "11111"),
)

/** The words the banner spells. Pixel art, not text (the letters above are all it can draw), so they aren't translated. */
const val TouchdownWord = "TOUCHDOWN"
const val GoalWord = "GOAL"

/**
 * A strip of scrolling chunky pixel letters ("TOUCHDOWN", "GOAL"), like a 16-bit console title, in the scoring team's colours
 * (port of ScoreBanner.swift). Scrolls right to left at 70 dp a second, with a pixel bullet between repeats.
 */
@Composable
fun ScoreBanner(word: String, colorHex: String, start: Double, modifier: Modifier = Modifier) {
    val clock = rememberFrameClock()
    val letter = readableTextOn(colorHex)
    Box(
        modifier
            .fillMaxWidth()
            .height(30.dp)
            .background(colorFromHex(colorHex))
            .clearAndSetSemantics { },
    ) {
        Canvas(Modifier.matchParentSize()) {
            val pixel = px(3f)
            val shadow = Color.Black.copy(alpha = 0.75f)
            val wordWidth = word.length * 6 * pixel // 5 columns plus a 1-pixel gap per letter
            val gap = pixel * 24
            val unit = wordWidth + gap
            val shift = ((clock.value - start) * px(70f)).toFloat() % unit
            val top = (size.height - 7 * pixel) / 2
            var x = -shift
            while (x < size.width) {
                drawPixelWord(word, Offset(x, top), pixel, letter, shadow)
                // A square pixel "bullet" between the words.
                val bullet = Offset(x + wordWidth + gap / 2 - pixel / 2, top + pixel * 3)
                drawRect(shadow, bullet + Offset(pixel * 0.6f, pixel * 0.6f), Size(pixel, pixel))
                drawRect(letter, bullet, Size(pixel, pixel))
                x += unit
            }
            // Chunky pixel border along the bottom edge.
            drawRect(Color.Black.copy(alpha = 0.55f), Offset(0f, size.height - px(3f)), Size(size.width, px(3f)))
        }
    }
}

private fun DrawScope.drawPixelWord(word: String, origin: Offset, pixel: Float, letter: Color, shadow: Color) {
    // The shadow goes down and to the right; the letter pixels sit on top of it.
    for ((color, offset) in listOf(shadow to pixel * 0.6f, letter to 0f)) {
        var left = origin.x
        for (character in word) {
            Glyphs[character]?.forEachIndexed { row, bits ->
                bits.forEachIndexed { column, bit ->
                    if (bit == '1') drawRect(color, Offset(left + column * pixel + offset, origin.y + row * pixel + offset), Size(pixel, pixel))
                }
            }
            left += 6 * pixel
        }
    }
}

/**
 * Runs a [ScoreBanner] across the top of a live graphic whenever a new scoring play arrives (a touchdown, a goal), in the
 * scoring team's colour, for 10 seconds. The first look at the plays only records what's already there, so opening a game
 * mid-way doesn't show an old score. Put it inside the graphic's Box. [plays] are the latest plays, newest first.
 */
@Composable
fun ScoreBannerOverlay(game: Game, plays: List<PlayItem>, word: String, modifier: Modifier = Modifier, isScore: (PlayItem) -> Boolean) {
    var seen by remember(game.id) { mutableStateOf<Set<String>?>(null) }
    var bannerColor by remember { mutableStateOf("333333") }
    var bannerStart by remember { mutableStateOf<Double?>(null) }

    LaunchedEffect(game.id, plays.firstOrNull()?.id) {
        // The plays load a moment after the graphic appears; wait for them before recording what's already there.
        if (plays.isEmpty()) return@LaunchedEffect
        val before = seen
        seen = plays.map { it.id }.toSet()
        if (before == null || !game.isLive) return@LaunchedEffect
        val score = plays.firstOrNull { it.id !in before && isScore(it) } ?: return@LaunchedEffect
        bannerColor = listOf(game.away.team, game.home.team).firstOrNull { it.abbreviation == score.teamAbbreviation }?.colorHex ?: "333333"
        bannerStart = nowSeconds()
    }
    // Slides away after 10 seconds (a new score starts the time again).
    LaunchedEffect(bannerStart) {
        if (bannerStart != null) {
            delay(10.seconds)
            bannerStart = null
        }
    }

    AnimatedVisibility(
        visible = bannerStart != null,
        modifier = modifier,
        enter = slideInVertically(tween(300)) { -it } + fadeIn(tween(300)),
        exit = slideOutVertically(tween(300)) { -it } + fadeOut(tween(300)),
    ) {
        // Keep showing the last banner while it slides out.
        var shownStart by remember { mutableStateOf(0.0) }
        bannerStart?.let { shownStart = it }
        ScoreBanner(word, bannerColor, shownStart)
    }
}

/** The plays that put a touchdown on the board (the scoring list's type, e.g. "Passing Touchdown"). */
fun PlayItem.isTouchdown(): Boolean = (typeText ?: "").contains("touchdown", ignoreCase = true)

/** The plays that put a goal on the board. */
fun PlayItem.isGoal(): Boolean = (typeText ?: "").contains("goal", ignoreCase = true)
