package com.michaelconaway.sideline.ui.games

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.michaelconaway.sideline.ui.theme.LocalSidelineColors
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

private val SlotWidth = 52.dp

/**
 * The week / day scroller: three numbers showing, the picked one centered in a blob (glossy in the accent color when it's the
 * current week or today). Swipe or tap a number to pick it; double tap jumps back to the current one.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WeekStrip(
    items: List<PeriodItem>,
    selectedSlot: Int,
    defaultCaption: String,
    accessibilityLabel: String,
    accessibilityValue: String,
    onSelect: (Int) -> Unit,
    onGoToCurrent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (selectedSlot - 1).coerceAtLeast(0))
    val haptics = LocalHapticFeedback.current
    val accent = LocalSidelineColors.current.accent
    val selected = items.getOrNull(selectedSlot - 1)

    // Follow the selection made elsewhere (paging the games).
    LaunchedEffect(selectedSlot) {
        if (listState.firstVisibleItemIndex != selectedSlot - 1 && !listState.isScrollInProgress) {
            listState.animateScrollToItem((selectedSlot - 1).coerceAtLeast(0))
        }
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }
    // A swipe that settles picks the number under the blob.
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress to listState.firstVisibleItemIndex }
            .filter { !it.first }
            .distinctUntilChanged()
            .collect { (_, index) -> if (index + 1 != selectedSlot) onSelect(index + 1) }
    }

    Box(
        modifier
            .width(SlotWidth * 3 + 4.dp)
            .height(48.dp)
            .shadow(4.dp, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
            .background(LocalSidelineColors.current.card.copy(alpha = 0.92f))
            .semantics {
                contentDescription = accessibilityLabel
                stateDescription = accessibilityValue
            },
        contentAlignment = Alignment.Center,
    ) {
        // The blob behind the picked number.
        val isCurrent = selected?.isCurrent == true
        Box(
            Modifier
                .size(SlotWidth - 6.dp, 42.dp)
                .clip(CircleShape)
                .background(
                    if (isCurrent) Brush.linearGradient(listOf(accent, lerp(accent, Color.Black, 0.4f)))
                    else Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.surfaceContainerHighest)),
                ),
        )
        LazyRow(
            state = listState,
            flingBehavior = rememberSnapFlingBehavior(listState),
            contentPadding = PaddingValues(horizontal = SlotWidth + 2.dp),
            modifier = Modifier.fillMaxHeight(),
        ) {
            items(items, key = { it.slot }) { item ->
                val isSelected = item.slot == selectedSlot
                Column(
                    Modifier
                        .width(SlotWidth)
                        .fillMaxHeight()
                        .combinedClickable(onClick = { onSelect(item.slot) }, onDoubleClick = onGoToCurrent),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                ) {
                    if (isSelected) {
                        Text(
                            item.caption ?: defaultCaption,
                            fontSize = 8.sp,
                            lineHeight = 9.sp,
                            fontWeight = FontWeight.Black,
                            color = if (item.isCurrent) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        item.number.toString(),
                        fontSize = 17.sp,
                        lineHeight = 19.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = when {
                            isSelected && item.isCurrent -> Color.White
                            isSelected -> MaterialTheme.colorScheme.onSurface
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}
