package io.github.nischaljs.hisab.parser

enum class Direction { Out, In }

data class Transaction(
    val direction: Direction,
    val paisa: Long,
    val accountHint: String? = null,
    val counterparty: String? = null,
    val balancePaisa: Long? = null,
)

sealed interface Reading {
    data class Known(val transaction: Transaction) : Reading
    data class Guess(val transaction: Transaction) : Reading
    data object Ignored : Reading
}
