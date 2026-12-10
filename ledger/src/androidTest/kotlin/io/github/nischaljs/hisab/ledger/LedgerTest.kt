package io.github.nischaljs.hisab.ledger

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import net.zetetic.database.sqlcipher.SQLiteDatabase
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
    fun refundsLowerSpendingAndIncomeIsPositive() {
        val bank = ledger.account(AccountKind.Asset, "Bank", "test:bank")
        val food = ledger.accountByKey("category:food")!!
        val shopping = ledger.accountByKey("category:shopping")!!
        val salary = ledger.accountByKey(OTHER_INCOME)!!
        ledger.record(1_000, Entry("NPR", listOf(Posting(bank.id, -45_000), Posting(food.id, 45_000))), null, "sms")
        ledger.record(1_100, Entry("NPR", listOf(Posting(bank.id, 5_000), Posting(food.id, -5_000))), null, "sms")
        ledger.record(1_200, Entry("NPR", listOf(Posting(bank.id, 9_000), Posting(shopping.id, -9_000))), null, "sms")
        ledger.record(1_300, Entry("NPR", listOf(Posting(bank.id, 70_000), Posting(salary.id, -70_000))), null, "sms")

        val spending = ledger.totals(AccountKind.Expense, Period(0, 2_000)).associate { it.category.id to it.paisa }
        assertEquals(40_000L, spending[food.id])
        assertEquals(-9_000L, spending[shopping.id])
        assertEquals(70_000L, ledger.totals(AccountKind.Income, Period(0, 2_000)).single().paisa)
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
    fun typedBalanceSurvivesOlderMessagesArrivingLater() {
        val bank = ledger.account(AccountKind.Asset, "Bank", "test:bank")
        val food = ledger.accountByKey("category:food")!!
        fun spend(at: Long, paisa: Long) = ledger.record(at, Entry("NPR", listOf(Posting(bank.id, -paisa), Posting(food.id, paisa))), null, "sms")

        spend(5_000, 10_000)
        ledger.setBalance(bank.id, 100_000, at = 6_000)
        spend(1_000, 20_000)
        ledger.checkpoint(bank.id, 1_000, 150_000)

        assertEquals(100_000L, ledger.balances().first { it.account.id == bank.id }.paisa)
    }

    @Test
    fun sendersMarkedNotMoneyLoseTheirCards() {
        ledger.queueReview("Ncell", "spent Rs 5", 1_000)
        ledger.queueReview("Nabil_Alert", "withdrawn by NPR 2,000.00", 2_000)
        assertEquals(listOf("Nabil_Alert", "Ncell"), ledger.undecidedSenders().map { it.sender }.sorted())

        ledger.decideSource("Ncell", isMoney = false)
        ledger.decideSource("Nabil_Alert", isMoney = true)

        assertTrue(ledger.undecidedSenders().isEmpty())
        assertEquals(listOf("Nabil_Alert"), ledger.reviewsFromMoneySources().map { it.sender })
        assertEquals(false, ledger.source("Ncell")?.isMoney)
    }

    @Test
    fun versionOneLedgerUpgrades() {
        ledger.close()
        context.deleteDatabase("ledger.db")
        val key = DatabaseKey(File(context.noBackupFilesDir, "ledger.key")).load()
        val raw = ("x'" + key.joinToString("") { "%02X".format(it) } + "'").toByteArray()
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath("ledger.db"), raw, null, null).use { old ->
            V1_SCHEMA.forEach(old::execSQL)
            old.execSQL("INSERT INTO accounts(kind, name, source_key) VALUES('Asset', 'Cash', 'cash')")
            old.execSQL("INSERT INTO ignored_senders(sender) VALUES('Ncell')")
            old.execSQL("INSERT INTO checkpoints(account_id, at, paisa) VALUES(1, 1000, 5000)")
            old.execSQL("INSERT INTO entries(occurred_at, currency, note, source) VALUES(0, 'NPR', 'Opening balance', 'opening')")
            old.execSQL("INSERT INTO postings(entry_id, account_id, paisa) VALUES(1, 1, 5000)")
            old.execSQL("INSERT INTO entries(occurred_at, currency, note, source) VALUES(2000, 'NPR', 'Balance fixed', 'adjustment')")
            old.execSQL("INSERT INTO postings(entry_id, account_id, paisa) VALUES(2, 1, 700)")
            old.version = 1
        }

        ledger = Ledger.open(context)
        val cash = ledger.accountByKey(CASH)!!
        ledger.checkpoint(cash.id, 500, 5_000)

        assertEquals(false, ledger.source("Ncell")?.isMoney)
        assertEquals(5_700L, ledger.balances().first { it.account.id == cash.id }.paisa)
    }

    @Test
    fun removingAUsedCategoryMovesItsMoney() {
        val bank = ledger.account(AccountKind.Asset, "Bank", "test:bank")
        val rent = ledger.addCategory(AccountKind.Expense, "Hostel rent")!!
        val family = ledger.accountByKey("category:family")!!
        val period = Period(0, 10_000)
        ledger.record(1_000, Entry("NPR", listOf(Posting(bank.id, -50_000), Posting(rent.id, 50_000))), "Hostel", "sms")
        ledger.rememberCategory("Hostel", rent.id)
        ledger.setBudget(rent.id, 100_000)

        assertNull(ledger.addCategory(AccountKind.Expense, " hostel RENT "))
        assertFalse(ledger.removeCategory(rent.id, moveTo = null))
        assertTrue(ledger.removeCategory(rent.id, moveTo = family.id))

        assertNull(ledger.accountById(rent.id))
        assertEquals(family.id, ledger.categoryFor("Hostel"))
        assertEquals(50_000L, ledger.totals(AccountKind.Expense, period).first { it.category.id == family.id }.paisa)
        assertEquals(-50_000L, ledger.balances().first { it.account.id == bank.id }.paisa)
        assertFalse(ledger.removeCategory(ledger.accountByKey(OTHER_SPENDING)!!.id, moveTo = family.id))
    }

    @Test
    fun revisingASavedSmsKeepsTheUsersCategory() {
        val bank = ledger.account(AccountKind.Asset, "Bank", "test:bank")
        val other = ledger.accountByKey(OTHER_SPENDING)!!
        val food = ledger.accountByKey("category:food")!!
        val wallet = ledger.account(AccountKind.Asset, "eSewa", "test:esewa")
        fun spend(at: Long, category: Long) = ledger.record(at, Entry("NPR", listOf(Posting(bank.id, -50_000), Posting(category, 50_000))), null, "sms")
        val waiting = spend(1_000_000, other.id)
        val picked = spend(5_000_000, food.id)

        assertEquals(waiting, ledger.smsEntryNear(1_060_000, -50_000))
        assertNull(ledger.smsEntryNear(1_000_000, -40_000))
        ledger.reviseSmsEntry(waiting, "eSewa Load", wallet.id)
        ledger.reviseSmsEntry(picked, "MPAY FPQR", wallet.id)

        assertEquals("eSewa Load", ledger.entry(waiting)?.note)
        assertNull(ledger.entry(waiting)?.category)
        assertEquals(food.id, ledger.entry(picked)?.category?.id)
        assertEquals(50_000L, ledger.balances().first { it.account.id == wallet.id }.paisa)
    }

    @Test
    fun aSpendingPickNeverMovesIncome() {
        val bank = ledger.account(AccountKind.Asset, "Bank", "test:bank")
        val food = ledger.accountByKey("category:food")!!
        val income = ledger.record(1_000, Entry("NPR", listOf(Posting(bank.id, 300), Posting(ledger.accountByKey(OTHER_INCOME)!!.id, -300))), "FON:IBFT", "sms")

        ledger.categorizeSamePayee("FON:IBFT", food.id)

        assertEquals(OTHER_INCOME, ledger.entry(income)?.category?.key)
    }

    @Test
    fun walletOwnMessageJoinsTheBankTransfer() {
        val bank = ledger.account(AccountKind.Asset, "Bank", "test:bank")
        val wallet = ledger.account(AccountKind.Asset, "eSewa", "test:esewa")
        val loaded = ledger.record(1_000_000, Entry("NPR", listOf(Posting(wallet.id, 50_000), Posting(ledger.accountByKey(OTHER_INCOME)!!.id, -50_000))), null, "sms")

        assertEquals(loaded, ledger.walletEntryNear(wallet.id, 1_200_000, 50_000))
        ledger.makeTransferFrom(loaded, bank.id)

        assertNull(ledger.entry(loaded)?.category)
        assertEquals(-50_000L, ledger.balances().first { it.account.id == bank.id }.paisa)
        assertEquals(loaded, ledger.transferInto(wallet.id, 1_100_000, 50_000))
        assertTrue(ledger.totals(AccountKind.Income, Period(0, 2_000_000)).isEmpty())
    }

    @Test
    fun pickingACategorySortsThatPayeesWaitingEntries() {
        val bank = ledger.account(AccountKind.Asset, "Bank", "test:bank")
        val other = ledger.accountByKey(OTHER_SPENDING)!!
        val food = ledger.accountByKey("category:food")!!
        val first = ledger.record(1_000, Entry("NPR", listOf(Posting(bank.id, -100), Posting(other.id, 100))), "MPAY FPQR", "sms")
        val second = ledger.record(2_000, Entry("NPR", listOf(Posting(bank.id, -200), Posting(other.id, 200))), "mpay fpqr", "sms")

        ledger.categorizeSamePayee("MPAY FPQR", food.id)

        assertEquals(food.id, ledger.entry(first)?.category?.id)
        assertEquals(food.id, ledger.entry(second)?.category?.id)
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
    fun allEntriesOldestFirstNamesBothSidesOfATransfer() {
        val bank = ledger.account(AccountKind.Asset, "Bank", "test:bank")
        val wallet = ledger.account(AccountKind.Asset, "eSewa", "test:wallet")
        val food = ledger.accountByKey("category:food")!!
        val salary = ledger.accountByKey("category:salary")!!
        ledger.setBalance(bank.id, 1_000_000, at = 500)
        ledger.record(3_000, Entry("NPR", listOf(Posting(wallet.id, -45_000), Posting(food.id, 45_000))), "Momo", "notification")
        ledger.record(1_000, Entry("NPR", listOf(Posting(bank.id, 5_000_000), Posting(salary.id, -5_000_000))), null, "manual")
        ledger.record(2_000, Entry("NPR", listOf(Posting(bank.id, -50_000), Posting(wallet.id, 50_000))), "eSewa Load", "sms")

        val lines = ledger.allEntriesOldestFirst()

        assertEquals(listOf(1_000L, 2_000L, 3_000L), lines.map { it.occurredAt })
        val (income, transfer, spending) = lines
        assertEquals(listOf(bank.id, salary.id), listOf(income.moneyAccount.id, income.category?.id))
        assertNull(income.transferTo)
        assertEquals(listOf(bank.id, wallet.id), listOf(transfer.moneyAccount.id, transfer.transferTo?.id))
        assertEquals(-50_000L, transfer.paisa)
        assertNull(transfer.category)
        assertEquals(listOf(wallet.id, food.id), listOf(spending.moneyAccount.id, spending.category?.id))
        assertEquals("notification", spending.source)
        assertNull(spending.transferTo)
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
