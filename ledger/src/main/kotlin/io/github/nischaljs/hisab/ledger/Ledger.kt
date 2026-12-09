package io.github.nischaljs.hisab.ledger

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import net.zetetic.database.sqlcipher.SQLiteDatabase
import java.io.File

private const val OPENING_KEY = "equity:opening"

class Ledger private constructor(private val db: SQLiteDatabase) {

    private val version = MutableStateFlow(0)
    val changes: StateFlow<Int> = version.asStateFlow()

    fun markSeen(fingerprint: String, at: Long): Boolean = write {
        val seen = longs("SELECT COUNT(*) FROM fingerprints WHERE hash = ?", fingerprint).first() > 0
        if (!seen) db.insert("fingerprints", null, values("hash" to fingerprint, "seen_at" to at))
        !seen
    }

    fun templates(sender: String): List<String> =
        query("SELECT encoded FROM templates WHERE sender = ? ORDER BY id", sender) { getString(0) }

    fun saveTemplate(sender: String, encoded: String, at: Long) = write {
        db.insert("templates", null, values("sender" to sender, "encoded" to encoded, "created_at" to at))
    }

    fun queueReview(sender: String, body: String, receivedAt: Long): Long = write {
        db.insert("reviews", null, values("sender" to sender, "body" to body, "received_at" to receivedAt))
    }

    fun reviews(): List<Review> =
        query("SELECT id, sender, body, received_at FROM reviews ORDER BY received_at") {
            Review(getLong(0), getString(1), getString(2), getLong(3))
        }

    fun review(id: Long): Review? = reviews().firstOrNull { it.id == id }

    fun dropReview(id: Long) = write { db.delete("reviews", "id = ?", arrayOf(id.toString())) }

    fun account(kind: AccountKind, name: String, sourceKey: String): Long = write {
        longs("SELECT id FROM accounts WHERE source_key = ?", sourceKey).firstOrNull()
            ?: db.insert("accounts", null, values("kind" to kind.name, "name" to name, "source_key" to sourceKey))
    }

    fun record(occurredAt: Long, entry: Entry, note: String?): Long = write { insertEntry(occurredAt, entry, note, isOpening = false) }

    fun checkpoint(accountId: Long, at: Long, paisa: Long) = write {
        val isFirst = longs("SELECT COUNT(*) FROM checkpoints WHERE account_id = ?", accountId).first() == 0L
        db.insert("checkpoints", null, values("account_id" to accountId, "at" to at, "paisa" to paisa))
        if (isFirst) openAt(accountId, at, paisa)
    }

    fun balances(): List<Balance> =
        query(
            """SELECT a.id, a.kind, a.name, COALESCE(SUM(p.paisa), 0)
               FROM accounts a LEFT JOIN postings p ON p.account_id = a.id
               WHERE a.kind IN ('Asset', 'Liability')
               GROUP BY a.id ORDER BY a.name""",
        ) { Balance(getLong(0), AccountKind.valueOf(getString(1)), getString(2), getLong(3)) }

    fun recent(limit: Int): List<EntryLine> =
        query(
            """SELECT e.id, e.occurred_at, e.note, a.name, p.paisa
               FROM entries e
               JOIN postings p ON p.entry_id = e.id
               JOIN accounts a ON a.id = p.account_id
               WHERE a.kind IN ('Asset', 'Liability') AND e.is_opening = 0
               ORDER BY e.occurred_at DESC, e.id DESC LIMIT ?""",
            limit,
        ) { EntryLine(getLong(0), getLong(1), getString(2), getString(3), getLong(4)) }

    private fun openAt(accountId: Long, at: Long, reported: Long) {
        val computed = longs(
            """SELECT COALESCE(SUM(p.paisa), 0) FROM postings p JOIN entries e ON e.id = p.entry_id
               WHERE p.account_id = ? AND e.occurred_at <= ?""",
            accountId, at,
        ).first()
        val gap = reported - computed
        if (gap == 0L) return
        val opening = account(AccountKind.Equity, "Opening balance", OPENING_KEY)
        insertEntry(0, Entry("NPR", listOf(Posting(accountId, gap), Posting(opening, -gap))), "Opening balance", isOpening = true)
    }

    private fun insertEntry(occurredAt: Long, entry: Entry, note: String?, isOpening: Boolean): Long {
        val id = db.insert(
            "entries", null,
            values("occurred_at" to occurredAt, "currency" to entry.currency, "note" to note, "is_opening" to if (isOpening) 1 else 0),
        )
        entry.postings.forEach { db.insert("postings", null, values("entry_id" to id, "account_id" to it.accountId, "paisa" to it.paisa)) }
        return id
    }

    private fun <T> write(block: () -> T): T {
        db.beginTransaction()
        try {
            return block().also { db.setTransactionSuccessful() }
        } finally {
            db.endTransaction()
            if (!db.inTransaction()) version.value++
        }
    }

    private fun <T> query(sql: String, vararg args: Any, row: Cursor.() -> T): List<T> =
        db.rawQuery(sql, args.map(Any::toString).toTypedArray()).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.row()) }
        }

    private fun longs(sql: String, vararg args: Any): List<Long> = query(sql, *args) { getLong(0) }

    companion object {

        fun open(context: Context): Ledger {
            System.loadLibrary("sqlcipher")
            val file = context.getDatabasePath("ledger.db").apply { parentFile?.mkdirs() }
            val keyFile = File(context.noBackupFilesDir, "ledger.key")
            check(keyFile.exists() || !file.exists()) { "The ledger key is missing, so the ledger cannot be opened" }

            val key = DatabaseKey(keyFile).load()
            val rawKey = "x'" + key.joinToString("") { "%02X".format(it) } + "'"
            val db = SQLiteDatabase.openOrCreateDatabase(file, rawKey.toByteArray(), null, null)
            db.setForeignKeyConstraintsEnabled(true)
            migrate(db)
            return Ledger(db)
        }

        private fun migrate(db: SQLiteDatabase) {
            if (db.version == SCHEMA_VERSION) return
            db.beginTransaction()
            try {
                SCHEMA.forEach(db::execSQL)
                db.version = SCHEMA_VERSION
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }
}

private fun values(vararg pairs: Pair<String, Any?>) = ContentValues().apply {
    pairs.forEach { (key, value) ->
        when (value) {
            null -> putNull(key)
            is Long -> put(key, value)
            is Int -> put(key, value)
            is String -> put(key, value)
            else -> error("Unsupported column value for $key")
        }
    }
}
