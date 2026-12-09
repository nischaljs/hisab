package io.github.nischaljs.hisab.ledger

import org.junit.Assert.assertEquals
import org.junit.Test

class EntryTest {

    @Test
    fun acceptsBalancedPostings() {
        val atmWithdrawal = Entry(listOf(Posting(accountId = 1, paisa = -500_000), Posting(accountId = 2, paisa = 500_000)))
        assertEquals(2, atmWithdrawal.postings.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnbalancedPostings() {
        Entry(listOf(Posting(1, -500_000), Posting(2, 400_000)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsSinglePosting() {
        Entry(listOf(Posting(1, 0)))
    }
}
