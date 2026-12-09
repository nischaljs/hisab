package io.github.nischaljs.hisab.intake

import android.content.Context
import android.provider.Telephony
import io.github.nischaljs.hisab.ScanState
import io.github.nischaljs.hisab.hisab
import io.github.nischaljs.hisab.parser.Message
import java.util.concurrent.TimeUnit

private const val BATCH = 200

fun readInbox(context: Context, days: Long = 180): List<Message> {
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
                add(Message(sender, body, if (sentAt > 0) sentAt else it.getLong(2)))
            }
        }
    }
}

fun Intake.scanInbox(context: Context, onProgress: (done: Int, total: Int) -> Unit, onFinished: () -> Unit) = later {
    val messages = readInbox(context)
    if (messages.isEmpty()) onProgress(0, 0)
    messages.chunked(BATCH).forEachIndexed { index, batch ->
        receive(batch)
        later { onProgress(minOf((index + 1) * BATCH, messages.size), messages.size) }
    }
    later(onFinished)
}

fun startInboxScan(context: Context) {
    val app = context.hisab
    if (app.scan.value is ScanState.Running) return
    app.scan.value = ScanState.Running(0, 0)
    app.intake.scanInbox(
        context.applicationContext,
        onProgress = { done, total -> app.scan.value = ScanState.Running(done, total) },
        onFinished = {
            app.prefs.inboxScanned = true
            app.scan.value = ScanState.Finished
        },
    )
}
