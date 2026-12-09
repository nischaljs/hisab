package io.github.nischaljs.hisab.parser

private const val DEVANAGARI_DIGITS = "०१२३४५६७८९"
private const val MAX_RUPEE_DIGITS = 13

private val AMOUNT = Regex("""(\d+|\d{1,3}(?:,\d{2})*,\d{3}|\d{1,3}(?:,\d{3})+)(?:\.(\d{1,2}))?""")

fun parsePaisa(text: String): Long? {
    val match = AMOUNT.matchEntire(text.map(Char::toAsciiDigit).joinToString("").trim()) ?: return null
    val rupeeDigits = match.groupValues[1].replace(",", "")
    if (rupeeDigits.length > MAX_RUPEE_DIGITS) return null
    return rupeeDigits.toLong() * 100 + match.groupValues[2].padEnd(2, '0').toLong()
}

private fun Char.toAsciiDigit(): Char {
    val index = DEVANAGARI_DIGITS.indexOf(this)
    return if (index >= 0) '0' + index else this
}
