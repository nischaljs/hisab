package io.github.nischaljs.hisab.calendar

import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BikramSambatTest {

    private fun ad(text: String) = LocalDate.parse(text)

    @Test
    fun startsAtTheAnchor() = assertEquals(BsDate(2000, 1, 1), BikramSambat.fromGregorian(ad("1943-04-14")))

    @Test
    fun knowsRecentNewYears() {
        assertEquals(ad("2024-04-13"), BikramSambat.monthStart(2081, 1))
        assertEquals(ad("2025-04-14"), BikramSambat.monthStart(2082, 1))
        assertEquals(ad("2026-04-14"), BikramSambat.monthStart(2083, 1))
    }

    @Test
    fun placesRepublicDayOnJestha15() = assertEquals(BsDate(2082, 2, 15), BikramSambat.fromGregorian(ad("2025-05-29")))

    @Test
    fun matchesMangsir2083() {
        assertEquals(ad("2026-11-17"), BikramSambat.monthStart(2083, 8))
        assertEquals(29, BikramSambat.monthLength(2083, 8))
        assertEquals(BsDate(2083, 8, 24), BikramSambat.fromGregorian(ad("2026-12-10")))
    }

    @Test
    fun matchesGazetteWeekdaysIn2062() {
        assertEquals(DayOfWeek.MONDAY, BikramSambat.toGregorian(BsDate(2062, 1, 5))!!.dayOfWeek)
        assertEquals(DayOfWeek.THURSDAY, BikramSambat.toGregorian(BsDate(2062, 2, 5))!!.dayOfWeek)
    }

    @Test
    fun namesMonths() {
        assertEquals("Baisakh", BikramSambat.monthName(1))
        assertEquals("Mangsir", BikramSambat.monthName(8))
        assertEquals("Chaitra", BikramSambat.monthName(12))
    }

    @Test
    fun endsWithTheLastYear() {
        assertEquals(ad("2044-04-12"), BikramSambat.lastDay)
        assertEquals(BsDate(2100, 12, BikramSambat.monthLength(2100, 12)), BikramSambat.fromGregorian(BikramSambat.lastDay))
    }

    @Test
    fun returnsNullOutsideTheTable() {
        assertNull(BikramSambat.fromGregorian(BikramSambat.firstDay.minusDays(1)))
        assertNull(BikramSambat.fromGregorian(BikramSambat.lastDay.plusDays(1)))
        assertNull(BikramSambat.monthStart(1999, 12))
        assertNull(BikramSambat.monthStart(2101, 1))
    }

    @Test
    fun roundTripsEveryDay() {
        var day = BikramSambat.firstDay
        var previous: BsDate? = null
        while (!day.isAfter(BikramSambat.lastDay)) {
            val bs = BikramSambat.fromGregorian(day)!!
            assertEquals(day, BikramSambat.toGregorian(bs))
            assertTrue("$bs", bs.day in 1..BikramSambat.monthLength(bs.year, bs.month))
            previous?.let { assertEquals(nextDay(it), bs) }
            previous = bs
            day = day.plusDays(1)
        }
    }

    private fun nextDay(date: BsDate): BsDate = when {
        date.day < BikramSambat.monthLength(date.year, date.month) -> date.copy(day = date.day + 1)
        date.month < 12 -> BsDate(date.year, date.month + 1, 1)
        else -> BsDate(date.year + 1, 1, 1)
    }
}
