package io.github.nischaljs.hisab.export

import io.github.nischaljs.hisab.ledger.Account
import io.github.nischaljs.hisab.ledger.AccountKind
import io.github.nischaljs.hisab.ledger.EntryLine
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvExportTest {

    private val bank = Account(1, AccountKind.Asset, "Nabil Bank", "sms:nabil:1")
    private val wallet = Account(2, AccountKind.Asset, "eSewa", "sms:esewa:1")
    private val food = Account(3, AccountKind.Expense, "Food & dining", "category:food")
    private val salary = Account(4, AccountKind.Income, "Salary", "category:salary")
    private val tenDecember = Instant.parse("2026-12-10T09:05:00Z").toEpochMilli()

    private fun line(paisa: Long, category: Account? = food, to: Account? = null, note: String? = "Momo", at: Long = tenDecember) =
        EntryLine(1, at, note, "sms", bank, paisa, category, to)

    private fun csv(vararg lines: EntryLine) = entriesCsv(lines.toList(), ZoneOffset.UTC)

    private fun rows(vararg lines: EntryLine) = csv(*lines).removePrefix("﻿").split("\r\n")

    @Test
    fun startsWithByteOrderMarkAndHeader() {
        val bytes = csv().toByteArray(Charsets.UTF_8)
        assertEquals(listOf(0xEF, 0xBB, 0xBF).map(Int::toByte), bytes.take(3))
        assertEquals("date_ad,date_bs,time,type,amount,account,to_account,category,payee_or_note,source\r\n", String(bytes.drop(3).toByteArray(), Charsets.UTF_8))
    }

    @Test
    fun everyLineEndsWithCrlf() {
        val text = csv(line(-45_000), line(-100))
        assertTrue(text.endsWith("\r\n"))
        assertEquals(3, text.split("\r\n").size - 1)
        assertEquals(0, text.replace("\r\n", "").count { it == '\n' || it == '\r' })
    }

    @Test
    fun spendingRow() =
        assertEquals("2026-12-10,2083-08-24,09:05,spending,450.00,Nabil Bank,,Food & dining,Momo,sms", rows(line(-45_000))[1])

    @Test
    fun incomeRow() =
        assertEquals("2026-12-10,2083-08-24,09:05,income,50000.00,Nabil Bank,,Salary,,sms", rows(line(5_000_000, salary, note = null))[1])

    @Test
    fun transferRowNamesBothAccountsAndNoCategory() =
        assertEquals("2026-12-10,2083-08-24,09:05,transfer,500.00,Nabil Bank,eSewa,,eSewa Load,sms", rows(line(-50_000, null, wallet, "eSewa Load"))[1])

    @Test
    fun bikramSambatDateIsEmptyOutsideTheTable() {
        val old = Instant.parse("1900-01-01T00:00:00Z").toEpochMilli()
        assertTrue(rows(line(-100, at = old))[1].startsWith("1900-01-01,,00:00,"))
    }

    @Test
    fun amountsComeFromPaisaWithoutRounding() {
        assertEquals("0.05", csvAmount(5))
        assertEquals("0.50", csvAmount(50))
        assertEquals("123456789.01", csvAmount(12_345_678_901))
        assertEquals("123456789.01", csvAmount(-12_345_678_901))
        assertEquals("92233720368547758.08", csvAmount(Long.MIN_VALUE))
    }

    @Test
    fun quotesCommasQuotesAndLineBreaks() {
        assertEquals("plain", csvText("plain"))
        assertEquals("\"a, b\"", csvText("a, b"))
        assertEquals("\"say \"\"hi\"\"\"", csvText("say \"hi\""))
        assertEquals("\"two\nlines\"", csvText("two\nlines"))
        assertEquals("\"two\r\nlines\"", csvText("two\r\nlines"))
        assertEquals("", csvText(null))
    }

    @Test
    fun guardsAgainstSpreadsheetFormulas() {
        assertEquals("'=SUM(A1)", csvText("=SUM(A1)"))
        assertEquals("'+977", csvText("+977"))
        assertEquals("'-5", csvText("-5"))
        assertEquals("'@cmd", csvText("@cmd"))
        assertEquals("'\tx", csvText("\tx"))
        assertEquals("\"'\rx\"", csvText("\rx"))
        assertEquals("\"'=1,2\"", csvText("=1,2"))
        assertEquals("a=b", csvText("a=b"))
    }

    @Test
    fun keepsNepaliText() = assertEquals("मोमो पसल", rows(line(-100, note = "मोमो पसल"))[1].split(",")[8])
}
