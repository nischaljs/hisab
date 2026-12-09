package io.github.nischaljs.hisab.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import io.github.nischaljs.hisab.hisab
import io.github.nischaljs.hisab.ledger.Ledger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Bursts of writes, like an inbox scan, become one reload.
private const val RELOAD_DELAY_MS = 120L

val LocalResumeCount = compositionLocalOf { 0 }

@Composable
fun <T> rememberLedger(initial: T, vararg keys: Any?, load: Ledger.() -> T): T {
    val app = LocalContext.current.hisab
    val latestLoad by rememberUpdatedState(load)
    val state = remember { mutableStateOf(initial) }
    LaunchedEffect(*keys) {
        val ledger = withContext(Dispatchers.IO) { app.ledger }
        ledger.changes.collectLatest {
            delay(RELOAD_DELAY_MS)
            state.value = withContext(Dispatchers.IO) { ledger.latestLoad() }
        }
    }
    return state.value
}

@Composable
fun rememberLedgerWriter(): (Ledger.() -> Unit) -> Unit {
    val app = LocalContext.current.hisab
    val scope: CoroutineScope = rememberCoroutineScope()
    return { block -> scope.launch(Dispatchers.IO) { app.ledger.block() } }
}
