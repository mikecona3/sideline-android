package com.michaelconaway.sideline.ui.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.michaelconaway.sideline.R
import com.michaelconaway.sideline.appContainer
import com.michaelconaway.sideline.data.GameOrdering
import com.michaelconaway.sideline.data.LiveHeat
import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.GameState
import com.michaelconaway.sideline.data.model.PlayItem
import com.michaelconaway.sideline.data.model.Sport
import com.michaelconaway.sideline.data.prefs.AppSettings
import com.michaelconaway.sideline.data.prefs.WatchlistState
import com.michaelconaway.sideline.ui.components.ErrorState
import com.michaelconaway.sideline.ui.components.GameRow
import com.michaelconaway.sideline.ui.components.ListHeading
import com.michaelconaway.sideline.ui.components.LoadingState
import com.michaelconaway.sideline.ui.components.MessageState
import com.michaelconaway.sideline.ui.components.PageBackdrop
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.distinctUntilChanged

/** Space at the bottom for the floating menu bar. */
val BottomBarClearance = 96.dp

/**
 * The week's (football) or day's schedule and scores, as pages swiped sideways. The week / day scroller sits at the top right;
 * games in progress show as big live cards at the top of the current week or today.
 */
@Composable
fun GamesScreen(
    sport: Sport,
    college: Boolean,
    settings: AppSettings,
    watchlist: WatchlistState,
    onOpenGame: (Game) -> Unit,
) {
    val container = LocalContext.current.appContainer
    val vm: GamesViewModel = viewModel(
        key = "games-${sport.key}-$college",
        factory = GamesViewModel.factory(container, sport, college),
    )
    val state by vm.state.collectAsStateWithLifecycle()
    val livePlays by vm.livePlays.collectAsStateWithLifecycle()

    // Refresh only while the screen is on screen (the iOS polling stopped when the tab was hidden too).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.startPolling() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.stopPolling() }

    Box(Modifier.fillMaxSize()) {
        PageBackdrop()
        when {
            !state.isReady && state.bootstrapError != null -> ErrorState(
                title = stringResource(R.string.couldnt_load_games),
                message = state.bootstrapError,
                onRetry = vm::bootstrap,
                modifier = Modifier.align(Alignment.Center),
            )
            !state.isReady -> LoadingState(stringResource(R.string.loading_games))
            else -> GamesPager(vm, state, livePlays, settings, watchlist, onOpenGame)
        }

        if (state.isReady && state.items.isNotEmpty()) {
            WeekStrip(
                items = state.items,
                selectedSlot = state.selectedSlot,
                defaultCaption = stringResource(R.string.week_caption),
                accessibilityLabel = stringResource(if (state.byDay) R.string.no_games_day else R.string.week_caption),
                accessibilityValue = slotLabel(state, state.selectedSlot),
                onSelect = vm::select,
                onGoToCurrent = vm::goToCurrent,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 4.dp, end = 16.dp),
            )
        }
    }
}

/** "Week 5", "Wild Card", or "Sunday, November 2". */
@Composable
fun slotLabel(state: GamesUiState, slot: Int): String {
    if (state.byDay) {
        val day = state.days.getOrNull(slot - 1) ?: return ""
        return day.format(DateTimeFormatter.ofPattern("EEEE, MMMM d"))
    }
    return when (state.seasonType) {
        1 -> stringResource(R.string.pre_week_n, slot)
        3 -> when (slot) {
            1 -> stringResource(R.string.wild_card)
            2 -> stringResource(R.string.divisional)
            3 -> stringResource(R.string.conf_champ)
            4 -> stringResource(R.string.pro_bowl)
            5 -> stringResource(R.string.super_bowl)
            else -> stringResource(R.string.playoffs_week_n, slot)
        }
        else -> stringResource(R.string.week_n, slot)
    }
}

@Composable
private fun GamesPager(
    vm: GamesViewModel,
    state: GamesUiState,
    livePlays: Map<String, List<PlayItem>>,
    settings: AppSettings,
    watchlist: WatchlistState,
    onOpenGame: (Game) -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = state.selectedSlot - 1) { state.items.size }

    // A swipe changes the week or day...
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.distinctUntilChanged().collect { vm.select(it + 1) }
    }
    // ...and a change from the scroller pages to it.
    LaunchedEffect(state.selectedSlot) {
        if (pagerState.settledPage != state.selectedSlot - 1) pagerState.animateScrollToPage(state.selectedSlot - 1)
    }

    HorizontalPager(state = pagerState, beyondViewportPageCount = 1, key = { it }) { page ->
        val slot = page + 1
        // Keyed on the page's own date too, so a page loads again if a calendar refresh moves a different day into this slot.
        LaunchedEffect(vm, slot, state.days.getOrNull(page)) { vm.ensureLoaded(slot) }
        val pageState by vm.page(slot).collectAsStateWithLifecycle()
        GamesPage(
            pageState = pageState,
            byDay = state.byDay,
            showsLive = slot == state.currentSlot,
            livePlays = livePlays,
            settings = settings,
            watchlist = watchlist,
            onRefresh = { vm.refresh(slot) },
            onOpenGame = onOpenGame,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GamesPage(
    pageState: PageState,
    byDay: Boolean,
    showsLive: Boolean,
    livePlays: Map<String, List<PlayItem>>,
    settings: AppSettings,
    watchlist: WatchlistState,
    onRefresh: () -> Unit,
    onOpenGame: (Game) -> Unit,
) {
    val board = pageState.board
    when {
        board == null && pageState.error != null -> ErrorState(
            title = stringResource(R.string.couldnt_load_games),
            message = pageState.error,
            onRetry = onRefresh,
            modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(top = 60.dp),
        )
        board == null -> LoadingState(stringResource(R.string.loading_games))
        board.games.isEmpty() -> Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(top = 60.dp)) {
            MessageState(
                title = stringResource(if (byDay) R.string.no_games_day else R.string.no_games_week),
                icon = Icons.Rounded.EventBusy,
            )
        }
        else -> PullToRefreshBox(isRefreshing = pageState.isLoading && board.games.none { it.isLive }, onRefresh = onRefresh) {
            val games = GameOrdering.sorted(board.games)
            val listState = rememberLazyListState()
            val cardsState = rememberLazyListState()
            val live = rememberHeldLiveOrder(
                games = if (showsLive) games.filter { it.isLive } else emptyList(),
                settings = settings,
                watchlist = watchlist,
                isScrolling = { listState.isScrollInProgress || cardsState.isScrollInProgress },
                isOnFirstCard = { cardsState.firstVisibleItemIndex == 0 && cardsState.firstVisibleItemScrollOffset < 40 },
            )
            val rest = if (live.isEmpty()) games else games.filterNot { it.isLive }
            val firstFinalId = rest.firstOrNull { it.state == GameState.POST }?.id
            val screenWidth = LocalConfiguration.current.screenWidthDp.dp

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = BottomBarClearance),
            ) {
                // Clears the week / day scroller in the top-right corner. (Each live card now carries its own LIVE pill.)
                item(key = "top") { Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars).height(58.dp)) }
                if (live.isNotEmpty()) {
                    item(key = "live-cards") {
                        LazyRow(
                            state = cardsState,
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(live, key = { it.id }) { game ->
                                LiveCard(
                                    game = game,
                                    plays = livePlays[game.id].orEmpty(),
                                    onClick = { onOpenGame(game) },
                                    // Cards fill the width, with the next one peeking in when there are several. When the order
                                    // changes, the cards glide to their new places.
                                    modifier = Modifier
                                        .animateItem()
                                        .padding(bottom = 4.dp)
                                        .width(if (live.size > 1) screenWidth - 48.dp else screenWidth - 24.dp),
                                )
                            }
                        }
                    }
                    if (rest.any { it.state == GameState.PRE }) item(key = "upcoming") { ListHeading(stringResource(R.string.upcoming)) }
                }
                items(rest, key = { it.id }) { game ->
                    if (game.id == firstFinalId) ListHeading(stringResource(R.string.final_heading))
                    GameRow(game, onClick = { onOpenGame(game) })
                }
            }
        }
    }
}


/**
 * The live cards in a steady order (like iOS): it follows [rankLive], but changes at most once every 20 seconds, never while the list
 * or the cards are being scrolled, and only while the first card is showing, so the game someone is watching never jumps away.
 * A game that just started is added where the ranking puts it, and one that ended drops out right away.
 */
@Composable
private fun rememberHeldLiveOrder(
    games: List<Game>,
    settings: AppSettings,
    watchlist: WatchlistState,
    isScrolling: () -> Boolean,
    isOnFirstCard: () -> Boolean,
): List<Game> {
    var order by remember { mutableStateOf<List<String>>(emptyList()) }
    var lastReorder by remember { mutableLongStateOf(0L) }
    val latestGames by rememberUpdatedState(games)
    val latestSettings by rememberUpdatedState(settings)
    val latestWatchlist by rememberUpdatedState(watchlist)

    LaunchedEffect(Unit) {
        while (true) {
            val target = rankLive(latestGames, latestSettings, latestWatchlist).map { it.id }
            val now = System.currentTimeMillis()
            val first = order.isEmpty() && target.isNotEmpty()
            if (target != order && (first || (!isScrolling() && isOnFirstCard() && now - lastReorder >= 20_000))) {
                order = target
                lastReorder = now
            }
            delay(2.seconds)
        }
    }

    val byId = games.associateBy { it.id }
    val held = order.mapNotNull { byId[it] }
    return held + rankLive(games, settings, watchlist).filter { it.id !in order }
}

/** Your teams' games first; within each group the most exciting first (when that setting is on), then by start time. */
private fun rankLive(games: List<Game>, settings: AppSettings, watchlist: WatchlistState): List<Game> {
    fun isFavorite(g: Game) = watchlist.contains(g.home.team) || watchlist.contains(g.away.team)
    fun sorted(list: List<Game>) = if (!settings.movesExcitingGamesUp) list.sortedBy { it.dateMillis }
    else list.sortedWith(compareByDescending<Game> { LiveHeat.score(it) }.thenBy { it.dateMillis })
    return sorted(games.filter(::isFavorite)) + sorted(games.filterNot(::isFavorite))
}
