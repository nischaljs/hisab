package io.github.nischaljs.hisab.ui

import io.github.nischaljs.hisab.ledger.Period
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private val zone: ZoneId get() = ZoneId.systemDefault()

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

fun YearMonth.period(): Period =
    Period(atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(), plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli())

fun YearMonth.label(): String = format(DateTimeFormatter.ofPattern("MMMM yyyy"))

fun dayOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

fun dayLabel(day: LocalDate): String {
    val today = LocalDate.now(zone)
    return when (day) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "EEE, d MMM" else "d MMM yyyy"))
    }
}

fun timeLabel(millis: Long): String = Instant.ofEpochMilli(millis).atZone(zone).format(DateTimeFormatter.ofPattern("h:mm a"))

fun dateTimeLabel(millis: Long): String = "${dayLabel(dayOf(millis))}, ${timeLabel(millis)}"

fun LocalDate.atNoonMillis(): Long = atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
