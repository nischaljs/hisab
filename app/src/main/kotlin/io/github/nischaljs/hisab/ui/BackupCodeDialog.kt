package io.github.nischaljs.hisab.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.nischaljs.hisab.R

@Composable
fun BackupCodeDialog(code: String, onDone: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.backup_code)) },
        text = {
            Column {
                Text(stringResource(R.string.backup_code_warning), style = MaterialTheme.typography.bodyMedium)
                Text(
                    code,
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.backup_code_saved)) } },
        dismissButton = { TextButton(onClick = { copyCode(context, code) }) { Text(stringResource(R.string.action_copy)) } },
    )
}

private fun copyCode(context: Context, code: String) {
    val clip = ClipData.newPlainText("Hisab backup code", code).apply {
        description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    }
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
    Toast.makeText(context, R.string.backup_code_copied, Toast.LENGTH_SHORT).show()
}
