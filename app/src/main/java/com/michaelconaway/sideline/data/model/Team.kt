package com.michaelconaway.sideline.data.model

import kotlinx.serialization.Serializable

/** A team in any of the leagues. Kept small so it's cheap to pass around and persist. */
@Serializable
data class Team(
    val id: String,
    val abbreviation: String,
    /** "Buffalo Bills" */
    val displayName: String,
    /** "Bills" */
    val shortName: String,
    /** "00338d" (no #) */
    val colorHex: String,
    val altColorHex: String,
    /** Which sport the team plays. null means football, matching the iOS saved format. */
    val sport: Sport? = null,
    /** True for a college team: shown with its logo. */
    val isCollege: Boolean? = null,
) {
    val sportOrDefault: Sport get() = sport ?: Sport.FOOTBALL
    val college: Boolean get() = isCollege == true

    /** A college team and a pro team can share an ESPN id, so the league counts too. */
    fun isSameTeam(other: Team): Boolean = id == other.id && college == other.college

    /** "football", "basketball", "hockey", "collegeFootball" or "collegeBasketball". */
    val leagueKey: String
        get() = when {
            !college -> sportOrDefault.key
            sportOrDefault == Sport.BASKETBALL -> "collegeBasketball"
            else -> "collegeFootball"
        }

    /** Football uses the helmet graphics, drawn tilted and mirrored to face each other. Logos are upright. */
    val usesHelmetArt: Boolean get() = sportOrDefault == Sport.FOOTBALL && !college

    /** The team's picture: the plastic NFL helmet, or the team logo. */
    val helmetUrl: String
        get() {
            if (college) return "https://a.espncdn.com/i/teamlogos/ncaa/500/$id.png"
            if (sportOrDefault != Sport.FOOTBALL) {
                return "https://a.espncdn.com/i/teamlogos/${sportOrDefault.logoFolder}/500/${abbreviation.lowercase()}.png"
            }
            val abbr = when (abbreviation.uppercase()) {
                "LAR" -> "LA"
                "WSH" -> "WAS"
                else -> abbreviation.uppercase()
            }
            return "https://raw.githubusercontent.com/ajreinhard/data-viz/master/helmet_left/$abbr.png"
        }

    /** The city or region ("Kansas City"). */
    val locationName: String
        get() {
            if (shortName.isNotEmpty() && displayName.endsWith(shortName)) {
                val prefix = displayName.dropLast(shortName.length).trim()
                if (prefix.isNotEmpty()) return prefix
            }
            val parts = displayName.split(" ")
            return if (parts.size > 1) parts.dropLast(1).joinToString(" ") else displayName
        }

    /** The nickname ("Chiefs"). */
    val mascotName: String
        get() = shortName.ifEmpty { displayName.split(" ").lastOrNull() ?: displayName }
}
