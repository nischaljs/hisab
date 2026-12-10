package io.github.nischaljs.hisab.export

import io.github.nischaljs.hisab.calendar.BikramSambat
import io.github.nischaljs.hisab.ledger.AccountKind
import io.github.nischaljs.hisab.ledger.EntryLine
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private const val BYTE_ORDER_MARK = "﻿"
private const val LINE_END = "\r\n"
private val HEADER = listOf("date_ad", "date_bs", "time", "type", "amount", "account", "to_account", "category", "payee_or_note", "source")
private val AD_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)
private val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
private val FORMULA_STARTS = setOf('=', '+', '-', '@', '\t', '\r')

// The byte order mark lets Excel read the UTF-8 Nepali text.
fun entriesCsv(lines: List<EntryLine>, zone: ZoneId): String =
    BYTE_ORDER_MARK + (listOf(HEADER) + lines.map { csvRow(it, zone) }).joinToString("") { it.joinToString(",") + LINE_END }

private fun csvRow(line: EntryLine, zone: ZoneId): List<String> {
    val at = Instant.ofEpochMilli(line.occurredAt).atZone(zone)
    val bs = BikramSambat.fromGregorian(at.toLocalDate())
    return listOf(
        at.format(AD_DATE),
        bs?.let { String.format(Locale.ROOT, "%04d-%02d-%02d", it.year, it.month, it.day) }.orEmpty(),
        at.format(TIME),
        entryType(line),
        csvAmount(line.paisa),
        csvText(line.moneyAccount.name),
        csvText(line.transferTo?.name),
        csvText(line.category?.name),
        csvText(line.note),
        csvText(line.source),
    )
}

private fun entryType(line: EntryLine): String = when (line.category?.kind) {
    null -> "transfer"
    AccountKind.Income -> "income"
    else -> "spending"
}

// Always positive; the type column tells the direction.
internal fun csvAmount(paisa: Long): String = "${abs(paisa / 100)}.${abs(paisa % 100).toString().padStart(2, '0')}"

// A leading quote stops spreadsheets from running the text as a formula.
internal fun csvText(value: String?): String {
    val safe = value.orEmpty().let { if (it.firstOrNull() in FORMULA_STARTS) "'$it" else it }
    val needsQuotes = safe.any { it == ',' || it == '"' || it == '\r' || it == '\n' }
    return if (needsQuotes) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
}
