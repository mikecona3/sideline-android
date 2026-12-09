package com.michaelconaway.sideline.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.SportsFootball
import androidx.compose.material.icons.rounded.SportsHockey
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.michaelconaway.sideline.R
import com.michaelconaway.sideline.data.model.League
import com.michaelconaway.sideline.data.model.Sport
import com.michaelconaway.sideline.ui.theme.SidelineTheme

private val ItemWidth = 46.dp
private val ItemHeight = 42.dp
private val Inset = 3.dp

data class MenuItem(val icon: ImageVector, val label: String)

private val BlobSpring = spring<Float>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)

/**
 * A floating glass-style pill of icons with a blob that slides behind the one picked (the liquid-glass menus on iOS).
 * Tap an icon, or put a finger down and slide across them: the blob follows the finger and [onSlide] fires each time it
 * passes onto another icon (with the icon the touch started on), then it springs onto the nearest one on release.
 * No ripple is drawn: the blob is the only highlight. [selectedIndex] = null hides the blob.
 */
@Composable
fun FloatingPill(
    items: List<MenuItem>,
    selectedIndex: Int?,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onSlide: (index: Int, startIndex: Int) -> Unit = { i, _ -> onTap(i) },
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val stepPx = with(density) { ItemWidth.toPx() }
    val maxPx = stepPx * (items.size - 1)
    val currentOnSlide by rememberUpdatedState(onSlide)

    // The blob's left edge in pixels. It follows the finger exactly while dragging and springs to the selection otherwise.
    val blobX = remember { Animatable(stepPx * (selectedIndex ?: 0)) }
    var dragging by remember { mutableStateOf(false) }
    var hovered by remember { mutableIntStateOf(selectedIndex ?: 0) }
    LaunchedEffect(selectedIndex, dragging) {
        if (!dragging && selectedIndex != null) blobX.animateTo(stepPx * selectedIndex, BlobSpring)
    }
    val scope = rememberCoroutineScope()
    val lit = if (dragging) hovered else selectedIndex

    Box(
        modifier
            .shadow(8.dp, CircleShape)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
            .padding(Inset),
    ) {
        if (selectedIndex != null || dragging) {
            Box(
                Modifier
                    .offset { IntOffset(blobX.value.roundToInt(), 0) }
                    .size(ItemWidth, ItemHeight)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
            )
        }
        Row(
            Modifier
                .selectableGroup()
                .pointerInput(items.size, stepPx) {
                    var startIndex = 0
                    fun indexAt(blobLeft: Float) = (blobLeft / stepPx).roundToInt().coerceIn(0, items.size - 1)
                    detectHorizontalDragGestures(
                        onDragStart = { down ->
                            dragging = true
                            startIndex = (down.x / stepPx).toInt().coerceIn(0, items.size - 1)
                            hovered = startIndex
                            scope.launch { blobX.snapTo((down.x - stepPx / 2).coerceIn(0f, maxPx)) }
                        },
                        onHorizontalDrag = { change, dx ->
                            change.consume()
                            val next = (blobX.value + dx).coerceIn(0f, maxPx)
                            scope.launch { blobX.snapTo(next) }
                            val index = indexAt(next)
                            if (index != hovered) {
                                hovered = index
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                currentOnSlide(index, startIndex)
                            }
                        },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false },
                    )
                },
        ) {
            items.forEachIndexed { i, item ->
                val isOn = i == lit
                Box(
                    Modifier
                        .size(ItemWidth, ItemHeight)
                        .selectable(
                            selected = i == selectedIndex,
                            interactionSource = null,
                            indication = null,
                            role = Role.Tab,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onTap(i)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        item.icon, contentDescription = item.label, modifier = Modifier.size(22.dp),
                        tint = if (isOn) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The sport switcher with the star for My Teams as its fourth icon. */
@Composable
fun SportSwitcher(sport: Sport, myTeamsShowing: Boolean, onSelectSport: (Sport) -> Unit, onStar: () -> Unit, modifier: Modifier = Modifier) {
    val sports = Sport.entries
    val items = sports.map {
        when (it) {
            Sport.FOOTBALL -> MenuItem(Icons.Rounded.SportsFootball, stringResource(R.string.sport_football))
            Sport.BASKETBALL -> MenuItem(Icons.Rounded.SportsBasketball, stringResource(R.string.sport_basketball))
            Sport.HOCKEY -> MenuItem(Icons.Rounded.SportsHockey, stringResource(R.string.sport_hockey))
        }
    } + MenuItem(if (myTeamsShowing) Icons.Rounded.Star else Icons.Rounded.StarBorder, stringResource(R.string.my_teams))
    FloatingPill(
        items = items,
        selectedIndex = if (myTeamsShowing) sports.size else sports.indexOf(sport),
        // A tap on the star toggles My Teams (a second tap goes back to Games).
        onTap = { i -> if (i < sports.size) onSelectSport(sports[i]) else onStar() },
        // Sliding switches sports as the finger passes over them. Arriving on the star opens My Teams in the sport the touch
        // started on, so sliding over the other sports on the way doesn't change it.
        onSlide = { i, start ->
            if (i < sports.size) {
                onSelectSport(sports[i])
            } else {
                if (start < sports.size) onSelectSport(sports[start])
                onStar()
            }
        },
        modifier = modifier,
    )
}

/** The pro / college menu for football and basketball. */
@Composable
fun LeagueMenu(sport: Sport, league: League, onSelect: (League) -> Unit, modifier: Modifier = Modifier) {
    val pro = if (sport == Sport.BASKETBALL) {
        MenuItem(Icons.Rounded.SportsBasketball, stringResource(R.string.league_nba))
    } else {
        MenuItem(if (league == League.PRO) Icons.Rounded.Shield else Icons.Outlined.Shield, stringResource(R.string.league_nfl))
    }
    val college = MenuItem(
        if (league == League.COLLEGE) Icons.Rounded.School else Icons.Outlined.School,
        stringResource(if (sport == Sport.BASKETBALL) R.string.league_college_basketball else R.string.league_college_football),
    )
    FloatingPill(listOf(pro, college), League.entries.indexOf(league), onTap = { onSelect(League.entries[it]) }, modifier = modifier)
}

/** Width of an empty slot the size of the league menu, so the sport menu doesn't shift on hockey or My Teams. */
val LeagueMenuWidth: Dp = ItemWidth * 2 + Inset * 2

@Preview
@Composable
private fun MenusPreview() {
    SidelineTheme {
        Row(Modifier.padding(16.dp)) {
            SportSwitcher(Sport.FOOTBALL, false, {}, {})
            Box(Modifier.size(16.dp))
            LeagueMenu(Sport.FOOTBALL, League.PRO, {})
        }
    }
}
