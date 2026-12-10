package io.github.nischaljs.hisab.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.nischaljs.hisab.R
import io.github.nischaljs.hisab.hisab
import io.github.nischaljs.hisab.ledger.Balance
import io.github.nischaljs.hisab.ledger.LearnedFormat
import io.github.nischaljs.hisab.ledger.Source
import io.github.nischaljs.hisab.parser.parsePaisa
import io.github.nischaljs.hisab.parser.senderName
import io.github.nischaljs.hisab.ui.CategoriesEditor
import io.github.nischaljs.hisab.ui.EmptyState
import io.github.nischaljs.hisab.ui.Panel
import io.github.nischaljs.hisab.ui.RowDivider
import io.github.nischaljs.hisab.ui.dateTimeLabel
import io.github.nischaljs.hisab.ui.plainAmount
import io.github.nischaljs.hisab.ui.rememberLedger
import io.github.nischaljs.hisab.ui.rememberLedgerWriter
import io.github.nischaljs.hisab.ui.rupees

@Composable
fun FormatsPage(contentPadding: PaddingValues, onBack: () -> Unit) {
    val write = rememberLedgerWriter()
    val formats = rememberLedger(emptyList<LearnedFormat>()) { learnedFormats() }
    var forgetting by remember { mutableStateOf<LearnedFormat?>(null) }

    LazyColumn(contentPadding = contentPadding, modifier = Modifier.padding(horizontal = 16.dp)) {
        item {
            PageHeader(stringResource(R.string.settings_formats), onBack)
            Text(stringResource(R.string.formats_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (formats.isEmpty()) item { EmptyState(stringResource(R.string.formats_empty), stringResource(R.string.formats_empty_hint)) }
        items(formats, key = { it.id }) { format ->
            Panel(Modifier.padding(top = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(format.sender, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(R.string.formats_learned_on, dateTimeLabel(format.createdAt)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { forgetting = format }) { Text(stringResource(R.string.formats_forget)) }
                }
            }
        }
    }

    forgetting?.let { format ->
        AlertDialog(
            onDismissRequest = { forgetting = null },
            title = { Text(stringResource(R.string.formats_forget_title, format.sender)) },
            text = { Text(stringResource(R.string.formats_forget_body)) },
            confirmButton = {
                TextButton(onClick = {
                    write { forgetFormat(format.id) }
                    forgetting = null
                }) { Text(stringResource(R.string.formats_forget)) }
            },
            dismissButton = { TextButton(onClick = { forgetting = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
fun AccountsPage(contentPadding: PaddingValues, onBack: () -> Unit) {
    val write = rememberLedgerWriter()
    val balances = rememberLedger(emptyList<Balance>()) { balances() }
    var editing by remember { mutableStateOf<Balance?>(null) }

    LazyColumn(contentPadding = contentPadding, modifier = Modifier.padding(horizontal = 16.dp)) {
        item {
            PageHeader(stringResource(R.string.settings_accounts), onBack)
            Text(stringResource(R.string.accounts_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(balances, key = { it.account.id }) { balance ->
            Panel(Modifier.padding(top = 8.dp), onClick = { editing = balance }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(balance.account.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(rupees(balance.paisa), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }

    editing?.let { balance ->
        AccountDialog(balance, onDismiss = { editing = null }) { name, paisa ->
            write {
                if (name != balance.account.name) rename(balance.account.id, name)
                if (paisa != null && paisa != balance.paisa) setBalance(balance.account.id, paisa)
            }
            editing = null
        }
    }
}

@Composable
private fun AccountDialog(balance: Balance, onDismiss: () -> Unit, onSave: (String, Long?) -> Unit) {
    var name by remember { mutableStateOf(balance.account.name) }
    var amount by remember { mutableStateOf(plainAmount(balance.paisa)) }
    val paisa = parsePaisa(amount.removePrefix("-"))?.let { if (amount.startsWith("-")) -it else it }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.accounts_edit)) },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.accounts_name)) }, singleLine = true)
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text(stringResource(R.string.accounts_balance_now)) },
                    prefix = { Text("Rs ") },
                    singleLine = true,
                    isError = paisa == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    stringResource(R.string.accounts_balance_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank() && paisa != null, onClick = { onSave(name.trim(), paisa) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
fun SourcesPage(contentPadding: PaddingValues, onBack: () -> Unit) {
    val app = LocalContext.current.hisab
    val sources = rememberLedger(emptyList<Source>()) { sources() }
    LazyColumn(contentPadding = contentPadding, modifier = Modifier.padding(horizontal = 16.dp)) {
        item {
            PageHeader(stringResource(R.string.settings_sources), onBack)
            Text(stringResource(R.string.sources_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (sources.isEmpty()) item { EmptyState(stringResource(R.string.sources_empty), stringResource(R.string.sources_empty_hint)) }
        items(sources, key = { it.sender }) { source ->
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(senderName(source.sender), style = MaterialTheme.typography.bodyLarge)
                    Text(source.sender, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = source.isMoney, onCheckedChange = { app.intake.decideSource(source.sender, it, linkedAccountId = source.accountId) })
            }
            RowDivider()
        }
    }
}

@Composable
fun CategoriesPage(contentPadding: PaddingValues, onBack: () -> Unit) {
    LazyColumn(contentPadding = contentPadding, modifier = Modifier.padding(horizontal = 16.dp)) {
        item {
            PageHeader(stringResource(R.string.settings_categories), onBack)
            CategoriesEditor()
        }
    }
}

@Composable
private fun PageHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.action_back)) }
        Text(title, style = MaterialTheme.typography.headlineSmall)
    }
}
