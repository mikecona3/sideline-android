package com.michaelconaway.sideline.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/*
 * Sideline's type scale, tuned to read like the iOS app instead of stock Material.
 *
 * Material's defaults add letter spacing to almost everything (0.5 sp on body text and labels) and use fixed line heights,
 * which makes Roboto look loose next to San Francisco. Here:
 *  - Letter spacing is in em, so it scales with the size: slightly negative for big text, about neutral for small text.
 *  - Line height is in em too, so text drawn at a custom size (team names, scores) gets a line height that fits it, instead
 *    of inheriting the 24 sp meant for 16 sp body text.
 *  - The extra padding above the first line and below the last is trimmed, so stacked lines (city over team name,
 *    date over kickoff time) sit snugly.
 */

/** Trims the leading above the first line and below the last, and centres the text in its line. */
private val Snug = LineHeightStyle(alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.Both)

private fun style(size: Int, weight: FontWeight, lineHeight: TextUnit, tracking: TextUnit) = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight,
    letterSpacing = tracking,
    lineHeightStyle = Snug,
)

val Typography = Typography(
    // Big headings ("My Teams"): tight, like iOS large titles.
    displayLarge = style(52, FontWeight.Bold, 1.1.em, (-0.025).em),
    displayMedium = style(42, FontWeight.Bold, 1.1.em, (-0.025).em),
    displaySmall = style(34, FontWeight.Bold, 1.12.em, (-0.022).em),
    headlineLarge = style(32, FontWeight.Bold, 1.15.em, (-0.02).em),
    headlineMedium = style(28, FontWeight.Bold, 1.15.em, (-0.018).em),
    headlineSmall = style(24, FontWeight.Bold, 1.18.em, (-0.015).em),
    // Section titles, team names in lists, sheet titles.
    titleLarge = style(21, FontWeight.Bold, 1.2.em, (-0.012).em),
    titleMedium = style(17, FontWeight.SemiBold, 1.25.em, (-0.01).em),
    titleSmall = style(15, FontWeight.SemiBold, 1.25.em, (-0.006).em),
    // Body text. bodyLarge is also the default for any Text without a style, so it sets the feel of the whole app.
    bodyLarge = style(16, FontWeight.Normal, 1.3.em, (-0.008).em),
    bodyMedium = style(14, FontWeight.Normal, 1.3.em, (-0.004).em),
    bodySmall = style(12, FontWeight.Normal, 1.3.em, 0.em),
    // Small labels: play types, captions, tags.
    labelLarge = style(14, FontWeight.Medium, 1.25.em, (-0.004).em),
    labelMedium = style(12, FontWeight.Medium, 1.25.em, 0.em),
    labelSmall = style(11, FontWeight.Medium, 1.25.em, 0.005.em),
)
