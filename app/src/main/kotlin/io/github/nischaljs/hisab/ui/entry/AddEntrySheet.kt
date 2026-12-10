package io.github.nischaljs.hisab.ui.entry

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.nischaljs.hisab.R
import io.github.nischaljs.hisab.ledger.Account
import io.github.nischaljs.hisab.ledger.AccountKind
import io.github.nischaljs.hisab.ledger.CASH
import io.github.nischaljs.hisab.ledger.Entry
import io.github.nischaljs.hisab.ledger.Posting
import io.github.nischaljs.hisab.parser.parsePaisa
import io.github.nischaljs.hisab.ui.CategoryPicker
import io.github.nischaljs.hisab.ui.atNoonMillis
import io.github.nischaljs.hisab.ui.dayLabel
import io.github.nischaljs.hisab.ui.rememberLedger
import io.github.nischaljs.hisab.ui.rememberLedgerWriter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private enum class Kind(val label: Int) { Spent(R.string.add_spent), Received(R.string.add_received), Moved(R.string.add_moved) }

private data class AddData(val spending: List<Account> = emptyList(), val income: List<Account> = emptyList(), val money: List<Account> = emptyList())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEntrySheet(onClose: () -> Unit) {
    val write = rememberLedgerWriter()
    val data = rememberLedger(AddData()) {
        AddData(categories(AccountKind.Expense), categories(AccountKind.Income), moneyAccounts())
    }
    var kind by remember { mutableStateOf(Kind.Spent) }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<Long?>(null) }
    var from by remember { mutableStateOf<Long?>(null) }
    var to by remember { mutableStateOf<Long?>(null) }
    var day by remember { mutableStateOf(LocalDate.now()) }
    var pickDate by remember { mutableStateOf(false) }

    val cash = data.money.firstOrNull { it.key == CASH }?.id
    val account = from ?: cash
    val categories = if (kind == Kind.Received) data.income else data.spending
    val chosenCategory = category?.takeIf { id -> categories.any { it.id == id } }
    val paisa = parsePaisa(amount)?.takeIf { it > 0 }
    val target = to?.takeIf { it != account }
    val ready = paisa != null && account != null && if (kind == Kind.Moved) target != null else chosenCategory != null

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding()) {
            Text(stringResource(R.string.add_title), style = MaterialTheme.typography.titleLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Kind.entries.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = kind == option,
                        onClick = { kind = option },
                        shape = SegmentedButtonDefaults.itemShape(index, Kind.entries.size),
                    ) { Text(stringResource(option.label)) }
                }
            }
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it },
                label = { Text(stringResource(R.string.field_amount)) },
                prefix = { Text("Rs ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            )

            Text(
                stringResource(if (kind == Kind.Received) R.string.add_into else R.string.add_from),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
            )
            AccountChips(data.money, account) { from = it }

            if (kind == Kind.Moved) {
                Text(stringResource(R.string.add_to), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                AccountChips(data.money.filter { it.id != account }, target) { to = it }
            } else {
                Text(stringResource(R.string.field_category), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                CategoryPicker(categories, chosenCategory) { category = it }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.field_note)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            )
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { pickDate = true }) { Text(dayLabel(day)) }
                Button(
                    enabled = ready,
                    onClick = {
                        val signed = if (kind == Kind.Received) paisa!! else -paisa!!
                        val other = if (kind == Kind.Moved) target!! else chosenCategory!!
                        val entry = Entry("NPR", listOf(Posting(account!!, signed), Posting(other, -signed)))
                        val noteText = note.trim().ifEmpty { null }
                        write {
                            record(day.atNoonMillis(), entry, noteText, "manual")
                            if (noteText != null && kind != Kind.Moved) rememberCategory(noteText, other)
                        }
                        onClose()
                    },
                ) { Text(stringResource(R.string.action_save)) }
            }
        }
    }

    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickDate = false
                }) { Text(stringResource(R.string.action_done)) }
            },
        ) {
            DatePicker(
                state,
                headline = {
                    val picked = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    Text(picked?.let(::dayLabel).orEmpty(), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 24.dp, end = 12.dp, bottom = 12.dp))
                },
            )
        }
    }
}

@Composable
private fun AccountChips(accounts: List<Account>, selected: Long?, onSelect: (Long) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        accounts.forEach { FilterChip(it.id == selected, { onSelect(it.id) }, label = { Text(it.name) }) }
    }
}
