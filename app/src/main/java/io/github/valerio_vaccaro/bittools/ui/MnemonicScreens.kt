package io.github.valerio_vaccaro.bittools.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.valerio_vaccaro.bittools.*
import io.github.valerio_vaccaro.bittools.core.*
import io.github.valerio_vaccaro.bittools.data.*
import io.github.valerio_vaccaro.bittools.print.*

@Composable
fun CreateMnemonicScreen(model: AppModel) {
    SecureScreen()
    var session by remember { mutableStateOf<TrmgSession?>(null) }
    var count by remember { mutableIntStateOf(12) }
    var leaving by remember { mutableStateOf(false) }
    val s = session
    val back = { if (s != null && !s.empty) leaving = true else if (s != null) session = null else model.back() }
    androidx.activity.compose.BackHandler { back() }

    when {
        s == null -> Page("Create a mnemonic", back) { pad ->
            LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { TestOnlyBanner() }
                item { Panel("Length") { Chips(listOf(12, 24), count, { "$it words" }) { count = it } } }
                item { Text("Choose a method", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
                items(Trmg.entries) { m ->
                    Surface({ session = TrmgSession(m, count) }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Row(Modifier.padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                            Icon(when (m) { Trmg.COIN -> Icons.Rounded.Toll; Trmg.POKER, Trmg.PIACENTINE -> Icons.Rounded.Style; Trmg.TAROT -> Icons.Rounded.AutoAwesome; else -> Icons.Rounded.Casino }, null, tint = MaterialTheme.colorScheme.primary)
                            Column { Text(m.title, style = MaterialTheme.typography.titleMedium); Text(m.summary, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
                        }
                    }
                }
                item { Text("Use fair coins and dice and shuffle cards well: a biased source makes weaker words. Methods from TRMG, valerio-vaccaro.github.io/TRMG", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        s.complete -> Finished(model, s, back) { session = s.undo() }
        else -> Entry(s, back) { session = it }
    }
    if (leaving) AlertDialog({ leaving = false }, title = { Text("Start over?") }, text = { Text("The results entered so far will be lost.") },
        confirmButton = { TextButton({ leaving = false; session = null }) { Text("Start over") } }, dismissButton = { TextButton({ leaving = false }) { Text("Continue") } })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Entry(s: TrmgSession, onBack: () -> Unit, onChange: (TrmgSession) -> Unit) = Page(s.method.title, onBack, {
    TextButton({ onChange(s.undo()) }, enabled = !s.empty) { Icon(Icons.Rounded.Undo, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Undo") }
}) { pad ->
    val done = s.doneWords
    val bits = s.currentBits
    var group by remember { mutableIntStateOf(0) }
    Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(14.dp)) {
        Panel("Word ${done.size + 1} of ${s.wordCount}") {
            LinearProgressIndicator({ (done.size + bits.length / 11f) / s.wordCount }, Modifier.fillMaxWidth(), drawStopIndicator = {})
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                repeat(11) { i ->
                    val b = bits.getOrNull(i)
                    Box(Modifier.weight(1f).height(36.dp).clip(MaterialTheme.shapes.extraSmall).background(if (b == null) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.primary), Alignment.Center) {
                        if (b != null) Text("$b", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
            // Always one line, so that the keys below never move while results are entered.
            Text(done.lastOrNull()?.let { "Last word: ${Bip39.words[it]}" } ?: "Each word needs 11 bits", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val step = s.step
        Panel(step.prompt) {
            Text(s.method.hint, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            if (step.groups.size > 1) Chips(step.groups.indices.toList(), group, { step.groups[it].title }) { group = it }
            val choices = step.groups[group.coerceAtMost(step.groups.size - 1)].choices
            val columns = when { choices.size == 2 || choices.any { it.label.length > 9 } -> 2; choices.size == 6 || choices.any { it.label.length > 3 } -> 3; choices.size in listOf(10, 13) -> 5; else -> 4 }
            choices.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { c ->
                        FilledTonalButton({ onChange(s.add(c)) }, Modifier.weight(1f).heightIn(min = 54.dp), shape = MaterialTheme.shapes.small, contentPadding = PaddingValues(6.dp)) {
                            Text(c.label, style = if (c.label.length < 4) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (done.isNotEmpty()) Panel("Words so far") { WordGrid(done.map { Bip39.words[it] }) }
    }
}

@Composable
private fun Finished(model: AppModel, s: TrmgSession, onBack: () -> Unit, onUndo: () -> Unit) = Page("Your mnemonic", onBack, { TextButton(onUndo) { Text("Undo last") } }) { pad ->
    val raw = s.doneWords
    val fixed = remember(s) { Bip39.correctFinalWord(raw) }
    val origin = "TRMG ${s.method.title}"
    var name by remember { mutableStateOf("") }
    Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(14.dp)) {
        TestOnlyBanner()
        Panel("${fixed.size} words") {
            WordGrid(fixed.map { Bip39.words[it] })
            Text(if (raw.last() == fixed.last()) "Your last word already had the right checksum."
                else "The last word was corrected from “${Bip39.words[raw.last()]}” to “${Bip39.words[fixed.last()]}”, so that the checksum is right.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name (optional)") }, singleLine = true)
        BusyButton("Save encrypted on this device", Icons.Rounded.Lock, false) { model.saveMnemonic(name, Bip39.phrase(fixed), origin) }
        OutlinedButton({
            val words = Bip39.phrase(fixed)
            model.ticket = Tickets.mnemonic(name.ifBlank { "New mnemonic" }, words, Seed(words, "", Net.TESTNET4).fingerprint, origin, false)
        }, Modifier.fillMaxWidth().height(52.dp)) { Icon(Icons.Rounded.Print, null); Spacer(Modifier.width(8.dp)); Text("Print") }
    }
}

private class Derived(val fingerprint: String, val account: AccountDescriptors, val receiving: List<String>, val change: List<String>)

@Composable
fun MnemonicScreen(model: AppModel, id: String) {
    SecureScreen()
    val entry = model.mnemonics.firstOrNull { it.id == id } ?: return
    val context = LocalContext.current
    var shown by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var net by remember { mutableStateOf(Net.TESTNET4) }
    var type by remember { mutableStateOf(ScriptType.SEGWIT) }
    var account by remember { mutableStateOf("0") }
    var passphrase by remember { mutableStateOf("") }
    var count by remember { mutableIntStateOf(10) }
    var change by remember { mutableStateOf(false) }
    var derived by remember { mutableStateOf<Derived?>(null) }
    val accountNumber = account.toIntOrNull()?.takeIf { it >= 0 }

    LaunchedEffect(net, type, accountNumber, passphrase, count) {
        if (accountNumber == null) { derived = null; return@LaunchedEffect }
        derived = model.tryIo {
            val seed = Seed(entry.words, passphrase, net)
            val a = seed.account(type, accountNumber)
            Derived(seed.fingerprint, a, deriveAddresses(a.external, net, 0, count), deriveAddresses(a.change, net, 0, count))
        }
    }

    Page(entry.name, model::back, { IconButton({ deleting = true }) { Icon(Icons.Rounded.Delete, "Delete mnemonic") } }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { TestOnlyBanner() }
            item {
                val words = entry.words.split(' ')
                Panel("${words.size} words", action = { TextButton({ shown = !shown }) { Text(if (shown) "Hide" else "Show") } }) {
                    WordGrid(words, !shown)
                    Text(entry.origin + (derived?.let { " · fingerprint ${it.fingerprint}" } ?: ""), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        fun print(qr: Boolean) { derived?.let { model.ticket = Tickets.mnemonic(entry.name, entry.words, it.fingerprint, entry.origin + if (passphrase.isEmpty()) "" else ", with passphrase", qr) } }
                        OutlinedButton({ print(false) }, Modifier.weight(1f)) { Text("Print") }
                        OutlinedButton({ print(true) }, Modifier.weight(1f)) { Text("Print with QR") }
                    }
                }
            }
            item { BusyButton("Import and sign a PSBT", Icons.Rounded.Draw, false) { model.go(Screen.SignPsbt(id)) } }
            item {
                Panel("Derivation") {
                    NetChips(Net.tests, net) { net = it }
                    Chips(ScriptType.entries, type, { it.label }) { type = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(account, { account = it.filter(Char::isDigit).take(9) }, Modifier.weight(1f), label = { Text("Account") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        OutlinedTextField(passphrase, { passphrase = it }, Modifier.weight(2f), label = { Text("Passphrase") }, supportingText = { Text("Not saved") }, singleLine = true, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password))
                    }
                }
            }
            derived?.let { d ->
                item {
                    Panel("Descriptors ${d.account.path}") {
                        listOf("Receiving and change" to d.account.multipath, "Receiving" to d.account.external, "Change" to d.account.change).forEach { (l, v) ->
                            ValueBox(l, v, { copy(context, model, "Descriptor", v) }, { model.qr = QrContent("$l descriptor", v) }, { model.ticket = Tickets.descriptor(v, net, "${entry.name}: $l") }, 3)
                        }
                        var private by remember { mutableStateOf(false) }
                        if (private) d.account.privateMultipath.let { v ->
                            ValueBox("Private", v, { copy(context, model, "Private descriptor", v, true) }, { model.qr = QrContent("Private descriptor", v) }, { model.ticket = Tickets.descriptor(v, net, "${entry.name}: private", true) })
                        }
                        TextButton({ private = !private }) { Text(if (private) "Hide the private descriptor" else "Show the private descriptor") }
                        BusyButton("Watch this account", Icons.Rounded.Visibility, false) { model.go(Screen.AddWallet(entry.name, net, d.account.multipath)) }
                    }
                }
                item {
                    Panel("Addresses") {
                        Chips(listOf(false, true), change, { if (it) "Change" else "Receiving" }) { change = it }
                        (if (change) d.change else d.receiving).forEachIndexed { i, a ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("$i", Modifier.width(28.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                                Mono(shorten(a, 9, 7), Modifier.weight(1f), 1)
                                IconButton({ copy(context, model, "Address", a) }) { Icon(Icons.Rounded.ContentCopy, "Copy address $i", Modifier.size(18.dp)) }
                                IconButton({ model.qr = QrContent("Address $i", a) }) { Icon(Icons.Rounded.QrCode2, "QR code of address $i", Modifier.size(18.dp)) }
                                IconButton({ model.ticket = Tickets.address(a, net, "${entry.name} ${if (change) "change" else "receiving"} #$i") }) { Icon(Icons.Rounded.Print, "Print address $i", Modifier.size(18.dp)) }
                            }
                        }
                        TextButton({ count += 10 }) { Text("Show 10 more") }
                    }
                }
            }
            item { Bip85Panel(model, entry, passphrase) }
        }
    }
    if (deleting) ConfirmDelete("“${entry.name}”", "Without a copy on paper the mnemonic and everything it controls is lost.", { deleting = false }) { model.deleteMnemonic(id) }
}

@Composable
private fun Bip85Panel(model: AppModel, entry: MnemonicEntry, passphrase: String) = Panel("BIP85 child mnemonics") {
    var words by remember { mutableIntStateOf(12) }
    var index by remember { mutableStateOf("0") }
    var child by remember(words, index, passphrase) { mutableStateOf<Pair<String, String>?>(null) }
    var generate by remember { mutableIntStateOf(0) }
    val number = index.toIntOrNull()
    val path = Bip85.path(words, number ?: 0)

    Banner("ONLY for testnet and signet. Do not use child mnemonics with funds on mainnet.")
    Text("The same parent, length and index always give the same child, so the parent is the only backup you need.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Chips(listOf(12, 18, 24), words, { "$it words" }) { words = it }
    OutlinedTextField(index, { index = it.filter(Char::isDigit).take(9) }, Modifier.fillMaxWidth(), label = { Text("Index") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), supportingText = { Text(path) })
    LaunchedEffect(generate) {
        if (generate > 0 && number != null) child = model.tryIo {
            val c = Seed(entry.words, passphrase, Net.TESTNET4).bip85(words, number)
            c to Seed(c, "", Net.TESTNET4).fingerprint
        }
    }
    BusyButton("Generate child", Icons.Rounded.AccountTree, false, number != null) { generate++ }
    child?.let { (c, fingerprint) ->
        val origin = "BIP85 child $index of ${entry.name}" + if (passphrase.isEmpty()) "" else ", with passphrase"
        WordGrid(c.split(' '))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton({ model.saveMnemonic("${entry.name} / $index", c, origin) }, Modifier.weight(1f)) { Text("Save") }
            OutlinedButton({ model.ticket = Tickets.mnemonic("${entry.name} / $index", c, fingerprint, "$origin, $path", false) }, Modifier.weight(1f)) { Text("Print") }
        }
    }
}
