package io.github.nischaljs.hisab.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.nischaljs.hisab.R
import io.github.nischaljs.hisab.ledger.Account
import io.github.nischaljs.hisab.ledger.Review
import io.github.nischaljs.hisab.parser.Direction
import io.github.nischaljs.hisab.parser.Transaction
import io.github.nischaljs.hisab.parser.parsePaisa
import io.github.nischaljs.hisab.ui.CategoryPicker
import io.github.nischaljs.hisab.ui.Panel
import io.github.nischaljs.hisab.ui.dateTimeLabel
import io.github.nischaljs.hisab.ui.plainAmount

data class ReviewItem(val review: Review, val guess: Transaction?, val suggestedCategory: Long?)

@Composable
fun ReviewCard(
    item: ReviewItem,
    spending: List<Account>,
    income: List<Account>,
    onSave: (Transaction, Long) -> Unit,
    onDismiss: (notMoneySender: Boolean) -> Unit,
) {
    val guess = item.guess
    var direction by remember(item.review.id) { mutableStateOf(guess?.direction ?: Direction.Out) }
    var amount by remember(item.review.id) { mutableStateOf(guess?.paisa?.let(::plainAmount).orEmpty()) }
    var party by remember(item.review.id) { mutableStateOf(guess?.counterparty.orEmpty()) }
    var category by remember(item.review.id) { mutableStateOf(item.suggestedCategory) }
    var menuOpen by remember { mutableStateOf(false) }

    val categories = if (direction == Direction.Out) spending else income
    val chosenCategory = category?.takeIf { id -> categories.any { it.id == id } } ?: categories.lastOrNull()?.id
    val paisa = parsePaisa(amount)

    Panel {
        Column {
            Text(
                "${item.review.sender} · ${dateTimeLabel(item.review.receivedAt)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text(item.review.body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp), maxLines = 6)
            }

            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(direction == Direction.Out, { direction = Direction.Out }, label = { Text(stringResource(R.string.review_paid)) })
                FilterChip(direction == Direction.In, { direction = Direction.In }, label = { Text(stringResource(R.string.review_received)) })
            }
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it },
                label = { Text(stringResource(R.string.field_amount)) },
                prefix = { Text("Rs ") },
                isError = amount.isNotEmpty() && paisa == null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            OutlinedTextField(
                value = party,
                onValueChange = { party = it },
                label = { Text(stringResource(if (direction == Direction.Out) R.string.field_paid_to else R.string.field_received_from)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            Text(stringResource(R.string.field_category), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
            CategoryPicker(categories, chosenCategory) { category = it }

            Text(
                stringResource(R.string.review_learns),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    TextButton(onClick = { menuOpen = true }) { Text(stringResource(R.string.review_not_payment)) }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.review_skip_this)) }, onClick = { menuOpen = false; onDismiss(false) })
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.review_ignore_sender, item.review.sender)) },
                            onClick = { menuOpen = false; onDismiss(true) },
                        )
                    }
                }
                Button(
                    enabled = paisa != null && paisa > 0 && chosenCategory != null,
                    onClick = {
                        val confirmed = Transaction(
                            direction = direction,
                            paisa = paisa!!,
                            accountHint = guess?.accountHint,
                            counterparty = party.trim().ifEmpty { null },
                            balancePaisa = guess?.balancePaisa,
                        )
                        onSave(confirmed, chosenCategory!!)
                    },
                ) { Text(stringResource(R.string.review_save)) }
            }
        }
    }
}
