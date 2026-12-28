# BitTools: user guide

This guide covers version 0.0.1.

- [Home page](#home-page)
- [Watch a wallet](#watch-a-wallet)
- [The wallet screen](#the-wallet-screen)
- [Addresses](#addresses)
- [Create a PSBT](#create-a-psbt)
- [Make a mnemonic](#make-a-mnemonic)
- [Use a saved mnemonic](#use-a-saved-mnemonic)
- [Complete or repair a mnemonic](#complete-or-repair-a-mnemonic)
- [Sign a PSBT](#sign-a-psbt)
- [BIP85 child mnemonics](#bip85-child-mnemonics)
- [Printing](#printing)
- [Settings](#settings)
- [Problems and solutions](#problems-and-solutions)

## Home page

> **Do not use this app with real funds. It is experimental and made for testing and learning.**

<img src="images/home.png" width="260" align="right" alt="Home page">

The app opens here. The page shows the version and leads to the three parts of the app: watch-only wallets, test
mnemonics, and the settings for printer and servers. The back key returns here from every tab.

<br clear="right">

## Watch a wallet

<img src="images/add-descriptor.png" width="260" align="right" alt="Adding a descriptor">

1. On the **Wallets** tab tap **Add a descriptor**.
2. Choose the network.
3. Paste the descriptor, or tap **Scan** and point the camera at its QR code.
4. Tap **Add and sync**.

These forms work:

| Form | Change addresses |
|---|---|
| `wpkh([…]tpub…/<0;1>/*)` | from the second number |
| `wpkh([…]tpub…/0/*)` | worked out by replacing `/0/*` with `/1/*` |
| two descriptors separated by a space | from the second one |
| a descriptor without `*` | none, it has one address |

Multisig and Taproot descriptors work the same way. If a descriptor holds private keys, the app leaves them out
and tells you so: wallets here can only watch.

<br clear="right">

## The wallet screen

<img src="images/wallet.png" width="260" align="right" alt="Wallet screen">

The card has its own colour for each network and shows the balance. Money that is still unconfirmed appears in
yellow as *In mempool*. The wallet syncs when you open it; the round arrows sync again. The first sync of a busy
wallet can take a minute.

| Part | Shows |
|---|---|
| **Receive**, **Change** | the two address tables |
| **History** | all transactions, newest first; tap one to copy its id |
| **Details** | the descriptors, to copy, show as QR code or print, and the server |

The printer at the top prints the balance, the one next to the filters prints the table (up to 50 rows).

<br clear="right">

## Addresses

<img src="images/address.png" width="260" align="right" alt="One address">

Each row has the number of the address, its status and its balance:

- **Not used:** never seen on the network
- **In mempool:** part of a transaction that is not confirmed yet
- **Used:** has confirmed transactions only

Filter with **All**, **Not used** and **Used**; *Used* includes the mempool. Tap a row for the QR code, the full
address and its totals.

<br clear="right">

## Create a PSBT

<img src="images/new-psbt.png" width="230" alt="Recipients"> <img src="images/psbt.png" width="230" alt="Finished PSBT"> <img src="images/psbt-qr.png" width="230" alt="Animated QR code">

1. In a wallet tap **Create PSBT**.
2. Enter an address or scan it. A payment code with an amount fills in the amount too. Addresses of another
   network are refused.
3. Tap **Add recipient** for more outputs, or turn on **Send the whole balance** for a single one.
4. Set the fee rate. The buttons below it are suggestions of the server; test networks often have none.
5. Tap **Create PSBT** and check recipients, change and fee.

Give the PSBT to your signing device in one of these ways:

- **Show as QR code:** *UR for hardware wallets* is the animated `crypto-psbt` format; *Base64* is one still image.
- **Save file:** a binary `.psbt` file, for example for a memory card.
- **Share**, copy or print it.

A watch-only wallet does not sign. Do that with your signing wallet, or on the test networks with a
[mnemonic in this app](#sign-a-psbt).

## Make a mnemonic

> **ONLY for testnet and signet. Do not use these mnemonics with funds on mainnet.**

<img src="images/methods.png" width="230" alt="Methods"> <img src="images/dice.png" width="230" alt="Entering dice"> <img src="images/new-mnemonic.png" width="230" alt="Finished mnemonic">

On the **Mnemonics** tab tap **Create with dice, coins or cards**, choose 12 or 24 words and a method of
[TRMG](https://valerio-vaccaro.github.io/TRMG/):

| Method | For one word |
|---|---|
| Coin | 11 flips |
| D6 | 6 to 11 rolls |
| D8 | 4 rolls |
| D8 / D16 / D16 | 3 rolls |
| D8 / D8 / D8 / coin / coin | 3 rolls and 2 flips |
| Poker cards | 3 to 6 draws |
| Piacentine cards | 3 to 4 draws |
| Tarot | 2 to 11 draws |

Tap each result as it falls. The bar fills with bits, and at 11 the word is complete; what is too much in the last
result is dropped, as TRMG prescribes. **Undo** takes back one result at a time.

At the end the app corrects the last word, because part of it is a checksum, and tells you what it changed. Then
save the mnemonic on the device or print it. It is not saved unless you tap **Save**.

## Complete or repair a mnemonic

<img src="images/word-entry.png" width="230" alt="Entering words"> <img src="images/last-words.png" width="230" alt="Possible last words"> <img src="images/checksum.png" width="230" alt="Wrong checksum">

On the **Mnemonics** tab tap **Enter or complete a test mnemonic** and choose 12 or 24 words. Each word has its
own field:

- While you type, the matching words of the English BIP39 list appear above the keyboard. Tap one to use it.
- The space bar and the arrow key complete a word as soon as only one fits, and go to the next field. Four letters are
  always enough.
- A beginning that no word has turns red at once.
- **Scan** reads all words from a QR code. You can also paste a whole mnemonic into any field.

| You enter | The app shows |
|---|---|
| the first 11 words | all 128 last words that make a valid mnemonic |
| the first 23 words | all 8 of them |
| 12 or 24 words with a wrong checksum | that this is not valid BIP39, and **Fix the checksum** |
| a word that is not in the list | which word it is |

Tap a last word to use it; you can still tap another one. Mnemonics of 15, 18 or 21 words can be scanned or
pasted too.

**Fix the checksum** changes only the last word. Every last word opens a different wallet, so if you are restoring an
existing mnemonic, look for the mistake in all of the words first.

## Use a saved mnemonic

<img src="images/mnemonic.png" width="260" align="right" alt="Saved mnemonic">

The words stay hidden until you tap **Show**. Under **Derivation** choose the network, the kind of address, the
account and, if you use one, the passphrase. The passphrase is never saved. Below you find:

- the descriptors, to copy, show as QR code or print;
- **Import and sign a PSBT**, see [below](#sign-a-psbt);
- **Watch this account**, which adds it to the wallets;
- the receiving and change addresses.

Mainnet is not offered here on purpose. Release versions of the app block screenshots on these screens.

<br clear="right">

## Sign a PSBT

> **ONLY for testnet and signet.** A PSBT that names mainnet keys is refused.

<img src="images/sign.png" width="230" alt="Graph of a transaction"> <img src="images/signed.png" width="230" alt="Signed PSBT">

1. Open a saved mnemonic and tap **Import and sign a PSBT**.
2. Tap **Scan the PSBT** and hold the camera still. Animated codes (UR) show how many parts were read, and the order
   does not matter. Still codes in Base64 or UR work too, and you can paste the text instead.
3. Check the graph and the lists below it. If the mnemonic has a passphrase, enter it here.
4. Tap **Sign**.

The graph shows coins flowing from the left into the transaction and out on the right. The thicker a stream, the
more it carries.

| Label | Meaning |
|---|---|
| **Your coin** | belongs to this mnemonic and can be signed |
| **Other coin** | belongs to someone else |
| **Change** | comes back to a change address of this mnemonic |
| **Your address** | goes to one of its receiving addresses |
| **Recipient** | leaves this mnemonic |
| **Data** | an `OP_RETURN` output |

The app never trusts what the PSBT says about change: it derives each address again and compares. It also finds change
that the PSBT does not mark, among the first 100 addresses of the accounts being spent from.

Show the signed PSBT as a QR code, save, share, copy or print it. When all signatures are there you also get the finished
transaction. The app does not broadcast it. Multisig coins cannot be signed.

## BIP85 child mnemonics

> **ONLY for testnet and signet. Do not use child mnemonics with funds on mainnet.**

<img src="images/bip85.png" width="260" align="right" alt="BIP85 child">

BIP85 makes new, independent mnemonics from one parent. Choose 12, 18 or 24 words and an index, then tap
**Generate child**. The same parent, passphrase, length and index always give the same child, so a backup of the
parent and a note of the index is enough.

A child can be saved, which makes it a mnemonic like any other, or printed.

<br clear="right">

## Printing

<img src="images/print.png" width="260" align="right" alt="Print preview">

Every printer symbol opens a preview first. Tickets begin with the logo and end with the version of the app and the date. Choose the printer in the settings:

| Printer | Use it for |
|---|---|
| **thprnt app** | printers set up in [thprnt](https://github.com/valerio-vaccaro/thprnt-android), over Bluetooth, USB or network |
| **Bluetooth** | any paired ESC/POS printer, without another app. Built-in printers of payment terminals often appear as *InnerPrinter* |
| **Network** | printers with an address, usually port 9100 |

For Bluetooth and network also choose 58 mm or 80 mm paper. **Print test page** checks everything at once.

Thermal paper fades. For a lasting backup write the words down.

<br clear="right">

## Settings

<img src="images/settings.png" width="260" align="right" alt="Settings">

- **Thermal printer:** see [Printing](#printing).
- **Electrum servers:** one for each network. **Test and save** connects first and refuses a server of another
  network. Turn off **Check the certificate** only for your own server with a self-made certificate.
- **Address gap:** how many unused addresses in a row to check before a sync stops. Raise it if coins on later
  addresses are missing.
- **Dark theme**

<br clear="right">

## Problems and solutions

| Problem | Solution |
|---|---|
| *Sync failed* | Check the connection, then try another server in the settings. Public servers are sometimes down. |
| The balance is lower than expected | Check the network and the kind of descriptor, then raise the address gap. |
| *miniscript error* when adding a descriptor | It has a typing error, or belongs to the other kind of network: `xpub` is for mainnet, `tpub` for the test networks. |
| A long QR code does not scan | Make the screen brighter, or use the animated code. On paper use 80 mm. |
| *Install the thprnt app…* | Install it, or choose Bluetooth or network in the settings. |
| *Android no longer has the key…* | On Android 5 changing the screen lock can delete the key of the saved mnemonics. Restore them from paper. |
