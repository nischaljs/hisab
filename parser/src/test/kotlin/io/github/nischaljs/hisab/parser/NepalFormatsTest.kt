package io.github.nischaljs.hisab.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NepalFormatsTest {

    @Test
    fun readsBankWithdrawalWithRemarks() {
        val message = Message(
            "Nabil_Alert",
            "Dear Customer, Your 1590000000001 has been withdrawn by NPR 2,000.00 on 07/12/2026 15:08:13, " +
                "Remarks: MPAY NABIL,12345678 Download App: https://rebrand.ly/nBank",
            0,
        )
        assertEquals(Reading.Guess(Transaction(Direction.Out, 200_000, null, "MPAY NABIL", null)), read(message, emptyList()))
    }

    @Test
    fun learnsBankFormatFromOneMessage() {
        fun deposit(amount: String, remarks: String) = Message(
            "Nabil_Alert",
            "Dear Customer, Your 1590000000001 has been deposited by NPR $amount on 08/12/2026 08:27:18, " +
                "Remarks: $remarks,87654321 Download App: https://rebrand.ly/nBank",
            0,
        )
        val first = deposit("10,000.00", "SALARY DEC")
        val template = learn(first, (read(first, emptyList()) as Reading.Guess).transaction)!!

        val next = read(deposit("2,500.00", "FROM RAM"), listOf(template))

        assertEquals(Reading.Known(Transaction(Direction.In, 250_000, null, "FROM RAM", null)), next)
    }

    @Test
    fun readsConnectIpsMandate() {
        val message = Message(
            "NCHL",
            "Dear customer, Your account has been debited by NPR. 3500 on behalf of 'Nabil Investment E-Mandate'. " +
                "Thank you for using tokenization service - connectIPS",
            0,
        )
        assertEquals(
            Reading.Guess(Transaction(Direction.Out, 350_000, null, "Nabil Investment E-Mandate", null)),
            read(message, emptyList()),
        )
    }

    @Test
    fun ignoresSimProviders() {
        val airtime = listOf(
            Message("Ncell Data", "You've already spent Rs. 5 from your balance for data usage.", 0),
            Message("Ncell", "Your account has been recharged with Rs 100. Your balance is Rs 112.50", 0),
            Message("1415", "Service Number 9800000000 has been credited for 49.02Rupees, your new balance is 167.56Rupees", 0),
            Message("NTC", "Rs 50 has been debited from your balance for Unlimited Pack", 0),
        )
        airtime.forEach { assertEquals(it.sender, Reading.Ignored, read(it, emptyList())) }
    }

    @Test
    fun ignoresOffersFromAnySender() {
        val offers = listOf(
            Message("Khalti", "Final Reminder: Rs 20 bonus has been added to your Khalti account. Use it on topup.", 0),
            Message("App_Alert", "Rs 150 samma cashback! Wallets/Banks bata recharge garda instant cashback.", 0),
        )
        offers.forEach { assertEquals(it.sender, Reading.Ignored, read(it, emptyList())) }
    }

    @Test
    fun simProviderNamesDoNotCatchBanks() {
        assertTrue(!isSimProvider("Nabil_Alert"))
        assertTrue(!isSimProvider("NCHL"))
        assertTrue(isSimProvider("Ncell Offer"))
    }

    @Test
    fun namesKnownSendersAndKeepsOthersReadable() {
        assertEquals("Nabil Bank", senderName("Nabil_Alert"))
        assertEquals(SenderKind.PaymentNetwork, knownSender("NCHL")?.kind)
        assertEquals("Global IME", senderName("Global_IME"))
    }

    @Test
    fun sortsMessagesForTheSetupSummary() {
        assertEquals(MessageKind.PhoneNetwork, sort(Message("Ncell Data", "You've already spent Rs. 5 from your balance", 0)))
        assertEquals(MessageKind.CodeOrOffer, sort(Message("eSewa", "48213 is your OTP code for Payment.", 0)))
        assertEquals(MessageKind.Payment, sort(Message("NCHL", "Your account has been debited by NPR. 3500 on behalf of 'X'.", 0)))
        assertEquals(MessageKind.Other, sort(Message("Wlink_Alert", "Your ticket has been closed.", 0)))
    }

    @Test
    fun samePhoneNumberIsOneSender() {
        assertEquals("9800000001", smsSender("+19800000001"))
        assertEquals("9800000001", smsSender("+977 980-0000001"))
        assertEquals("9800000001", smsSender("9800000001"))
        assertEquals("Nabil_Alert", smsSender(" Nabil_Alert "))
        assertEquals("1415", smsSender("1415"))
    }

    @Test
    fun clearGuessesNeedOneAmountAndAnAccountOrBalance() {
        fun clear(text: String) = Message("Bank", text, 0).let { isClearGuess(it, (read(it, emptyList()) as Reading.Guess).transaction) }
        assertTrue(clear("Your A/C XXXX1234 has been debited by NPR 450.00. Avl Bal NPR 10,250.50."))
        assertTrue(clear("NPR 450.00 debited from A/C XXXX1234 for rent."))
        assertFalse(clear("NPR 450.00 debited for rent."))
        assertFalse(clear("NPR 450.00 debited from A/C XXXX1234, charge NPR 5.00."))
        assertFalse(clear("NPR 5,000.00 will be debited from A/C XXXX1234 on 15-12 for EMI."))
        assertTrue(clear("NPR 20,000.00 debited from A/C XXXX1234. Remarks: school fees due"))
    }

    @Test
    fun creditCardUseIsSpendingAndNeedsALook() {
        val message = Message("Bank", "Your Credit Card XXXX1234 has been used for NPR 2,000.00 at DARAZ. Avl Limit NPR 48,000.00", 0)
        val guess = (read(message, emptyList()) as Reading.Guess).transaction
        assertEquals(Direction.Out, guess.direction)
        assertEquals(200_000L, guess.paisa)
        assertFalse(isClearGuess(message, guess))
    }

    @Test
    fun sameOpeningIsOneFormat() {
        fun format(text: String) = Message("Bank", text, 0).let { formatOf(it, (read(it, emptyList()) as Reading.Guess).transaction) }
        assertEquals(
            format("Fund of NPR 450.00 debited to QR merchant ABC remarks lunch."),
            format("Fund of NPR 1,200.00 debited to QR merchant XYZ remarks bus."),
        )
        assertNotEquals(
            format("Fund of NPR 450.00 debited to QR merchant ABC."),
            format("Fund of NPR 450.00 credited from QR merchant ABC."),
        )
    }

    @Test
    fun remarksBecomeThePayeeAndWalletLoadsAreTransfers() {
        fun payee(remark: String) = (read(Message("Nabil_Alert", "Dear Customer, Your 012##00573 has been withdrawn by NPR 500.00 on 10/12/2026 10:00:00, Remarks: $remark\nDownload App: https://example.com", 0), emptyList()) as Reading.Guess).transaction.counterparty
        assertEquals("eSewa Load", payee("eSewa Load 98123"))
        assertEquals("MPAY FPQR", payee("MPAY FPQR,4455667"))
        assertEquals("eSewa", walletOf(payee("eSewa Load 98123")))
        assertEquals("Khalti", walletOf(payee("Load Wallet Khalti")))
        assertEquals("eSewa", walletOf(payee("ESW WD:12345")))
        assertEquals(null, walletOf(payee("MPAY FPQR,4455667")))
    }

    @Test
    fun everyNcellSenderIsThePhoneNetwork() {
        listOf("Ncell_Info", "My_NcellApp", "UseNcellApp", "Ncell Offer", "NTC").forEach { assertTrue(it, isSimProvider(it)) }
        assertFalse(isSimProvider("NCHL"))
    }

    @Test
    fun noticesAreNotLearnedButRemarksDoNotCount() {
        assertTrue(isNotice(Message("Bank", "NPR 5,000.00 will be debited from A/C XXXX1234 on 15-12 for EMI.", 0)))
        assertFalse(isNotice(Message("Bank", "NPR 5,000.00 debited from A/C XXXX1234. Remarks: rent due", 0)))
    }

    @Test
    fun remarkStopsBeforeTheBalance() {
        val message = Message("Bank", "NPR 450.00 debited from A/C XXXX1234. Remarks: rent. Avl Bal NPR 8,975.50", 0)
        assertEquals("rent", (read(message, emptyList()) as Reading.Guess).transaction.counterparty)
    }

    @Test
    fun learnedFormatsUseTheCleanRemark() {
        fun nabil(remark: String) = Message("Nabil_Alert", "Dear Customer, Your 012##00573 has been withdrawn by NPR 500.00 on 10/12/2026 10:00:00, Remarks: $remark Download App: https://example.com", 0)
        val first = nabil("eSewa Load 98123")
        val template = learn(first, (read(first, emptyList()) as Reading.Guess).transaction)!!
        assertEquals("Load Wallet Khalti", (read(nabil("Load Wallet Khalti"), listOf(template)) as Reading.Known).transaction.counterparty)
    }
}
