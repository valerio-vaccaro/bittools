# Publishing on Google Play

Store texts, icon, screenshots and the feature graphic are the ones in `fastlane/metadata/android/en-US/`,
shared with F-Droid.

## The signing key

Google Play takes a signed `.aab` file. Create a key once and keep a backup of it outside this folder:

```sh
keytool -genkeypair -v -keystore ~/bittools-upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
```

The same key signs the APKs on GitHub. If you lose it, users of those APKs can no longer update.

**On GitHub** add three secrets under *Settings > Secrets and variables > Actions*:

| Secret | Value |
|---|---|
| `KEYSTORE_BASE64` | output of `base64 -w0 ~/bittools-upload.jks` |
| `KEYSTORE_PASSWORD` | the password of the key store |
| `KEY_ALIAS` | `upload` |

The workflow then builds signed APKs. For a tag such as `v0.0.1` it also builds the bundle, which you find as
*bittools-aab* on the page of that run, and publishes the APK as a GitHub release. Tags fail without the secrets.

**On your computer:**

```sh
export BITTOOLS_KEYSTORE=~/bittools-upload.jks BITTOOLS_KEY_ALIAS=upload
read -rs BITTOOLS_KEYSTORE_PASSWORD && export BITTOOLS_KEYSTORE_PASSWORD
./build.sh bundle        # dist/bittools-release.aab
```

## First release

1. Push the repository to GitHub, so that the privacy policy has a public address.
2. In the Play Console create the app: name *BitTools*, type app, free. Accept Play App Signing.
3. Fill in the store listing from the `fastlane` folder: `title.txt`, `short_description.txt`,
   `full_description.txt`, `images/icon.png`, `images/featureGraphic.png`, `images/phoneScreenshots/`.
4. Answer the forms under *App content*:

   | Form | Answer |
   |---|---|
   | Privacy policy | `https://github.com/valerio-vaccaro/bittools/blob/main/PRIVACY.md` |
   | Ads | No |
   | App access | All functions are available without special access |
   | Financial features | *Cryptocurrency wallet*, then confirm that it is a **non-custodial software wallet** |
   | Data safety | see below |
   | Target audience | 18 and over |
   | Content rating | Utility; answer No to all questions |

5. Upload the bundle to a closed test. Personal developer accounts created after 13 November 2023 must run it
   with at least 12 testers for 14 days in a row before they can apply for production.
6. Mention in the review notes that the app is for testing and learning, and that a wallet can be tried with the
   descriptor in [Text for the review](#text-for-the-review).

### Data safety

You receive no data. But the app sends the addresses of a watched wallet (as hashes) to an Electrum server, and Google
counts data that leaves the device as collected. The careful answer is therefore:

| Question | Answer |
|---|---|
| Does the app collect or share data? | Yes |
| Type | Financial info > Other financial info |
| Purpose | App functionality; optional |
| Encrypted in transit | Yes for the servers the app comes with. A user can enter an unencrypted `tcp://` server, so read Google's definition before you answer |
| Can users ask for deletion? | No; you hold nothing that could be deleted |

Read the current help text of the form before you send it: the answers are your statement, not that of this file.

### Text for the review

> BitTools is an experimental, open source toolbox for learning about Bitcoin. It is non-custodial: no accounts, no
> purchases, no exchange. Mnemonics work only on the test networks, whose coins have no value. To try it, add this
> public test descriptor on the network *Testnet4*:
> `wpkh([73c5da0a/84'/1'/0']tpubDC8msFGeGuwnKG9Upg7DM2b4DaRqg3CUZa5g8v2SRQ6K4NSkxUgd7HsL2XVWbVm39yBA4LAxysQAm397zwQSQoQgewGiYZqrA9DsP4zbQ1M/<0;1>/*)`
> Printing needs an ESC/POS printer; the preview works without one.

## Later releases

Raise `versionCode` and `versionName` in `app/build.gradle.kts`, add a changelog as described in
[fdroid/README.md](../fdroid/README.md), tag it and upload the bundle.

## Good to know

- Requirements the app meets: it targets Android 16 (API 36), needed for new apps and updates since 31 August 2026,
  and its 64-bit libraries support memory pages of 16 KB.
- Google's rules for *Cryptocurrency Exchanges and Software Wallets* ask for licences in many countries.
  Non-custodial wallets are [out of scope](https://support.google.com/googleplay/android-developer/answer/16329703),
  but they must still be declared. Check that page again before you publish.
- Google Play, F-Droid and GitHub versions can have different signatures. Users must uninstall one to switch, and
  uninstalling deletes the saved mnemonics.
