package io.github.nischaljs.hisab

import android.content.Context
import androidx.core.content.edit

class Prefs(context: Context) {

    private val store = context.getSharedPreferences("hisab", Context.MODE_PRIVATE)

    var onboarded: Boolean
        get() = store.getBoolean("onboarded", false)
        set(value) = store.edit(commit = true) { putBoolean("onboarded", value) }

    var lockEnabled: Boolean
        get() = store.getBoolean("lock", false)
        set(value) = store.edit { putBoolean("lock", value) }

    var tourSeen: Boolean
        get() = store.getBoolean("tour_seen", false)
        set(value) = store.edit(commit = true) { putBoolean("tour_seen", value) }

    var inboxScanned: Boolean
        get() = store.getBoolean("inbox_scanned", false)
        set(value) = store.edit { putBoolean("inbox_scanned", value) }
}
