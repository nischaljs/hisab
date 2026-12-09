package io.github.nischaljs.hisab.ledger

internal const val SCHEMA_VERSION = 2

internal val V1_SCHEMA = listOf(
    """CREATE TABLE accounts(
        id INTEGER PRIMARY KEY,
        kind TEXT NOT NULL,
        name TEXT NOT NULL,
        source_key TEXT NOT NULL UNIQUE
    )""",
    """CREATE TABLE entries(
        id INTEGER PRIMARY KEY,
        occurred_at INTEGER NOT NULL,
        currency TEXT NOT NULL,
        note TEXT,
        source TEXT NOT NULL
    )""",
    "CREATE INDEX entries_by_time ON entries(occurred_at)",
    """CREATE TABLE postings(
        entry_id INTEGER NOT NULL REFERENCES entries(id) ON DELETE CASCADE,
        account_id INTEGER NOT NULL REFERENCES accounts(id),
        paisa INTEGER NOT NULL,
        PRIMARY KEY(entry_id, account_id)
    )""",
    "CREATE INDEX postings_by_account ON postings(account_id)",
    """CREATE TABLE checkpoints(
        account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
        at INTEGER NOT NULL,
        paisa INTEGER NOT NULL
    )""",
    "CREATE INDEX checkpoints_by_account ON checkpoints(account_id, at)",
    """CREATE TABLE templates(
        id INTEGER PRIMARY KEY,
        sender TEXT NOT NULL,
        encoded TEXT NOT NULL,
        created_at INTEGER NOT NULL
    )""",
    "CREATE INDEX templates_by_sender ON templates(sender)",
    """CREATE TABLE reviews(
        id INTEGER PRIMARY KEY,
        sender TEXT NOT NULL,
        body TEXT NOT NULL,
        received_at INTEGER NOT NULL
    )""",
    "CREATE TABLE fingerprints(hash TEXT NOT NULL, seen_at INTEGER NOT NULL)",
    "CREATE INDEX fingerprints_by_hash ON fingerprints(hash)",
    """CREATE TABLE merchant_rules(
        party TEXT PRIMARY KEY,
        account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE
    )""",
    "CREATE TABLE ignored_senders(sender TEXT PRIMARY KEY)",
    "CREATE TABLE settings(name TEXT PRIMARY KEY, value TEXT NOT NULL)",
    """CREATE TABLE budgets(
        account_id INTEGER PRIMARY KEY REFERENCES accounts(id) ON DELETE CASCADE,
        monthly_paisa INTEGER NOT NULL
    )""",
)

// MIGRATIONS[n] upgrades version n + 1 to n + 2.
internal val MIGRATIONS = listOf(
    listOf(
        "ALTER TABLE checkpoints ADD COLUMN manual INTEGER NOT NULL DEFAULT 0",
        """CREATE TABLE sources(
            sender TEXT PRIMARY KEY,
            is_money INTEGER NOT NULL,
            account_id INTEGER REFERENCES accounts(id) ON DELETE SET NULL
        )""",
        "INSERT INTO sources(sender, is_money) SELECT sender, 0 FROM ignored_senders",
        "INSERT OR IGNORE INTO sources(sender, is_money) SELECT DISTINCT sender, 1 FROM templates",
        "DROP TABLE ignored_senders",
    ),
)

internal data class Seed(val kind: AccountKind, val key: String, val name: String)

internal val SEED_ACCOUNTS = listOf(
    Seed(AccountKind.Asset, "cash", "Cash"),
    Seed(AccountKind.Expense, "category:food", "Food & dining"),
    Seed(AccountKind.Expense, "category:groceries", "Groceries"),
    Seed(AccountKind.Expense, "category:transport", "Transport"),
    Seed(AccountKind.Expense, "category:shopping", "Shopping"),
    Seed(AccountKind.Expense, "category:bills", "Bills & utilities"),
    Seed(AccountKind.Expense, "category:rent", "Rent"),
    Seed(AccountKind.Expense, "category:health", "Health"),
    Seed(AccountKind.Expense, "category:education", "Education"),
    Seed(AccountKind.Expense, "category:fun", "Entertainment"),
    Seed(AccountKind.Expense, "category:family", "Family & gifts"),
    Seed(AccountKind.Expense, OTHER_SPENDING, "Other spending"),
    Seed(AccountKind.Income, "category:salary", "Salary"),
    Seed(AccountKind.Income, OTHER_INCOME, "Other income"),
)

const val OTHER_SPENDING = "category:other"
const val OTHER_INCOME = "category:income-other"
const val CASH = "cash"
internal const val OPENING = "equity:opening"
