package io.github.nischaljs.hisab.ui.home

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import io.github.nischaljs.hisab.ui.EmptyState
import io.github.nischaljs.hisab.ui.EntryRow
import io.github.nischaljs.hisab.ui.MoneyText
import io.github.nischaljs.hisab.ui.Notice
import io.github.nischaljs.hisab.ui.Panel
import io.github.nischaljs.hisab.ui.SectionTitle
import io.github.nischaljs.hisab.ui.label
import io.github.nischaljs.hisab.ui.period
import io.github.nischaljs.hisab.ui.rememberLedger
import io.github.nischaljs.hisab.ui.rupees
import java.time.YearMonth

private const val REVIEWS_SHOWN = 3

private data class HomeData(
    val spent: Long = 0,
    val received: Long = 0,
    val budgetLimit: Long = 0,
    val reviews: List<ReviewItem> = emptyList(),
    val balances: List<Balance> = emptyList(),
    val recent: List<EntryLine> = emptyList(),
    val spending: List<Account> = emptyList(),
    val income: List<Account> = emptyList(),
)

val SMS_PERMISSIONS = arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)

@Composable
fun HomeScreen(contentPadding: PaddingValues, onOpenEntry: (Long) -> Unit, onSeeAll: () -> Unit) {
    val context = LocalContext.current
    val app = context.hisab
    val month = YearMonth.now()
    val scan by app.scan.collectAsState()
    var smsAllowed by remember { mutableStateOf(SMS_PERMISSIONS.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) }
    var showAllReviews by remember { mutableStateOf(false) }
    val askSms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        smsAllowed = result.values.all { it }
        if (smsAllowed && !app.prefs.inboxScanned) startInboxScan(context)
    }

    val data = rememberLedger(HomeData(), month) {
        val period = month.period()
        HomeData(
            spent = totals(AccountKind.Expense, period).sumOf { it.paisa },
            received = totals(AccountKind.Income, period).sumOf { it.paisa },
            budgetLimit = budgets(period).sumOf { it.limitPaisa },
            reviews = reviews().map { review ->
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
        item {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 16.dp))
            Text(month.label(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { MonthSummary(data, Modifier.padding(top = 16.dp)) }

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

        if (data.reviews.isNotEmpty()) {
            item {
                SectionTitle(pluralStringResource(R.plurals.review_title, data.reviews.size, data.reviews.size))
                Text(stringResource(R.string.review_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val shown = if (showAllReviews) data.reviews else data.reviews.take(REVIEWS_SHOWN)
            items(shown, key = { "review-${it.review.id}" }) { item ->
                Column(Modifier.padding(top = 12.dp)) {
                    ReviewCard(
                        item = item,
                        spending = data.spending,
                        income = data.income,
                        onSave = { transaction, category -> app.intake.confirm(item.review, transaction, category) },
                        onDismiss = { ignore -> app.intake.dismiss(item.review, ignore) },
                    )
                }
            }
            if (data.reviews.size > REVIEWS_SHOWN && !showAllReviews) {
                item { TextButton(onClick = { showAllReviews = true }) { Text(stringResource(R.string.review_show_all, data.reviews.size)) } }
            }
        }

        if (data.balances.isNotEmpty()) {
            item {
                SectionTitle(stringResource(R.string.home_accounts))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(data.balances, key = { it.account.id }) { BalanceCard(it) }
                }
            }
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
private fun MonthSummary(data: HomeData, modifier: Modifier) {
    Panel(modifier) {
        Column {
            Text(stringResource(R.string.home_spent), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(rupees(data.spent), style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(top = 4.dp))
            if (data.budgetLimit > 0) {
                LinearProgressIndicator(
                    progress = { (data.spent.toFloat() / data.budgetLimit).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                Text(
                    stringResource(R.string.home_budget_left, rupees((data.budgetLimit - data.spent).coerceAtLeast(0)), rupees(data.budgetLimit)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Row(Modifier.padding(top = 12.dp)) {
                Text(stringResource(R.string.home_received), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(" ")
                MoneyText(data.received)
            }
        }
    }
}

@Composable
private fun BalanceCard(balance: Balance) {
    Panel(Modifier.width(200.dp)) {
        Column {
            Text(balance.account.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Text(rupees(balance.paisa), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 6.dp))
            balance.bankPaisa?.takeIf { it != balance.paisa }?.let {
                Text(
                    stringResource(R.string.home_bank_says, rupees(it)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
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
