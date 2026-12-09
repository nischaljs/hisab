# Hisab

Private, offline Android money tracker for Nepal. Kotlin, Jetpack Compose, SQLCipher.

## Rules

- Never name other expense-tracker apps anywhere in this repo: code, comments, docs, commits, PR text. CI enforces it.
- Code reads like careful human work: small modular functions, clear names, clean layout. Comments only when truly needed, one line, to the point.
- Never add the INTERNET permission. CI fails if it appears.
- Money is `Long` paisa. Never `Double` or `BigDecimal` in storage.
- Balances are computed from postings, never stored.
- `parser` stays pure Kotlin with no Android dependency.
- All database access lives inside `ledger`. The app never writes SQL.
- Do not build locally (the dev laptop is too slow). Push and let GitHub Actions build. Install with `adb install -r`.
- Work in vertical slices. A slice is done when its emulator end-to-end test passes.

## Layout

- `parser/` message reading and template learning
- `ledger/` encrypted storage and money rules
- `app/` Android entry points and screens
- `docs/` architecture and decisions
