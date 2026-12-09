package io.github.nischaljs.hisab.ledger

internal const val SCHEMA_VERSION = 1

internal val SCHEMA = listOf(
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
        is_opening INTEGER NOT NULL DEFAULT 0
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
        account_id INTEGER NOT NULL REFERENCES accounts(id),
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
    "CREATE TABLE fingerprints(hash TEXT PRIMARY KEY, seen_at INTEGER NOT NULL)",
)
