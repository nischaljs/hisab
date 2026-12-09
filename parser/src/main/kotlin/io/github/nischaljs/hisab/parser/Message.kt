package io.github.nischaljs.hisab.parser

import java.security.MessageDigest

data class Message(val sender: String, val body: String, val receivedAt: Long) {

    val text: String = body.trim().replace(Regex("""\s+"""), " ")

    fun fingerprint(): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest("$sender\n$text".toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
