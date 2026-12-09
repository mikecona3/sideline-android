package com.michaelconaway.sideline.data.model

import kotlinx.serialization.Serializable

/** The three roster units ESPN groups players into. */
@Serializable
enum class RosterGroup {
    OFFENSE, DEFENSE, SPECIAL_TEAMS;

    /** Display order for positions inside each unit, roughly depth-chart order. */
    val positionOrder: List<String>
        get() = when (this) {
            OFFENSE -> listOf("QB", "RB", "FB", "WR", "TE", "OT", "T", "G", "OG", "C", "OL")
            DEFENSE -> listOf("DE", "EDGE", "DT", "NT", "DL", "OLB", "ILB", "MLB", "LB", "CB", "S", "FS", "SS", "DB")
            SPECIAL_TEAMS -> listOf("PK", "K", "P", "LS", "KR", "PR")
        }

    companion object {
        /** ESPN sends "offense", "defense" and "specialTeam". */
        fun fromEspn(key: String?): RosterGroup {
            val k = (key ?: "").lowercase()
            return when {
                k.startsWith("off") -> OFFENSE
                k.startsWith("def") -> DEFENSE
                else -> SPECIAL_TEAMS
            }
        }
    }
}

@Serializable
data class Player(
    val id: String,
    val name: String,
    val shortName: String,
    val jersey: String? = null,
    val positionAbbr: String,
    val positionName: String,
    val group: RosterGroup,
    val headshotUrl: String? = null,
    val age: Int? = null,
    val height: String? = null,
    val weight: String? = null,
    val experienceYears: Int? = null,
    val college: String? = null,
    /** "Questionable", "Out", "Injured Reserve" */
    val injuryStatus: String? = null,
    val rosterStatus: String? = null,
    val teamId: String,
    val teamAbbreviation: String,
    val teamColorHex: String,
) {
    val jerseyAndPosition: String
        get() = if (!jersey.isNullOrEmpty()) "#$jersey · $positionAbbr" else positionAbbr
}

enum class InjurySeverity {
    NONE, QUESTIONABLE, OUT;

    companion object {
        fun of(status: String?): InjurySeverity {
            val value = (status ?: "").lowercase()
            return when {
                value.isEmpty() || value == "active" -> NONE
                "questionable" in value || "probable" in value || "day-to-day" in value -> QUESTIONABLE
                else -> OUT
            }
        }

        fun shortLabel(status: String): String = when (status.lowercase()) {
            "questionable" -> "Q"
            "doubtful" -> "D"
            "out" -> "OUT"
            "injured reserve" -> "IR"
            "physically unable to perform" -> "PUP"
            "suspension", "suspended" -> "SUSP"
            else -> status.uppercase()
        }
    }
}
