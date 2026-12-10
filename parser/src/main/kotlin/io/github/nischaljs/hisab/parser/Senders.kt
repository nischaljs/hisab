package io.github.nischaljs.hisab.parser

enum class SenderKind { Bank, Wallet, PaymentNetwork }

data class KnownSender(val name: String, val kind: SenderKind)

// Only senders seen on a real phone. Add new ones from real reports, never guesses.
private val KNOWN = mapOf(
    "nabil_alert" to KnownSender("Nabil Bank", SenderKind.Bank),
    "nchl" to KnownSender("connectIPS", SenderKind.PaymentNetwork),
    "esewa" to KnownSender("eSewa", SenderKind.Wallet),
    "khalti" to KnownSender("Khalti", SenderKind.Wallet),
)

fun knownSender(sender: String): KnownSender? = KNOWN[sender.trim().lowercase()]

fun senderName(sender: String): String = knownSender(sender)?.name ?: sender.replace('_', ' ').trim()

// Bank remarks that mean money moved to or from the user's own wallet, not spent or earned.
private val WALLET_TRANSFERS = listOf(
    Regex("""(?i)^esewa\s*load\b""") to "eSewa",
    Regex("""(?i)^esw\s*(?:wd|law)\b""") to "eSewa",
    Regex("""(?i)^(?:load\s*wallet\s*khalti|khalti\s*load)\b""") to "Khalti",
)

fun walletOf(payee: String?): String? =
    payee?.let { name -> WALLET_TRANSFERS.firstOrNull { (pattern, _) -> pattern.containsMatchIn(name) }?.second }
