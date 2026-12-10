package io.github.nischaljs.hisab

import android.app.Application
import android.content.Context
import io.github.nischaljs.hisab.backup.Backup
import io.github.nischaljs.hisab.intake.Intake
import io.github.nischaljs.hisab.ledger.Ledger
import io.github.nischaljs.hisab.ui.AppCalendar
import kotlinx.coroutines.flow.MutableStateFlow

class HisabApp : Application() {
    val ledger: Ledger by lazy { Ledger.open(this) }
    val intake: Intake by lazy { Intake { ledger } }
    val backup: Backup by lazy { Backup(this) { ledger } }
    val prefs: Prefs by lazy { Prefs(this) }
    @Volatile var unlocked = false
    @Volatile var leftAt = 0L
    val scan = MutableStateFlow<ScanState>(ScanState.Idle)

    override fun onCreate() {
        super.onCreate()
        AppCalendar.bikramSambat = prefs.bikramSambat
    }
}

val Context.hisab: HisabApp get() = applicationContext as HisabApp

sealed interface ScanState {
    data object Idle : ScanState
    data class Running(val done: Int, val total: Int) : ScanState
    data class Finished(val summary: ScanSummary?) : ScanState
}

data class ScanSummary(
    val total: Int,
    val paymentsBySender: Map<String, Int>,
    val phoneNetwork: Int,
    val codesAndOffers: Int,
    val other: Int,
)
