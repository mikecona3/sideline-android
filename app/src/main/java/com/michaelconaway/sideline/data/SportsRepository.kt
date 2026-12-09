package com.michaelconaway.sideline.data

import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.Sport
import com.michaelconaway.sideline.data.model.Team
import com.michaelconaway.sideline.data.remote.EspnClient
import okhttp3.OkHttpClient

/** One place to pick the data provider for a league (the Android twin of `Services` on iOS). */
class SportsRepository(
    private val http: OkHttpClient,
    /** Debug builds only: made-up live games in every league. */
    private val simulator: LiveSimulator? = null,
) {
    private val clients = HashMap<Pair<Sport, Boolean>, EspnClient>()

    @Synchronized
    fun client(sport: Sport, college: Boolean = false): EspnClient {
        val isCollege = college && sport.hasCollege
        return clients.getOrPut(sport to isCollege) { EspnClient(sport, isCollege, http, simulator) }
    }

    fun client(team: Team): EspnClient = client(team.sportOrDefault, team.college)

    /** College games come from the college league; every other game from its sport's league. */
    fun client(game: Game): EspnClient = client(game.home.team)
}
