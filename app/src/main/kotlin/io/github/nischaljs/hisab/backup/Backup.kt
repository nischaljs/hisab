package io.github.nischaljs.hisab.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import io.github.nischaljs.hisab.ledger.Ledger
import java.io.File
import java.security.SecureRandom

private const val FILE_NAME = "Hisab backup.hisab"
private const val MIME = "application/octet-stream"
private const val CODE_ALPHABET = "ABCDEFGHJKMNPQRSTVWXYZ23456789"

enum class RestoreResult { Restored, Rejected, Broken }

class Backup(private val context: Context, private val ledgerProvider: () -> Ledger) {

    private val ledger get() = ledgerProvider()

    val folder: Uri? get() = ledger.setting("backup_folder")?.let(Uri::parse)
    val lastBackupAt: Long? get() = ledger.setting("backup_at")?.toLongOrNull()

    fun code(): String = ledger.setting("backup_code") ?: newCode().also { ledger.putSetting("backup_code", it) }

    fun useFolder(uri: Uri) {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        ledger.putSetting("backup_folder", uri.toString())
    }

    fun runNow(): Boolean {
        val tree = folder?.let { DocumentFile.fromTreeUri(context, it) } ?: return false
        val staging = File(context.cacheDir, "staging.hisab")
        return try {
            ledger.exportTo(staging, code())
            val target = tree.findFile(FILE_NAME) ?: tree.createFile(MIME, FILE_NAME) ?: return false
            context.contentResolver.openOutputStream(target.uri, "wt")?.use { out -> staging.inputStream().use { it.copyTo(out) } } ?: return false
            ledger.putSetting("backup_at", System.currentTimeMillis().toString())
            true
        } catch (e: Exception) {
            false
        } finally {
            staging.delete()
        }
    }

    fun restore(file: Uri, code: String): RestoreResult {
        val staging = File(context.cacheDir, "restore.hisab")
        try {
            val copied = runCatching {
                context.contentResolver.openInputStream(file)?.use { input -> staging.outputStream().use { input.copyTo(it) } }
            }.getOrNull()
            val cleanCode = code.uppercase().filter { it.isLetterOrDigit() }.chunked(4).joinToString("-")
            if (copied == null || !Ledger.canRestore(staging, cleanCode)) return RestoreResult.Rejected
            ledger.close()
            return if (runCatching { Ledger.restore(context, staging, cleanCode) }.isSuccess) RestoreResult.Restored else RestoreResult.Broken
        } finally {
            staging.delete()
        }
    }

    private fun newCode(): String {
        val random = SecureRandom()
        return (1..5).joinToString("-") { (1..4).map { CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)] }.joinToString("") }
    }
}
