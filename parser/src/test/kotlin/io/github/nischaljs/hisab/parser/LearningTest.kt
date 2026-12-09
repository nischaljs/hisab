package io.github.nischaljs.hisab.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LearningTest {

    private val first = sms(
        "Dear Customer, your A/C XXXX1234 has been debited by NPR 450.00 on 09-12-2026 " +
            "for BHATBHATENI. Avl Bal NPR 10,250.50. Ref 88213",
    )
    private val second = sms(
        "Dear Customer, your A/C XXXX1234 has been debited by NPR 1,200.00 on 10-12-2026 " +
            "for SALEWA SHOP. Avl Bal NPR 9,050.50. Ref 88355",
    )

    @Test
    fun guessesAnUnknownFormat() {
        val guess = read(first, emptyList()) as Reading.Guess
        assertEquals(
            Transaction(Direction.Out, 45_000, "XXXX1234", "BHATBHATENI", 1_025_050),
            guess.transaction,
        )
    }

    @Test
    fun readsTheNextMessageAfterOneConfirmation() {
        val confirmed = (read(first, emptyList()) as Reading.Guess).transaction
        val template = learn(first, confirmed)
        assertNotNull(template)

        val reading = read(second, listOf(template!!))

        assertEquals(
            Reading.Known(Transaction(Direction.Out, 120_000, "XXXX1234", "SALEWA SHOP", 905_050)),
            reading,
        )
    }

    @Test
    fun survivesEncoding() {
        val confirmed = (read(first, emptyList()) as Reading.Guess).transaction
        val template = Template.decode(learn(first, confirmed)!!.encode())!!
        assertTrue(read(second, listOf(template)) is Reading.Known)
    }

    @Test
    fun learnsIncomingMoney() {
        val credit = sms("Your A/C XXXX1234 is credited by NPR 5,000.00 from RAM BAHADUR on 09-12-2026. Bal NPR 15,250.50")
        val guess = (read(credit, emptyList()) as Reading.Guess).transaction
        assertEquals(Transaction(Direction.In, 500_000, "XXXX1234", "RAM BAHADUR", 1_525_050), guess)
    }

    @Test
    fun ignoresOtp() = assertEquals(Reading.Ignored, read(sms("Your OTP for NPR 450.00 payment is 482913"), emptyList()))

    @Test
    fun ignoresAmountWithoutDirection() = assertEquals(Reading.Ignored, read(sms("Get NPR 500 cashback this Dashain!"), emptyList()))

    @Test
    fun ignoresFailedPayment() =
        assertEquals(Reading.Ignored, read(sms("Payment of NPR 450.00 to BHATBHATENI failed"), emptyList()))

    @Test
    fun differentWordingNeedsItsOwnTemplate() {
        val confirmed = (read(first, emptyList()) as Reading.Guess).transaction
        val template = learn(first, confirmed)!!
        val other = sms("NPR 300.00 withdrawn from A/C XXXX1234 at ATM NEWROAD. Bal NPR 9,950.50")
        assertTrue(read(other, listOf(template)) is Reading.Guess)
    }

    private fun sms(body: String) = Message(sender = "9800000001", body = body, receivedAt = 0)
}
