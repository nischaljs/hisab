package io.github.nischaljs.hisab.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import io.github.nischaljs.hisab.ledger.Ledger
import java.io.File
import java.security.SecureRandom

private const val FILE_NAME = "Hisab backup.hisab"
private const val NEW_FILE_NAME = "Hisab backup (saving).hisab"
private const val MIME = "application/octet-stream"
private const val CODE_ALPHABET = "ABCDEFGHJKMNPQRSTVWXYZ23456789"
private const val FOLDER = "backup_folder"
private const val LAST_BACKUP = "backup_at"
private const val CODE = "backup_code"

enum class RestoreResult { Restored, Rejected, Broken }

class Backup(private val context: Context, private val ledgerProvider: () -> Ledger) {

    private val ledger get() = ledgerProvider()

    val folder: Uri? get() = ledger.setting(FOLDER)?.let(Uri::parse)
    val lastBackupAt: Long? get() = ledger.setting(LAST_BACKUP)?.toLongOrNull()

    fun code(): String = ledger.setting(CODE) ?: newCode().also { ledger.putSetting(CODE, it) }

    fun useFolder(uri: Uri) {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        ledger.putSetting(FOLDER, uri.toString())
    }

    // The old backup is replaced only after the new one is fully written.
    @Synchronized
    fun runNow(): Boolean {
        val tree = folder?.let { DocumentFile.fromTreeUri(context, it) } ?: return false
        val staging = File(context.cacheDir, "staging.hisab")
        return try {
            ledger.exportTo(staging, code())
            tree.findFile(NEW_FILE_NAME)?.delete()
            val fresh = tree.createFile(MIME, NEW_FILE_NAME) ?: return false
            context.contentResolver.openOutputStream(fresh.uri, "w")?.use { out -> staging.inputStream().use { it.copyTo(out) } } ?: return false
            tree.findFile(FILE_NAME)?.delete()
            fresh.renameTo(FILE_NAME)
            ledger.putSetting(LAST_BACKUP, System.currentTimeMillis().toString())
            true
        } catch (e: Exception) {
            Log.w("HisabBackup", "Backup failed", e)
            false
        } finally {
            staging.delete()
        }
    }

    @Synchronized
    fun restore(file: Uri, code: String): RestoreResult {
        val staging = File(context.cacheDir, "restore.hisab")
        try {
            val copied = runCatching {
                context.contentResolver.openInputStream(file)?.use { input -> staging.outputStream().use { input.copyTo(it) } }
            }.getOrNull()
            val cleanCode = code.uppercase().filter { it.isLetterOrDigit() }.chunked(4).joinToString("-")
            if (copied == null || !Ledger.canRestore(staging, cleanCode)) return RestoreResult.Rejected
            ledger.close()
            val restored = runCatching {
                Ledger.restore(context, staging, cleanCode)
                forgetOldPhoneFolder()
            }
            return if (restored.isSuccess) RestoreResult.Restored else RestoreResult.Broken
        } finally {
            staging.delete()
        }
    }

    private fun forgetOldPhoneFolder() {
        val restored = Ledger.open(context)
        try {
            restored.removeSetting(FOLDER)
            restored.removeSetting(LAST_BACKUP)
        } finally {
            restored.close()
        }
    }

    private fun newCode(): String {
        val random = SecureRandom()
        return (1..5).joinToString("-") { (1..4).map { CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)] }.joinToString("") }
    }
}
