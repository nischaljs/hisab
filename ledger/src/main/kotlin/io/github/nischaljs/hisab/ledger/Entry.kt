package io.github.nischaljs.hisab.ledger

enum class AccountKind { Asset, Liability, Income, Expense, Equity }

data class Posting(val accountId: Long, val paisa: Long)

class Entry(val postings: List<Posting>) {
    init {
        require(postings.size >= 2) { "An entry needs at least two postings" }
        require(postings.sumOf { it.paisa } == 0L) { "Postings must sum to zero" }
    }
}
