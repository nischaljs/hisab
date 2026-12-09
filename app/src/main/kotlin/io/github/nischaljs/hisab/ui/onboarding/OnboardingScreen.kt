package io.github.nischaljs.hisab.ui.onboarding

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.nischaljs.hisab.R
import io.github.nischaljs.hisab.backup.BackupWorker
import io.github.nischaljs.hisab.hisab
import io.github.nischaljs.hisab.intake.startInboxScan
import io.github.nischaljs.hisab.ui.home.SMS_PERMISSIONS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Step { Welcome, Sms, Backup }

@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val app = context.hisab
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(Step.Welcome) }
    val smsGranted = { SMS_PERMISSIONS.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED } }

    val askSms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) startInboxScan(context)
        step = Step.Backup
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            withContext(Dispatchers.IO) { app.backup.useFolder(uri) }
            BackupWorker.schedule(context)
            onFinished()
        }
    }

    when (step) {
        Step.Welcome -> StepPage(
            icon = R.drawable.ic_shield,
            title = stringResource(R.string.onboard_welcome_title),
            points = listOf(R.string.onboard_welcome_1, R.string.onboard_welcome_2, R.string.onboard_welcome_3).map { stringResource(it) },
            primary = stringResource(R.string.onboard_start),
            onPrimary = {
                if (smsGranted()) {
                    startInboxScan(context)
                    step = Step.Backup
                } else {
                    step = Step.Sms
                }
            },
        )
        Step.Sms -> StepPage(
            icon = R.drawable.ic_message,
            title = stringResource(R.string.onboard_sms_title),
            points = listOf(R.string.onboard_sms_1, R.string.onboard_sms_2, R.string.onboard_sms_3).map { stringResource(it) },
            primary = stringResource(R.string.setup_sms_action),
            onPrimary = { askSms.launch(SMS_PERMISSIONS) },
            secondary = stringResource(R.string.onboard_not_now),
            onSecondary = { step = Step.Backup },
        )
        Step.Backup -> StepPage(
            icon = R.drawable.ic_cloud,
            title = stringResource(R.string.onboard_backup_title),
            points = listOf(R.string.onboard_backup_1, R.string.onboard_backup_2, R.string.onboard_backup_3).map { stringResource(it) },
            primary = stringResource(R.string.backup_choose),
            onPrimary = { pickFolder.launch(null) },
            secondary = stringResource(R.string.onboard_skip),
            onSecondary = onFinished,
        )
    }
}

@Composable
private fun StepPage(
    @DrawableRes icon: Int,
    title: String,
    points: List<String>,
    primary: String,
    onPrimary: () -> Unit,
    secondary: String? = null,
    onSecondary: () -> Unit = {},
) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp)) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(36.dp))
        }
        Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 24.dp))
        Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            points.forEach { point ->
                Row {
                    Icon(painterResource(R.drawable.ic_check), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(point, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        Spacer(Modifier.weight(1.4f))
        Button(onClick = onPrimary, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(primary) }
        if (secondary != null) {
            TextButton(onClick = onSecondary, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) { Text(secondary) }
        } else {
            Spacer(Modifier.height(52.dp))
        }
    }
}
