package io.github.nischaljs.hisab.ledger

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class LedgerTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var ledger: Ledger

    @Before
    fun freshLedger() {
        context.deleteDatabase("ledger.db")
        ledger = Ledger.open(context)
    }

    @Test
    fun databaseFileIsEncrypted() {
        val header = context.getDatabasePath("ledger.db").readBytes().copyOf(15)
        assertNotEquals("SQLite format 3", String(header))
    }

    @Test
    fun bankBalanceAnchorsTheOpeningBalance() {
        val bank = ledger.account(AccountKind.Asset, "Bank", "test:bank")
        val food = ledger.accountByKey("category:food")!!
        ledger.record(1_000, Entry("NPR", listOf(Posting(bank.id, -45_000), Posting(food.id, 45_000))), "Momo", "sms")
        ledger.checkpoint(bank.id, 1_000, 1_025_050)

        assertEquals(1_025_050L, ledger.balances().first { it.account.id == bank.id }.paisa)
        assertEquals(45_000L, ledger.totals(AccountKind.Expense, Period(0, 2_000)).single().paisa)
    }

    @Test
    fun olderEntriesBookedLaterKeepTheBankBalance() {
        val bank = ledger.account(AccountKind.Asset, "Bank", "test:bank")
        val food = ledger.accountByKey("category:food")!!
        fun spend(at: Long, paisa: Long) = ledger.record(at, Entry("NPR", listOf(Posting(bank.id, -paisa), Posting(food.id, paisa))), null, "sms")

        spend(3_000, 30_000)
        ledger.checkpoint(bank.id, 3_000, 40_000)
        spend(2_000, 20_000)
        ledger.checkpoint(bank.id, 2_000, 70_000)
        spend(1_000, 10_000)
        ledger.checkpoint(bank.id, 1_000, 90_000)

        assertEquals(40_000L, ledger.balances().first { it.account.id == bank.id }.paisa)
    }

    @Test
    fun duplicatesInsideTenMinutesAreSeen() {
        assertTrue(ledger.markSeen("abc", 1_000_000))
        assertFalse(ledger.markSeen("abc", 1_300_000))
        assertTrue(ledger.markSeen("abc", 1_000_000 + 86_400_000))
    }

    @Test
    fun deletedEntriesLeaveTheBalance() {
        val cash = ledger.accountByKey(CASH)!!
        val food = ledger.accountByKey("category:food")!!
        val id = ledger.record(1_000, Entry("NPR", listOf(Posting(cash.id, -10_000), Posting(food.id, 10_000))), null, "manual")
        ledger.delete(id)
        assertEquals(0L, ledger.balances().first { it.account.id == cash.id }.paisa)
    }

    @Test
    fun backupRestoresWithTheRightCodeOnly() {
        val cash = ledger.accountByKey(CASH)!!
        ledger.setBalance(cash.id, 500_000)
        val backup = File(context.cacheDir, "test.hisab")
        ledger.exportTo(backup, "right code")

        assertFalse(Ledger.canRestore(backup, "wrong code"))
        assertTrue(Ledger.canRestore(backup, "right code"))

        ledger.close()
        Ledger.restore(context, backup, "right code")
        ledger = Ledger.open(context)
        assertEquals(500_000L, ledger.balances().first { it.account.key == CASH }.paisa)
    }
}
