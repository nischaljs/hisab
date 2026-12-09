package io.github.nischaljs.hisab.parser

import java.security.MessageDigest

data class Message(val sender: String, val body: String, val receivedAt: Long) {

    val text: String = body.trim().replace(Regex("""\s+"""), " ")

    fun fingerprint(): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest("$sender\n$text".toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

private val PHONE_NUMBER = Regex("""^\+?[\d\s-]{7,}$""")

// Android gives the same number as "9800000001" or "+9779800000001" depending on the source; keep the last 10 digits.
fun smsSender(address: String): String {
    val trimmed = address.trim()
    return if (PHONE_NUMBER.matches(trimmed)) trimmed.filter(Char::isDigit).takeLast(10) else trimmed
}
