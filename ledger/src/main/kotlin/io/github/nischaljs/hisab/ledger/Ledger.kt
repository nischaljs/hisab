package io.github.nischaljs.hisab.ledger

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import net.zetetic.database.sqlcipher.SQLiteDatabase
import java.io.File
import java.util.UUID

private const val DUPLICATE_WINDOW_MS = 10 * 60_000L
private const val SAME_SMS_WINDOW_MS = 2 * 60 * 1000L
private const val SAME_MONEY_WINDOW_MS = 10 * 60 * 1000L
private const val ENTRY_COLUMNS = """
    e.id, e.occurred_at, e.note, e.source,
    ma.id, ma.kind, ma.name, ma.source_key, m.paisa,
    ca.id, ca.kind, ca.name, ca.source_key,
    ta.id, ta.kind, ta.name, ta.source_key"""
private const val ENTRY_JOINS = """
    FROM entries e
    JOIN postings m ON m.entry_id = e.id
    JOIN accounts ma ON ma.id = m.account_id AND ma.kind IN ('Asset', 'Liability')
    LEFT JOIN postings c ON c.entry_id = e.id
        AND c.account_id IN (SELECT id FROM accounts WHERE kind IN ('Income', 'Expense'))
    LEFT JOIN accounts ca ON ca.id = c.account_id
    LEFT JOIN postings t ON t.entry_id = e.id AND c.account_id IS NULL AND t.account_id = (
        SELECT p.account_id FROM postings p JOIN accounts pa ON pa.id = p.account_id
        WHERE p.entry_id = e.id AND p.paisa > 0 AND pa.kind IN ('Asset', 'Liability') LIMIT 1)
    LEFT JOIN accounts ta ON ta.id = t.account_id"""
private const val OPENING_SOURCE = "opening"
private const val ADJUSTMENT = "adjustment"
private const val ENTRY_FILTER = "e.source NOT IN ('opening', 'adjustment') AND (c.account_id IS NOT NULL OR m.paisa < 0)"

class Ledger private constructor(private val db: SQLiteDatabase) {

    private val version = MutableStateFlow(0)
    val changes: StateFlow<Int> = version.asStateFlow()

    fun markSeen(fingerprint: String, at: Long): Boolean = write {
        val seen = count(
            "SELECT COUNT(*) FROM fingerprints WHERE hash = ? AND seen_at BETWEEN ? AND ?",
            fingerprint, at - DUPLICATE_WINDOW_MS, at + DUPLICATE_WINDOW_MS,
        ) > 0
        if (!seen) db.insert("fingerprints", null, values("hash" to fingerprint, "seen_at" to at))
        !seen
    }

    fun templates(sender: String): List<String> =
        query("SELECT encoded FROM templates WHERE sender = ? ORDER BY id DESC", sender) { getString(0) }

    fun saveTemplate(sender: String, encoded: String, at: Long) = write {
        db.insert("templates", null, values("sender" to sender, "encoded" to encoded, "created_at" to at))
    }

    fun learnedFormats(): List<LearnedFormat> =
        query("SELECT id, sender, created_at FROM templates ORDER BY created_at DESC") {
            LearnedFormat(getLong(0), getString(1), getLong(2))
        }

    fun forgetFormat(id: Long) = write { db.delete("templates", "id = ?", arrayOf(id.toString())) }

    fun decideSource(sender: String, isMoney: Boolean, accountId: Long? = null) = write {
        db.insertWithOnConflict(
            "sources", null,
            values("sender" to sender, "is_money" to if (isMoney) 1 else 0, "account_id" to accountId),
            SQLiteDatabase.CONFLICT_REPLACE,
        )
        if (!isMoney) db.delete("reviews", "sender = ?", arrayOf(sender))
    }

    fun source(sender: String): Source? =
        query("SELECT sender, is_money, account_id FROM sources WHERE sender = ?", sender) { source() }.firstOrNull()

    fun sources(): List<Source> = query("SELECT sender, is_money, account_id FROM sources ORDER BY sender") { source() }

    fun undecidedSenders(): List<UndecidedSender> =
        query(
            """SELECT r.sender, COUNT(*), (SELECT x.body FROM reviews x WHERE x.sender = r.sender ORDER BY x.received_at DESC LIMIT 1)
               FROM reviews r LEFT JOIN sources s ON s.sender = r.sender
               WHERE s.sender IS NULL GROUP BY r.sender ORDER BY COUNT(*) DESC""",
        ) { UndecidedSender(getString(0), getInt(1), getString(2)) }

    fun setting(name: String): String? = query("SELECT value FROM settings WHERE name = ?", name) { getString(0) }.firstOrNull()

    fun putSetting(name: String, value: String) = write {
        db.insertWithOnConflict("settings", null, values("name" to name, "value" to value), SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun queueReview(sender: String, body: String, receivedAt: Long): Long = write {
        db.insert("reviews", null, values("sender" to sender, "body" to body, "received_at" to receivedAt))
    }

    fun reviewCountFrom(sender: String): Int =
        query("SELECT COUNT(*) FROM reviews WHERE sender = ?", sender) { getInt(0) }.first()

    fun reviews(): List<Review> =
        query("SELECT id, sender, body, received_at FROM reviews ORDER BY received_at DESC") {
            Review(getLong(0), getString(1), getString(2), getLong(3))
        }

    fun reviewsFromMoneySources(): List<Review> =
        query(
            """SELECT r.id, r.sender, r.body, r.received_at FROM reviews r JOIN sources s ON s.sender = r.sender
               WHERE s.is_money = 1 ORDER BY r.received_at DESC""",
        ) { Review(getLong(0), getString(1), getString(2), getLong(3)) }

    fun entryCount(): Long = count("SELECT COUNT(*) FROM entries WHERE source = 'sms'")

    fun dropReview(id: Long): Boolean = write { db.delete("reviews", "id = ?", arrayOf(id.toString())) > 0 }

    fun <T> atomically(block: Ledger.() -> T): T = write { block() }

    fun removeSetting(name: String) = write { db.delete("settings", "name = ?", arrayOf(name)) }

    fun account(kind: AccountKind, name: String, key: String): Account = write {
        accountByKey(key) ?: run {
            db.insert("accounts", null, values("kind" to kind.name, "name" to name, "source_key" to key))
            accountByKey(key)!!
        }
    }

    fun accountById(id: Long): Account? =
        query("SELECT id, kind, name, source_key FROM accounts WHERE id = ?", id) { account(0) }.firstOrNull()

    // The sender's account with the most entries, for linking a payment network to it.
    fun busiestAccountOf(sender: String): Account? =
        query(
            """SELECT a.id, a.kind, a.name, a.source_key FROM accounts a LEFT JOIN postings p ON p.account_id = a.id
               WHERE a.source_key LIKE ? ESCAPE '\' GROUP BY a.id ORDER BY COUNT(p.entry_id) DESC LIMIT 1""",
            "sms:" + sender.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + ":%",
        ) { account(0) }.firstOrNull()

    fun accountByKey(key: String): Account? =
        query("SELECT id, kind, name, source_key FROM accounts WHERE source_key = ?", key) { account(0) }.firstOrNull()

    fun categories(kind: AccountKind): List<Account> =
        query("SELECT id, kind, name, source_key FROM accounts WHERE kind = ? ORDER BY id", kind.name) { account(0) }

    fun moneyAccounts(): List<Account> =
        query("SELECT id, kind, name, source_key FROM accounts WHERE kind IN ('Asset', 'Liability') ORDER BY id") { account(0) }

    fun rename(accountId: Long, name: String) = write {
        db.update("accounts", values("name" to name.trim()), "id = ?", arrayOf(accountId.toString()))
    }

    fun record(occurredAt: Long, entry: Entry, note: String?, source: String): Long = write {
        val id = insertEntry(occurredAt, entry, note, source)
        entry.postings.forEach { reanchor(it.accountId) }
        id
    }

    fun delete(entryId: Long) = write {
        val touched = query("SELECT account_id FROM postings WHERE entry_id = ?", entryId) { getLong(0) }
        db.delete("entries", "id = ?", arrayOf(entryId.toString()))
        touched.forEach(::reanchor)
    }

    fun setNote(entryId: Long, note: String?) = write {
        db.update("entries", values("note" to note?.trim()?.ifEmpty { null }), "id = ?", arrayOf(entryId.toString()))
    }

    fun setCategory(entryId: Long, categoryId: Long) = write {
        db.execSQL(
            """UPDATE postings SET account_id = ? WHERE entry_id = ?
               AND account_id IN (SELECT id FROM accounts WHERE kind IN ('Income', 'Expense'))""",
            arrayOf<Any>(categoryId, entryId),
        )
    }

    // Null when a category of the same kind already has this name.
    fun addCategory(kind: AccountKind, name: String): Account? = write {
        val clean = name.trim()
        if (clean.isEmpty() || categoryNamed(kind, clean, exceptId = null)) return@write null
        account(kind, clean, "$OWN_CATEGORY_PREFIX${UUID.randomUUID()}")
    }

    fun renameCategory(id: Long, name: String): Boolean = write {
        val category = accountById(id) ?: return@write false
        val clean = name.trim()
        if (clean.isEmpty() || categoryNamed(category.kind, clean, exceptId = id)) return@write false
        db.update("accounts", values("name" to clean), "id = ?", arrayOf(id.toString())) > 0
    }

    fun categoryUseCounts(): Map<Long, Long> =
        query(
            """SELECT a.id, COUNT(p.entry_id) FROM accounts a LEFT JOIN postings p ON p.account_id = a.id
               WHERE a.kind IN ('Income', 'Expense') GROUP BY a.id""",
        ) { getLong(0) to getLong(1) }.toMap()

    // Entries and payee rules move to moveTo; the removed category's budget is dropped.
    fun removeCategory(id: Long, moveTo: Long?): Boolean = write {
        val category = accountById(id) ?: return@write false
        if (!category.canBeRemoved) return@write false
        val used = count("SELECT COUNT(*) FROM postings WHERE account_id = ?", id) > 0
        val target = moveTo?.let(::accountById)
        if (target != null && (target.kind != category.kind || target.id == id)) return@write false
        if (used && target == null) return@write false
        if (target != null) {
            db.execSQL("UPDATE postings SET account_id = ? WHERE account_id = ?", arrayOf<Any>(target.id, id))
            db.execSQL("UPDATE merchant_rules SET account_id = ? WHERE account_id = ?", arrayOf<Any>(target.id, id))
        } else {
            db.delete("merchant_rules", "account_id = ?", arrayOf(id.toString()))
        }
        db.delete("budgets", "account_id = ?", arrayOf(id.toString()))
        db.delete("accounts", "id = ?", arrayOf(id.toString())) > 0
    }

    private fun categoryNamed(kind: AccountKind, name: String, exceptId: Long?): Boolean =
        count("SELECT COUNT(*) FROM accounts WHERE kind = ? AND name = ? COLLATE NOCASE AND id != ?", kind.name, name, exceptId ?: -1) > 0

    // The SMS entry saved for this money movement, found by time and amount, since entries do not keep the SMS text.
    fun smsEntryNear(at: Long, accountPaisa: Long): Long? =
        query(
            """SELECT e.id FROM entries e JOIN postings p ON p.entry_id = e.id JOIN accounts a ON a.id = p.account_id
               WHERE e.source = 'sms' AND a.kind IN ('Asset', 'Liability') AND p.paisa = ? AND e.occurred_at BETWEEN ? AND ?
               ORDER BY ABS(e.occurred_at - ?) LIMIT 1""",
            accountPaisa, at - SAME_SMS_WINDOW_MS, at + SAME_SMS_WINDOW_MS, at,
        ) { getLong(0) }.firstOrNull()

    // Fills what newer reading rules know; a category the user picked is never replaced.
    fun reviseSmsEntry(entryId: Long, note: String?, counterAccountId: Long?) = write {
        note?.let { db.execSQL("UPDATE entries SET note = ? WHERE id = ? AND note IS NULL", arrayOf<Any>(it, entryId)) }
        counterAccountId?.let {
            replaceDefaultCategory(entryId, it)
            reanchor(it)
        }
    }

    // A wallet's own message, already saved as income or spending, is the same money as the bank's transfer.
    fun walletEntryNear(walletAccountId: Long, at: Long, paisa: Long): Long? =
        query(
            """SELECT e.id FROM entries e JOIN postings w ON w.entry_id = e.id AND w.account_id = ? AND w.paisa = ?
               JOIN postings c ON c.entry_id = e.id JOIN accounts ca ON ca.id = c.account_id AND ca.kind IN ('Income', 'Expense')
               WHERE e.occurred_at BETWEEN ? AND ? ORDER BY ABS(e.occurred_at - ?) LIMIT 1""",
            walletAccountId, paisa, at - SAME_MONEY_WINDOW_MS, at + SAME_MONEY_WINDOW_MS, at,
        ) { getLong(0) }.firstOrNull()

    // The bank's transfer into a wallet, already saved, is the same money as the wallet's own "loaded" message.
    fun transferInto(walletAccountId: Long, at: Long, paisa: Long): Long? =
        query(
            """SELECT e.id FROM entries e JOIN postings w ON w.entry_id = e.id AND w.account_id = ? AND w.paisa = ?
               JOIN postings b ON b.entry_id = e.id AND b.account_id != w.account_id JOIN accounts ba ON ba.id = b.account_id AND ba.kind IN ('Asset', 'Liability')
               WHERE e.occurred_at BETWEEN ? AND ? LIMIT 1""",
            walletAccountId, paisa, at - SAME_MONEY_WINDOW_MS, at + SAME_MONEY_WINDOW_MS,
        ) { getLong(0) }.firstOrNull()

    // Turns that wallet entry into the transfer with the bank, so the money is counted once.
    fun makeTransferFrom(entryId: Long, bankAccountId: Long) = write {
        db.execSQL(
            """UPDATE postings SET account_id = ? WHERE entry_id = ?
               AND account_id IN (SELECT id FROM accounts WHERE kind IN ('Income', 'Expense'))
               AND NOT EXISTS (SELECT 1 FROM postings WHERE entry_id = ? AND account_id = ?)""",
            arrayOf<Any>(bankAccountId, entryId, entryId, bankAccountId),
        )
        reanchor(bankAccountId)
    }

    // A category picked for one payee also sorts that payee's entries still waiting in "Other".
    fun categorizeSamePayee(note: String, categoryId: Long) = write {
        query("SELECT id FROM entries WHERE note = ? COLLATE NOCASE", note) { getLong(0) }.forEach { replaceDefaultCategory(it, categoryId) }
    }

    // Only the default of the same kind is replaced, so a spending pick never lands on income.
    private fun replaceDefaultCategory(entryId: Long, accountId: Long) {
        val kind = accountById(accountId)?.kind ?: return
        val defaults = when (kind) {
            AccountKind.Expense -> listOf(OTHER_SPENDING)
            AccountKind.Income -> listOf(OTHER_INCOME)
            else -> listOf(OTHER_SPENDING, OTHER_INCOME)
        }
        db.execSQL(
            """UPDATE postings SET account_id = ? WHERE entry_id = ?
               AND account_id IN (SELECT id FROM accounts WHERE source_key IN (${defaults.joinToString { "?" }}))
               AND NOT EXISTS (SELECT 1 FROM postings WHERE entry_id = ? AND account_id = ?)""",
            arrayOf<Any>(accountId, entryId, *defaults.toTypedArray(), entryId, accountId),
        )
    }

    fun categoryFor(party: String): Long? =
        query("SELECT account_id FROM merchant_rules WHERE party = ?", party.normalizedParty()) { getLong(0) }.firstOrNull()

    fun rememberCategory(party: String, categoryId: Long) = write {
        db.insertWithOnConflict(
            "merchant_rules", null,
            values("party" to party.normalizedParty(), "account_id" to categoryId),
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun checkpoint(accountId: Long, at: Long, paisa: Long) = write {
        db.insert("checkpoints", null, values("account_id" to accountId, "at" to at, "paisa" to paisa, "manual" to 0))
        reanchor(accountId)
    }

    fun setBalance(accountId: Long, paisa: Long, at: Long = System.currentTimeMillis()) = write {
        db.insert("checkpoints", null, values("account_id" to accountId, "at" to at, "paisa" to paisa, "manual" to 1))
        reanchor(accountId)
    }

    fun balances(): List<Balance> =
        query(
            """SELECT a.id, a.kind, a.name, a.source_key, COALESCE(SUM(p.paisa), 0),
                   (SELECT k.paisa FROM checkpoints k WHERE k.account_id = a.id AND k.manual = 0 ORDER BY k.at DESC LIMIT 1)
               FROM accounts a LEFT JOIN postings p ON p.account_id = a.id
               WHERE a.kind IN ('Asset', 'Liability')
               GROUP BY a.id ORDER BY a.id""",
        ) { Balance(account(0), getLong(4), if (isNull(5)) null else getLong(5)) }

    fun entries(period: Period, limit: Int = 500, search: String? = null): List<EntryLine> {
        val like = search?.trim()?.takeIf { it.isNotEmpty() }?.let { "%$it%" }
        val searchSql = if (like == null) "" else "AND (e.note LIKE ? OR ca.name LIKE ? OR ma.name LIKE ?)"
        val args = listOfNotNull<Any>(period.from, period.until) + (if (like == null) emptyList() else listOf(like, like, like)) + limit
        return query(
            """SELECT $ENTRY_COLUMNS $ENTRY_JOINS
               WHERE $ENTRY_FILTER AND e.occurred_at >= ? AND e.occurred_at < ? $searchSql
               ORDER BY e.occurred_at DESC, e.id DESC LIMIT ?""",
            *args.toTypedArray(),
        ) { entryLine() }
    }

    fun allEntriesOldestFirst(): List<EntryLine> =
        query("SELECT $ENTRY_COLUMNS $ENTRY_JOINS WHERE $ENTRY_FILTER ORDER BY e.occurred_at, e.id") { entryLine() }

    fun entry(entryId: Long): EntryLine? =
        query("SELECT $ENTRY_COLUMNS $ENTRY_JOINS WHERE $ENTRY_FILTER AND e.id = ?", entryId) { entryLine() }.firstOrNull()

    // Net per category, so refunds lower spending; a category refunded more than it spent comes out negative.
    fun totals(kind: AccountKind, period: Period): List<CategoryTotal> {
        val sign = if (kind == AccountKind.Income) -1 else 1
        return query(
            """SELECT a.id, a.kind, a.name, a.source_key, ? * SUM(p.paisa) AS net
               FROM postings p JOIN entries e ON e.id = p.entry_id JOIN accounts a ON a.id = p.account_id
               WHERE a.kind = ? AND e.occurred_at >= ? AND e.occurred_at < ?
               GROUP BY a.id ORDER BY net DESC""",
            sign, kind.name, period.from, period.until,
        ) { CategoryTotal(account(0), getLong(4)) }
    }

    fun budgets(period: Period): List<Budget> {
        val spent = totals(AccountKind.Expense, period).associate { it.category.id to it.paisa.coerceAtLeast(0) }
        return query(
            """SELECT a.id, a.kind, a.name, a.source_key, b.monthly_paisa
               FROM budgets b JOIN accounts a ON a.id = b.account_id ORDER BY a.id""",
        ) { account(0) to getLong(4) }
            .map { (category, limit) -> Budget(category, limit, spent[category.id] ?: 0) }
    }

    fun setBudget(categoryId: Long, monthlyPaisa: Long?) = write {
        if (monthlyPaisa == null || monthlyPaisa <= 0) {
            db.delete("budgets", "account_id = ?", arrayOf(categoryId.toString()))
        } else {
            db.insertWithOnConflict("budgets", null, values("account_id" to categoryId, "monthly_paisa" to monthlyPaisa), SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun exportTo(target: File, code: String) {
        target.delete()
        db.rawExecSQL("ATTACH DATABASE ? AS backup KEY ?", target.absolutePath, code)
        try {
            db.rawExecSQL("SELECT sqlcipher_export('backup')")
            db.rawExecSQL("PRAGMA backup.user_version = $SCHEMA_VERSION")
        } finally {
            db.rawExecSQL("DETACH DATABASE backup")
        }
    }

    fun close() = db.close()

    // Rebuilt after every change: the oldest checkpoint sets the opening, each later typed balance adds a correction.
    private fun reanchor(accountId: Long) {
        val anchors = query("SELECT at, paisa, manual FROM checkpoints WHERE account_id = ? ORDER BY at", accountId) {
            Triple(getLong(0), getLong(1), getInt(2) == 1)
        }
        if (anchors.isEmpty()) return
        db.execSQL(
            "DELETE FROM entries WHERE source IN (?, ?) AND id IN (SELECT entry_id FROM postings WHERE account_id = ?)",
            arrayOf<Any>(OPENING_SOURCE, ADJUSTMENT, accountId),
        )
        val (oldestAt, oldestPaisa) = anchors.first()
        val opening = oldestPaisa - balanceAt(accountId, oldestAt)
        if (opening != 0L) insertEntry(0, adjustment(accountId, opening), "Opening balance", OPENING_SOURCE)
        anchors.drop(1).filter { it.third }.forEach { (at, paisa) ->
            val gap = paisa - balanceAt(accountId, at)
            if (gap != 0L) insertEntry(at, adjustment(accountId, gap), "Balance correction", ADJUSTMENT)
        }
    }

    private fun Cursor.source() = Source(getString(0), getInt(1) == 1, if (isNull(2)) null else getLong(2))

    private fun adjustment(accountId: Long, gap: Long): Entry {
        val opening = account(AccountKind.Equity, "Opening balance", OPENING)
        return Entry("NPR", listOf(Posting(accountId, gap), Posting(opening.id, -gap)))
    }

    private fun insertEntry(occurredAt: Long, entry: Entry, note: String?, source: String): Long {
        val id = db.insert("entries", null, values("occurred_at" to occurredAt, "currency" to entry.currency, "note" to note, "source" to source))
        entry.postings.forEach { db.insert("postings", null, values("entry_id" to id, "account_id" to it.accountId, "paisa" to it.paisa)) }
        return id
    }

    private fun balanceAt(accountId: Long, at: Long): Long = count(
        """SELECT COALESCE(SUM(p.paisa), 0) FROM postings p JOIN entries e ON e.id = p.entry_id
           WHERE p.account_id = ? AND e.occurred_at <= ?""",
        accountId, at,
    )

    private fun Cursor.account(start: Int) =
        Account(getLong(start), AccountKind.valueOf(getString(start + 1)), getString(start + 2), getString(start + 3))

    private fun Cursor.entryLine() = EntryLine(
        entryId = getLong(0),
        occurredAt = getLong(1),
        note = getString(2),
        source = getString(3),
        moneyAccount = account(4),
        paisa = getLong(8),
        category = if (isNull(9)) null else account(9),
        transferTo = if (isNull(13)) null else account(13),
    )

    private fun <T> write(block: () -> T): T {
        db.beginTransaction()
        try {
            return block().also { db.setTransactionSuccessful() }
        } finally {
            db.endTransaction()
            if (!db.inTransaction()) version.update { it + 1 }
        }
    }

    private fun <T> query(sql: String, vararg args: Any, row: Cursor.() -> T): List<T> =
        db.rawQuery(sql, args.map(Any::toString).toTypedArray()).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.row()) }
        }

    private fun count(sql: String, vararg args: Any): Long = query(sql, *args) { getLong(0) }.first()

    companion object {

        fun open(context: Context): Ledger {
            System.loadLibrary("sqlcipher")
            val file = databaseFile(context)
            val keyFile = keyFile(context)
            check(keyFile.exists() || !file.exists()) { "The ledger key is missing, so the ledger cannot be opened" }

            val db = SQLiteDatabase.openOrCreateDatabase(file, rawKey(keyFile), null, null)
            db.setForeignKeyConstraintsEnabled(true)
            migrate(db)
            return Ledger(db)
        }

        fun canRestore(source: File, code: String): Boolean = runCatching {
            System.loadLibrary("sqlcipher")
            SQLiteDatabase.openDatabase(source.absolutePath, code, null, SQLiteDatabase.OPEN_READONLY, null, null).use {
                it.version in 1..SCHEMA_VERSION
            }
        }.getOrDefault(false)

        fun restore(context: Context, source: File, code: String) {
            System.loadLibrary("sqlcipher")
            val target = databaseFile(context)
            val incoming = File(target.parentFile, "ledger-restore.db").also { SQLiteDatabase.deleteDatabase(it) }
            SQLiteDatabase.openOrCreateDatabase(incoming, rawKey(keyFile(context)), null, null).use { fresh ->
                fresh.rawExecSQL("ATTACH DATABASE ? AS backup KEY ?", source.absolutePath, code)
                val backupVersion = try {
                    fresh.rawExecSQL("SELECT sqlcipher_export('main', 'backup')")
                    fresh.rawQuery("PRAGMA backup.user_version", arrayOf<String>()).use { it.moveToFirst(); it.getInt(0) }
                } finally {
                    fresh.rawExecSQL("DETACH DATABASE backup")
                }
                fresh.version = backupVersion
            }
            listOf("-journal", "-wal", "-shm").forEach { File(target.path + it).delete() }
            check(incoming.renameTo(target)) { "Could not move the restored ledger into place" }
        }

        private fun databaseFile(context: Context) = context.getDatabasePath("ledger.db").apply { parentFile?.mkdirs() }

        private fun keyFile(context: Context) = File(context.noBackupFilesDir, "ledger.key")

        private fun rawKey(keyFile: File): ByteArray {
            val key = DatabaseKey(keyFile).load()
            return ("x'" + key.joinToString("") { "%02X".format(it) } + "'").toByteArray()
        }

        private fun migrate(db: SQLiteDatabase) {
            if (db.version == SCHEMA_VERSION) return
            check(db.version < SCHEMA_VERSION) { "This ledger was made by a newer Hisab" }
            db.beginTransaction()
            try {
                if (db.version == 0) {
                    V1_SCHEMA.forEach(db::execSQL)
                    SEED_ACCOUNTS.forEach { db.insert("accounts", null, values("kind" to it.kind.name, "name" to it.name, "source_key" to it.key)) }
                    db.version = 1
                }
                MIGRATIONS.drop(db.version - 1).forEach { step -> step.forEach(db::execSQL) }
                db.version = SCHEMA_VERSION
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }
}

private fun String.normalizedParty() = trim().uppercase().replace(Regex("""\s+"""), " ")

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
