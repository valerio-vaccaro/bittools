# <img src="docs/images/icon.png" width="44" alt=""> BitTools

A Bitcoin toolbox for old and new Android phones and for payment terminals. It runs on Android 5 (API 21)
and newer and uses the [Bitcoin Development Kit](https://bitcoindevkit.org).

- **Watch-only wallets:** paste or scan a descriptor for mainnet, testnet3, testnet4 or signet. See the balance,
  the history and tables of used and unused addresses, including transactions in the mempool.
- **PSBT:** prepare transactions with one or more recipients, scanned from QR codes. Hand them to a hardware
  wallet as an animated QR code, a file or text.
- **Test mnemonics:** make words from coins, dice and cards with the methods of
  [TRMG](https://valerio-vaccaro.github.io/TRMG/), derive descriptors and addresses, generate BIP85 children.
  Enter 12 or 24 words with completion from the BIP39 list, find a missing last word, repair a wrong checksum.
- **Signing for test networks:** scan a PSBT, see it as a graph with the change recognised, and sign it with a test
  mnemonic.
- **Thermal printing:** addresses, address tables, descriptors, balances, PSBTs and mnemonics.

> **Do not use this app with real funds. It is experimental and made for testing and learning.**
> **The mnemonic tools, BIP85 included, are ONLY for testnet and signet. Do not use them with funds on mainnet.**

<img src="docs/images/home.png" width="200" alt="Home page"> <img src="docs/images/wallet.png" width="200" alt="A wallet on testnet4"> <img src="docs/images/psbt.png" width="200" alt="A PSBT with two recipients"> <img src="docs/images/sign.png" width="200" alt="Graph of a PSBT before signing"> <img src="docs/images/dice.png" width="200" alt="Making words with dice"> <img src="docs/images/print.png" width="200" alt="Preview of a printed address">

**[User guide](docs/README.md)** · [Privacy policy](PRIVACY.md) · Publishing on [F-Droid](fdroid/README.md) and [Google Play](play/README.md)

## Build

You need a JDK (17 or newer), the Android SDK with the NDK, and [rustup](https://rustup.rs).

```sh
./build.sh            # tests, lint and dist/bittools-release.apk
./build.sh install    # the same, then installs it over adb
```

The first run compiles BDK's native libraries, which takes about five minutes.

### Why BDK is built here

The official `bdk-android` package needs Android 7. On Android 5 its library does not load: it lacks the older
kind of symbol table (`DT_HASH`) and imports `__register_atfork` and `stderr`, which came with Android 6.
`scripts/build-bdk.sh` builds the same release, 3.2.1, for API 21 and checks the result for these three things.

## Tests

```sh
./gradlew testDebugUnitTest           # TRMG tables against the site, checksums, animated PSBTs, amounts, links
./gradlew connectedDebugAndroidTest   # BDK on a device: BIP85 vectors, addresses, PSBT signing, QR codes
```

## Code

| Folder | Content |
|---|---|
| `bdk/` | BDK's Kotlin bindings and, once built, its native libraries |
| `app/…/core` | TRMG, BIP39, BIP85, descriptors, wallet; no user interface |
| `app/…/data` | saved wallets, encrypted mnemonics, settings |
| `app/…/print` | tickets, QR codes, ESC/POS, printers |
| `app/…/ui` | screens, in Jetpack Compose |

Compose and AndroidX stay at the last versions that support Android 5, and ZXing at 3.3.3 for the same reason.

## License

MIT. BDK is MIT or Apache-2.0.
