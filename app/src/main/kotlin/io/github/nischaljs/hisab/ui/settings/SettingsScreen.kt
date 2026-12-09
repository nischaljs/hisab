package io.github.nischaljs.hisab.ui.settings

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import io.github.nischaljs.hisab.R
import io.github.nischaljs.hisab.backup.BackupWorker
import io.github.nischaljs.hisab.backup.RestoreResult
import io.github.nischaljs.hisab.hisab
import io.github.nischaljs.hisab.intake.startInboxScan
import io.github.nischaljs.hisab.lock.canLock
import io.github.nischaljs.hisab.lock.unlock
import io.github.nischaljs.hisab.ui.Panel
import io.github.nischaljs.hisab.ui.SectionTitle
import io.github.nischaljs.hisab.ui.dateTimeLabel
import io.github.nischaljs.hisab.ui.home.SMS_PERMISSIONS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Page { Main, Formats, Accounts }

@Composable
fun SettingsScreen(contentPadding: PaddingValues) {
    var page by remember { mutableStateOf(Page.Main) }
    BackHandler(enabled = page != Page.Main) { page = Page.Main }
    when (page) {
        Page.Main -> MainSettings(contentPadding, onOpen = { page = it })
        Page.Formats -> FormatsPage(contentPadding) { page = Page.Main }
        Page.Accounts -> AccountsPage(contentPadding) { page = Page.Main }
    }
}

@Composable
private fun MainSettings(contentPadding: PaddingValues, onOpen: (Page) -> Unit) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val app = context.hisab
    val scope = rememberCoroutineScope()

    var refresh by remember { mutableStateOf(0) }
    var smsAllowed by remember { mutableStateOf(false) }
    var walletAllowed by remember { mutableStateOf(false) }
    var lockOn by remember { mutableStateOf(app.prefs.lockEnabled) }
    var folder by remember { mutableStateOf<Uri?>(null) }
    var lastBackup by remember { mutableStateOf<Long?>(null) }
    var code by remember { mutableStateOf<String?>(null) }
    var restoreFile by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(refresh) {
        smsAllowed = SMS_PERMISSIONS.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        walletAllowed = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        withContext(Dispatchers.IO) {
            folder = app.backup.folder
            lastBackup = app.backup.lastBackupAt
        }
    }

    val askSms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refresh++
        if (it.values.all { granted -> granted }) startInboxScan(context)
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                app.backup.useFolder(uri)
                app.backup.runNow()
            }
            BackupWorker.schedule(context)
            toast(context, if (saved) R.string.backup_saved else R.string.backup_failed)
            refresh++
        }
    }
    val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restoreFile = it }

    LazyColumn(contentPadding = contentPadding, modifier = Modifier.padding(horizontal = 16.dp)) {
        item {
            Text(stringResource(R.string.tab_settings), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 16.dp))

            SectionTitle(stringResource(R.string.settings_tracking))
            Panel {
                Column {
                    SettingRow(
                        icon = R.drawable.ic_message,
                        title = stringResource(R.string.settings_sms),
                        body = stringResource(if (smsAllowed) R.string.settings_on else R.string.settings_sms_off),
                        onClick = if (smsAllowed) null else ({ askSms.launch(SMS_PERMISSIONS) }),
                    )
                    if (smsAllowed) {
                        Divider()
                        SettingRow(R.drawable.ic_search, stringResource(R.string.settings_rescan), stringResource(R.string.settings_rescan_body)) {
                            startInboxScan(context)
                            toast(context, R.string.settings_rescan_started)
                        }
                    }
                    Divider()
                    SettingRow(
                        icon = R.drawable.ic_cloud,
                        title = stringResource(R.string.settings_wallets),
                        body = stringResource(if (walletAllowed) R.string.settings_on else R.string.settings_wallets_off),
                    ) { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                }
            }

            SectionTitle(stringResource(R.string.settings_security))
            Panel {
                val canLock = activity?.canLock() == true
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_lock), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(if (canLock) R.string.settings_lock_body else R.string.settings_lock_unavailable),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = lockOn,
                        enabled = canLock,
                        onCheckedChange = { wanted ->
                            activity?.unlock(context.getString(R.string.lock_confirm)) {
                                app.prefs.lockEnabled = wanted
                                lockOn = wanted
                            }
                        },
                    )
                }
            }

            SectionTitle(stringResource(R.string.settings_backup))
            Panel {
                Column {
                    Text(
                        when {
                            folder == null -> stringResource(R.string.backup_off)
                            lastBackup != null -> stringResource(R.string.backup_last, dateTimeLabel(lastBackup!!))
                            else -> stringResource(R.string.backup_folder_set)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    SettingRow(R.drawable.ic_cloud, stringResource(if (folder == null) R.string.backup_choose else R.string.backup_change), stringResource(R.string.backup_choose_body)) {
                        pickFolder.launch(null)
                    }
                    if (folder != null) {
                        Divider()
                        SettingRow(R.drawable.ic_check, stringResource(R.string.backup_now), stringResource(R.string.backup_now_body)) {
                            scope.launch {
                                val saved = withContext(Dispatchers.IO) { app.backup.runNow() }
                                toast(context, if (saved) R.string.backup_saved else R.string.backup_failed)
                                refresh++
                            }
                        }
                    }
                    Divider()
                    SettingRow(R.drawable.ic_lock, stringResource(R.string.backup_code), stringResource(R.string.backup_code_body)) {
                        scope.launch { code = withContext(Dispatchers.IO) { app.backup.code() } }
                    }
                    Divider()
                    SettingRow(R.drawable.ic_back, stringResource(R.string.backup_restore), stringResource(R.string.backup_restore_body)) {
                        pickBackup.launch(arrayOf("*/*"))
                    }
                }
            }

            SectionTitle(stringResource(R.string.settings_data))
            Panel {
                Column {
                    SettingRow(R.drawable.ic_home, stringResource(R.string.settings_accounts), stringResource(R.string.settings_accounts_body)) { onOpen(Page.Accounts) }
                    Divider()
                    SettingRow(R.drawable.ic_list, stringResource(R.string.settings_formats), stringResource(R.string.settings_formats_body)) { onOpen(Page.Formats) }
                }
            }

            SectionTitle(stringResource(R.string.settings_privacy))
            Panel {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(painterResource(R.drawable.ic_shield), null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.settings_privacy_body), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Text(
                stringResource(R.string.settings_version, appVersion(context)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
        }
    }

    code?.let { shown ->
        AlertDialog(
            onDismissRequest = { code = null },
            title = { Text(stringResource(R.string.backup_code)) },
            text = {
                Column {
                    Text(shown, style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace))
                    Text(stringResource(R.string.backup_code_warning), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Hisab backup code", shown))
                    toast(context, R.string.backup_code_copied)
                }) { Text(stringResource(R.string.action_copy)) }
            },
            dismissButton = { TextButton(onClick = { code = null }) { Text(stringResource(R.string.action_done)) } },
        )
    }

    restoreFile?.let { file ->
        RestoreDialog(onDismiss = { restoreFile = null }) { entered ->
            scope.launch {
                when (withContext(Dispatchers.IO) { app.backup.restore(file, entered) }) {
                    RestoreResult.Restored -> {
                        toast(context, R.string.restore_done)
                        activity?.restart()
                    }
                    RestoreResult.Rejected -> toast(context, R.string.restore_failed)
                    RestoreResult.Broken -> {
                        toast(context, R.string.restore_broken)
                        activity?.restart()
                    }
                }
            }
            restoreFile = null
        }
    }
}

@Composable
private fun RestoreDialog(onDismiss: () -> Unit, onRestore: (String) -> Unit) {
    var entered by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_restore)) },
        text = {
            Column {
                Text(stringResource(R.string.restore_warning), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = entered,
                    onValueChange = { entered = it },
                    label = { Text(stringResource(R.string.backup_code)) },
                    singleLine = true,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        },
        confirmButton = { TextButton(enabled = entered.count { it.isLetterOrDigit() } == 20, onClick = { onRestore(entered) }) { Text(stringResource(R.string.restore_action)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun SettingRow(@DrawableRes icon: Int, title: String, body: String, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Divider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

private fun toast(context: Context, message: Int) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

private fun appVersion(context: Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

fun Context.findActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun Activity.restart() {
    val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return
    startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    Runtime.getRuntime().exit(0)
}
