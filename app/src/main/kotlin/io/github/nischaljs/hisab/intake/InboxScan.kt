package io.github.nischaljs.hisab.intake

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import android.util.Log
import io.github.nischaljs.hisab.ScanState
import io.github.nischaljs.hisab.hisab
import io.github.nischaljs.hisab.ScanSummary
import io.github.nischaljs.hisab.parser.Message
import io.github.nischaljs.hisab.parser.smsSender
import io.github.nischaljs.hisab.parser.MessageKind
import io.github.nischaljs.hisab.parser.senderName
import io.github.nischaljs.hisab.parser.sort
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private const val BATCH = 50

// 2: remarks become payees and wallet loads become transfers.
const val READING_RULES = 2
private val scanner = Executors.newSingleThreadExecutor()

// Batches go through the intake one at a time, so new SMS and taps are never stuck behind the whole scan.
fun startInboxScan(context: Context) {
    val app = context.hisab
    if (app.scan.value is ScanState.Running) return
    app.scan.value = ScanState.Running(0, 0)
    scanner.execute {
        val messages = runCatching { readInbox(context.applicationContext) }
            .onFailure { Log.w("HisabScan", "Could not read the SMS inbox", it) }
            .getOrNull()
        messages?.chunked(BATCH)?.forEachIndexed { index, batch ->
            app.intake.receive(batch).get()
            app.scan.value = ScanState.Running(minOf((index + 1) * BATCH, messages.size), messages.size)
        }
        if (messages != null) {
            app.prefs.inboxScanned = true
            app.prefs.readingRules = READING_RULES
        }
        app.scan.value = ScanState.Finished(messages?.let(::summarize))
    }
}

private fun readInbox(context: Context, days: Long = 180): List<Message> {
    check(context.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) { "READ_SMS is not granted yet" }
    val since = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days)
    val columns = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.DATE_SENT)
    val cursor = context.contentResolver.query(
        Telephony.Sms.Inbox.CONTENT_URI, columns, "${Telephony.Sms.DATE} >= ?", arrayOf(since.toString()), "${Telephony.Sms.DATE} ASC",
    ) ?: return emptyList()
    return cursor.use {
        buildList {
            while (it.moveToNext()) {
                val sender = it.getString(0) ?: continue
                val body = it.getString(1) ?: continue
                val sentAt = it.getLong(3)
                add(Message(smsSender(sender), body, if (sentAt > 0) sentAt else it.getLong(2)))
            }
        }
    }
}

private fun summarize(messages: List<Message>): ScanSummary {
    val kinds = messages.groupBy(::sort)
    return ScanSummary(
        total = messages.size,
        paymentsBySender = kinds[MessageKind.Payment].orEmpty().groupingBy { senderName(it.sender) }.eachCount(),
        phoneNetwork = kinds[MessageKind.PhoneNetwork].orEmpty().size,
        codesAndOffers = kinds[MessageKind.CodeOrOffer].orEmpty().size,
        other = kinds[MessageKind.Other].orEmpty().size,
    )
}
