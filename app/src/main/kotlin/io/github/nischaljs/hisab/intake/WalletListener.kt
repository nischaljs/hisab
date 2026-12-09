package io.github.nischaljs.hisab.intake

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.nischaljs.hisab.hisab
import io.github.nischaljs.hisab.parser.Message

val WALLET_APPS = mapOf(
    "com.f1soft.esewa" to "eSewa",
    "com.khalti" to "Khalti",
    "com.fonepay.wallet" to "Fonepay",
    "com.swifttech.imepaymobile" to "IME Pay",
)

class WalletListener : NotificationListenerService() {

    override fun onNotificationPosted(notification: StatusBarNotification) {
        val wallet = WALLET_APPS[notification.packageName] ?: return
        val extras = notification.notification.extras
        val text = listOfNotNull(
            extras.getCharSequence(Notification.EXTRA_TITLE),
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT),
        ).joinToString(" ")
        if (text.isBlank()) return
        applicationContext.hisab.intake.receive(listOf(Message(wallet, text, notification.postTime)))
    }
}
