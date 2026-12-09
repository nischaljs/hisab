package io.github.nischaljs.hisab.parser

private enum class Slot(val group: String, val pattern: String) {
    Amount("amount", AMOUNT_PATTERN),
    Balance("balance", AMOUNT_PATTERN),
    Account("account", """\S+"""),
    Party("party", ".+?"),
}

private data class Labeled(val range: IntRange, val slot: Slot)

fun learn(message: Message, confirmed: Transaction): Template? {
    val text = message.text
    val amounts = spotAmounts(text)
    val amount = amounts.firstOrNull { it.paisa == confirmed.paisa && !it.isBalance }
        ?: amounts.firstOrNull { it.paisa == confirmed.paisa }
        ?: return null

    val labels = mutableListOf(Labeled(amount.range, Slot.Amount))
    confirmed.balancePaisa?.let { balance ->
        amounts.lastOrNull { it.paisa == balance && it.range != amount.range }?.let { labels += Labeled(it.range, Slot.Balance) }
    }
    confirmed.accountHint?.let { labels.addIfFree(text, it, Slot.Account) }
    confirmed.counterparty?.takeIf { it.isNotBlank() }?.let { labels.addIfFree(text, it.trim(), Slot.Party) }

    return Template(confirmed.direction, buildPattern(text, labels.sortedBy { it.range.first }))
}

private fun MutableList<Labeled>.addIfFree(text: String, value: String, slot: Slot) {
    var start = text.indexOf(value)
    while (start >= 0) {
        val range = start until start + value.length
        if (none { it.range.overlaps(range) }) {
            add(Labeled(range, slot))
            return
        }
        start = text.indexOf(value, start + 1)
    }
}

private fun IntRange.overlaps(other: IntRange) = first <= other.last && other.first <= last

private fun buildPattern(text: String, labels: List<Labeled>): String = buildString {
    var cursor = 0
    for (label in labels) {
        append(generalize(text.substring(cursor, label.range.first)))
        append("(?<${label.slot.group}>${label.slot.pattern})")
        cursor = label.range.last + 1
    }
    append(generalize(text.substring(cursor)))
}

private fun generalize(segment: String): String {
    if (segment.isEmpty()) return ""
    val pieces = segment.split(" ").filter { it.isNotEmpty() }
    val body = pieces.joinToString("""\s+""") { piece ->
        if (piece.any { it.isDigit() }) Regex.escape(piece.takeWhile { !it.isLetterOrDigit() }) + """\S+""" else Regex.escape(piece)
    }
    val lead = if (segment.first() == ' ') """\s*""" else ""
    val tail = if (segment.last() == ' ' && pieces.isNotEmpty()) """\s*""" else ""
    return lead + body + tail
}
