package io.github.nischaljs.hisab.ui.summary

import io.github.nischaljs.hisab.ledger.Account
import io.github.nischaljs.hisab.ledger.CategoryTotal

private const val TOP_CATEGORIES = 3

data class CategoryShare(val category: Account, val paisa: Long, val percent: Int)

data class MonthSummary(
    val spent: Long,
    val received: Long,
    val spending: List<CategoryShare>,
    val income: List<CategoryShare>,
    // Null when the month before had no spending, so there is nothing to compare with.
    val spendingChange: Long?,
) {
    val net: Long get() = received - spent
    val topSpending: List<CategoryShare> get() = spending.take(TOP_CATEGORIES)
    val isEmpty: Boolean get() = spent == 0L && received == 0L
}

fun monthSummary(spending: List<CategoryTotal>, income: List<CategoryTotal>, spentMonthBefore: Long?): MonthSummary {
    val spent = spending.sumOf { it.paisa }
    return MonthSummary(
        spent = spent,
        received = income.sumOf { it.paisa },
        spending = shares(spending),
        income = shares(income),
        spendingChange = spentMonthBefore?.takeIf { it > 0 }?.let { spent - it },
    )
}

// Largest remainder rounding, so the shown percents always add up to exactly 100.
fun shares(totals: List<CategoryTotal>): List<CategoryShare> {
    val lines = totals.filter { it.paisa > 0 }.sortedByDescending { it.paisa }
    val total = lines.sumOf { it.paisa }
    if (total == 0L) return emptyList()
    val floors = lines.map { it.paisa * 100 / total }
    val missing = (100 - floors.sum()).toInt()
    val roundedUp = lines.indices.sortedByDescending { lines[it].paisa * 100 % total }.take(missing).toSet()
    return lines.mapIndexed { index, line ->
        CategoryShare(line.category, line.paisa, floors[index].toInt() + if (index in roundedUp) 1 else 0)
    }
}
