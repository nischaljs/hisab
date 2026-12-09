package io.github.nischaljs.hisab.intake

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import io.github.nischaljs.hisab.hisab
import io.github.nischaljs.hisab.parser.Message
import io.github.nischaljs.hisab.parser.smsSender

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent).orEmpty().filterNotNull()
        val messages = parts.groupBy { it.originatingAddress.orEmpty() }.map { (sender, pieces) ->
            Message(smsSender(sender), pieces.joinToString("") { it.messageBody.orEmpty() }, pieces.first().timestampMillis)
        }
        if (messages.isEmpty()) return
        val pending = goAsync()
        context.hisab.intake.receive(messages) { pending.finish() }
    }
}
