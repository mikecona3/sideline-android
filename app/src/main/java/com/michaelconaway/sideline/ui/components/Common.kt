package com.michaelconaway.sideline.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.michaelconaway.sideline.R
import com.michaelconaway.sideline.data.model.InjurySeverity
import com.michaelconaway.sideline.ui.theme.LocalSidelineColors

/** The page wash behind every screen: the sport's color with gentle lighter patches (the MeshGradient on iOS). */
@Composable
fun PageBackdrop(modifier: Modifier = Modifier) {
    val colors = LocalSidelineColors.current
    Box(
        modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    0f to colors.pageBase, 0.3f to colors.pagePatch, 0.55f to colors.pageBase,
                    0.8f to colors.pagePatch, 1f to colors.pageBase,
                ),
            ),
    )
}

/** The pulsing red "LIVE" tag. */
@Composable
fun LivePill(modifier: Modifier = Modifier, large: Boolean = false) {
    val pulse by rememberInfiniteTransition(label = "live").animateFloat(
        initialValue = 1f, targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "dot",
    )
    Row(
        modifier
            .clip(CircleShape)
            .background(LocalSidelineColors.current.live)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(if (large) 8.dp else 6.dp).alpha(pulse).clip(CircleShape).background(androidx.compose.ui.graphics.Color.White))
        Spacer(Modifier.width(5.dp))
        Text(
            stringResource(R.string.live),
            color = androidx.compose.ui.graphics.Color.White,
            fontWeight = FontWeight.Black,
            fontSize = if (large) 13.sp else 11.sp,
        )
    }
}

/** The tag on made-up live games (debug builds), so they're never mistaken for real ones. */
@Composable
fun SimulatedTag(modifier: Modifier = Modifier) {
    val color = androidx.compose.ui.graphics.Color(0xFF7E57C2)
    Text(
        stringResource(R.string.simulated),
        color = color,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Black,
        modifier = modifier.clip(CircleShape).background(color.copy(alpha = 0.15f)).padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/** A small capsule with an injury designation ("Q", "OUT", "IR"). Shows nothing for healthy players. */
@Composable
fun StatusTag(status: String?, compact: Boolean = true, modifier: Modifier = Modifier) {
    val severity = InjurySeverity.of(status)
    if (severity == InjurySeverity.NONE || status == null) return
    val color = when (severity) {
        InjurySeverity.QUESTIONABLE -> androidx.compose.ui.graphics.Color(0xFFF59E0B)
        else -> androidx.compose.ui.graphics.Color(0xFFE53935)
    }
    Text(
        text = if (compact) InjurySeverity.shortLabel(status) else status,
        color = color,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        modifier = modifier.clip(CircleShape).background(color.copy(alpha = 0.18f)).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** The full-page loading spinner with a caption. */
@Composable
fun LoadingState(text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator()
        Spacer(Modifier.height(12.dp))
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** An empty or error message (ContentUnavailableView on iOS), with an optional action. */
@Composable
fun MessageState(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    description: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    content: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
        }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (description != null) {
            Spacer(Modifier.height(6.dp))
            Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        content?.let {
            Spacer(Modifier.height(10.dp))
            it()
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(14.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun ErrorState(title: String, message: String?, onRetry: () -> Unit, modifier: Modifier = Modifier) = MessageState(
    title = title,
    modifier = modifier,
    icon = Icons.Rounded.WifiOff,
    description = message,
    actionLabel = stringResource(R.string.try_again),
    onAction = onRetry,
)

/** A rounded card section with an optional header above it (an inset-grouped List section on iOS). */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    header: String? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    content: @Composable () -> Unit,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        if (header != null) {
            Text(
                header,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, bottom = 6.dp, top = 4.dp),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(LocalSidelineColors.current.card)
                .padding(contentPadding),
        ) { content() }
    }
}

/** A bold heading row in a list ("Final", "Upcoming"). */
@Composable
fun ListHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 2.dp),
    )
}
