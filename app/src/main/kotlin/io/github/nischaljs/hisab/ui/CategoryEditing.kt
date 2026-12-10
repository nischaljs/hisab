package io.github.nischaljs.hisab.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.nischaljs.hisab.R
import io.github.nischaljs.hisab.hisab
import io.github.nischaljs.hisab.ledger.Account
import io.github.nischaljs.hisab.ledger.AccountKind
import io.github.nischaljs.hisab.ledger.Ledger
import io.github.nischaljs.hisab.ledger.canBeRemoved
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Runs one category change off the main thread; the dialog stays open with an error when the ledger refuses.
@Composable
fun rememberCategoryChange(): (change: Ledger.() -> Boolean, onDone: (Boolean) -> Unit) -> Unit {
    val app = LocalContext.current.hisab
    val scope = rememberCoroutineScope()
    return { change, onDone -> scope.launch { onDone(withContext(Dispatchers.IO) { app.ledger.change() }) } }
}

@Composable
fun NewCategoryDialog(kind: AccountKind, onDismiss: () -> Unit, onAdded: (Account) -> Unit) {
    val app = LocalContext.current.hisab
    val scope = rememberCoroutineScope()
    var taken by remember { mutableStateOf(false) }
    CategoryNameDialog(
        title = stringResource(if (kind == AccountKind.Expense) R.string.category_new_spending else R.string.category_new_income),
        initial = "",
        taken = taken,
        onDismiss = onDismiss,
        onSave = { name ->
            scope.launch {
                val added = withContext(Dispatchers.IO) { app.ledger.addCategory(kind, name) }
                if (added == null) taken = true else onAdded(added)
            }
        },
        onEdit = { taken = false },
    )
}

@Composable
fun CategoryNameDialog(title: String, initial: String, taken: Boolean, onDismiss: () -> Unit, onSave: (String) -> Unit, onEdit: () -> Unit = {}) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; onEdit() },
                label = { Text(stringResource(R.string.category_name)) },
                isError = taken,
                supportingText = if (taken) ({ Text(stringResource(R.string.category_taken)) }) else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

// A used category can only go once its entries have somewhere to go.
@Composable
fun MoveEntriesDialog(category: Account, uses: Long, targets: List<Account>, onDismiss: () -> Unit, onMove: (Long) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.category_remove_title, category.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(pluralStringResource(R.plurals.category_move_body, uses.toInt(), uses.toInt(), category.name))
                Text(stringResource(R.string.category_move_budget, category.name), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                targets.forEach { target ->
                    OutlinedButton(onClick = { onMove(target.id) }, modifier = Modifier.fillMaxWidth().padding(top = 2.dp)) { Text(target.name) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

private data class CategoriesData(
    val spending: List<Account> = emptyList(),
    val income: List<Account> = emptyList(),
    val uses: Map<Long, Long> = emptyMap(),
)

private sealed interface Editing {
    data class Add(val kind: AccountKind) : Editing
    data class Rename(val category: Account) : Editing
    data class Move(val category: Account, val uses: Long) : Editing
}

// The one place categories are added, renamed and removed: the setup screen and Settings both show it.
@Composable
fun CategoriesEditor(modifier: Modifier = Modifier) {
    val data = rememberLedger(CategoriesData()) {
        CategoriesData(categories(AccountKind.Expense), categories(AccountKind.Income), categoryUseCounts())
    }
    val change = rememberCategoryChange()
    var editing by remember { mutableStateOf<Editing?>(null) }
    var taken by remember { mutableStateOf(false) }
    val close = { editing = null; taken = false }

    Column(modifier) {
        listOf(AccountKind.Expense to data.spending, AccountKind.Income to data.income).forEach { (kind, categories) ->
            SectionTitle(stringResource(if (kind == AccountKind.Expense) R.string.categories_spending else R.string.categories_income))
            categories.forEach { category ->
                val uses = data.uses[category.id] ?: 0
                CategoryRow(
                    category = category,
                    uses = uses,
                    onRename = { editing = Editing.Rename(category) },
                    onRemove = {
                        // Counts can be a moment old; if the category got an entry meanwhile, ask where to move it.
                        if (uses == 0L) change({ removeCategory(category.id, moveTo = null) }) { removed -> if (!removed) editing = Editing.Move(category, 1) }
                        else editing = Editing.Move(category, uses)
                    },
                )
                RowDivider()
            }
            TextButton(onClick = { editing = Editing.Add(kind) }) {
                Text("+ " + stringResource(if (kind == AccountKind.Expense) R.string.category_new_spending else R.string.category_new_income))
            }
        }
    }

    when (val current = editing) {
        is Editing.Add -> NewCategoryDialog(current.kind, onDismiss = close) { close() }
        is Editing.Rename -> CategoryNameDialog(
            title = stringResource(R.string.category_rename),
            initial = current.category.name,
            taken = taken,
            onDismiss = close,
            onSave = { name -> change({ renameCategory(current.category.id, name) }) { saved -> if (saved) close() else taken = true } },
            onEdit = { taken = false },
        )
        is Editing.Move -> MoveEntriesDialog(
            category = current.category,
            uses = data.uses[current.category.id]?.takeIf { it > 0 } ?: current.uses,
            targets = (if (current.category.kind == AccountKind.Expense) data.spending else data.income).filter { it.id != current.category.id },
            onDismiss = close,
            onMove = { target -> change({ removeCategory(current.category.id, moveTo = target) }) { removed -> if (removed) close() } },
        )
        null -> Unit
    }
}

@Composable
private fun CategoryRow(category: Account, uses: Long, onRename: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onRename).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(category.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                when {
                    !category.canBeRemoved -> stringResource(R.string.category_fallback)
                    uses == 0L -> stringResource(R.string.category_unused)
                    else -> pluralStringResource(R.plurals.category_uses, uses.toInt(), uses.toInt())
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (category.canBeRemoved) {
            IconButton(onClick = onRemove) {
                Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.category_remove, category.name))
            }
        }
    }
}
