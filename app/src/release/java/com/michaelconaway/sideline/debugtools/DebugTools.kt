package com.michaelconaway.sideline.debugtools

import android.content.Intent
import com.michaelconaway.sideline.data.LiveSimulator

/** Release builds: no debug tools. The simulated games and store screenshot mode exist only in `src/debug`. */
object DebugTools {
    fun liveSimulator(): LiveSimulator? = null

    @Suppress("UNUSED_PARAMETER")
    fun onLaunch(intent: Intent?) = Unit
}
