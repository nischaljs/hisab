package io.github.nischaljs.hisab.ui.entry

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.nischaljs.hisab.R
import io.github.nischaljs.hisab.ledger.Account
import io.github.nischaljs.hisab.ledger.AccountKind
import io.github.nischaljs.hisab.ledger.EntryLine
import io.github.nischaljs.hisab.ui.CategoryPicker
import io.github.nischaljs.hisab.ui.dateTimeLabel
import io.github.nischaljs.hisab.ui.incomeColor
import io.github.nischaljs.hisab.ui.rememberLedger
import io.github.nischaljs.hisab.ui.rememberLedgerWriter
import io.github.nischaljs.hisab.ui.rupees

private data class EntryData(val line: EntryLine? = null, val categories: List<Account> = emptyList())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntrySheet(entryId: Long, onClose: () -> Unit) {
    val write = rememberLedgerWriter()
    val data = rememberLedger(EntryData(), entryId) {
        val line = entry(entryId)
        val kind = if ((line?.paisa ?: 0) > 0) AccountKind.Income else AccountKind.Expense
        EntryData(line, categories(kind))
    }
    var note by remember(data.line?.entryId) { mutableStateOf(data.line?.note.orEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        val line = data.line ?: return@ModalBottomSheet
        LaunchedEffect(line.entryId) { note = line.note.orEmpty() }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding()) {
            Text(
                rupees(line.paisa, signed = true),
                style = MaterialTheme.typography.displaySmall,
                color = if (line.paisa > 0) incomeColor else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                listOf(line.moneyAccount.name, dateTimeLabel(line.occurredAt), sourceLabel(line.source)).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.field_note)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
            )
            if (line.category != null) {
                Text(stringResource(R.string.field_category), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                CategoryPicker(data.categories, line.category?.id) { id ->
                    write {
                        setCategory(line.entryId, id)
                        line.note?.let {
                            rememberCategory(it, id)
                            categorizeSamePayee(it, id)
                        }
                    }
                }
                Text(
                    stringResource(R.string.entry_category_memory),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 20.dp)) {
                OutlinedButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.entry_delete)) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    if (note != line.note.orEmpty()) write { setNote(line.entryId, note) }
                    onClose()
                }) { Text(stringResource(R.string.action_done)) }
                Spacer(Modifier.width(4.dp))
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.entry_delete_title)) },
            text = { Text(stringResource(R.string.entry_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    write { delete(entryId) }
                    confirmDelete = false
                    onClose()
                }) { Text(stringResource(R.string.entry_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun sourceLabel(source: String) = stringResource(
    when (source) {
        "sms" -> R.string.source_sms
        else -> R.string.source_manual
    },
)
