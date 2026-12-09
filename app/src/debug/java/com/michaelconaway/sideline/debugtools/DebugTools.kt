package com.michaelconaway.sideline.debugtools

import android.content.Intent
import com.michaelconaway.sideline.data.LiveSimulator
import com.michaelconaway.sideline.data.StoreScreenshots

/** Debug builds: the made-up live games (see [SimulatedLiveGames]) and the store screenshot mode. */
object DebugTools {
    fun liveSimulator(): LiveSimulator? = SimulatedLiveGames()

    /**
     * `adb shell am start -n com.michaelconaway.sideline.debug/com.michaelconaway.sideline.MainActivity --ez store_screenshots true`
     * hides the SIMULATED tags for Play Store screenshots (until the app is closed).
     */
    fun onLaunch(intent: Intent?) {
        if (intent?.getBooleanExtra("store_screenshots", false) == true) StoreScreenshots.on = true
    }
}
