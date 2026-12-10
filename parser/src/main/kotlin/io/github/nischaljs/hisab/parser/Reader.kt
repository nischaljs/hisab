package io.github.nischaljs.hisab.parser

enum class MessageKind { Payment, PhoneNetwork, CodeOrOffer, Other }

// The same rules as read(), told as a reason, so the setup summary matches what Hisab did.
fun sort(message: Message): MessageKind = when {
    isSimProvider(message.sender) -> MessageKind.PhoneNetwork
    isNotMoney(message.text) -> MessageKind.CodeOrOffer
    guess(message.text) != null -> MessageKind.Payment
    else -> MessageKind.Other
}

fun read(message: Message, templates: List<Template>): Reading {
    if (isSimProvider(message.sender)) return Reading.Ignored
    val text = message.text
    // A learned party slot cannot tell a reference number from the remark, so the cleaned remark wins.
    templates.firstNotNullOfOrNull { it.match(text) }?.let { known ->
        return Reading.Known(spotRemark(text)?.let { known.copy(counterparty = it) } ?: known)
    }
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
