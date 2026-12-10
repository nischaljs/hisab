package io.github.nischaljs.hisab.ui.setup

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.nischaljs.hisab.R
import io.github.nischaljs.hisab.ScanState
import io.github.nischaljs.hisab.backup.BackupWorker
import io.github.nischaljs.hisab.hisab
import io.github.nischaljs.hisab.intake.startInboxScan
import io.github.nischaljs.hisab.ledger.UndecidedSender
import io.github.nischaljs.hisab.parser.SenderKind
import io.github.nischaljs.hisab.parser.knownSender
import io.github.nischaljs.hisab.ui.CategoriesEditor
import io.github.nischaljs.hisab.ui.SourceQuestion
import io.github.nischaljs.hisab.ui.bankSenders
import io.github.nischaljs.hisab.ui.home.SMS_PERMISSIONS
import io.github.nischaljs.hisab.ui.rememberLedger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SetupStep { Welcome, Sms, Reading, Found, Sources, Categories, Teach, Backup, Code, Done }

// First run, one question per screen. The step is saved, so closing the app resumes here.
@Composable
fun SetupScreen(onFinished: () -> Unit) {
    val app = LocalContext.current.hisab
    var step by remember { mutableStateOf(app.prefs.setupStep?.let { runCatching { SetupStep.valueOf(it) }.getOrNull() } ?: SetupStep.Welcome) }
    val goTo = { next: SetupStep ->
        app.prefs.setupStep = next.name
        step = next
    }

    when (step) {
        SetupStep.Welcome -> WelcomeStep { goTo(SetupStep.Sms) }
        SetupStep.Sms -> SmsStep(onAllowed = { goTo(SetupStep.Reading) }, onSkip = { goTo(SetupStep.Categories) })
        SetupStep.Reading -> ReadingStep { goTo(SetupStep.Found) }
        SetupStep.Found -> FoundStep { hasSenders, _ -> goTo(if (hasSenders) SetupStep.Sources else SetupStep.Categories) }
        SetupStep.Sources -> SourcesStep { goTo(SetupStep.Categories) }
        SetupStep.Categories -> StepPage(
            title = stringResource(R.string.setup_categories_title),
            body = stringResource(R.string.setup_categories_body),
            primary = stringResource(R.string.setup_categories_done),
            onPrimary = { goTo(SetupStep.Teach) },
        ) { CategoriesEditor(Modifier.padding(top = 8.dp)) }
        SetupStep.Teach -> TeachStep { goTo(SetupStep.Backup) }
        SetupStep.Backup -> BackupStep(onChosen = { goTo(SetupStep.Code) }, onLater = { goTo(SetupStep.Done) })
        SetupStep.Code -> CodeStep { goTo(SetupStep.Done) }
        SetupStep.Done -> DoneStep {
            app.prefs.setupStep = null
            onFinished()
        }
    }
}

@Composable
internal fun StepPage(
    title: String,
    body: String? = null,
    primary: String? = null,
    onPrimary: () -> Unit = {},
    secondary: String? = null,
    onSecondary: () -> Unit = {},
    top: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 28.dp, vertical = 24.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(32.dp))
            top?.invoke()
            Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 16.dp))
            body?.let {
                Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
            }
            content()
        }
        if (primary != null) Button(onClick = onPrimary, modifier = Modifier.fillMaxWidth().height(52.dp).padding(top = 4.dp)) { Text(primary) }
        if (secondary != null) {
            TextButton(onClick = onSecondary, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(secondary) }
        } else {
            Spacer(Modifier.height(52.dp))
        }
    }
}

@Composable
private fun WelcomeStep(onNext: () -> Unit) = StepPage(
    title = stringResource(R.string.setup_welcome_title),
    body = stringResource(R.string.setup_welcome_body),
    primary = stringResource(R.string.setup_next),
    onPrimary = onNext,
    top = { StaysOnPhone() },
)

@Composable
private fun SmsStep(onAllowed: () -> Unit, onSkip: () -> Unit) {
    val context = LocalContext.current
    val granted = { SMS_PERMISSIONS.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { if (granted()) onAllowed() }
    StepPage(
        title = stringResource(R.string.setup_sms_step_title),
        body = stringResource(R.string.setup_sms_step_body),
        primary = stringResource(R.string.setup_sms_action),
        onPrimary = { if (granted()) onAllowed() else ask.launch(SMS_PERMISSIONS) },
        secondary = stringResource(R.string.setup_sms_skip),
        onSecondary = onSkip,
    )
}

@Composable
private fun ReadingStep(onRead: () -> Unit) {
    val context = LocalContext.current
    val app = context.hisab
    val scan by app.scan.collectAsState()
    LaunchedEffect(Unit) { if (!app.prefs.inboxScanned) startInboxScan(context) }
    LaunchedEffect(scan) {
        if (app.prefs.inboxScanned || scan is ScanState.Finished) onRead()
    }
    val running = scan as? ScanState.Running
    StepPage(
        title = stringResource(R.string.setup_reading_title),
        body = stringResource(R.string.setup_reading_body),
    ) {
        if (running != null && running.total > 0) {
            LinearProgressIndicator(progress = { running.done.toFloat() / running.total }, modifier = Modifier.fillMaxWidth().padding(top = 28.dp))
            Text(
                stringResource(R.string.scan_progress, running.done, running.total),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp),
            )
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 28.dp))
        }
    }
}

// Says plainly what was read and what was skipped, before asking anything.
@Composable
private fun FoundStep(onNext: (hasSenders: Boolean, hasCards: Boolean) -> Unit) {
    val app = LocalContext.current.hisab
    val summary = (app.scan.collectAsState().value as? ScanState.Finished)?.summary
    val scope = rememberCoroutineScope()
    val next: () -> Unit = {
        scope.launch {
            val (senders, cards) = withContext(Dispatchers.IO) { app.ledger.undecidedSenders().isNotEmpty() to app.ledger.reviewsFromMoneySources().isNotEmpty() }
            onNext(senders, cards)
        }
    }
    if (summary == null) {
        LaunchedEffect(Unit) { next() }
        return
    }
    val payments = summary.paymentsBySender.values.sum()
    StepPage(
        title = stringResource(R.string.setup_found_title),
        body = stringResource(R.string.setup_found_body, summary.total),
        primary = stringResource(R.string.setup_next),
        onPrimary = next,
    ) {
        Column(Modifier.padding(top = 20.dp)) {
            FoundRow(stringResource(R.string.setup_found_payments), payments, stringResource(R.string.setup_found_payments_note))
            summary.paymentsBySender.entries.sortedByDescending { it.value }.forEach { (name, count) ->
                Text(
                    "$name  ·  $count",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, top = 2.dp),
                )
            }
            FoundRow(stringResource(R.string.setup_found_network), summary.phoneNetwork, stringResource(R.string.setup_found_network_note))
            FoundRow(stringResource(R.string.setup_found_codes), summary.codesAndOffers, stringResource(R.string.setup_found_codes_note))
            FoundRow(stringResource(R.string.setup_found_other), summary.other, stringResource(R.string.setup_found_other_note))
        }
    }
}

@Composable
private fun FoundRow(label: String, count: Int, note: String) {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Row {
            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(count.toString(), style = MaterialTheme.typography.titleMedium)
        }
        Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private data class SourcesData(val loaded: Boolean = false, val senders: List<UndecidedSender> = emptyList(), val banks: List<String> = emptyList())

@Composable
private fun SourcesStep(onDone: () -> Unit) {
    val context = LocalContext.current
    val app = context.hisab
    var answered by remember { mutableStateOf(emptySet<String>()) }
    var saving by remember { mutableStateOf(0) }
    val data = rememberLedger(SourcesData()) {
        SourcesData(
            loaded = true,
            senders = undecidedSenders(),
            banks = bankSenders(sources()),
        )
    }
    // Banks first, so a payment network can be linked to a bank already answered.
    val next = data.senders.filter { it.sender !in answered }
        .minByOrNull { if (knownSender(it.sender)?.kind == SenderKind.PaymentNetwork) 1 else 0 }
    // Waits for every answer to be saved, so Teach sees the senders just marked as money.
    LaunchedEffect(data.loaded, next, saving) { if (data.loaded && next == null && saving == 0) onDone() }
    next ?: return
    val total = (data.senders.map { it.sender } + answered).distinct().size
    StepPage(
        title = "",
        top = {
            Text(
                stringResource(R.string.setup_count, answered.size + 1, total.coerceAtLeast(answered.size + 1)),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    ) {
        SourceQuestion(next, data.banks) { isMoney, paysFrom ->
            answered = answered + next.sender
            saving++
            app.intake.decideSource(next.sender, isMoney, paysFrom) { ContextCompat.getMainExecutor(context).execute { saving-- } }
        }
    }
}

@Composable
private fun BackupStep(onChosen: () -> Unit, onLater: () -> Unit) {
    val context = LocalContext.current
    val app = context.hisab
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            withContext(Dispatchers.IO) {
                app.backup.useFolder(uri)
                app.backup.code()
            }
            BackupWorker.schedule(context)
            onChosen()
        }
    }
    StepPage(
        title = stringResource(R.string.setup_backup_title),
        body = stringResource(R.string.setup_backup_body),
        primary = stringResource(R.string.backup_choose),
        onPrimary = { pick.launch(null) },
        secondary = stringResource(R.string.setup_later),
        onSecondary = onLater,
    )
}

@Composable
private fun CodeStep(onDone: () -> Unit) {
    val code = rememberLedger("") { setting("backup_code").orEmpty() }
    StepPage(
        title = stringResource(R.string.setup_code_title),
        body = stringResource(R.string.backup_code_warning),
        primary = stringResource(R.string.backup_code_saved),
        onPrimary = onDone,
    ) {
        Text(code, style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace), modifier = Modifier.padding(top = 28.dp))
    }
}

@Composable
private fun DoneStep(onOpen: () -> Unit) {
    val summary = rememberLedger(0L to 0) { entryCount() to learnedFormats().size }
    StepPage(
        title = stringResource(R.string.setup_done_title),
        body = if (summary.first > 0) stringResource(R.string.setup_done_body, summary.first, summary.second) else stringResource(R.string.setup_done_empty),
        primary = stringResource(R.string.setup_open),
        onPrimary = onOpen,
    )
}
