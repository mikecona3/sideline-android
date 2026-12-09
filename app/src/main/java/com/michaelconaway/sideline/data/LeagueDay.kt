package com.michaelconaway.sideline.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Days follow the phone's own calendar. A day runs from 6 AM to 6 AM local time, so a late game that ends after midnight
 * stays on the day it started. ESPN files games under US Eastern dates, so a day is turned into the Eastern dates it overlaps.
 */
object LeagueDay {
    private val eastern: ZoneId = ZoneId.of("America/New_York")
    private val keyFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")

    private val zone: ZoneId get() = ZoneId.systemDefault()

    /** The person's "today": their local date, rolling over at 6 AM. */
    fun today(now: Instant = Instant.now()): LocalDate = now.minusSeconds(6 * 3600).atZone(zone).toLocalDate()

    /** 6 AM that day to 6 AM the next, as epoch millis [start, end). */
    fun interval(day: LocalDate): LongRange {
        val start = day.atTime(6, 0).atZone(zone).toInstant().toEpochMilli()
        val end = day.plusDays(1).atTime(6, 0).atZone(zone).toInstant().toEpochMilli()
        return start until end
    }

    /** The Eastern dates (YYYYMMDD) a local day overlaps: one in the US East, usually two elsewhere. */
    fun easternKeys(day: LocalDate): List<String> {
        val span = interval(day)
        return listOf(span.first, span.last).map {
            ZonedDateTime.ofInstant(Instant.ofEpochMilli(it), eastern).toLocalDate().format(keyFormat)
        }.distinct()
    }

    /** YYYYMMDD on the phone's calendar. */
    fun dayKey(day: LocalDate): String = day.format(keyFormat)
}
