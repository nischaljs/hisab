package io.github.nischaljs.hisab.ledger

import org.junit.Assert.assertEquals
import org.junit.Test

class EntryTest {

    @Test
    fun acceptsBalancedPostings() {
        val atmWithdrawal = Entry("NPR", listOf(Posting(1, -500_000), Posting(2, 500_000)))
        assertEquals(2, atmWithdrawal.postings.size)
    }

    @Test
    fun keepsItsOwnCopyOfPostings() {
        val postings = mutableListOf(Posting(1, -100), Posting(2, 100))
        val entry = Entry("NPR", postings)
        postings.add(Posting(3, 50))
        assertEquals(2, entry.postings.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnbalancedPostings() {
        Entry("NPR", listOf(Posting(1, -500_000), Posting(2, 400_000)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsSinglePosting() {
        Entry("NPR", listOf(Posting(1, 100)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsZeroPostings() {
        Entry("NPR", listOf(Posting(1, 0), Posting(2, 0)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsSameAccountTwice() {
        Entry("NPR", listOf(Posting(1, -100), Posting(1, 100)))
    }

    @Test(expected = ArithmeticException::class)
    fun rejectsOverflowThatWrapsToZero() {
        Entry("NPR", listOf(Posting(1, Long.MAX_VALUE), Posting(2, Long.MAX_VALUE), Posting(3, 2)))
    }
}
