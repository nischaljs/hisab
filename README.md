# Hisab

A private money tracker for Nepal. Hisab reads your bank SMS and wallet notifications on your phone, learns new bank formats from one confirmation, and keeps everything in an encrypted ledger that never leaves the device.

![How a payment becomes a ledger entry](docs/assets/how-it-works.gif)

## Design goals

- **No internet permission.** Hisab cannot send your data anywhere. CI fails if the permission ever appears.
- **Encrypted on the phone.** The ledger is encrypted with a key held in Android Keystore.
- **Learns, not hard-coded.** An unknown bank SMS is asked about once, then read automatically.
- **Light.** Nothing runs in the background until a message arrives.
- **Your backup, your Drive.** An encrypted file in a Drive folder you choose, opened only with your backup code.

## Download

[**Download the latest Hisab APK**](https://github.com/nischaljs/hisab/releases/latest/download/hisab.apk) (Android 8.0 or newer)

Each [release](https://github.com/nischaljs/hisab/releases) lists the APK's SHA-256 checksum. For automatic updates, add this repository in [Obtainium](https://github.com/ImranR98/Obtainium).

## Status

Early development. Dates show in AD for now. See [docs/architecture.md](docs/architecture.md).

## Build

Builds run in GitHub Actions. Every pull request uploads a signed test APK as the `hisab-debug-apk` artifact. A `v*` tag publishes a release.

## License

GPL-3.0. See [LICENSE](LICENSE).
