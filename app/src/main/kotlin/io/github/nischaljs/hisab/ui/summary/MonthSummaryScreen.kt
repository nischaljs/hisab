package io.github.nischaljs.hisab.ui.summary

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nischaljs.hisab.R
import io.github.nischaljs.hisab.ledger.AccountKind
import io.github.nischaljs.hisab.ledger.Ledger
import io.github.nischaljs.hisab.ledger.Period
import io.github.nischaljs.hisab.ui.CalendarMonth
import io.github.nischaljs.hisab.ui.EmptyState
import io.github.nischaljs.hisab.ui.MonthSwitcher
import io.github.nischaljs.hisab.ui.PageHeader
import io.github.nischaljs.hisab.ui.Panel
import io.github.nischaljs.hisab.ui.RowDivider
import io.github.nischaljs.hisab.ui.SectionTitle
import io.github.nischaljs.hisab.ui.calendarMonth
import io.github.nischaljs.hisab.ui.dayOf
import io.github.nischaljs.hisab.ui.hasCalendarMonth
import io.github.nischaljs.hisab.ui.rememberLedger
import io.github.nischaljs.hisab.ui.rupees
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private const val CARD_DAYS = 7

// Transfers and opening or correction entries never touch income or spending accounts, so totals leave them out.
fun Ledger.summaryOf(month: Period, monthBefore: Period?): MonthSummary = monthSummary(
    spending = totals(AccountKind.Expense, month),
    income = totals(AccountKind.Income, month),
    spentMonthBefore = monthBefore?.let { period -> totals(AccountKind.Expense, period).sumOf { it.paisa } },
)

// Null at the start of the Bikram Sambat table, where there is no earlier month to compare with.
fun monthBefore(monthsAgo: Int): CalendarMonth? = if (hasCalendarMonth(monthsAgo + 1)) calendarMonth(monthsAgo + 1) else null

fun isFirstWeekOf(month: CalendarMonth): Boolean =
    ChronoUnit.DAYS.between(dayOf(month.period.from), LocalDate.now()) < CARD_DAYS

@Composable
fun LastMonthCard(month: CalendarMonth, monthBefore: CalendarMonth?, summary: MonthSummary, onOpen: () -> Unit, onClose: () -> Unit) {
    Panel(onClick = onOpen) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.summary_card_title, month.label), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.summary_close)) }
            }
            SummaryNumbers(summary, monthBefore?.label)
            if (summary.topSpending.isNotEmpty()) {
                Text(
                    stringResource(R.string.summary_top_spending),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
                summary.topSpending.forEach { AmountLine(it.category.name, rupees(it.paisa)) }
            }
        }
    }
}

@Composable
fun MonthSummaryPage(contentPadding: PaddingValues, startMonthsAgo: Int, onBack: () -> Unit) {
    var monthsAgo by rememberSaveable { mutableIntStateOf(startMonthsAgo) }
    val month = calendarMonth(monthsAgo)
    val before = monthBefore(monthsAgo)
    // Tagged with its month, so switching months never shows the previous month's numbers while loading.
    val loaded = rememberLedger<Pair<Period, MonthSummary>?>(null, month, before) { month.period to summaryOf(month.period, before?.period) }
    val summary = loaded?.takeIf { it.first == month.period }?.second

    LazyColumn(contentPadding = contentPadding, modifier = Modifier.padding(horizontal = 16.dp)) {
        item {
            PageHeader(stringResource(R.string.summary_title), onBack)
            MonthSwitcher(month, monthsAgo) { monthsAgo = it }
        }
        when {
            summary == null -> Unit
            summary.isEmpty -> item { EmptyState(stringResource(R.string.summary_empty), stringResource(R.string.summary_empty_hint)) }
            else -> {
                item {
                    Column(Modifier.padding(top = 8.dp)) {
                        Text(rupees(summary.spent), style = MaterialTheme.typography.displaySmall)
                        SummaryNumbers(summary, before?.label)
                    }
                }
                if (summary.spending.isNotEmpty()) {
                    item { SectionTitle(stringResource(R.string.summary_spending_by_category)) }
                    items(summary.spending, key = { "spending-${it.category.id}" }) { ShareRow(it) }
                }
                if (summary.income.isNotEmpty()) {
                    item { SectionTitle(stringResource(R.string.summary_income_by_category)) }
                    items(summary.income, key = { "income-${it.category.id}" }) { ShareRow(it) }
                }
            }
        }
    }
}

@Composable
private fun SummaryNumbers(summary: MonthSummary, monthBeforeLabel: String?) {
    Column(Modifier.padding(top = 8.dp)) {
        AmountLine(stringResource(R.string.summary_spent), rupees(summary.spent))
        AmountLine(stringResource(R.string.summary_received), rupees(summary.received))
        AmountLine(stringResource(R.string.summary_net), rupees(summary.net, signed = true))
        val change = summary.spendingChange
        if (change != null && monthBeforeLabel != null) {
            Text(
                when {
                    change < 0 -> stringResource(R.string.summary_less_than, rupees(-change), monthBeforeLabel)
                    change > 0 -> stringResource(R.string.summary_more_than, rupees(change), monthBeforeLabel)
                    else -> stringResource(R.string.summary_same_as, monthBeforeLabel)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun AmountLine(label: String, amount: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(amount, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ShareRow(share: CategoryShare) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(share.category.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(rupees(share.paisa), style = MaterialTheme.typography.bodyLarge)
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                Box(Modifier.fillMaxWidth(share.percent / 100f).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
            }
            Text(
                stringResource(R.string.summary_share, share.percent),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.width(48.dp),
            )
        }
    }
    RowDivider()
}
