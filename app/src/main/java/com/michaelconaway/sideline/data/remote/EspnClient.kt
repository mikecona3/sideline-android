package com.michaelconaway.sideline.data.remote

import com.michaelconaway.sideline.data.LeagueDay
import com.michaelconaway.sideline.data.LiveSimulator
import com.michaelconaway.sideline.data.model.BoxCategory
import com.michaelconaway.sideline.data.model.BoxRow
import com.michaelconaway.sideline.data.model.DriveItem
import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.GameDetail
import com.michaelconaway.sideline.data.model.GameExtras
import com.michaelconaway.sideline.data.model.GameSituation
import com.michaelconaway.sideline.data.model.GameState
import com.michaelconaway.sideline.data.model.GameTeam
import com.michaelconaway.sideline.data.model.LeaderLine
import com.michaelconaway.sideline.data.model.Player
import com.michaelconaway.sideline.data.model.PlayItem
import com.michaelconaway.sideline.data.model.QuarterScores
import com.michaelconaway.sideline.data.model.RosterGroup
import com.michaelconaway.sideline.data.model.Scoreboard
import com.michaelconaway.sideline.data.model.Sport
import com.michaelconaway.sideline.data.model.StandingRow
import com.michaelconaway.sideline.data.model.StandingsTable
import com.michaelconaway.sideline.data.model.Team
import com.michaelconaway.sideline.data.model.TeamBox
import com.michaelconaway.sideline.data.model.TeamLeaders
import com.michaelconaway.sideline.data.model.TeamStatLine
import com.michaelconaway.sideline.data.model.WinProbPoint
import java.io.IOException
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.temporal.ChronoField
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.CacheControl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

class SportsDataException(message: String) : IOException(message)

/**
 * Talks to ESPN's free, public-but-unofficial site API (no key needed). It can change without notice, so every
 * response is read tolerantly and mapped into app models here, in one place.
 */
class EspnClient(
    private val sport: Sport,
    private val isCollege: Boolean,
    private val http: OkHttpClient,
    /** Debug builds only: made-up live games added to the current week or today (null in release builds). */
    private val simulator: LiveSimulator? = null,
) {
    /** The current week as ESPN last reported it, so the made-up games go on that week's page only. */
    @Volatile private var currentWeekSeen: Int? = null

    private fun Scoreboard.withSimulated(): Scoreboard {
        val made = simulator?.games(sport, isCollege).orEmpty()
        return if (made.isEmpty()) this else copy(games = made + games.filterNot { real -> made.any { it.id == real.id } })
    }

    private val baseUrl = "https://site.api.espn.com/apis/site/v2/sports/${path(sport, isCollege)}"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val teamsMutex = Mutex()
    private var teamsCache: List<Team>? = null

    /**
     * One ESPN date's scoreboard, shared for a few seconds. Neighbouring days overlap (a 6 AM–6 AM day spans two ESPN dates), and
     * the Games screen asks for today while the calendar is still loading, so identical requests join the one already on the way
     * instead of downloading the same data again. Kept shorter than the 5-second live refresh so scores never go stale.
     */
    private class DateEntry(val at: Long, val board: Deferred<Scoreboard>)

    private val dateBoards = ConcurrentHashMap<String, DateEntry>()
    private val requestScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // region Teams & roster

    suspend fun fetchTeams(): List<Team> = teamsMutex.withLock {
        teamsCache?.let { return it }
        val root = get("/teams", if (isCollege) mapOf("limit" to "1000") else emptyMap())
        val teams = root["sports"].arr.flatMap { it["leagues"].arr }.flatMap { it["teams"].arr }
            .mapNotNull { wrapper ->
                val dto = wrapper["team"]
                if (dto["isActive"].bool == false) null else makeTeam(dto)
            }
            .sortedBy { it.displayName }
        teamsCache = teams
        teams
    }

    suspend fun fetchRoster(teamId: String): List<Player> {
        val team = fetchTeams().firstOrNull { it.id == teamId } ?: throw SportsDataException("That team couldn't be found.")
        val root = get("/teams/$teamId/roster")
        val players = mutableListOf<Player>()
        for (group in root["athletes"].arr) {
            val rosterGroup = RosterGroup.fromEspn(group["position"].str)
            val items = group["items"].arr
            if (items.isNotEmpty()) {
                items.mapNotNullTo(players) { makePlayer(it, rosterGroup, team) }
            } else if (group["id"] != null) {
                // Basketball and hockey send a flat list of athletes.
                makePlayer(group, RosterGroup.OFFENSE, team)?.let(players::add)
            }
        }
        return players
    }

    // endregion

    // region Scoreboard

    /** Pass null for both to get the current week. */
    suspend fun fetchScoreboard(week: Int?, seasonType: Int?): Scoreboard {
        val board = fetchRealScoreboard(week, seasonType)
        if (simulator == null) return board
        if (week == null) {
            currentWeekSeen = board.week
            return board.withSimulated()
        }
        return if (week == currentWeekSeen) board.withSimulated() else board
    }

    private suspend fun fetchRealScoreboard(week: Int?, seasonType: Int?): Scoreboard {
        if (isCollege && sport == Sport.FOOTBALL) return fetchCollegeScoreboard(week)
        val query = buildMap {
            week?.let { put("week", it.toString()) }
            seasonType?.let { put("seasontype", it.toString()) }
        }
        val board = scoreboard(query, week, seasonType)

        // Asking for "the current week": once every game in it is final, give the next week right away.
        val current = board.week
        if (week != null || seasonType != null || current == null || board.games.isEmpty() ||
            !board.games.all { it.state == GameState.POST }
        ) return board
        val lastWeek = when (board.seasonType ?: 2) {
            1 -> 4
            3 -> 5
            else -> 18
        }
        if (current >= lastWeek) return board
        val nextQuery = buildMap {
            put("week", (current + 1).toString())
            board.seasonType?.let { put("seasontype", it.toString()) }
        }
        val next = runCatching { scoreboard(nextQuery, current + 1, board.seasonType) }.getOrNull()
        return if (next != null && next.games.isNotEmpty()) next else board
    }

    /** One week of college football (FBS). null asks for the current week. */
    suspend fun fetchCollegeScoreboard(week: Int?): Scoreboard {
        val query = buildMap {
            put("groups", "80")
            put("limit", "300")
            if (week != null) {
                put("week", week.toString())
                put("seasontype", "2")
            }
        }
        return scoreboard(query, week, 2)
    }

    /** The days this sport has games on (YYYYMMDD), from ESPN's season calendar. Empty if unknown. */
    suspend fun fetchGameDays(): Set<String> {
        val root = get("/scoreboard")
        val days = root["leagues"].arr.firstOrNull()?.get("calendar").arr.mapNotNull { entry ->
            entry.str?.take(10)?.replace("-", "")?.takeIf { it.length == 8 }
        }.toSet()
        // With made-up games, today has to be on the day bar even when there are no real games.
        return if (simulator != null && days.isNotEmpty()) days + LeagueDay.easternKeys(LeagueDay.today()) else days
    }

    /** One day's games (6 AM to 6 AM local), asking ESPN for each Eastern date it overlaps, in parallel. */
    suspend fun fetchScoreboard(day: LocalDate): Scoreboard {
        val span = LeagueDay.interval(day)
        val boards = coroutineScope { LeagueDay.easternKeys(day).map { key -> async { dateBoard(key) } }.awaitAll() }
        val first = boards.firstOrNull()
        val inDay = boards.flatMap { it.games }.filter { it.dateMillis in span }.distinctBy { it.id }.sortedBy { it.dateMillis }
        val board = Scoreboard(first?.week, first?.seasonType, first?.year, inDay)
        return if (simulator != null && day == LeagueDay.today()) board.withSimulated() else board
    }

    /** One ESPN date, joining an identical request made in the last few seconds (or still on the way). */
    private suspend fun dateBoard(key: String): Scoreboard {
        val now = System.currentTimeMillis()
        val entry = dateBoards.compute(key) { _, existing ->
            // A failed request reports itself as cancelled, so it's never reused.
            val reusable = existing != null && now - existing.at < SHARE_MILLIS && !existing.board.isCancelled
            if (reusable) existing else DateEntry(now, requestScope.async { scoreboard(mapOf("dates" to key), null, null) })
        }!!
        return try {
            entry.board.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            dateBoards.remove(key, entry)
            throw e
        }
    }

    private suspend fun scoreboard(query: Map<String, String>, week: Int?, seasonType: Int?): Scoreboard {
        val q = query.toMutableMap()
        if (isCollege && sport == Sport.BASKETBALL) {
            q["groups"] = "50"
            q["limit"] = "400"
        }
        val root = get("/scoreboard", q)
        val games = root["events"].arr.mapNotNull { event ->
            val id = event["id"].str?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val competition = event["competitions"].arr.firstOrNull() ?: return@mapNotNull null
            makeGame(id, event["shortName"].str, event["date"].str, event["status"], competition)
        }.sortedBy { it.dateMillis }
        return Scoreboard(
            week = root["week"]["number"].int ?: week,
            seasonType = root["season"]["type"].int ?: seasonType,
            year = root["season"]["year"].int,
            games = games,
        )
    }

    // endregion

    // region Game detail

    suspend fun fetchGameDetail(gameId: String): GameDetail {
        simulator?.detail(gameId)?.let { return it }
        val root = get("/summary", mapOf("event" to gameId))
        return withContext(Dispatchers.Default) { mapDetail(gameId, root) }
    }

    private fun mapDetail(gameId: String, root: JsonElement): GameDetail {
        val game = root["header"]["competitions"].arr.firstOrNull()?.let { makeGame(gameId, null, null, null, it) }

        val teamsById = HashMap<String, Team>()
        root["boxscore"]["teams"].arr.forEach { box -> makeTeam(box["team"])?.let { teamsById[it.id] = it } }
        game?.let {
            teamsById[it.away.team.id] = it.away.team
            teamsById[it.home.team.id] = it.home.team
        }

        var scoringPlays = root["scoringPlays"].arr.mapIndexed { i, play ->
            makePlay(play, "score-$i", resolveTeam(play["team"], teamsById), forceScoring = true)
        }
        // Basketball and hockey send one flat list of plays instead of drives and scoring plays.
        val flatPlays = if (root["drives"] == null && root["scoringPlays"] == null) flatPlayItems(root["plays"].arr, teamsById) else emptyList()
        if (scoringPlays.isEmpty()) scoringPlays = flatPlays.filter { it.isScoring }

        val drives = mutableListOf<DriveItem>()
        var currentDriveId: String? = null
        root["drives"]["current"]?.obj?.let {
            val drive = makeDrive(it, "drive-current", true, teamsById)
            currentDriveId = drive.id
            drives += drive
        }
        val previous = root["drives"]["previous"].arr.mapIndexed { i, d -> makeDrive(d, "drive-$i", false, teamsById) }
            .filter { it.id != currentDriveId }
        drives += previous.reversed()
        if (drives.isEmpty() && flatPlays.isNotEmpty()) {
            val periods = flatPlays.mapNotNull { it.period }.distinct().sorted()
            for (period in periods.reversed()) {
                drives += DriveItem(
                    id = "period-$period", teamAbbreviation = null, teamColorHex = null, result = null, summary = null,
                    plays = flatPlays.filter { it.period == period },
                    isCurrent = period == periods.last() && game?.isLive == true,
                )
            }
        }

        // Team stats (away vs home)
        val boxTeams = root["boxscore"]["teams"].arr
        val awayBox = boxTeams.firstOrNull { it["homeAway"].str == "away" } ?: boxTeams.firstOrNull()
        val homeBox = boxTeams.firstOrNull { it["homeAway"].str == "home" } ?: boxTeams.lastOrNull()
        val teamStats = mutableListOf<TeamStatLine>()
        if (awayBox != null && homeBox != null) {
            val homeStats = homeBox["statistics"].arr
            awayBox["statistics"].arr.forEachIndexed { index, stat ->
                val key = stat["name"].str ?: "stat"
                val homeStat = homeStats.firstOrNull { it["name"].str != null && it["name"].str == stat["name"].str }
                    ?: homeStats.getOrNull(index)
                teamStats += TeamStatLine("$index-$key", stat["label"].str ?: key, stat["displayValue"].str ?: "-", homeStat["displayValue"].str ?: "-")
            }
        }

        // Player box score
        val boxScore = root["boxscore"]["players"].arr.mapNotNull { teamPlayers ->
            val team = resolveTeam(teamPlayers["team"], teamsById) ?: return@mapNotNull null
            val categories = teamPlayers["statistics"].arr.mapIndexed { ci, category ->
                val keys = category["keys"].arr.mapNotNull { it.str }
                // Hockey skaters come with 20-odd columns; keep the ones people read.
                val keep: List<Int>? = if (sport == Sport.HOCKEY && "ytdGoals" in keys) {
                    listOf("goals", "assists", "plusMinus", "shotsTotal", "hits", "blockedShots", "takeaways", "giveaways", "timeOnIce", "penaltyMinutes")
                        .mapNotNull { k -> keys.indexOf(k).takeIf { it >= 0 } }
                } else null
                fun pick(values: List<String>): List<String> = keep?.mapNotNull { values.getOrNull(it) } ?: values
                val rows = category["athletes"].arr.mapIndexedNotNull { ri, entry ->
                    val stats = entry["stats"].arr.map { it.str ?: "" }
                    if (sport != Sport.FOOTBALL && stats.isEmpty()) return@mapIndexedNotNull null
                    BoxRow(entry["athlete"]["id"].str ?: "$ci-$ri", entry["athlete"]["displayName"].str ?: "—", pick(stats))
                }
                val name = category["name"].str ?: "category-$ci"
                val title = category["text"].str?.takeIf { it.isNotEmpty() }
                    ?: category["name"].str?.replaceFirstChar { it.uppercase() }?.takeIf { it.isNotEmpty() }
                    ?: "Players"
                BoxCategory(
                    id = "$name-$ci", title = title,
                    labels = pick(category["labels"].arr.map { it.str ?: "" }),
                    rows = rows,
                    totals = pick(category["totals"].arr.map { it.str ?: "" }),
                )
            }
            TeamBox(team.id, team.abbreviation, categories)
        }

        return GameDetail(game, scoringPlays, drives, teamStats, boxScore, makeExtras(root))
    }

    private fun makeExtras(root: JsonElement): GameExtras {
        val competitors = root["header"]["competitions"].arr.firstOrNull()?.get("competitors").arr
        val away = competitors.firstOrNull { it["homeAway"].str == "away" }
        val home = competitors.firstOrNull { it["homeAway"].str == "home" }
        var quarterScores: QuarterScores? = null
        if (away != null && home != null) {
            val awayScores = away["linescores"].arr.map { it["displayValue"].str ?: "-" }
            val homeScores = home["linescores"].arr.map { it["displayValue"].str ?: "-" }
            val count = maxOf(awayScores.size, homeScores.size)
            if (count > 0) {
                val regulation = if (sport == Sport.HOCKEY) 3 else 4
                val labels = (0 until count).map {
                    when {
                        it < regulation -> (it + 1).toString()
                        it == regulation -> "OT"
                        else -> "OT${it - regulation + 1}"
                    }
                }
                quarterScores = QuarterScores(
                    labels,
                    (0 until count).map { awayScores.getOrElse(it) { "-" } },
                    (0 until count).map { homeScores.getOrElse(it) { "-" } },
                )
            }
        }

        val leaders = root["leaders"].arr.mapIndexedNotNull { teamIndex, entry ->
            val lines = entry["leaders"].arr.mapIndexedNotNull { index, category ->
                val top = category["leaders"].arr.firstOrNull() ?: return@mapIndexedNotNull null
                val name = top["athlete"]["displayName"].str ?: return@mapIndexedNotNull null
                LeaderLine(
                    id = "$teamIndex-${category["name"].str ?: index}",
                    title = category["displayName"].str ?: category["name"].str ?: "Leader",
                    playerName = name,
                    position = top["athlete"]["position"]["abbreviation"].str,
                    value = top["displayValue"].str ?: "",
                )
            }
            if (lines.isEmpty()) null
            else TeamLeaders(entry["team"]["id"].str ?: teamIndex.toString(), entry["team"]["abbreviation"].str ?: "-", lines)
        }

        val winProbability = root["winprobability"].arr.mapNotNull { point ->
            point["homeWinPercentage"].double?.let { WinProbPoint(point["playId"].str, it) }
        }

        val standings = root["standings"]["groups"].arr.firstOrNull()?.let { group ->
            val rows = group["standings"]["entries"].arr.mapIndexedNotNull { index, entry ->
                val team = entry["team"].str?.takeIf { it.isNotEmpty() } ?: return@mapIndexedNotNull null
                fun stat(name: String) = entry["stats"].arr.firstOrNull { it["name"].str == name }?.get("displayValue").str ?: "-"
                StandingRow("$index-$team", team, stat("overall"), stat("pointsFor"), stat("pointsAgainst"))
            }
            if (rows.isEmpty()) null else StandingsTable(group["header"].str ?: "Standings", rows)
        }

        return GameExtras(quarterScores, leaders, winProbability, standings)
    }

    // endregion

    // region Networking

    private suspend fun get(path: String, query: Map<String, String> = emptyMap()): JsonElement = withContext(Dispatchers.IO) {
        val url = (baseUrl + path).toHttpUrl().newBuilder().apply {
            query.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build()
        val request = Request.Builder().url(url).cacheControl(CacheControl.FORCE_NETWORK).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw SportsDataException("The server responded with an error (${response.code}).")
            json.parseToJsonElement(response.body.string())
        }
    }

    // endregion

    // region Mapping

    private fun makeTeam(dto: JsonElement?): Team? {
        val id = dto["id"].str?.takeIf { it.isNotEmpty() } ?: return null
        val abbreviation = dto["abbreviation"].str?.takeIf { it.isNotEmpty() } ?: return null
        return Team(
            id = id,
            abbreviation = abbreviation,
            displayName = dto["displayName"].str ?: abbreviation,
            // College: the nickname ("Fighting Illini") is the short name, so "Illinois" is the location above it.
            shortName = (if (isCollege) dto["name"].str else null) ?: dto["shortDisplayName"].str ?: dto["name"].str ?: abbreviation,
            colorHex = dto["color"].str ?: "333333",
            altColorHex = dto["alternateColor"].str ?: "999999",
            sport = if (sport == Sport.FOOTBALL) null else sport,
            isCollege = if (isCollege) true else null,
        )
    }

    private fun resolveTeam(dto: JsonElement?, teams: Map<String, Team>): Team? {
        if (dto == null) return null
        dto["id"].str?.let { id -> teams[id]?.let { return it } }
        return makeTeam(dto)
    }

    private fun makePlayer(athlete: JsonElement, group: RosterGroup, team: Team): Player? {
        val id = athlete["id"].str?.takeIf { it.isNotEmpty() } ?: return null
        val name = athlete["displayName"].str ?: athlete["fullName"].str ?: "Unknown"
        return Player(
            id = id,
            name = name,
            shortName = athlete["shortName"].str ?: name,
            jersey = athlete["jersey"].str?.takeIf { it.isNotEmpty() },
            positionAbbr = athlete["position"]["abbreviation"].str ?: "—",
            positionName = athlete["position"]["displayName"].str ?: athlete["position"]["name"].str ?: "",
            group = group,
            headshotUrl = athlete["headshot"]["href"].str,
            age = athlete["age"].int,
            height = athlete["displayHeight"].str,
            weight = athlete["displayWeight"].str,
            experienceYears = athlete["experience"]["years"].int,
            college = athlete["college"]["name"].str,
            injuryStatus = athlete["injuries"].arr.firstOrNull()?.get("status").str,
            rosterStatus = athlete["status"]["name"].str,
            teamId = team.id,
            teamAbbreviation = team.abbreviation,
            teamColorHex = team.colorHex,
        )
    }

    private fun makeGame(id: String, shortName: String?, date: String?, eventStatus: JsonElement?, competition: JsonElement): Game? {
        val competitors = competition["competitors"].arr
        val awayDto = competitors.firstOrNull { it["homeAway"].str == "away" } ?: competitors.lastOrNull() ?: return null
        val homeDto = competitors.firstOrNull { it["homeAway"].str == "home" } ?: competitors.firstOrNull() ?: return null
        val away = makeGameTeam(awayDto) ?: return null
        val home = makeGameTeam(homeDto) ?: return null

        val status = competition["status"] ?: eventStatus
        val state = GameState.fromEspn(status["type"]["state"].str)
        val detail = status["type"]["shortDetail"].str ?: status["type"]["detail"].str ?: ""
        val situation = if (state == GameState.LIVE) competition["situation"]?.obj?.let {
            GameSituation(it["downDistanceText"].str, it["possession"].str, it["isRedZone"].bool ?: false)
        } else null
        val broadcast = competition["broadcast"].str?.takeIf { it.isNotEmpty() }
            ?.let { if (it.contains("prime", ignoreCase = true)) "Prime" else it }

        return Game(
            id = id,
            dateMillis = parseDate(competition["date"].str ?: date) ?: FAR_FUTURE,
            shortName = shortName ?: "${away.team.abbreviation} @ ${home.team.abbreviation}",
            state = state,
            statusDetail = detail,
            away = away,
            home = home,
            broadcast = broadcast,
            situation = situation,
        )
    }

    private fun makeGameTeam(dto: JsonElement): GameTeam? {
        val team = makeTeam(dto["team"]) ?: return null
        val records = dto["records"].arr
        val record = records.firstOrNull { it["type"].str == "total" }?.get("summary").str ?: records.firstOrNull()?.get("summary").str
        return GameTeam(team, dto["score"].str?.takeIf { it.isNotEmpty() }, record, dto["winner"].bool ?: false)
    }

    /** Basketball and hockey's flat play list, oldest first. Hockey's faceoffs and stoppages are left out. */
    private fun flatPlayItems(plays: List<JsonElement>, teams: Map<String, Team>): List<PlayItem> {
        val skipped = setOf("face off", "stoppage", "period start", "period end")
        return plays.mapIndexedNotNull { index, play ->
            if (sport == Sport.HOCKEY && (play["type"]["text"].str ?: "").lowercase() in skipped) return@mapIndexedNotNull null
            makePlay(play, "play-$index", resolveTeam(play["team"], teams)).copy(isHalves = isCollege && sport == Sport.BASKETBALL)
        }
    }

    private fun makeDrive(dto: JsonElement, fallbackId: String, isCurrent: Boolean, teams: Map<String, Team>): DriveItem {
        val team = resolveTeam(dto["team"], teams)
        val driveId = dto["id"].str ?: fallbackId
        return DriveItem(
            id = driveId,
            teamAbbreviation = team?.abbreviation,
            teamColorHex = team?.colorHex,
            result = dto["displayResult"].str ?: dto["shortDisplayResult"].str,
            summary = dto["description"].str,
            plays = dto["plays"].arr.mapIndexed { i, p -> makePlay(p, "$driveId-play-$i", team) },
            isCurrent = isCurrent,
        )
    }

    private fun makePlay(dto: JsonElement, fallbackId: String, team: Team?, forceScoring: Boolean = false) = PlayItem(
        id = dto["id"].str ?: fallbackId,
        text = dto["text"].str ?: "",
        typeText = dto["type"]["text"].str,
        period = dto["period"]["number"].int,
        clock = dto["clock"]["displayValue"].str,
        awayScore = dto["awayScore"].int,
        homeScore = dto["homeScore"].int,
        isScoring = forceScoring || dto["scoringPlay"].bool == true,
        teamAbbreviation = team?.abbreviation,
        teamColorHex = team?.colorHex,
        // ESPN uses a huge negative number when a play has no position.
        x = dto["coordinate"]["x"].double?.takeIf { it > -1000 },
        y = dto["coordinate"]["y"].double?.takeIf { it > -1000 },
        isShot = dto["shootingPlay"].bool == true,
        pointsAttempted = dto["pointsAttempted"].int,
    )

    // endregion

    companion object {
        private const val FAR_FUTURE = 4_102_444_800_000L // 2100-01-01
        private const val SHARE_MILLIS = 4_000L

        private fun path(sport: Sport, isCollege: Boolean): String = when {
            !isCollege -> sport.espnPath
            sport == Sport.BASKETBALL -> "basketball/mens-college-basketball"
            else -> "football/college-football"
        }

        /** ESPN sends "2026-10-26T00:20Z" (no seconds), so seconds and fractions are optional. */
        private val dateFormat: DateTimeFormatter = DateTimeFormatterBuilder()
            .appendPattern("yyyy-MM-dd'T'HH:mm")
            .optionalStart().appendPattern(":ss").optionalEnd()
            .optionalStart().appendFraction(ChronoField.NANO_OF_SECOND, 0, 9, true).optionalEnd()
            .appendOffset("+HH:MM", "Z")
            .toFormatter()

        fun parseDate(value: String?): Long? {
            if (value.isNullOrEmpty()) return null
            return runCatching { OffsetDateTime.parse(value, dateFormat).toInstant().toEpochMilli() }.getOrNull()
        }
    }
}
