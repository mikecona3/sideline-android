package com.michaelconaway.sideline.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

// The iOS palette: a warm gold page for football, rink blue for hockey, a soft red for basketball, off-white cards.

internal val GoldPageLight = Color(1.00f, 0.92f, 0.74f)
internal val GoldPageDark = Color(0.16f, 0.13f, 0.06f)
internal val GoldPatchLight = Color(1.00f, 0.95f, 0.83f)
internal val GoldPatchDark = Color(0.21f, 0.17f, 0.07f)

internal val HoopsPageLight = Color(1.00f, 0.91f, 0.92f)
internal val HoopsPageDark = Color(0.17f, 0.04f, 0.07f)
internal val HoopsPatchLight = Color(1.00f, 0.82f, 0.85f)
internal val HoopsPatchDark = Color(0.29f, 0.06f, 0.11f)

internal val RinkPageLight = Color(0.93f, 0.97f, 1.00f)
internal val RinkPageDark = Color(0.05f, 0.08f, 0.14f)
internal val RinkPatchLight = Color(0.80f, 0.90f, 0.98f)
internal val RinkPatchDark = Color(0.09f, 0.15f, 0.27f)

internal val CardLight = Color(1.00f, 0.998f, 0.99f)
internal val CardDark = Color(0.20f, 0.19f, 0.17f)

internal val FieldLightGreen = Color(0.17f, 0.52f, 0.26f)
internal val HardwoodBrown = Color(0.68f, 0.40f, 0.17f)
internal val HockeyRed = Color(0.78f, 0.06f, 0.18f)
internal val LiveRed = Color(0xFFE53935)
internal val PossessionBrown = Color(0.55f, 0.30f, 0.12f)

/** Builds a color from a 6-digit hex like "00338d" or "#00338d". */
fun colorFromHex(hex: String?, fallback: Color = Color.Gray): Color {
    val cleaned = hex?.trim()?.removePrefix("#") ?: return fallback
    if (cleaned.length != 6) return fallback
    val value = cleaned.toLongOrNull(16) ?: return fallback
    return Color(0xFF000000 or value)
}

/** Black or white, whichever reads better on the given hex color. */
fun readableTextOn(hex: String?): Color {
    val c = colorFromHex(hex, Color.DarkGray)
    val luminance = 0.299f * c.red + 0.587f * c.green + 0.114f * c.blue
    return if (luminance > 0.6f) Color.Black else Color.White
}

/** The team's color adjusted so it reads on the screen: very light colors darken in light mode, very dark ones lift in dark mode. */
fun readableTeamColor(color: Color, darkMode: Boolean): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    val (h, s, b) = Triple(hsv[0], hsv[1], hsv[2])
    if (darkMode && b < 0.55f) {
        return if (s < 0.15f) Color(0.8f, 0.8f, 0.8f) else Color(android.graphics.Color.HSVToColor(floatArrayOf(h, (s * 0.85f).coerceAtMost(1f), 0.85f)))
    }
    if (!darkMode && b > 0.9f && s < 0.35f) {
        return if (s < 0.1f) Color(0.3f, 0.3f, 0.3f) else Color(android.graphics.Color.HSVToColor(floatArrayOf(h, (s + 0.5f).coerceAtMost(1f), 0.65f)))
    }
    return color
}
