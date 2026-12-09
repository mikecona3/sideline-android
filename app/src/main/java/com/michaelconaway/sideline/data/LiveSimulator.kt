package com.michaelconaway.sideline.data

import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.GameDetail
import com.michaelconaway.sideline.data.model.Sport

/**
 * Made-up live games for trying the live screens with no real game on. Only debug builds have one
 * (`DebugTools.liveSimulator()` in `src/debug`); release builds get null from `src/release` and none of the simulation code.
 */
interface LiveSimulator {
    /** The made-up live games for a league, shown at the top of its current week or today. */
    fun games(sport: Sport, college: Boolean): List<Game>

    /** The game page for a made-up game, or null when [gameId] isn't one. */
    fun detail(gameId: String): GameDetail?
}

/**
 * Store screenshots (debug builds only, turned on by launching with the `store_screenshots` extra; see DebugTools): the made-up
 * games show without their SIMULATED tag and "SIM" network, so the Play Store pictures look like a real game day.
 */
object StoreScreenshots {
    @Volatile var on = false
}

/** True for a made-up game (debug builds only), unless store screenshots are being taken. */
val Game.isSimulated: Boolean get() = id.startsWith("sim-") && !StoreScreenshots.on
