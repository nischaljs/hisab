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
import io.github.nischaljs.hisab.parser.walletOf

internal fun Ledger.book(message: Message, transaction: Transaction, chosenCategory: Long? = null): Long {
    val account = source(message.sender)?.accountId?.let(::accountById)
        ?: account(AccountKind.Asset, accountName(message.sender, transaction.accountHint), accountKey(message.sender, transaction.accountHint))
    val signed = if (transaction.direction == Direction.Out) -transaction.paisa else transaction.paisa
    val wallet = if (chosenCategory == null) walletTransferAccount(account.id, transaction) else null
    sameMoneyAlreadySaved(account.id, wallet, message.receivedAt, signed)?.let { existing ->
        transaction.balancePaisa?.let { checkpoint(account.id, message.receivedAt, it) }
        return existing
    }
    val counter = chosenCategory
        ?: wallet
        ?: transaction.counterparty?.let(::categoryFor)
        ?: defaultCategory(transaction.direction)
    val entryId = record(
        occurredAt = message.receivedAt,
        entry = Entry("NPR", listOf(Posting(account.id, signed), Posting(counter, -signed))),
        note = transaction.counterparty,
        source = "sms",
    )
    transaction.balancePaisa?.let { checkpoint(account.id, message.receivedAt, it) }
    return entryId
}

internal fun Ledger.defaultCategory(direction: Direction): Long =
    accountByKey(if (direction == Direction.Out) OTHER_SPENDING else OTHER_INCOME)!!.id

// "eSewa Load" moves money into the user's own eSewa account, so it is a transfer, not spending.
internal fun Ledger.walletTransferAccount(bankAccountId: Long, transaction: Transaction): Long? =
    walletOf(transaction.counterparty)
        ?.let { wallet -> source(wallet)?.accountId ?: busiestAccountOf(wallet)?.id ?: mainAccountOf(wallet).id }
        ?.takeIf { it != bankAccountId }

// The bank and the wallet each report one load; whichever arrives second joins the first instead of counting again.
private fun Ledger.sameMoneyAlreadySaved(accountId: Long, wallet: Long?, at: Long, signed: Long): Long? {
    if (wallet != null) {
        return walletEntryNear(wallet, at, -signed)?.also { makeTransferFrom(it, accountId) }
    }
    return transferInto(accountId, at, signed)
}

internal fun Ledger.mainAccountOf(sender: String) = account(AccountKind.Asset, accountName(sender, null), accountKey(sender, null))

private fun accountKey(sender: String, hint: String?) = "sms:$sender:${hint?.takeLast(4) ?: "main"}"

private fun accountName(sender: String, hint: String?): String {
    val name = senderName(sender)
    return if (hint == null) name else "$name ·${hint.takeLast(4)}"
}
