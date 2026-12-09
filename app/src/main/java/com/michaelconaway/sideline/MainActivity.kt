package com.michaelconaway.sideline

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.michaelconaway.sideline.debugtools.DebugTools
import com.michaelconaway.sideline.ui.MainViewModel
import com.michaelconaway.sideline.ui.navigation.SidelineNavHost
import com.michaelconaway.sideline.ui.theme.SidelineTheme

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels { MainViewModel.factory(appContainer) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Debug builds: the store screenshot mode (does nothing in release builds).
        DebugTools.onLaunch(intent)
        enableEdgeToEdge()
        setContent {
            val shell by vm.shell.collectAsStateWithLifecycle()
            val watchlist by vm.watchlist.collectAsStateWithLifecycle()
            // Nothing is drawn until the last-used sport has been read (a few milliseconds), so the app reopens where it was left.
            val sport = shell.sport ?: return@setContent
            SidelineTheme(sport = sport, primaryTeam = watchlist.primaryTeam) {
                SidelineNavHost(vm = vm, sport = sport)
            }
        }
    }
}
