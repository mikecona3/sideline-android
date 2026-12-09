package com.michaelconaway.sideline.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.michaelconaway.sideline.data.model.Sport
import com.michaelconaway.sideline.data.model.Team

/** Colors Material 3 has no slot for: the sport's page wash and the live red. */
@Immutable
data class SidelineColors(
    val pageBase: Color,
    val pagePatch: Color,
    val card: Color,
    val live: Color,
    val possession: Color,
    /** The accent for round buttons and the current-week blob: my team's color, or the sport's. */
    val accent: Color,
    val onAccent: Color,
)

val LocalSidelineColors = staticCompositionLocalOf {
    SidelineColors(GoldPageLight, GoldPatchLight, CardLight, LiveRed, PossessionBrown, FieldLightGreen, Color.White)
}

/** The sport's own button color (green field, hardwood brown, hockey red), whatever team is "my team". */
fun sportAccent(sport: Sport) = when (sport) {
    Sport.FOOTBALL -> FieldLightGreen
    Sport.BASKETBALL -> HardwoodBrown
    Sport.HOCKEY -> HockeyRed
}

/**
 * The app theme. The page color follows the sport showing, and the accent follows "my team"
 * (the primary followed team), like TeamThemeHost on iOS.
 */
@Composable
fun SidelineTheme(
    sport: Sport = Sport.FOOTBALL,
    primaryTeam: Team? = null,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val (base, patch) = when (sport) {
        Sport.FOOTBALL -> if (darkTheme) GoldPageDark to GoldPatchDark else GoldPageLight to GoldPatchLight
        Sport.BASKETBALL -> if (darkTheme) HoopsPageDark to HoopsPatchDark else HoopsPageLight to HoopsPatchLight
        Sport.HOCKEY -> if (darkTheme) RinkPageDark to RinkPatchDark else RinkPageLight to RinkPatchLight
    }
    val card = if (darkTheme) CardDark else CardLight
    val accent = primaryTeam?.let { readableTeamColor(colorFromHex(it.colorHex), darkTheme) } ?: sportAccent(sport)
    val secondary = primaryTeam?.let { readableTeamColor(colorFromHex(it.altColorHex), darkTheme) } ?: accent

    // Tonal containers (segmented buttons, tonal icon buttons, chips) take a wash of the accent instead of Material's lavender.
    val tonal = lerp(card, accent, if (darkTheme) 0.35f else 0.18f)
    val onTonal = if (darkTheme) Color.White else lerp(Color.Black, accent, 0.35f)
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = accent, onPrimary = Color.White, secondary = secondary,
            secondaryContainer = tonal, onSecondaryContainer = onTonal, primaryContainer = tonal, onPrimaryContainer = onTonal,
            background = base, surface = card, surfaceContainer = card, surfaceContainerLow = card,
            surfaceContainerHigh = card, surfaceContainerHighest = card,
        )
    } else {
        lightColorScheme(
            primary = accent, onPrimary = Color.White, secondary = secondary,
            secondaryContainer = tonal, onSecondaryContainer = onTonal, primaryContainer = tonal, onPrimaryContainer = onTonal,
            background = base, surface = card, surfaceContainer = card, surfaceContainerLow = card,
            surfaceContainerHigh = card, surfaceContainerHighest = Color(0xFFF1EDE4),
        )
    }
    val extended = SidelineColors(base, patch, card, LiveRed, PossessionBrown, accent, Color.White)

    CompositionLocalProvider(LocalSidelineColors provides extended) {
        MaterialTheme(colorScheme = scheme, typography = Typography, content = content)
    }
}
