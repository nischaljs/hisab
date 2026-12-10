package io.github.nischaljs.hisab.parser

private const val FORMAT_WORDS = 6

// Wording where money may not have moved yet, or the second amount is not a balance.
private val NEEDS_A_LOOK = Regex("""(?i)\b(?:credit\s*card|limit|will\s+be|due|scheduled|request(?:ed)?|charges?|fees?|revers(?:ed|al))\b""")

// Safe to book without asking: one amount only, and the bank also names the account or the balance.
fun isClearGuess(message: Message, guess: Transaction): Boolean =
    hasOneAmount(message, guess) && (guess.balancePaisa != null || guess.accountHint != null)

// A message may share the user's answer about another message only if it carries the same kinds of facts.
fun canShareAnswer(message: Message, guess: Transaction, example: Transaction): Boolean =
    hasOneAmount(message, guess) &&
        guess.direction == example.direction &&
        (guess.accountHint == null) == (example.accountHint == null) &&
        (guess.balancePaisa == null) == (example.balancePaisa == null)

private fun hasOneAmount(message: Message, guess: Transaction): Boolean {
    if (NEEDS_A_LOOK.containsMatchIn(message.text)) return false
    val amounts = spotAmounts(message.text).filterNot { it.isBalance }.map { it.paisa }.distinct()
    return amounts == listOf(guess.paisa)
}

// Messages from one sender that open with the same words, numbers aside, are one format.
fun formatOf(message: Message, guess: Transaction): String {
    val opening = message.text.split(' ').take(FORMAT_WORDS).joinToString(" ") { word ->
        if (word.any(Char::isDigit)) "#" else word.lowercase()
    }
    return "${message.sender}|${guess.direction}|$opening"
}
