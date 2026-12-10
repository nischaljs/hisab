# Architecture

| Module | Kind | Job | Public surface |
|---|---|---|---|
| `parser` | Pure Kotlin (JVM) | Turns a message into a reading, learns templates | `parsePaisa` now; `read` and `learn` next |
| `ledger` | Android library | Owns all storage: encrypted database, accounts, entries, budgets, backup | `Entry` now; `Ledger` next |
| `app` | Android app | Receives SMS and notifications, wires them to the parser and ledger, draws screens | none |

Rules that shape the code:

- Money is a `Long` count of paisa. Each entry carries one currency code. Never a floating point number.
- Every entry is double-entry: its postings sum to zero. A balance is always a sum of postings, never a stored number.
- The parser has no Android or database dependency, so its tests run on the JVM.
- The app has no internet permission. Backups will go through the Android file picker (planned).
- The ledger will use SQLCipher directly with plain SQL (planned). No ORM or code generation.
- Screenshots are allowed on purpose.
- Dates and months show in Bikram Sambat by default (Settings can switch to AD). The ledger stores epoch millis; only labels and month boundaries follow the chosen calendar. The BS table in `app/.../calendar/BikramSambat.kt` covers BS 2000 to 2100.

Message flow: intake, then classify, learned template, generic reader, and finally a review card that asks the user once and saves a new template.
