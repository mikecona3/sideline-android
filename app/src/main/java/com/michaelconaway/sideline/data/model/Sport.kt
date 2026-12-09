package com.michaelconaway.sideline.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The sports the app covers. Each one has its own games, live games and followed teams. */
@Serializable
enum class Sport {
    @SerialName("football") FOOTBALL,
    @SerialName("basketball") BASKETBALL,
    @SerialName("hockey") HOCKEY;

    /** The id saved on disk and sent to ESPN-facing keys ("football", "basketball", "hockey"). */
    val key: String get() = name.lowercase()

    /** Where ESPN keeps this sport's data: `.../sports/{espnPath}/scoreboard`. */
    val espnPath: String
        get() = when (this) {
            FOOTBALL -> "football/nfl"
            BASKETBALL -> "basketball/nba"
            HOCKEY -> "hockey/nhl"
        }

    /** The folder ESPN keeps this sport's team logos in. */
    val logoFolder: String
        get() = when (this) {
            FOOTBALL -> "nfl"
            BASKETBALL -> "nba"
            HOCKEY -> "nhl"
        }

    /** Football and basketball also have college teams to follow. */
    val hasCollege: Boolean get() = this != HOCKEY

    /** How the schedule is laid out: football by week, everything else by day. */
    val schedulesByDay: Boolean get() = this != FOOTBALL

    companion object {
        fun fromKey(key: String?): Sport? = entries.firstOrNull { it.key == key }
    }
}

/** The league choice at the bottom of the football and basketball Games lists: the pro league or the college one. */
enum class League { PRO, COLLEGE }
