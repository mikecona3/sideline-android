package com.michaelconaway.sideline

import com.michaelconaway.sideline.data.ExcitementTag
import com.michaelconaway.sideline.data.GameOrdering
import com.michaelconaway.sideline.data.LiveHeat
import com.michaelconaway.sideline.data.LeagueDay
import com.michaelconaway.sideline.data.model.Game
import com.michaelconaway.sideline.data.model.GameSituation
import com.michaelconaway.sideline.data.model.GameState
import com.michaelconaway.sideline.data.model.GameTeam
import com.michaelconaway.sideline.data.model.MomentDetector
import com.michaelconaway.sideline.data.model.PlayItem
import com.michaelconaway.sideline.data.model.Team
import com.michaelconaway.sideline.data.model.WinProbPoint
import com.michaelconaway.sideline.data.model.fieldPosition
import com.michaelconaway.sideline.data.remote.EspnClient
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SidelineLogicTest {
    private val kc = Team("12", "KC", "Kansas City Chiefs", "Chiefs", "e31837", "ffb81c")
    private val buf = Team("2", "BUF", "Buffalo Bills", "Bills", "00338d", "c60c30")

    private fun game(id: String, state: GameState, at: Long) = Game(
        id = id, dateMillis = at, shortName = "KC @ BUF", state = state, statusDetail = "",
        away = GameTeam(kc, "0"), home = GameTeam(buf, "0"),
    )

    // region Field position (GameSituation.fieldPosition)

    @Test
    fun fieldPosition_onOwnSide_awayAttackingRight() {
        val pos = GameSituation("3rd & 4 at KC 32", "12").fieldPosition(kc, buf)!!
        assertEquals(32.0, pos.ball, 0.0)
        assertEquals(36.0, pos.firstDown!!, 0.0)
        assertTrue(pos.attacksRight)
    }

    @Test
    fun fieldPosition_homeTerritory_homeAttackingLeft() {
        val pos = GameSituation("2nd & 6 at BUF 45", "2").fieldPosition(kc, buf)!!
        assertEquals(55.0, pos.ball, 0.0)
        assertEquals(49.0, pos.firstDown!!, 0.0)
        assertTrue(!pos.attacksRight)
    }

    @Test
    fun fieldPosition_goalToGo_andMidfield() {
        val goal = GameSituation("1st & Goal at BUF 5", "12").fieldPosition(kc, buf)!!
        assertEquals(95.0, goal.ball, 0.0)
        assertEquals(100.0, goal.firstDown!!, 0.0)
        val mid = GameSituation("1st & 10 at 50", "12").fieldPosition(kc, buf)!!
        assertEquals(50.0, mid.ball, 0.0)
    }

    @Test
    fun fieldPosition_unreadable_isNull() {
        assertNull(GameSituation("Timeout", "12").fieldPosition(kc, buf))
        assertNull(GameSituation("3rd & 4 at NYJ 32", "12").fieldPosition(kc, buf))
        assertNull(GameSituation("3rd & 4 at KC 32", null).fieldPosition(kc, buf))
    }

    // endregion

    @Test
    fun espnDates_withAndWithoutSeconds() {
        assertEquals(Instant.parse("2026-10-26T00:20:00Z").toEpochMilli(), EspnClient.parseDate("2026-10-26T00:20Z"))
        assertEquals(Instant.parse("2026-10-26T00:20:15Z").toEpochMilli(), EspnClient.parseDate("2026-10-26T00:20:15Z"))
        assertNotNull(EspnClient.parseDate("2026-10-26T00:20:15.123Z"))
        assertNull(EspnClient.parseDate("not a date"))
        assertNull(EspnClient.parseDate(null))
    }

    @Test
    fun gameOrdering_liveThenUpcomingThenFinal() {
        val sorted = GameOrdering.sorted(
            listOf(game("final", GameState.POST, 1), game("pre2", GameState.PRE, 30), game("live", GameState.LIVE, 5), game("pre1", GameState.PRE, 20)),
        )
        assertEquals(listOf("live", "pre1", "pre2", "final"), sorted.map { it.id })
    }

    @Test
    fun leagueDay_rollsOverAt6am_andMapsToEasternDates() {
        val previous = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
            // 2 AM local still belongs to the day before.
            val lateNight = LocalDate.of(2026, 11, 2).atTime(2, 0).atZone(ZoneId.of("America/New_York")).toInstant()
            assertEquals(LocalDate.of(2026, 11, 1), LeagueDay.today(lateNight))
            // In the US East a day maps to its own date plus the early hours of the next one.
            assertEquals(listOf("20261101", "20261102"), LeagueDay.easternKeys(LocalDate.of(2026, 11, 1)))
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test
    fun momentDetector_findsBigSwingsAndLateLeadChanges() {
        val live = game("g", GameState.LIVE, 0)
        val plays = listOf(
            PlayItem("p1", "", null, 1, null, null, null, false, null, null),
            PlayItem("p2", "", null, 1, null, null, null, false, null, null),
            PlayItem("p3", "", null, 4, null, null, null, false, null, null),
        )
        val points = listOf(
            WinProbPoint(null, 0.50),
            WinProbPoint("p1", 0.52), // small: not a moment
            WinProbPoint("p2", 0.70), // +18%: big swing for the home team
            WinProbPoint("p3", 0.46), // -24% and a late lead change
        )
        val moments = MomentDetector.moments(points, plays, live)
        assertEquals(listOf("p2", "p3"), moments.map { it.playId })
        assertEquals("+18% BUF", moments[0].label)
        assertEquals("KC", moments[1].teamAbbreviation)
        assertTrue(moments[1].isLeadChange)
    }

    @Test
    fun liveHeat_bigPlayLightsTheFlame_butNotOnTheFirstLook() {
        // A blowout early in the game: not hot from the scoreboard alone.
        val live = game("heat-1", GameState.LIVE, 0).copy(
            statusDetail = "12:00 - 1st",
            away = GameTeam(kc, "21"), home = GameTeam(buf, "0"),
        )
        fun play(id: String, type: String) = PlayItem(id, "", type, 1, "12:00", null, null, false, "KC", null)

        // Already on the board when the game is first seen: doesn't count.
        LiveHeat.note(live, listOf(play("a", "Pass Interception Return")), emptyList())
        assertTrue(ExcitementTag.HOT !in LiveHeat.tags(live))
        // A routine play arrives: still not hot.
        LiveHeat.note(live, listOf(play("b", "Rush")), emptyList())
        assertTrue(ExcitementTag.HOT !in LiveHeat.tags(live))
        // A turnover arrives while watching: the flame comes on.
        LiveHeat.note(live, listOf(play("c", "Fumble Recovery (Opponent)")), emptyList())
        assertTrue(ExcitementTag.HOT in LiveHeat.tags(live))
        // ...and goes out after 45 seconds (heat has faded too).
        assertTrue(ExcitementTag.HOT !in LiveHeat.tags(live, now = System.currentTimeMillis() + 10 * 60_000))
    }

    @Test
    fun liveHeat_overtimeShowsTheClock() {
        val overtime = game("heat-2", GameState.LIVE, 0).copy(statusDetail = "8:12 - OT")
        assertTrue(ExcitementTag.OVERTIME in LiveHeat.tags(overtime))
        assertTrue(LiveHeat.tags(overtime.copy(state = GameState.POST)).isEmpty())
    }

    @Test
    fun team_namesAndHelmetUrls() {
        assertEquals("Kansas City", kc.locationName)
        assertEquals("Chiefs", kc.mascotName)
        assertTrue(kc.helmetUrl.endsWith("/KC.png"))
        val college = Team("356", "ILL", "Illinois Fighting Illini", "Fighting Illini", "e84a27", "13294b", isCollege = true)
        assertEquals("Illinois", college.locationName)
        assertEquals("https://a.espncdn.com/i/teamlogos/ncaa/500/356.png", college.helmetUrl)
        assertTrue(!college.isSameTeam(college.copy(isCollege = null)))
    }
}
