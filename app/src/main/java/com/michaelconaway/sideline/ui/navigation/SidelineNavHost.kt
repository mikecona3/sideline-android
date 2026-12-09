package com.michaelconaway.sideline.ui.navigation

import androidx.activity.BackEventCompat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.League
import com.michaelconaway.sideline.data.model.Player
import com.michaelconaway.sideline.data.model.Sport
import com.michaelconaway.sideline.data.model.Team
import com.michaelconaway.sideline.ui.AppTab
import com.michaelconaway.sideline.ui.MainViewModel
import com.michaelconaway.sideline.ui.detail.GameDetailScreen
import com.michaelconaway.sideline.ui.effects.CelebrationOverlay
import com.michaelconaway.sideline.ui.effects.CelebrationShow
import com.michaelconaway.sideline.ui.games.GamesScreen
import com.michaelconaway.sideline.ui.settings.SettingsActions
import com.michaelconaway.sideline.ui.settings.SettingsSheet
import com.michaelconaway.sideline.ui.teams.MyTeamsScreen
import com.michaelconaway.sideline.ui.teams.PlayerDetailScreen
import com.michaelconaway.sideline.ui.teams.TeamPickerSheet
import com.michaelconaway.sideline.ui.teams.TeamRosterScreen
import com.michaelconaway.sideline.ui.theme.colorFromHex
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Type-safe routes. Games, teams and players travel as JSON so a screen opens instantly with what the list already had
// (and survives process death), then refreshes from ESPN.
@Serializable data object HomeRoute
@Serializable data class GameRoute(val gameJson: String)
@Serializable data class TeamRoute(val teamJson: String)
@Serializable data class PlayerRoute(val playerJson: String)

private val routeJson = Json { ignoreUnknownKeys = true }

/** Opening and closing a page (taps, and a back swipe once it's let go). */
private val NavSlide = tween<IntOffset>(durationMillis = 320, easing = FastOutSlowInEasing)

/** While the back swipe is in progress the page tracks the finger one-to-one, so no easing of its own. */
private val GestureSlide = tween<IntOffset>(durationMillis = 320, easing = LinearEasing)

private fun NavHostController.openGame(game: Game) = navigate(GameRoute(routeJson.encodeToString(game))) { launchSingleTop = true }
private fun NavHostController.openTeam(team: Team) = navigate(TeamRoute(routeJson.encodeToString(team))) { launchSingleTop = true }
private fun NavHostController.openPlayer(player: Player) = navigate(PlayerRoute(routeJson.encodeToString(player))) { launchSingleTop = true }

@Composable
fun SidelineNavHost(vm: MainViewModel, sport: Sport) {
    val nav = rememberNavController()
    val watchlist by vm.watchlist.collectAsStateWithLifecycle()

    // Going back is gesture-only: the system back swipe from either screen edge pops one page. No screen draws a back arrow.
    //
    // Pages slide, like iOS: a new page slides in from the right over the one it came from, and swiping back slides it off the
    // screen in the direction of the swipe, following the finger (the library's default shrinks the page to 70% instead). The
    // page underneath moves a quarter of the way, so the two feel connected. Let go early and the page slides back into place.
    NavHost(
        navController = nav,
        startDestination = HomeRoute,
        enterTransition = { slideInHorizontally(NavSlide) { width -> width } },
        exitTransition = { slideOutHorizontally(NavSlide) { width -> -width / 4 } },
        popEnterTransition = { slideInHorizontally(NavSlide) { width -> -width / 4 } },
        popExitTransition = { slideOutHorizontally(NavSlide) { width -> width } },
        predictivePopEnterTransition = { edge ->
            slideInHorizontally(GestureSlide) { width -> if (edge == BackEventCompat.EDGE_RIGHT) width / 4 else -width / 4 }
        },
        predictivePopExitTransition = { edge ->
            slideOutHorizontally(GestureSlide) { width -> if (edge == BackEventCompat.EDGE_RIGHT) -width else width }
        },
    ) {
        composable<HomeRoute> { HomeShell(vm, sport, nav) }
        composable<GameRoute> { entry ->
            val game = routeJson.decodeFromString<Game>(entry.toRoute<GameRoute>().gameJson)
            GameDetailScreen(game, onOpenTeam = nav::openTeam, onOpenPlayer = nav::openPlayer)
        }
        composable<TeamRoute> { entry ->
            val team = routeJson.decodeFromString<Team>(entry.toRoute<TeamRoute>().teamJson)
            TeamRosterScreen(
                team = team,
                isFollowing = watchlist.contains(team),
                onToggleFollow = { vm.toggleFollow(team) },
                onOpenPlayer = nav::openPlayer,
            )
        }
        composable<PlayerRoute> { entry ->
            PlayerDetailScreen(routeJson.decodeFromString<Player>(entry.toRoute<PlayerRoute>().playerJson))
        }
    }
}

/** The two main screens (Games and My Teams) under the floating sport menu, plus the Settings and Add Teams sheets. */
@Composable
private fun HomeShell(vm: MainViewModel, sport: Sport, nav: NavHostController) {
    val shell by vm.shell.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val watchlist by vm.watchlist.collectAsStateWithLifecycle()
    val showSettings by vm.showSettings.collectAsStateWithLifecycle()
    val showPicker by vm.showTeamPicker.collectAsStateWithLifecycle()
    val commentaryMode by vm.commentaryMode.collectAsStateWithLifecycle()
    var preview by remember { mutableStateOf<CelebrationShow?>(null) }
    val league = shell.league(sport)

    Box(Modifier.fillMaxSize()) {
        when (shell.tab) {
            AppTab.GAMES -> {
                val college = sport.hasCollege && league == League.COLLEGE
                // Each sport and league gets its own Games screen: the pager, day strip and page loaders start fresh instead of
                // carrying over the last sport's positions (which left a newly opened sport's pages never loading).
                key(sport, college) {
                    GamesScreen(
                        sport = sport,
                        college = college,
                        settings = settings,
                        watchlist = watchlist,
                        onOpenGame = nav::openGame,
                    )
                }
            }
            AppTab.MY_TEAMS -> MyTeamsScreen(
                watchlist = watchlist,
                onOpenTeam = nav::openTeam,
                onRemove = vm::unfollow,
                onMakePrimary = vm::makePrimary,
                onAddTeams = { vm.setShowTeamPicker(true) },
                onOpenSettings = { vm.setShowSettings(true) },
            )
        }

        // The sport menu and the pro / college menu float at the bottom, spread evenly.
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SportSwitcher(
                sport = sport,
                myTeamsShowing = shell.tab == AppTab.MY_TEAMS,
                onSelectSport = vm::selectSport,
                onStar = vm::toggleMyTeams,
            )
            if (shell.tab == AppTab.GAMES && sport.hasCollege) {
                LeagueMenu(sport, league, onSelect = { vm.selectLeague(sport, it) })
            } else {
                Spacer(Modifier.width(LeagueMenuWidth))
            }
        }

        preview?.let { show -> CelebrationOverlay(show, onFinished = { if (preview?.id == show.id) preview = null }) }
    }

    if (showPicker) {
        TeamPickerSheet(initialSport = sport, watchlist = watchlist, onToggle = vm::toggleFollow, onDismiss = { vm.setShowTeamPicker(false) })
    }
    if (showSettings) {
        val primary = watchlist.primaryTeam
        SettingsSheet(
            settings = settings,
            primaryTeam = primary,
            commentaryMode = commentaryMode,
            actions = SettingsActions(
                setStadiumMode = vm::setStadiumMode,
                setAnnouncer = vm::setAnnouncer,
                setMovesExcitingGamesUp = vm::setMovesExcitingGamesUp,
                setCelebrationStyle = vm::setCelebrationStyle,
                previewCelebration = {
                    primary?.let {
                        vm.setShowSettings(false)
                        preview = CelebrationShow(listOf(colorFromHex(it.colorHex), colorFromHex(it.altColorHex)), settings.celebrationStyle)
                    }
                },
            ),
            onDismiss = { vm.setShowSettings(false) },
        )
    }
}
