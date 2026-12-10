package io.github.nischaljs.hisab.ui.budgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.nischaljs.hisab.R
import io.github.nischaljs.hisab.ledger.Account
import io.github.nischaljs.hisab.ledger.AccountKind
import io.github.nischaljs.hisab.parser.parsePaisa
import io.github.nischaljs.hisab.ui.RowDivider
import io.github.nischaljs.hisab.ui.MonthSwitcher
import io.github.nischaljs.hisab.ui.calendarMonth
import io.github.nischaljs.hisab.ui.SectionTitle
import io.github.nischaljs.hisab.ui.plainAmount
import io.github.nischaljs.hisab.ui.rememberLedger
import io.github.nischaljs.hisab.ui.rememberLedgerWriter
import io.github.nischaljs.hisab.ui.rupees

private data class CategoryLine(val category: Account, val spent: Long, val limit: Long?)

@Composable
fun BudgetsScreen(contentPadding: PaddingValues) {
    var monthsAgo by rememberSaveable { mutableStateOf(0) }
    val month = calendarMonth(monthsAgo)
    var editing by remember { mutableStateOf<CategoryLine?>(null) }
    val write = rememberLedgerWriter()
    val lines = rememberLedger(emptyList<CategoryLine>(), month) {
        val period = month.period
        val spent = totals(AccountKind.Expense, period).associate { it.category.id to it.paisa.coerceAtLeast(0) }
        val limits = budgets(period).associate { it.category.id to it.limitPaisa }
        categories(AccountKind.Expense)
            .map { CategoryLine(it, spent[it.id] ?: 0, limits[it.id]) }
            .sortedWith(compareByDescending<CategoryLine> { it.limit != null }.thenByDescending { it.spent })
    }
    val totalLimit = lines.mapNotNull { it.limit }.sum()
    val totalSpent = lines.sumOf { it.spent }

    LazyColumn(contentPadding = contentPadding, modifier = Modifier.padding(horizontal = 16.dp)) {
        item {
            Text(stringResource(R.string.tab_budgets), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 16.dp))
            MonthSwitcher(month, monthsAgo) { monthsAgo = it }
            Column(Modifier.padding(top = 8.dp)) {
                Column {
                    Text(stringResource(R.string.budget_spent_of, rupees(totalSpent)), style = MaterialTheme.typography.headlineSmall)
                    if (totalLimit > 0) {
                        Meter(totalSpent, totalLimit, Modifier.padding(top = 12.dp))
                        Text(
                            stringResource(R.string.budget_planned, rupees(totalLimit)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    } else {
                        Text(
                            stringResource(R.string.budget_none_yet),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
            SectionTitle(stringResource(R.string.budget_by_category))
        }
        items(lines, key = { it.category.id }) { line -> CategoryRow(line) { editing = line } }
    }

    editing?.let { line ->
        BudgetDialog(line, onDismiss = { editing = null }) { limit ->
            write { setBudget(line.category.id, limit) }
            editing = null
        }
    }
}

@Composable
private fun CategoryRow(line: CategoryLine, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(line.category.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(rupees(line.spent), style = MaterialTheme.typography.bodyLarge)
        }
        if (line.limit != null) {
            Meter(line.spent, line.limit, Modifier.padding(top = 10.dp))
            val left = line.limit - line.spent
            Text(
                if (left >= 0) stringResource(R.string.budget_left, rupees(left), rupees(line.limit))
                else stringResource(R.string.budget_over, rupees(-left), rupees(line.limit)),
                style = MaterialTheme.typography.bodySmall,
                color = if (left >= 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
    RowDivider()
}

@Composable
private fun Meter(spent: Long, limit: Long, modifier: Modifier) {
    val over = spent > limit
    LinearProgressIndicator(
        progress = { (spent.toFloat() / limit).coerceIn(0f, 1f) },
        color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        drawStopIndicator = {},
        gapSize = 0.dp,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun BudgetDialog(line: CategoryLine, onDismiss: () -> Unit, onSave: (Long?) -> Unit) {
    var amount by remember { mutableStateOf(line.limit?.let(::plainAmount).orEmpty()) }
    val paisa = parsePaisa(amount)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.budget_dialog_title, line.category.name)) },
        text = {
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it },
                label = { Text(stringResource(R.string.budget_monthly)) },
                prefix = { Text("Rs ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        },
        confirmButton = { TextButton(enabled = paisa != null && paisa > 0, onClick = { onSave(paisa) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = {
            if (line.limit != null) TextButton(onClick = { onSave(null) }) { Text(stringResource(R.string.budget_remove)) }
            else TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
