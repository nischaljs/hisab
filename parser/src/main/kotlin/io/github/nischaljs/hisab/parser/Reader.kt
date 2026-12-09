package io.github.nischaljs.hisab.parser

fun read(message: Message, templates: List<Template>): Reading {
    if (isSimProvider(message.sender)) return Reading.Ignored
    val text = message.text
    templates.firstNotNullOfOrNull { it.match(text) }?.let { return Reading.Known(it) }
    return guess(text)?.let(Reading::Guess) ?: Reading.Ignored
}

private fun guess(text: String): Transaction? {
    if (isNotMoney(text)) return null
    val direction = spotDirection(text) ?: return null
    val amounts = spotAmounts(text)
    val amount = amounts.firstOrNull { !it.isBalance } ?: return null
    return Transaction(
        direction = direction,
        paisa = amount.paisa,
        accountHint = spotAccountHint(text),
        counterparty = spotCounterparty(text),
        balancePaisa = amounts.lastOrNull { it.isBalance }?.paisa,
    )
}
