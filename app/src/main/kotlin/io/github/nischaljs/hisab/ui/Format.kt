package io.github.nischaljs.hisab.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.nischaljs.hisab.calendar.BikramSambat
import io.github.nischaljs.hisab.ledger.Period
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private val zone: ZoneId get() = ZoneId.systemDefault()

// Snapshot state, so every date on screen redraws when Settings switches the calendar.
object AppCalendar {
    var bikramSambat by mutableStateOf(true)
}

data class CalendarMonth(val label: String, val period: Period)

fun rupees(paisa: Long, signed: Boolean = false): String {
    val sign = when {
        paisa < 0 -> "−"
        signed && paisa > 0 -> "+"
        else -> ""
    }
    val whole = (abs(paisa) / 100).toString()
    val grouped = if (whole.length <= 3) whole else whole.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + whole.takeLast(3)
    val fraction = abs(paisa) % 100
    return if (fraction == 0L) "${sign}Rs $grouped" else "${sign}Rs $grouped.${"%02d".format(fraction)}"
}

fun plainAmount(paisa: Long): String = (paisa / 100).toString() + if (paisa % 100 == 0L) "" else ".%02d".format(paisa % 100)

// Before the start of the BS table there is no BS month, so going further back stops there.
fun hasCalendarMonth(monthsAgo: Int): Boolean =
    !AppCalendar.bikramSambat || bikramSambatMonth(LocalDate.now(zone), monthsAgo) != null

fun calendarMonth(monthsAgo: Int = 0): CalendarMonth {
    val today = LocalDate.now(zone)
    if (AppCalendar.bikramSambat) bikramSambatMonth(today, monthsAgo)?.let { return it }
    val month = YearMonth.from(today).minusMonths(monthsAgo.toLong())
    return CalendarMonth(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), period(month.atDay(1), month.plusMonths(1).atDay(1)))
}

private fun bikramSambatMonth(today: LocalDate, monthsAgo: Int): CalendarMonth? {
    val now = BikramSambat.fromGregorian(today) ?: return null
    val index = now.year * 12 + now.month - 1 - monthsAgo
    val year = index / 12
    val month = index % 12 + 1
    val start = BikramSambat.monthStart(year, month) ?: return null
    val label = "${BikramSambat.monthName(month)} $year"
    return CalendarMonth(label, period(start, start.plusDays(BikramSambat.monthLength(year, month).toLong())))
}

private fun period(from: LocalDate, until: LocalDate): Period =
    Period(from.atStartOfDay(zone).toInstant().toEpochMilli(), until.atStartOfDay(zone).toInstant().toEpochMilli())

fun dayOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

fun dayLabel(day: LocalDate): String {
    val today = LocalDate.now(zone)
    return when (day) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> bikramSambatDayLabel(day, today) ?: day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "EEE, d MMM" else "d MMM yyyy"))
    }
}

private fun bikramSambatDayLabel(day: LocalDate, today: LocalDate): String? {
    if (!AppCalendar.bikramSambat) return null
    val date = BikramSambat.fromGregorian(day) ?: return null
    val dayAndMonth = "${date.day} ${BikramSambat.monthName(date.month)}"
    return if (date.year == BikramSambat.fromGregorian(today)?.year) "${day.format(WEEKDAY)}, $dayAndMonth" else "$dayAndMonth ${date.year}"
}

private val WEEKDAY = DateTimeFormatter.ofPattern("EEE")

fun timeLabel(millis: Long): String = Instant.ofEpochMilli(millis).atZone(zone).format(DateTimeFormatter.ofPattern("h:mm a"))

fun dateTimeLabel(millis: Long): String = "${dayLabel(dayOf(millis))}, ${timeLabel(millis)}"

fun LocalDate.atNoonMillis(): Long = atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
