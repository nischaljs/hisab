package io.github.nischaljs.hisab.parser

private const val DEVANAGARI_DIGITS = "०१२३४५६७८९"
private val AMOUNT = Regex("""(\d+)(?:\.(\d{1,2}))?""")

fun parsePaisa(text: String): Long? {
    val normalized = text
        .map { char -> DEVANAGARI_DIGITS.indexOf(char).let { if (it >= 0) '0' + it else char } }
        .joinToString("")
        .replace(",", "")
        .trim()
    val match = AMOUNT.matchEntire(normalized) ?: return null
    val rupees = match.groupValues[1].toLongOrNull() ?: return null
    val paisa = match.groupValues[2].padEnd(2, '0').toLong()
    return rupees * 100 + paisa
}
