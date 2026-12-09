package com.michaelconaway.sideline.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import com.michaelconaway.sideline.R
import com.michaelconaway.sideline.data.model.Team
import com.michaelconaway.sideline.ui.theme.LocalSidelineColors
import com.michaelconaway.sideline.ui.theme.colorFromHex
import com.michaelconaway.sideline.ui.theme.readableTextOn

/**
 * Bundled helmet pictures that replace the downloaded one. Helmets with lettering on the side read backwards when mirrored,
 * so the home picture is already turned to face left. The Commanders art has the current "W" on both sides.
 */
@DrawableRes
fun Team.bundledHelmet(isHome: Boolean): Int? {
    if (!usesHelmetArt) return null
    return when (abbreviation.uppercase()) {
        "KC" -> if (isHome) R.drawable.helmet_kc_home else null
        "NYG" -> if (isHome) R.drawable.helmet_nyg_home else null
        "GB" -> if (isHome) R.drawable.helmet_gb_home else null
        "NYJ" -> if (isHome) R.drawable.helmet_nyj_home else null
        "CHI" -> if (isHome) R.drawable.helmet_chi_home else null
        "SF" -> if (isHome) R.drawable.helmet_sf_home else null
        "LV" -> if (isHome) R.drawable.helmet_lv_home else null
        "PIT" -> if (isHome) R.drawable.helmet_pit_home else null
        "BAL" -> if (isHome) R.drawable.helmet_bal_home else null
        "WAS", "WSH" -> if (isHome) R.drawable.helmet_was_home else R.drawable.helmet_was_away
        else -> null
    }
}

/** A round badge with the team's abbreviation in its colors (fallback when the picture can't load). */
@Composable
fun TeamBadge(abbreviation: String, colorHex: String, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(colorFromHex(colorHex, Color.DarkGray)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = abbreviation,
            color = readableTextOn(colorHex),
            fontWeight = FontWeight.Black,
            fontSize = (size.value * 0.3f).sp,
            maxLines = 1,
        )
    }
}

@Composable
fun TeamBadge(team: Team, size: Dp, modifier: Modifier = Modifier) =
    TeamBadge(team.abbreviation, team.colorHex, size, modifier)

/**
 * The team picture with no frame: a helmet (football) or a logo. [imageModifier] applies to the picture only, so a
 * mirrored or tilted helmet never mirrors the fallback badge's letters.
 */
@Composable
fun TeamPicture(
    team: Team,
    size: Dp,
    isHome: Boolean = false,
    modifier: Modifier = Modifier,
    imageModifier: Modifier = Modifier,
) {
    val bundled = team.bundledHelmet(isHome)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        if (bundled != null) {
            Image(painterResource(bundled), contentDescription = null, modifier = Modifier.size(size).then(imageModifier), contentScale = ContentScale.Fit)
        } else {
            SubcomposeAsyncImage(
                model = team.helmetUrl,
                contentDescription = null,
                modifier = Modifier.size(size),
                contentScale = ContentScale.Fit,
                loading = { CircularProgressIndicator(Modifier.size(size * 0.25f), strokeWidth = 2.dp) },
                // Centred at its own size (the image slot would otherwise stretch it to fill).
                error = { Box(Modifier.size(size), Alignment.Center) { TeamBadge(team, size * 0.65f) } },
                success = { SubcomposeAsyncImageContent(Modifier.then(imageModifier)) },
            )
        }
    }
}

/** A helmet for a matchup: tilted and mirrored so the two helmets face each other (logos stay upright). */
@Composable
fun MatchupHelmet(team: Team, size: Dp, isHome: Boolean, modifier: Modifier = Modifier) {
    val mirror = team.usesHelmetArt && isHome && team.bundledHelmet(true) == null
    val rotation = if (team.usesHelmetArt) (if (isHome) -12f else 12f) else 0f
    TeamPicture(
        team = team,
        size = size,
        isHome = isHome,
        modifier = modifier,
        imageModifier = Modifier.scale(scaleX = if (mirror) -1f else 1f, scaleY = 1f).rotate(rotation),
    )
}

/** The helmet in a glossy circle, like a 1990s vending machine capsule. */
@Composable
fun TeamHelmetBubble(team: Team, size: Dp, modifier: Modifier = Modifier) {
    val card = LocalSidelineColors.current.card
    Box(
        modifier = modifier
            .size(size)
            .shadow(4.dp, CircleShape)
            .clip(CircleShape)
            .background(card)
            .background(colorFromHex(team.colorHex).copy(alpha = 0.08f))
            .semantics { contentDescription = team.displayName },
        contentAlignment = Alignment.Center,
    ) {
        TeamPicture(team, size * 0.76f)
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.08f), Color.Transparent),
                        start = Offset.Zero,
                        end = Offset(size.value * 1.5f, size.value * 1.5f),
                    ),
                )
                .border(1.5.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.75f), Color.Black.copy(alpha = 0.12f))), CircleShape),
        )
    }
}
