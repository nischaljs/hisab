package io.github.nischaljs.hisab.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MessageTest {

    @Test
    fun spacingDoesNotChangeTheFingerprint() =
        assertEquals(Message("A", "Paid  NPR 5", 0).fingerprint(), Message("A", " Paid NPR 5 ", 0).fingerprint())

    @Test
    fun senderIsPartOfTheFingerprint() =
        assertNotEquals(Message("A", "Paid NPR 5", 0).fingerprint(), Message("B", "Paid NPR 5", 0).fingerprint())
}
