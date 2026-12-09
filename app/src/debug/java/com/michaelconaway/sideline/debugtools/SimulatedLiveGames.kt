package com.michaelconaway.sideline.debugtools

import com.michaelconaway.sideline.data.LiveSimulator
import com.michaelconaway.sideline.data.StoreScreenshots
import com.michaelconaway.sideline.data.model.DriveItem
import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.GameDetail
import com.michaelconaway.sideline.data.model.GameExtras
import com.michaelconaway.sideline.data.model.GameSituation
import com.michaelconaway.sideline.data.model.GameState
import com.michaelconaway.sideline.data.model.GameTeam
import com.michaelconaway.sideline.data.model.PlayItem
import com.michaelconaway.sideline.data.model.Sport
import com.michaelconaway.sideline.data.model.Team
import com.michaelconaway.sideline.data.model.TeamStatLine
import com.michaelconaway.sideline.data.model.WinProbPoint
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Debug builds only (port of the iOS SimulatedLiveService): two made-up live games in each league, so the live screens (the field,
 * the play feed, the live cards, celebrations) can be tried any time with no real game on. The games never end; their clocks and
 * plays keep moving while the app runs, and they start again from the same spot each launch. Everything else is real ESPN data.
 *
 * The second game is always exciting: tied or one score apart in the last minutes, with big plays, so it always rates as hot and
 * shows how the exciting-games ordering works.
 */
class SimulatedLiveGames(private val startedAt: Long = System.currentTimeMillis()) : LiveSimulator {

    private val leagues = listOf(
        League(Sport.FOOTBALL, college = false),
        League(Sport.FOOTBALL, college = true),
        League(Sport.BASKETBALL, college = false),
        League(Sport.BASKETBALL, college = true),
        League(Sport.HOCKEY, college = false),
    )

    override fun games(sport: Sport, college: Boolean): List<Game> =
        leagues.firstOrNull { it.sport == sport && it.college == (college && sport.hasCollege) }?.games().orEmpty()

    override fun detail(gameId: String): GameDetail? {
        for (league in leagues) for (variant in Variant.entries) {
            if (league.simId(variant) == gameId) return league.detail(variant)
        }
        return null
    }

    /** The calm game, and the always-exciting one. */
    private enum class Variant { CALM, EXCITING }

    private data class Generated(
        val plays: List<PlayItem>,
        val awayScore: Int,
        val homeScore: Int,
        val downDistance: String?,
        val possession: String?,
        val isRedZone: Boolean,
        val periodNumber: Int,
        val clock: String,
    )

    private data class Step(
        val text: String,
        val type: String,
        val byAway: Boolean,
        val awayPoints: Int = 0,
        val homePoints: Int = 0,
        val downDistance: String? = null,
        val possession: String? = null,
        val isRedZone: Boolean = false,
        val x: Double? = null,
        val y: Double? = null,
        val isShot: Boolean = false,
        val pointsAttempted: Int? = null,
    )

    private inner class League(val sport: Sport, val college: Boolean) {
        /** College basketball is played in two halves of 20 minutes. */
        private val isHalves = college && sport == Sport.BASKETBALL

        fun simId(variant: Variant): String =
            (if (college) "sim-college-${sport.key}" else "sim-${sport.key}") + if (variant == Variant.EXCITING) "-hot" else ""

        /** Both made-up games, the exciting one first. */
        fun games(): List<Game> = listOf(makeGame(generate(Variant.EXCITING), Variant.EXCITING), makeGame(generate(Variant.CALM), Variant.CALM))

        // region Clock

        /** One play every few seconds, so the screens have something to show. */
        private val secondsPerPlay = when (sport) {
            Sport.FOOTBALL -> 7.0
            Sport.BASKETBALL -> 4.0
            Sport.HOCKEY -> 6.0
        }

        private val playCount: Int get() = ((System.currentTimeMillis() - startedAt) / 1000.0 / secondsPerPlay).toInt() + 1

        /** Where the game is when the app opens: football in the 3rd quarter, the others in the 2nd. */
        private val startingSeconds = when (sport) {
            Sport.FOOTBALL -> 2 * 15 * 60 + 302
            Sport.BASKETBALL -> if (isHalves) 20 * 60 + 400 else 12 * 60 + 400
            Sport.HOCKEY -> 20 * 60 + 600
        }

        private val secondsPerPlayInGame = when (sport) {
            Sport.FOOTBALL -> 35
            Sport.BASKETBALL -> 16
            Sport.HOCKEY -> 25
        }

        private val periodLength = when (sport) {
            Sport.FOOTBALL -> 15 * 60
            Sport.BASKETBALL -> if (isHalves) 20 * 60 else 12 * 60
            Sport.HOCKEY -> 20 * 60
        }

        private val periodsInGame = if (sport == Sport.HOCKEY) 3 else if (isHalves) 2 else 4

        private fun ordinal(period: Int) = when (period) {
            1 -> "1st"
            2 -> "2nd"
            3 -> "3rd"
            4 -> "4th"
            else -> "OT"
        }

        private fun clockText(seconds: Int) = "%d:%02d".format(seconds / 60, seconds % 60)

        /**
         * The period and seconds left in it, [index] plays into the game. The exciting game stays in the last few minutes of the last
         * period (the clock runs down and starts again), so it is always late and close.
         */
        private fun timing(index: Int, variant: Variant): Pair<Int, Int> {
            if (variant == Variant.EXCITING) {
                val window = if (sport == Sport.HOCKEY) 300 else 240
                return periodsInGame to (window - (index * secondsPerPlayInGame) % window)
            }
            val elapsed = startingSeconds + index * secondsPerPlayInGame
            return (min(elapsed / periodLength, periodsInGame - 1) + 1) to (periodLength - elapsed % periodLength)
        }

        // endregion

        // region Teams

        private fun teams(variant: Variant): Pair<Team, Team> = if (variant == Variant.EXCITING) excitingTeams() else when {
            sport == Sport.BASKETBALL && college ->
                Team("153", "UNC", "North Carolina Tar Heels", "Tar Heels", "7bafd4", "13294b", Sport.BASKETBALL, true) to
                    Team("150", "DUKE", "Duke Blue Devils", "Blue Devils", "003087", "ffffff", Sport.BASKETBALL, true)
            sport == Sport.FOOTBALL && college ->
                Team("130", "MICH", "Michigan Wolverines", "Wolverines", "00274c", "ffcb05", isCollege = true) to
                    Team("194", "OSU", "Ohio State Buckeyes", "Buckeyes", "bb0000", "666666", isCollege = true)
            sport == Sport.FOOTBALL ->
                Team("12", "KC", "Kansas City Chiefs", "Chiefs", "e31837", "ffb81c") to
                    Team("2", "BUF", "Buffalo Bills", "Bills", "00338d", "c60c30")
            sport == Sport.BASKETBALL ->
                Team("13", "LAL", "Los Angeles Lakers", "Lakers", "552583", "fdb927", Sport.BASKETBALL) to
                    Team("2", "BOS", "Boston Celtics", "Celtics", "007a33", "ba9653", Sport.BASKETBALL)
            else ->
                Team("13", "NYR", "New York Rangers", "Rangers", "0038a8", "ce1126", Sport.HOCKEY) to
                    Team("1", "BOS", "Boston Bruins", "Bruins", "ffb81c", "000000", Sport.HOCKEY)
        }

        private fun excitingTeams(): Pair<Team, Team> = when {
            sport == Sport.BASKETBALL && college ->
                Team("2305", "KU", "Kansas Jayhawks", "Jayhawks", "0051ba", "e8000d", Sport.BASKETBALL, true) to
                    Team("96", "UK", "Kentucky Wildcats", "Wildcats", "0033a0", "ffffff", Sport.BASKETBALL, true)
            sport == Sport.FOOTBALL && college ->
                Team("61", "UGA", "Georgia Bulldogs", "Bulldogs", "ba0c2f", "000000", isCollege = true) to
                    Team("333", "ALA", "Alabama Crimson Tide", "Crimson Tide", "9e1b32", "ffffff", isCollege = true)
            sport == Sport.FOOTBALL ->
                Team("6", "DAL", "Dallas Cowboys", "Cowboys", "003594", "869397") to
                    Team("21", "PHI", "Philadelphia Eagles", "Eagles", "004c54", "a5acaf")
            sport == Sport.BASKETBALL ->
                Team("18", "NY", "New York Knicks", "Knicks", "006bb6", "f58426", Sport.BASKETBALL) to
                    Team("14", "MIA", "Miami Heat", "Heat", "98002e", "f9a01b", Sport.BASKETBALL)
            else ->
                Team("21", "TOR", "Toronto Maple Leafs", "Maple Leafs", "00205b", "ffffff", Sport.HOCKEY) to
                    Team("10", "MTL", "Montreal Canadiens", "Canadiens", "af1e2d", "192168", Sport.HOCKEY)
        }

        // endregion

        // region Game state

        /** Everything that has happened so far, worked out from how long the app has been running. */
        private fun generate(variant: Variant): Generated {
            val (away, home) = teams(variant)
            val exciting = variant == Variant.EXCITING
            var awayScore = when (sport) {
                Sport.FOOTBALL -> if (exciting) 24 else 17
                Sport.BASKETBALL -> if (exciting) 71 else 48
                Sport.HOCKEY -> if (exciting) 2 else 1
            }
            var homeScore = when (sport) {
                Sport.FOOTBALL -> if (exciting) 24 else 14
                Sport.BASKETBALL -> if (exciting) 71 else 51
                Sport.HOCKEY -> 2
            }
            val plays = ArrayList<PlayItem>()
            var downDistance: String? = null
            var possession: String? = null
            var redZone = false
            val count = playCount
            for (index in 0 until count) {
                val (period, remaining) = timing(index, variant)
                val step = scriptStep(index, away, home, variant)
                awayScore += step.awayPoints
                homeScore += step.homePoints
                downDistance = step.downDistance
                possession = step.possession
                redZone = step.isRedZone
                val team = if (step.byAway) away else home
                plays += PlayItem(
                    id = "${simId(variant)}-$index",
                    text = step.text,
                    typeText = step.type,
                    period = period,
                    clock = clockText(remaining),
                    awayScore = awayScore,
                    homeScore = homeScore,
                    isScoring = step.awayPoints + step.homePoints > 0,
                    teamAbbreviation = team.abbreviation,
                    teamColorHex = team.colorHex,
                    x = step.x,
                    y = step.y,
                    isShot = step.isShot,
                    pointsAttempted = step.pointsAttempted,
                    isHalves = isHalves,
                )
            }
            val (period, remaining) = timing(max(count - 1, 0), variant)
            return Generated(plays, awayScore, homeScore, downDistance, possession, redZone, period, clockText(remaining))
        }

        private fun makeGame(state: Generated, variant: Variant): Game {
            val (away, home) = teams(variant)
            return Game(
                id = simId(variant),
                dateMillis = startedAt - 3_600_000,
                shortName = "${away.abbreviation} @ ${home.abbreviation}",
                state = GameState.LIVE,
                statusDetail = "${state.clock} - ${ordinal(state.periodNumber)}",
                away = GameTeam(away, state.awayScore.toString(), if (sport == Sport.FOOTBALL) "9-1" else "12-8"),
                home = GameTeam(home, state.homeScore.toString(), if (sport == Sport.FOOTBALL) "9-2" else "14-6"),
                // A real-looking network for store screenshots; "SIM" otherwise.
                broadcast = if (!StoreScreenshots.on) "SIM" else when (sport) {
                    Sport.FOOTBALL -> if (variant == Variant.EXCITING) "FOX" else "CBS"
                    Sport.BASKETBALL -> if (variant == Variant.EXCITING) "ESPN" else "TNT"
                    Sport.HOCKEY -> if (variant == Variant.EXCITING) "ESPN+" else "TNT"
                },
                situation = if (sport == Sport.FOOTBALL) GameSituation(state.downDistance, state.possession, state.isRedZone) else null,
            )
        }

        fun detail(variant: Variant): GameDetail {
            val state = generate(variant)
            val game = makeGame(state, variant)
            val (away, home) = teams(variant)
            val id = simId(variant)

            val drives: List<DriveItem> = if (sport == Sport.FOOTBALL) {
                // A new drive every six plays, newest first.
                val chunks = state.plays.chunked(6)
                chunks.mapIndexed { index, plays ->
                    val team = if (index % 2 == 0) away else home
                    DriveItem(
                        id = "$id-drive-$index",
                        teamAbbreviation = team.abbreviation,
                        teamColorHex = team.colorHex,
                        result = if (index == chunks.lastIndex) null else "Drive",
                        summary = "${plays.size} plays",
                        plays = plays,
                        isCurrent = index == chunks.lastIndex,
                    )
                }.reversed()
            } else {
                // One group per period, newest first; the plays inside run oldest to newest.
                val periods = state.plays.mapNotNull { it.period }.distinct().sortedDescending()
                periods.map { period ->
                    DriveItem(
                        id = "$id-period-$period", teamAbbreviation = null, teamColorHex = null, result = ordinal(period), summary = null,
                        plays = state.plays.filter { it.period == period }, isCurrent = period == periods.firstOrNull(),
                    )
                }
            }

            val half = state.plays.size / 2
            return GameDetail(
                game = game,
                scoringPlays = state.plays.filter { it.isScoring },
                drives = drives,
                teamStats = listOf(
                    TeamStatLine("score", "Score", state.awayScore.toString(), state.homeScore.toString()),
                    TeamStatLine("plays", "Plays", half.toString(), (state.plays.size - half).toString()),
                ),
                boxScore = emptyList(),
                extras = GameExtras(winProbabilityPoints = winProbability(state.plays)),
            )
        }

        /**
         * A made-up win probability line: the home team's chance follows the score margin, and a lead counts for more the less time is
         * left, so late scores swing it a lot (which gives Key Moments something to find).
         */
        private fun winProbability(plays: List<PlayItem>): List<WinProbPoint> {
            val scale = when (sport) {
                Sport.FOOTBALL -> 8.0
                Sport.BASKETBALL -> 7.0
                Sport.HOCKEY -> 1.2
            }
            val total = (periodsInGame * periodLength).toDouble()
            return plays.map { play ->
                val margin = ((play.homeScore ?: 0) - (play.awayScore ?: 0)).toDouble()
                val clock = (play.clock ?: "0:00").split(":").mapNotNull { it.toDoubleOrNull() }
                val secondsInPeriod = if (clock.size == 2) clock[0] * 60 + clock[1] else 0.0
                val left = max(periodsInGame - (play.period ?: 1), 0) * periodLength + secondsInPeriod
                val spread = scale * (0.35 + 1.6 * sqrt(left / total))
                WinProbPoint(play.id, 1 / (1 + exp(-margin / spread * 1.7)))
            }
        }

        // endregion

        // region Scripts

        private fun scriptStep(index: Int, away: Team, home: Team, variant: Variant): Step = when {
            variant == Variant.EXCITING -> excitingStep(index, away, home)
            sport == Sport.FOOTBALL -> footballStep(index, away, home)
            sport == Sport.BASKETBALL -> basketballStep(index)
            else -> hockeyStep(index)
        }

        /** Football: drives of six plays. The ball changes hands each drive; drives end in a touchdown, a field goal or a punt in turn. */
        private fun footballStep(index: Int, away: Team, home: Team): Step {
            val drive = index / 6
            val play = index % 6
            val byAway = drive % 2 == 0
            val own = if (byAway) away else home
            val other = if (byAway) home else away
            val ending = (drive / 2) % 3 // 0 touchdown, 1 field goal, 2 punt
            val qb = if (college) (if (byAway) "D. Moore" else "J. Day") else (if (byAway) "P. Mahomes" else "J. Allen")
            val wr = if (college) (if (byAway) "C. Loveland" else "J. Smith") else (if (byAway) "T. Kelce" else "S. Diggs")
            fun step(text: String, type: String, down: String, red: Boolean = false) =
                Step(text, type, byAway, downDistance = down, possession = own.id, isRedZone = red)

            return when (play) {
                0 -> step("$qb rush for 5 yards to the ${own.abbreviation} 30", "Rush", "1st & 10 at ${own.abbreviation} 25")
                1 -> step("$qb pass incomplete to $wr", "Pass Incompletion", "2nd & 5 at ${own.abbreviation} 30")
                2 -> step("$qb pass complete to $wr for 14 yards", "Pass Reception", "3rd & 5 at ${own.abbreviation} 30")
                3 -> if (ending == 2) step("$qb sacked at the ${own.abbreviation} 40 for -6 yards", "Sack", "1st & 10 at ${own.abbreviation} 44")
                else step("$qb rush for 12 yards to the ${other.abbreviation} 34", "Rush", "1st & 10 at ${other.abbreviation} 46")
                4 -> when (ending) {
                    0 -> step("$qb pass complete to $wr for 26 yards", "Pass Reception", "1st & 10 at ${other.abbreviation} 34")
                    1 -> step("$qb pass incomplete to $wr", "Pass Incompletion", "3rd & 8 at ${other.abbreviation} 22", red = true)
                    else -> step("$qb pass incomplete to $wr", "Pass Incompletion", "3rd & 16 at ${own.abbreviation} 38")
                }
                else -> when (ending) {
                    0 -> Step("$qb pass complete to $wr for 8 yards, TOUCHDOWN", "Passing Touchdown", byAway,
                        awayPoints = if (byAway) 7 else 0, homePoints = if (byAway) 0 else 7,
                        downDistance = "1st & Goal at ${other.abbreviation} 8", possession = own.id, isRedZone = true)
                    1 -> Step("${if (byAway) "H. Butker" else "T. Bass"} 39 yard field goal is GOOD", "Field Goal Good", byAway,
                        awayPoints = if (byAway) 3 else 0, homePoints = if (byAway) 0 else 3,
                        downDistance = "4th & 8 at ${other.abbreviation} 22", possession = own.id, isRedZone = true)
                    else -> step("${if (byAway) "M. Araiza" else "S. Martin"} punts 44 yards to the ${other.abbreviation} 12", "Punt",
                        "4th & 16 at ${own.abbreviation} 38")
                }
            }
        }

        /** Basketball: a short loop of makes, misses, rebounds, a turnover, a foul and free throws. */
        private fun basketballStep(index: Int): Step = when (index % 8) {
            0 -> Step("A. Davis makes 18-foot pullup jump shot", "Jump Shot", true, awayPoints = 2, x = 25.0, y = 18.0, isShot = true, pointsAttempted = 2)
            1 -> Step("J. Tatum misses 26-foot three point jumper", "Three Point Jump Shot", false, x = 8.0, y = 24.0, isShot = true, pointsAttempted = 3)
            2 -> Step("L. James defensive rebound", "Defensive Rebound", true)
            3 -> Step("L. James makes driving layup", "Layup Shot", true, awayPoints = 2, x = 25.0, y = 2.0, isShot = true, pointsAttempted = 2)
            4 -> Step("J. Brown makes 25-foot three point jumper", "Three Point Jump Shot", false, homePoints = 3, x = 40.0, y = 25.0, isShot = true, pointsAttempted = 3)
            5 -> Step("A. Davis bad pass (D. White steals)", "Bad Pass Turnover", true)
            6 -> Step("D. White shooting foul", "Shooting Foul", false)
            else -> Step("A. Davis makes free throw 1 of 2", "Free Throw - 1 of 2", true, awayPoints = 1, x = 25.0, y = 15.0, isShot = true, pointsAttempted = 1)
        }

        /** Hockey: shots, a goal, hits, a takeaway, a giveaway and a penalty. ESPN's rink position has its origin at center ice. */
        private fun hockeyStep(index: Int): Step = when (index % 9) {
            0 -> Step("B. Marchand takeaway", "Takeaway", false, x = -30.0, y = 10.0)
            1 -> Step("D. Pastrnak wrist shot saved by I. Shesterkin", "Shot", false, x = -72.0, y = 8.0)
            2 -> Step("R. Smith hit against C. Coyle", "Hit", true, x = -50.0, y = -20.0)
            3 -> Step("A. Panarin snap shot saved by J. Swayman", "Shot", true, x = 70.0, y = -10.0)
            4 -> Step("M. Zibanejad scores a goal on a slap shot", "Goal", true, awayPoints = 1, x = 82.0, y = 3.0)
            5 -> Step("C. McAvoy giveaway", "Giveaway", false, x = 20.0, y = -15.0)
            6 -> Step("J. Lindholm wrist shot missed wide", "Missed", false, x = -80.0, y = 20.0)
            7 -> Step("K. Miller shot blocked by C. McAvoy", "Blocked", true, x = 60.0, y = 12.0)
            else -> Step("T. Zadorov Tripping against A. Panarin", "Tripping", false, x = -10.0, y = 5.0)
        }

        /** The always-exciting game: the teams trade scores so it stays tied or one score apart, with a turnover or big play now and then. */
        private fun excitingStep(index: Int, away: Team, home: Team): Step = when (sport) {
            Sport.FOOTBALL -> {
                // Drives of six plays; each ends in a touchdown, so the lead keeps changing hands. Every third drive has an interception.
                val drive = index / 6
                val byAway = drive % 2 == 0
                val own = if (byAway) away else home
                val other = if (byAway) home else away
                val qb = if (college) (if (byAway) "C. Beck" else "J. Milroe") else (if (byAway) "D. Prescott" else "J. Hurts")
                val wr = if (college) (if (byAway) "A. Bowers" else "R. Williams") else (if (byAway) "C. Lamb" else "A. Brown")
                fun step(text: String, type: String, down: String, red: Boolean = false) =
                    Step(text, type, byAway, downDistance = down, possession = own.id, isRedZone = red)
                when (index % 6) {
                    0 -> step("$qb pass complete to $wr for 18 yards", "Pass Reception", "1st & 10 at ${own.abbreviation} 25")
                    1 -> step("$qb rush for 7 yards", "Rush", "1st & 10 at ${own.abbreviation} 43")
                    2 -> if (drive % 3 == 2) {
                        step("$qb pass INTERCEPTED by ${if (byAway) "D. Wilson" else "M. Diggs"} at the ${other.abbreviation} 41",
                            "Pass Interception Return", "1st & 10 at ${other.abbreviation} 41")
                    } else {
                        step("$qb pass complete to $wr for 22 yards", "Pass Reception", "2nd & 3 at ${own.abbreviation} 50")
                    }
                    3 -> step("$qb pass complete to $wr for 31 yards", "Pass Reception", "1st & 10 at ${other.abbreviation} 28")
                    4 -> step("$qb rush for 12 yards to the ${other.abbreviation} 4", "Rush", "1st & Goal at ${other.abbreviation} 4", red = true)
                    else -> Step("$qb rush for 4 yards, TOUCHDOWN", "Rushing Touchdown", byAway,
                        awayPoints = if (byAway) 7 else 0, homePoints = if (byAway) 0 else 7,
                        downDistance = "1st & Goal at ${other.abbreviation} 4", possession = own.id, isRedZone = true)
                }
            }
            Sport.BASKETBALL -> {
                // Every play is a score, trading baskets, so the score stays within a few points.
                val byAway = index % 2 == 0
                val name = if (byAway) (if (college) "Z. Zeigler" else "J. Brunson") else (if (college) "R. Dillingham" else "J. Butler")
                fun basket(text: String, type: String, points: Int, x: Double, y: Double) = Step(
                    "$name $text", type, byAway, awayPoints = if (byAway) points else 0, homePoints = if (byAway) 0 else points,
                    x = x, y = y, isShot = true, pointsAttempted = points,
                )
                when ((index / 2) % 5) {
                    0 -> basket("makes 26-foot three point jumper", "Three Point Jump Shot", 3, 12.0, 26.0)
                    1 -> basket("makes two point dunk", "Dunk Shot", 2, 25.0, 1.0)
                    2 -> basket("makes driving layup, and one", "Layup Shot", 2, 24.0, 3.0)
                    3 -> basket("makes 18-foot pullup jump shot", "Jump Shot", 2, 30.0, 18.0)
                    else -> basket("makes 24-foot three point jumper at the buzzer", "Three Point Jump Shot", 3, 40.0, 24.0)
                }
            }
            Sport.HOCKEY -> {
                // A goal every four plays, trading between the teams, with saves, hits and a takeaway in between.
                val goalFor = (index / 4) % 2 == 0
                when (index % 4) {
                    0 -> Step("A. Matthews wrist shot saved by S. Montembeault", "Shot", true, x = 72.0, y = 6.0)
                    1 -> Step("N. Suzuki takeaway", "Takeaway", false, x = -20.0, y = 12.0)
                    2 -> Step("M. Marner hit against C. Caufield", "Hit", true, x = 40.0, y = -18.0)
                    else -> Step("${if (goalFor) "W. Nylander" else "N. Suzuki"} scores a goal on a backhand", "Goal", goalFor,
                        awayPoints = if (goalFor) 1 else 0, homePoints = if (goalFor) 0 else 1, x = if (goalFor) 84.0 else -84.0, y = 2.0)
                }
            }
        }

        // endregion
    }
}
