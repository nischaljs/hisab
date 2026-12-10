package io.github.nischaljs.hisab.ui.setup

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.nischaljs.hisab.R
import io.github.nischaljs.hisab.hisab
import io.github.nischaljs.hisab.ledger.Account
import io.github.nischaljs.hisab.ledger.AccountKind
import io.github.nischaljs.hisab.ledger.Review
import io.github.nischaljs.hisab.parser.Direction
import io.github.nischaljs.hisab.parser.Transaction
import io.github.nischaljs.hisab.parser.formatOf
import io.github.nischaljs.hisab.intake.toMessage
import io.github.nischaljs.hisab.parser.parsePaisa
import io.github.nischaljs.hisab.parser.senderName
import io.github.nischaljs.hisab.ui.CategoryPicker
import io.github.nischaljs.hisab.ui.plainAmount
import io.github.nischaljs.hisab.ui.rememberLedger
import io.github.nischaljs.hisab.ui.rupees

private sealed interface Phase {
    data object Check : Phase
    data class Fix(val review: Review, val guess: Transaction?) : Phase
    data class Category(val review: Review, val transaction: Transaction, val wholeFormat: Boolean) : Phase
    data object Saving : Phase
    data class Learned(val alsoRead: Int) : Phase
}

private data class TeachData(
    val loaded: Boolean = false,
    val review: Review? = null,
    val guess: Transaction? = null,
    val sameFormat: Int = 0,
    val left: Int = 0,
    val spending: List<Account> = emptyList(),
    val income: List<Account> = emptyList(),
)

// One question per message format, biggest format first: check Hisab's reading, pick a category, see what it learned.
@Composable
internal fun TeachStep(onDone: () -> Unit) {
    val context = LocalContext.current
    val app = context.hisab
    var phase by remember { mutableStateOf<Phase>(Phase.Check) }
    val data = rememberLedger(TeachData()) {
        val formats = reviewsFromMoneySources()
            .map { it to app.intake.guess(it) }
            .groupBy { (review, guess) -> guess?.let { formatOf(review.toMessage(), it) } ?: "review:${review.id}" }
            .values
        val biggest = formats.maxByOrNull { it.size }
        val (review, guess) = biggest?.first() ?: (null to null)
        TeachData(true, review, guess, (biggest?.size ?: 1) - 1, formats.size, categories(AccountKind.Expense), categories(AccountKind.Income))
    }
    val review = data.review
    LaunchedEffect(data.loaded, review, phase) {
        if (data.loaded && review == null && phase !is Phase.Learned && phase != Phase.Saving) onDone()
    }

    when (val current = phase) {
        is Phase.Learned -> StepPage(
            title = stringResource(R.string.teach_learned_title),
            body = if (current.alsoRead > 0) stringResource(R.string.teach_learned_body, current.alsoRead) else stringResource(R.string.teach_learned_none),
            primary = stringResource(R.string.setup_next),
            onPrimary = { phase = Phase.Check },
        )
        Phase.Saving -> StepPage(title = stringResource(R.string.teach_saving))
        // Fix and Category keep their own message, so a new SMS arriving meanwhile cannot swap it.
        is Phase.Fix -> FixPage(current.review, current.guess, onDone = { phase = Phase.Category(current.review, it, wholeFormat = false) }, onNotPayment = {
            app.intake.dismiss(current.review, notMoneySender = false)
            phase = Phase.Check
        })
        is Phase.Category -> CategoryPage(current.transaction, if (current.transaction.direction == Direction.Out) data.spending else data.income) { categoryId ->
            phase = Phase.Saving
            val show = { alsoRead: Int -> ContextCompat.getMainExecutor(context).execute { phase = Phase.Learned(alsoRead) } }
            if (current.wholeFormat) app.intake.confirmFormat(current.review, current.transaction, categoryId, show)
            else app.intake.confirm(current.review, current.transaction, categoryId, show)
        }
        Phase.Check -> {
            review ?: return
            val guess = data.guess
            CheckPage(review, guess, data.sameFormat, data.left, onRight = { phase = Phase.Category(review, guess!!, wholeFormat = true) }, onFix = { phase = Phase.Fix(review, guess) }, onLater = onDone)
        }
    }
}

@Composable
private fun CheckPage(review: Review, guess: Transaction?, sameFormat: Int, left: Int, onRight: () -> Unit, onFix: () -> Unit, onLater: () -> Unit) {
    if (guess == null) {
        LaunchedEffect(review.id) { onFix() }
        return
    }
    StepPage(
        title = stringResource(R.string.teach_check_title),
        primary = stringResource(R.string.teach_right),
        onPrimary = onRight,
        secondary = stringResource(R.string.teach_fix),
        onSecondary = onFix,
        top = { LeftLabel(left, onLater) },
    ) {
        Message(review)
        if (sameFormat > 0) {
            Text(
                pluralStringResource(R.plurals.teach_same_format, sameFormat, sameFormat),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Text(stringResource(R.string.teach_hisab_read), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 20.dp))
        Text(
            stringResource(if (guess.direction == Direction.Out) R.string.teach_paid else R.string.teach_received, rupees(guess.paisa)),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 4.dp),
        )
        guess.counterparty?.let {
            Text(
                stringResource(if (guess.direction == Direction.Out) R.string.teach_to else R.string.teach_from, it),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FixPage(review: Review, guess: Transaction?, onDone: (Transaction) -> Unit, onNotPayment: () -> Unit) {
    var direction by remember(review.id) { mutableStateOf(guess?.direction ?: Direction.Out) }
    var amount by remember(review.id) { mutableStateOf(guess?.paisa?.let(::plainAmount).orEmpty()) }
    var party by remember(review.id) { mutableStateOf(guess?.counterparty.orEmpty()) }
    val paisa = parsePaisa(amount)?.takeIf { it > 0 }
    StepPage(
        title = stringResource(R.string.teach_fix_title),
        primary = stringResource(R.string.setup_next),
        onPrimary = {
            if (paisa != null) onDone(Transaction(direction, paisa, guess?.accountHint, party.trim().ifEmpty { null }, guess?.balancePaisa))
        },
        secondary = stringResource(R.string.teach_not_payment),
        onSecondary = onNotPayment,
    ) {
        Message(review)
        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
    }
}

@Composable
private fun CategoryPage(transaction: Transaction, categories: List<Account>, onPick: (Long) -> Unit) = StepPage(
    title = stringResource(R.string.teach_category_title),
    body = listOfNotNull(
        stringResource(if (transaction.direction == Direction.Out) R.string.teach_paid else R.string.teach_received, rupees(transaction.paisa)),
        transaction.counterparty,
    ).joinToString(" · "),
) {
    Column(Modifier.padding(top = 20.dp)) { CategoryPicker(categories, null, onPick) }
}

@Composable
private fun LeftLabel(left: Int, onLater: () -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.teach_left, left),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(R.string.teach_later),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp).clickable(onClick = onLater),
        )
    }
}

@Composable
private fun Message(review: Review) {
    Text(
        stringResource(R.string.teach_from_sender, senderName(review.sender)),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 16.dp),
    )
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(review.body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(14.dp))
    }
}
