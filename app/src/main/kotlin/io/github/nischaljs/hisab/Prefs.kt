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

    var setupStep: String?
        get() = store.getString("setup_step", null)
        set(value) = store.edit(commit = true) { putString("setup_step", value) }

    var tourSeen: Boolean
        get() = store.getBoolean("tour_seen", false)
        set(value) = store.edit(commit = true) { putBoolean("tour_seen", value) }

    // Raised when reading rules change, so saved entries are read once more with the new rules.
    var readingRules: Int
        get() = store.getInt("reading_rules", 1)
        set(value) = store.edit { putInt("reading_rules", value) }

    var inboxScanned: Boolean
        get() = store.getBoolean("inbox_scanned", false)
        set(value) = store.edit { putBoolean("inbox_scanned", value) }

    // Start of the month whose summary card the user closed, so it stays closed for that month only.
    var dismissedSummaryMonthStart: Long
        get() = store.getLong("dismissed_summary_month_start", 0)
        set(value) = store.edit { putLong("dismissed_summary_month_start", value) }

    var bikramSambat: Boolean
        get() = store.getBoolean("bikram_sambat", true)
        set(value) = store.edit { putBoolean("bikram_sambat", value) }
}
