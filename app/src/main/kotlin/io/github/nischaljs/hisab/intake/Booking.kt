package io.github.nischaljs.hisab.intake

import io.github.nischaljs.hisab.ledger.AccountKind
import io.github.nischaljs.hisab.ledger.Entry
import io.github.nischaljs.hisab.ledger.Ledger
import io.github.nischaljs.hisab.ledger.OTHER_INCOME
import io.github.nischaljs.hisab.ledger.OTHER_SPENDING
import io.github.nischaljs.hisab.ledger.Posting
import io.github.nischaljs.hisab.parser.Direction
import io.github.nischaljs.hisab.parser.Message
import io.github.nischaljs.hisab.parser.Transaction
import io.github.nischaljs.hisab.parser.senderName

internal fun Ledger.book(message: Message, transaction: Transaction, chosenCategory: Long? = null): Long {
    val account = source(message.sender)?.accountId?.let(::accountById)
        ?: account(AccountKind.Asset, accountName(message.sender, transaction.accountHint), accountKey(message.sender, transaction.accountHint))
    val category = chosenCategory
        ?: transaction.counterparty?.let(::categoryFor)
        ?: defaultCategory(transaction.direction)
    val signed = if (transaction.direction == Direction.Out) -transaction.paisa else transaction.paisa
    val entryId = record(
        occurredAt = message.receivedAt,
        entry = Entry("NPR", listOf(Posting(account.id, signed), Posting(category, -signed))),
        note = transaction.counterparty,
        source = "sms",
    )
    transaction.balancePaisa?.let { checkpoint(account.id, message.receivedAt, it) }
    return entryId
}

internal fun Ledger.defaultCategory(direction: Direction): Long =
    accountByKey(if (direction == Direction.Out) OTHER_SPENDING else OTHER_INCOME)!!.id

internal fun Ledger.mainAccountOf(sender: String) = account(AccountKind.Asset, accountName(sender, null), accountKey(sender, null))

private fun accountKey(sender: String, hint: String?) = "sms:$sender:${hint?.takeLast(4) ?: "main"}"

private fun accountName(sender: String, hint: String?): String {
    val name = senderName(sender)
    return if (hint == null) name else "$name ·${hint.takeLast(4)}"
}
