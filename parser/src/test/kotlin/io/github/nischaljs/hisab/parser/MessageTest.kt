package io.github.nischaljs.hisab.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MessageTest {

    @Test
    fun sameMessageInSameMinuteHasSameFingerprint() =
        assertEquals(Message("A", "Paid  NPR 5", 60_000).fingerprint(), Message("A", "Paid NPR 5", 119_999).fingerprint())

    @Test
    fun sameTextOnAnotherDayIsANewMessage() =
        assertNotEquals(Message("A", "Paid NPR 5", 0).fingerprint(), Message("A", "Paid NPR 5", 86_400_000).fingerprint())
}
