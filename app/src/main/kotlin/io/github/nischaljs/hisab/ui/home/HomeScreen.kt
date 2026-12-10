package io.github.nischaljs.hisab.ui.home

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.nischaljs.hisab.R
import io.github.nischaljs.hisab.ScanState
import io.github.nischaljs.hisab.hisab
import io.github.nischaljs.hisab.intake.startInboxScan
import io.github.nischaljs.hisab.ledger.Account
import io.github.nischaljs.hisab.ledger.AccountKind
import io.github.nischaljs.hisab.ledger.Balance
import io.github.nischaljs.hisab.ledger.EntryLine
import io.github.nischaljs.hisab.ledger.UndecidedSender
import io.github.nischaljs.hisab.ui.CalendarMonth
import io.github.nischaljs.hisab.ui.EmptyState
import io.github.nischaljs.hisab.ui.EntryRow
import io.github.nischaljs.hisab.ui.LocalResumeCount
import io.github.nischaljs.hisab.ui.Notice
import io.github.nischaljs.hisab.ui.Panel
import io.github.nischaljs.hisab.ui.RowDivider
import io.github.nischaljs.hisab.ui.ValueRow
import io.github.nischaljs.hisab.ui.SectionTitle
import io.github.nischaljs.hisab.ui.SourceQuestion
import io.github.nischaljs.hisab.ui.bankSenders
import io.github.nischaljs.hisab.ui.calendarMonth
import io.github.nischaljs.hisab.ui.hasCalendarMonth
import io.github.nischaljs.hisab.ui.summary.LastMonthCard
import io.github.nischaljs.hisab.ui.summary.MonthSummary
import io.github.nischaljs.hisab.ui.summary.isFirstWeekOf
import io.github.nischaljs.hisab.ui.summary.monthBefore
import io.github.nischaljs.hisab.ui.summary.summaryOf
import io.github.nischaljs.hisab.ui.rememberLedger
import io.github.nischaljs.hisab.ui.rupees
import io.github.nischaljs.hisab.ui.tourTarget

private const val REVIEWS_SHOWN = 3

private data class HomeData(
    val spent: Long = 0,
    val received: Long = 0,
    val budgetLimit: Long = 0,
    val lastMonthSummary: MonthSummary? = null,
    val newSenders: List<UndecidedSender> = emptyList(),
    val moneyBanks: List<String> = emptyList(),
    val reviewCount: Int = 0,
    val reviews: List<ReviewItem> = emptyList(),
    val balances: List<Balance> = emptyList(),
    val recent: List<EntryLine> = emptyList(),
    val spending: List<Account> = emptyList(),
    val income: List<Account> = emptyList(),
)

val SMS_PERMISSIONS = arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)

@Composable
fun HomeScreen(contentPadding: PaddingValues, onOpenEntry: (Long) -> Unit, onSeeAll: () -> Unit, onOpenSummary: (monthsAgo: Int) -> Unit) {
    val context = LocalContext.current
    val app = context.hisab
    val month = calendarMonth()
    val scan by app.scan.collectAsState()
    val resumes = LocalResumeCount.current
    var smsAllowed by remember(resumes) { mutableStateOf(SMS_PERMISSIONS.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) }
    var showAllReviews by remember { mutableStateOf(false) }
    var settled by remember { mutableStateOf(emptySet<Long>()) }
    var answered by remember { mutableStateOf(emptySet<String>()) }
    val askSms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        smsAllowed = result.values.all { it }
    }
    LaunchedEffect(smsAllowed) {
        if (smsAllowed && !app.prefs.inboxScanned) startInboxScan(context)
    }

    val lastMonth = calendarMonth(1)
    var dismissedMonthStart by remember { mutableLongStateOf(app.prefs.dismissedSummaryMonthStart) }
    val wantLastMonthCard = hasCalendarMonth(1) && isFirstWeekOf(month) && dismissedMonthStart != lastMonth.period.from
    val monthBeforeLast = monthBefore(1)

    val data = rememberLedger(HomeData(), month, showAllReviews, wantLastMonthCard) {
        val period = month.period
        val waiting = reviewsFromMoneySources()
        HomeData(
            lastMonthSummary = if (wantLastMonthCard) summaryOf(lastMonth.period, monthBeforeLast?.period) else null,
            spent = totals(AccountKind.Expense, period).sumOf { it.paisa },
            received = totals(AccountKind.Income, period).sumOf { it.paisa },
            budgetLimit = budgets(period).sumOf { it.limitPaisa },
            newSenders = undecidedSenders(),
            moneyBanks = bankSenders(sources()),
            reviewCount = waiting.size,
            reviews = waiting.take(if (showAllReviews) waiting.size else REVIEWS_SHOWN + 2).map { review ->
                val guess = app.intake.guess(review)
                ReviewItem(review, guess, guess?.counterparty?.let { categoryFor(it) })
            },
            balances = balances(),
            recent = entries(period, limit = 6),
            spending = categories(AccountKind.Expense),
            income = categories(AccountKind.Income),
        )
    }

    LazyColumn(contentPadding = contentPadding, modifier = Modifier.padding(horizontal = 16.dp)) {
        item { SpentThisMonth(month, data, Modifier.padding(top = 24.dp, bottom = 8.dp).tourTarget("spent")) }

        data.lastMonthSummary?.takeIf { wantLastMonthCard && !it.isEmpty }?.let { summary ->
            item(key = "last-month") {
                Column(Modifier.padding(top = 16.dp)) {
                    LastMonthCard(
                        month = lastMonth,
                        monthBefore = monthBeforeLast,
                        summary = summary,
                        onOpen = { onOpenSummary(1) },
                        onClose = {
                            app.prefs.dismissedSummaryMonthStart = lastMonth.period.from
                            dismissedMonthStart = lastMonth.period.from
                        },
                    )
                }
            }
        }

        if (!smsAllowed) {
            item {
                Column(Modifier.padding(top = 16.dp)) {
                    Notice(R.drawable.ic_message, stringResource(R.string.setup_sms_title), stringResource(R.string.setup_sms_body)) {
                        Button(onClick = { askSms.launch(SMS_PERMISSIONS) }) { Text(stringResource(R.string.setup_sms_action)) }
                    }
                }
            }
        }
        (scan as? ScanState.Running)?.let { running ->
            item { ScanProgress(running, Modifier.padding(top = 16.dp)) }
        }

        data.newSenders.firstOrNull { it.sender !in answered }?.let { sender ->
            item(key = "source-${sender.sender}") {
                SectionTitle(stringResource(R.string.home_new_source))
                Panel {
                    SourceQuestion(sender, data.moneyBanks) { isMoney, paysFrom ->
                        answered = answered + sender.sender
                        app.intake.decideSource(sender.sender, isMoney, paysFrom)
                    }
                }
            }
        }

        val pending = data.reviews.filter { it.review.id !in settled }
        val pendingCount = data.reviewCount - (data.reviews.size - pending.size)
        if (pending.isNotEmpty()) {
            item {
                SectionTitle(pluralStringResource(R.plurals.review_title, pendingCount, pendingCount))
                Text(stringResource(R.string.review_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val shown = if (showAllReviews) pending else pending.take(REVIEWS_SHOWN)
            items(shown, key = { "review-${it.review.id}" }) { item ->
                val first = item == shown.first()
                Column(Modifier.padding(top = 12.dp).then(if (first) Modifier.tourTarget("review") else Modifier)) {
                    ReviewCard(
                        item = item,
                        spending = data.spending,
                        income = data.income,
                        onSave = { transaction, category ->
                            settled = settled + item.review.id
                            app.intake.confirm(item.review, transaction, category)
                        },
                        onDismiss = { ignore ->
                            settled = settled + item.review.id
                            app.intake.dismiss(item.review, ignore)
                        },
                    )
                }
            }
            if (pendingCount > REVIEWS_SHOWN && !showAllReviews) {
                item { TextButton(onClick = { showAllReviews = true }) { Text(stringResource(R.string.review_show_all, pendingCount)) } }
            }
        }

        if (data.balances.isNotEmpty()) {
            item {
                SectionTitle(stringResource(R.string.home_accounts))
            }
            items(data.balances, key = { "account-${it.account.id}" }) { BalanceRow(it) }
        }

        item {
            SectionTitle(stringResource(R.string.home_recent)) {
                if (data.recent.isNotEmpty()) TextButton(onClick = onSeeAll) { Text(stringResource(R.string.home_see_all)) }
            }
        }
        if (data.recent.isEmpty()) {
            item { EmptyState(stringResource(R.string.home_empty), stringResource(R.string.home_empty_hint)) }
        }
        items(data.recent, key = { "entry-${it.entryId}" }) { line -> EntryRow(line) { onOpenEntry(line.entryId) } }
    }
}

@Composable
private fun SpentThisMonth(month: CalendarMonth, data: HomeData, modifier: Modifier) {
    Column(modifier) {
        Text(
            stringResource(R.string.home_spent_in, month.label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(rupees(data.spent), style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(top = 4.dp))
        if (data.budgetLimit > 0) {
            LinearProgressIndicator(
                progress = { (data.spent.toFloat() / data.budgetLimit).coerceIn(0f, 1f) },
                color = if (data.spent > data.budgetLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                drawStopIndicator = {},
                gapSize = 0.dp,
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            )
            Text(
                stringResource(R.string.home_budget_left, rupees((data.budgetLimit - data.spent).coerceAtLeast(0)), rupees(data.budgetLimit)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        if (data.received > 0) {
            Text(
                stringResource(R.string.home_received_amount, rupees(data.received)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun BalanceRow(balance: Balance) {
    Column {
        ValueRow(balance.account.name, rupees(balance.paisa))
        balance.bankPaisa?.takeIf { it != balance.paisa }?.let {
            Text(
                stringResource(R.string.home_bank_says, rupees(it)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        RowDivider()
    }
}

@Composable
private fun ScanProgress(state: ScanState.Running, modifier: Modifier) {
    Panel(modifier) {
        Column {
            Text(stringResource(R.string.scan_title), style = MaterialTheme.typography.titleMedium)
            if (state.total > 0) {
                LinearProgressIndicator(progress = { state.done.toFloat() / state.total }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
                Text(stringResource(R.string.scan_progress, state.done, state.total), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
            }
        }
    }
}
