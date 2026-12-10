package io.github.nischaljs.hisab.parser

private const val FORMAT_WORDS = 6

// Safe to book without asking: one amount only, and the bank also names the account or the balance.
fun isClearGuess(message: Message, guess: Transaction): Boolean {
    val amounts = spotAmounts(message.text).filterNot { it.isBalance }.map { it.paisa }.distinct()
    return amounts == listOf(guess.paisa) && (guess.balancePaisa != null || guess.accountHint != null)
}

// Messages from one sender that open with the same words, numbers aside, are one format.
fun formatOf(message: Message, guess: Transaction): String {
    val opening = message.text.split(' ').take(FORMAT_WORDS).joinToString(" ") { word ->
        if (word.any(Char::isDigit)) "#" else word.lowercase()
    }
    return "${message.sender}|${guess.direction}|$opening"
}
