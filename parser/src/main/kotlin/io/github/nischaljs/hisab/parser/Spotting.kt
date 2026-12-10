package io.github.nischaljs.hisab.parser

internal const val AMOUNT_PATTERN = """[0-9०-९][0-9०-९,]*(?:\.[0-9०-९]{1,2})?"""

private val PREFIXED_AMOUNT = Regex("""(?i)(?:NPR\.?|Rs\.?|रु\.?|रू\.?)\s*($AMOUNT_PATTERN)""")
private val SUFFIXED_AMOUNT = Regex("""(?i)($AMOUNT_PATTERN)\s*NPR\b""")
private val BALANCE_CUE = Regex("""(?i)\b(?:bal|balance|avl|avail|available)\b[^0-9०-९]{0,20}$""")
private val ACCOUNT_HINT = Regex("""[xX*#]{2,}-?\d{3,6}""")
private val OUT_WORDS = Regex("""(?i)\b(?:debited|debit|withdrawn|withdrawal|paid|sent|spent|purchase|transferred to|used\s+for)\b""")
private val IN_WORDS = Regex("""(?i)\b(?:credited|credit(?!\s*card)|deposited|deposit|received|refund(?:ed)?)\b""")
private val NOT_MONEY = Regex(
    """(?i)\b(?:otp|one[- ]time password|verification code|passcode|failed|declined|unsuccessful|""" +
        """promo code|T&C|data usage|service number|recharge garda)\b""",
)

// SIM providers talk about airtime balance, which is not the user's money.
private val SIM_PROVIDERS = Regex("""(?i)^(?:.*ncell.*|ntc\w*|nt|nta|1415|1498|smart\s*cell|namaste|nepal\s*telecom)$""")

// Nabil-style "Remarks: eSewa Load 12345 Download App: ..." keeps its only detail here.
private val REMARK_TEXT = Regex("""(?i)\bremarks?\s*:\s*(.+?)(?=\s*(?:download app|https?://|\.\s|\b(?:avl|avail|bal|balance|ref)\b|$))""")
private val ON_BEHALF_OF = Regex("""(?i)\bon behalf of\s+['"]([^'"]{2,60})['"]""")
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

internal fun isSimProvider(sender: String): Boolean = SIM_PROVIDERS.matches(sender.trim())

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
    ON_BEHALF_OF.find(text)?.groupValues?.get(1)?.trim() ?: spotRemark(text) ?: COUNTERPARTY.findAll(text)
        .map { it.groupValues[1].trim() }
        .firstOrNull { party -> party.isNotEmpty() && spotAmounts(party).isEmpty() && !ACCOUNT_HINT.containsMatchIn(party) }

// Numbers in a remark are references, so "MPAY NABIL,1234567" and "MPAY NABIL,7654321" are one payee.
internal fun spotRemark(text: String): String? =
    REMARK_TEXT.find(text)?.groupValues?.get(1)
        ?.replace(Regex("""\d+"""), " ")
        ?.replace(Regex("""\s+"""), " ")
        ?.trim(' ', ',', ';', ':', '-', '#', '.', '/')
        ?.takeIf { it.length >= 2 }
