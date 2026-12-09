package io.github.nischaljs.hisab.ledger

data class Balance(val accountId: Long, val kind: AccountKind, val name: String, val paisa: Long)

data class EntryLine(val entryId: Long, val occurredAt: Long, val note: String?, val accountName: String, val paisa: Long)

data class Review(val id: Long, val sender: String, val body: String, val receivedAt: Long)
