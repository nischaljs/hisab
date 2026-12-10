package io.github.nischaljs.hisab.parser

private const val FORMAT_WORDS = 6

// Bank wording where money may not have moved yet, or the second amount is not a balance.
private val NEEDS_A_LOOK = Regex("""(?i)\b(?:credit\s*card|limit|will\s+be|due|scheduled|request(?:ed)?|revers(?:ed|al))\b""")
private val REMARKS = Regex("""(?i)\b(?:remarks?|rmks?|purpose)\b""")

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
    val bankWords = REMARKS.find(message.text)?.let { message.text.substring(0, it.range.first) } ?: message.text
    if (NEEDS_A_LOOK.containsMatchIn(bankWords)) return false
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
