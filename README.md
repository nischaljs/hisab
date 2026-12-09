# Hisab

A private money tracker for Nepal. Hisab reads your bank SMS and wallet notifications on your phone, learns new bank formats from one confirmation, and keeps everything in an encrypted ledger that never leaves the device.

![How a payment becomes a ledger entry](docs/assets/how-it-works.gif)

## Design goals

- **No internet permission.** Hisab cannot send your data anywhere. CI fails if the permission ever appears.
- **Encrypted on the phone** (planned). The ledger is encrypted with a key held in Android Keystore.
- **Learns, not hard-coded** (planned). An unknown bank SMS is asked about once, then read automatically.
- **Light.** Nothing runs in the background until a message arrives.
- **Your backup, your Drive** (planned). An encrypted file in a Drive folder you choose. Google cannot read it.

## Status

Early development. See [docs/architecture.md](docs/architecture.md).

## Build

Builds run in GitHub Actions. Download `hisab-debug-apk` from a CI run and install it:

```sh
adb install -r app-debug.apk
```

## License

GPL-3.0. See [LICENSE](LICENSE).
