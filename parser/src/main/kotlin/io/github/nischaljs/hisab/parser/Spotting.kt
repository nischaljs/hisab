package io.github.nischaljs.hisab.parser

internal const val AMOUNT_PATTERN = """[0-9०-९][0-9०-९,]*(?:\.[0-9०-९]{1,2})?"""

private val PREFIXED_AMOUNT = Regex("""(?i)(?:NPR|Rs\.?|रु\.?|रू\.?)\s*($AMOUNT_PATTERN)""")
private val SUFFIXED_AMOUNT = Regex("""(?i)($AMOUNT_PATTERN)\s*NPR\b""")
private val BALANCE_CUE = Regex("""(?i)\b(?:bal|balance|avl|avail|available)\b[^0-9०-९]{0,20}$""")
private val ACCOUNT_HINT = Regex("""[xX*#]{2,}-?\d{3,6}""")
private val OUT_WORDS = Regex("""(?i)\b(?:debited|debit|withdrawn|withdrawal|paid|sent|spent|purchase|transferred to)\b""")
private val IN_WORDS = Regex("""(?i)\b(?:credited|credit|deposited|deposit|received|refund(?:ed)?)\b""")
private val NOT_MONEY = Regex("""(?i)\b(?:otp|one[- ]time password|verification code|passcode|failed|declined|unsuccessful)\b""")
private val COUNTERPARTY = Regex(
    """(?i)\b(?:to|at|from|for|remarks?|rmk)\b:?\s+([\p{L}0-9&'@/._ -]{2,40}?)(?=\s*(?:[.,;]|\bon\b|\bbal|\bavl|\bref|$))""",
)

internal data class AmountSpan(val range: IntRange, val paisa: Long, val isBalance: Boolean)

internal fun spotAmounts(text: String): List<AmountSpan> =
    (PREFIXED_AMOUNT.findAll(text) + SUFFIXED_AMOUNT.findAll(text))
        .mapNotNull { match ->
            val group = match.groups[1] ?: return@mapNotNull null
            val paisa = parsePaisa(group.value.trimEnd(',')) ?: return@mapNotNull null
            val before = text.substring(0, group.range.first)
            AmountSpan(group.range, paisa, BALANCE_CUE.containsMatchIn(before.takeLast(30)))
        }
        .distinctBy { it.range.first }
        .sortedBy { it.range.first }
        .toList()

internal fun isNotMoney(text: String): Boolean = NOT_MONEY.containsMatchIn(text)

internal fun spotDirection(text: String): Direction? {
    val out = OUT_WORDS.find(text)?.range?.first
    val into = IN_WORDS.find(text)?.range?.first
    return when {
        out == null && into == null -> null
        into == null -> Direction.Out
        out == null -> Direction.In
        else -> if (out < into) Direction.Out else Direction.In
    }
}

internal fun spotAccountHint(text: String): String? = ACCOUNT_HINT.find(text)?.value

internal fun spotCounterparty(text: String): String? =
    COUNTERPARTY.findAll(text)
        .map { it.groupValues[1].trim() }
        .firstOrNull { party -> party.isNotEmpty() && spotAmounts(party).isEmpty() && !ACCOUNT_HINT.containsMatchIn(party) }
