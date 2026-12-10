package io.github.nischaljs.hisab.ledger

data class Account(val id: Long, val kind: AccountKind, val name: String, val key: String)

data class Balance(val account: Account, val paisa: Long, val bankPaisa: Long?)

data class EntryLine(
    val entryId: Long,
    val occurredAt: Long,
    val note: String?,
    val source: String,
    val moneyAccount: Account,
    val paisa: Long,
    val category: Account?,
    val transferTo: Account?,
)

data class CategoryTotal(val category: Account, val paisa: Long)

data class Budget(val category: Account, val limitPaisa: Long, val spentPaisa: Long)

data class LearnedFormat(val id: Long, val sender: String, val createdAt: Long)

data class Review(val id: Long, val sender: String, val body: String, val receivedAt: Long)

data class Period(val from: Long, val until: Long)

data class Source(val sender: String, val isMoney: Boolean, val accountId: Long?)

data class UndecidedSender(val sender: String, val messages: Int, val example: String)
