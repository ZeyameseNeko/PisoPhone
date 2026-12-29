package com.projectserahpisorent.launcher.utils

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Date math for the earnings filter and chart. Weeks run Monday to Sunday. */
object EarningsPeriod {

    enum class Type { DAY, WEEK, MONTH, YEAR }

    fun start(type: Type, date: LocalDate): LocalDate = when (type) {
        Type.DAY -> date
        Type.WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        Type.MONTH -> date.withDayOfMonth(1)
        Type.YEAR -> date.withDayOfYear(1)
    }

    fun shift(type: Type, date: LocalDate, steps: Long): LocalDate = when (type) {
        Type.DAY -> date.plusDays(steps)
        Type.WEEK -> date.plusWeeks(steps)
        Type.MONTH -> date.plusMonths(steps)
        Type.YEAR -> date.plusYears(steps)
    }

    /**
     * Oldest period the admin may open: one back from today,
     * or further if there are records older than that.
     */
    fun oldestStart(type: Type, today: LocalDate, firstRecord: LocalDate?): LocalDate {
        val previous = start(type, shift(type, today, -1))
        val first = firstRecord?.let { start(type, it) } ?: return previous
        return if (first.isBefore(previous)) first else previous
    }

    /** Start (inclusive) and end (exclusive) of the period, in epoch milliseconds. */
    fun range(type: Type, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> {
        val from = start(type, date)
        val to = shift(type, from, 1)
        return from.atStartOfDay(zone).toInstant().toEpochMilli() to
                to.atStartOfDay(zone).toInstant().toEpochMilli()
    }

    fun bucketLabels(type: Type, date: LocalDate): List<String> = when (type) {
        Type.DAY -> listOf("12a", "4a", "8a", "12p", "4p", "8p")
        Type.WEEK -> listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        Type.MONTH -> (1..date.lengthOfMonth()).map { it.toString() }
        Type.YEAR -> listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    }

    /** Which bar a transaction belongs to. */
    fun bucketIndex(type: Type, timestamp: Long, zone: ZoneId = ZoneId.systemDefault()): Int {
        val t = java.time.Instant.ofEpochMilli(timestamp).atZone(zone)
        return when (type) {
            Type.DAY -> t.hour / 4
            Type.WEEK -> t.dayOfWeek.value - 1
            Type.MONTH -> t.dayOfMonth - 1
            Type.YEAR -> t.monthValue - 1
        }
    }

    fun title(type: Type, date: LocalDate): String {
        fun f(pattern: String, d: LocalDate) = DateTimeFormatter.ofPattern(pattern, Locale.US).format(d)
        val from = start(type, date)
        return when (type) {
            Type.DAY -> f("EEE, MMM d yyyy", from)
            Type.WEEK -> "${f("MMM d", from)} – ${f("MMM d, yyyy", from.plusDays(6))}"
            Type.MONTH -> f("MMMM yyyy", from)
            Type.YEAR -> f("yyyy", from)
        }
    }
}
