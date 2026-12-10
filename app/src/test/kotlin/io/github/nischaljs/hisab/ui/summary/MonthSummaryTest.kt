package io.github.nischaljs.hisab.ui.summary

import io.github.nischaljs.hisab.ledger.Account
import io.github.nischaljs.hisab.ledger.AccountKind
import io.github.nischaljs.hisab.ledger.CategoryTotal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthSummaryTest {

    private var nextId = 1L

    private fun spend(name: String, rupees: Long) = total(AccountKind.Expense, name, rupees)

    private fun earn(name: String, rupees: Long) = total(AccountKind.Income, name, rupees)

    private fun total(kind: AccountKind, name: String, rupees: Long) =
        CategoryTotal(Account(nextId++, kind, name, "category:$name"), rupees * 100)

    @Test
    fun addsSpentReceivedAndNet() {
        val summary = monthSummary(listOf(spend("Food", 450), spend("Other", 1_275)), listOf(earn("Salary", 2_000)), null)
        assertEquals(172_500L, summary.spent)
        assertEquals(200_000L, summary.received)
        assertEquals(27_500L, summary.net)
    }

    @Test
    fun netIsNegativeWhenSpendingMoreThanReceived() {
        val summary = monthSummary(listOf(spend("Rent", 500)), listOf(earn("Salary", 200)), null)
        assertEquals(-30_000L, summary.net)
    }

    @Test
    fun comparesSpendingWithMonthBefore() {
        assertEquals(-320_000L, monthSummary(listOf(spend("Food", 800)), emptyList(), 400_000).spendingChange)
        assertEquals(320_000L, monthSummary(listOf(spend("Food", 7_200)), emptyList(), 400_000).spendingChange)
        assertEquals(0L, monthSummary(listOf(spend("Food", 4_000)), emptyList(), 400_000).spendingChange)
    }

    @Test
    fun noComparisonWhenMonthBeforeHadNoSpending() {
        assertNull(monthSummary(listOf(spend("Food", 800)), emptyList(), 0).spendingChange)
        assertNull(monthSummary(listOf(spend("Food", 800)), emptyList(), null).spendingChange)
    }

    @Test
    fun topSpendingIsTheThreeLargest() {
        val summary = monthSummary(
            listOf(spend("Small", 10), spend("Big", 900), spend("Middle", 300), spend("Large", 500)),
            emptyList(),
            null,
        )
        assertEquals(listOf("Big", "Large", "Middle"), summary.topSpending.map { it.category.name })
        assertEquals(4, summary.spending.size)
    }

    @Test
    fun sharesAddUpToExactlyOneHundred() {
        val thirds = shares(listOf(spend("A", 100), spend("B", 100), spend("C", 100)))
        assertEquals(100, thirds.sumOf { it.percent })
        assertEquals(listOf(34, 33, 33), thirds.map { it.percent })

        val uneven = shares(listOf(spend("Momo", 450), spend("Other", 1_275)))
        assertEquals(listOf(74, 26), uneven.map { it.percent })
    }

    @Test
    fun largestRemainderGetsTheRoundedUpPoint() {
        val split = shares(listOf(spend("A", 665), spend("B", 170), spend("C", 165)))
        assertEquals(listOf(67, 17, 16), split.map { it.percent })
    }

    @Test
    fun emptyMonthHasNoSharesAndNoDivisionByZero() {
        val summary = monthSummary(emptyList(), emptyList(), 50_000)
        assertTrue(summary.isEmpty)
        assertTrue(summary.spending.isEmpty())
        assertEquals(-50_000L, summary.spendingChange)
    }

    @Test
    fun zeroTotalsAreLeftOut() {
        assertTrue(shares(listOf(spend("Nothing", 0))).isEmpty())
        assertEquals(listOf(100), shares(listOf(spend("Nothing", 0), spend("Food", 5))).map { it.percent })
    }

    @Test
    fun incomeOnlyMonthIsNotEmpty() {
        val summary = monthSummary(emptyList(), listOf(earn("Salary", 1_000)), null)
        assertFalse(summary.isEmpty)
        assertEquals(listOf(100), summary.income.map { it.percent })
    }
}
