package io.github.nischaljs.hisab.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nischaljs.hisab.R
import io.github.nischaljs.hisab.ledger.Source
import io.github.nischaljs.hisab.ledger.UndecidedSender
import io.github.nischaljs.hisab.parser.SenderKind
import io.github.nischaljs.hisab.parser.knownSender
import io.github.nischaljs.hisab.parser.senderName

// Tracked senders that hold money themselves; unknown senders count, since most banks are not in the built-in list.
fun bankSenders(sources: List<Source>): List<String> =
    sources.filter { it.isMoney && knownSender(it.sender)?.kind.let { kind -> kind != SenderKind.Wallet && kind != SenderKind.PaymentNetwork } }
        .map { it.sender }

// "Is this sender yours?", then for a payment network "which account does it take money from?"
@Composable
fun SourceQuestion(
    sender: UndecidedSender,
    banks: List<String>,
    onAnswer: (isMoney: Boolean, paysFrom: String?) -> Unit,
) {
    var askAccount by remember(sender.sender) { mutableStateOf(false) }
    val name = senderName(sender.sender)
    val isNetwork = knownSender(sender.sender)?.kind == SenderKind.PaymentNetwork

    Column(Modifier.fillMaxWidth()) {
        if (!askAccount) {
            Text(stringResource(R.string.source_question, name), style = MaterialTheme.typography.headlineSmall)
            Text(
                pluralStringResource(R.plurals.source_messages, sender.messages, sender.messages, name),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            Text(stringResource(R.string.source_example), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 16.dp))
            Example(sender.example)
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { onAnswer(false, null) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.source_no)) }
                Button(
                    onClick = { if (isNetwork && banks.isNotEmpty()) askAccount = true else onAnswer(true, null) },
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.source_yes)) }
            }
        } else {
            Text(stringResource(R.string.source_which_account, name), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.source_which_account_why),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 16.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                banks.forEach { bank ->
                    Button(onClick = { onAnswer(true, bank) }, modifier = Modifier.fillMaxWidth()) { Text(senderName(bank)) }
                }
                OutlinedButton(onClick = { onAnswer(true, null) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.source_own_account))
                }
            }
        }
    }
}

@Composable
private fun Example(body: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
    ) {
        Text(body, style = MaterialTheme.typography.bodyMedium, maxLines = 5, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(14.dp))
    }
}
