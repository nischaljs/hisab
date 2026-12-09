package io.github.nischaljs.hisab.ledger

enum class AccountKind { Asset, Liability, Income, Expense, Equity }

data class Posting(val accountId: Long, val paisa: Long)

class Entry(val currency: String, postings: List<Posting>) {

    val postings: List<Posting> = postings.toList()

    init {
        require(this.postings.size >= 2) { "An entry needs at least two postings" }
        require(this.postings.none { it.paisa == 0L }) { "Postings cannot be zero" }
        require(this.postings.map { it.accountId }.toSet().size == this.postings.size) { "Each account appears once" }
        require(this.postings.fold(0L) { sum, posting -> Math.addExact(sum, posting.paisa) } == 0L) {
            "Postings must sum to zero"
        }
    }
}
