package io.github.valerio_vaccaro.bittools.ui

import androidx.compose.material.icons.automirrored.rounded.Send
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

import java.text.DateFormat
import java.util.Date

@Composable
fun AddWalletScreen(model: AppModel, start: Screen.AddWallet) = Page("Add a descriptor", model::back) { pad ->
    var name by remember { mutableStateOf(start.name) }
    var net by remember { mutableStateOf(start.net) }
    var text by remember { mutableStateOf(start.descriptor) }
    var busy by remember { mutableStateOf(false) }
    val scan = rememberScanner { text = it.trim() }
    Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) {
        Panel("Network") { NetChips(Net.entries, net) { net = it } }
        Panel("Descriptor", action = {
            FilledTonalButton(scan) { Icon(Icons.Rounded.QrCodeScanner, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Scan") }
        }) {
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 4, maxLines = 10,
                placeholder = { Text("wpkh([fingerprint/84h/1h/0h]tpub…/<0;1>/*)") }, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii))
            Text("For the change addresses use <0;1>, or enter the receiving descriptor ending in /0/*, or both descriptors separated by a space.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name (optional)") }, singleLine = true)
        BusyButton("Add and sync", Icons.Rounded.Sync, busy, text.isNotBlank()) { busy = true; model.addWallet(name, net, text) { busy = false } }
    }
}

private enum class Section(val label: String) { RECEIVE("Receive"), CHANGE("Change"), HISTORY("History"), DETAILS("Details") }
private enum class Filter(val label: String) { ALL("All"), UNUSED("Not used"), USED("Used") }

@Composable
fun WalletScreen(model: AppModel, id: String) {
    val entry = model.wallets.firstOrNull { it.id == id } ?: return
    LaunchedEffect(id) { model.openWallet(id) }
    val open = model.open?.takeIf { it.id == id }
    val state = open?.state
    var section by remember { mutableStateOf(Section.RECEIVE) }
    var filter by remember { mutableStateOf(Filter.ALL) }
    var address by remember { mutableStateOf<AddressRow?>(null) }
    var deleting by remember { mutableStateOf(false) }

    Page(entry.name, model::back, {
        if (state != null && entry.lastSync != 0L) IconButton({ model.ticket = Tickets.balance(entry.name, entry.net, state.confirmed, state.pending, state.total) }) { Icon(Icons.Rounded.Print, "Print balance") }
        IconButton({ deleting = true }) { Icon(Icons.Rounded.Delete, "Delete wallet") }
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { BalanceCard(entry, open, model.checked) { model.sync(id) } }
            open?.error?.let { e -> item { Banner("Sync failed. $e", Icons.Rounded.CloudOff) } }
            item { BusyButton("Create PSBT", androidx.compose.material.icons.Icons.AutoMirrored.Rounded.Send, false, state != null && entry.lastSync != 0L) { model.go(Screen.NewPsbt(id)) } }
            if (state == null) return@LazyColumn
            item { ChipLine(Section.entries.filter { it != Section.CHANGE || state.hasChange }, section, { it.label }) { section = it } }
            when (section) {
                Section.RECEIVE, Section.CHANGE -> {
                    val all = if (section == Section.CHANGE) state.change else state.receiving
                    val rows = all.filter { filter == Filter.ALL || (it.usage == Usage.UNUSED) == (filter == Filter.UNUSED) }
                    if (entry.lastSync != 0L) item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { ChipLine(Filter.entries, filter, { f -> f.label + " " + all.count { f == Filter.ALL || (it.usage == Usage.UNUSED) == (f == Filter.UNUSED) } }) { filter = it } }
                            IconButton({ model.ticket = Tickets.addressTable(rows.take(50), entry.net, entry.name) }, enabled = rows.isNotEmpty()) { Icon(Icons.Rounded.Print, "Print this table") }
                        }
                    }
                    item { TableHeader() }
                    items(rows, key = { "${it.change}${it.index}" }) { r -> AddressLine(r, entry.lastSync != 0L) { address = r } }
                    if (state.ranged) item { TextButton({ model.showMore(id) }, Modifier.fillMaxWidth()) { Text("Show 20 more addresses") } }
                }
                Section.HISTORY -> {
                    if (state.transactions.isEmpty()) item { Empty(Icons.Rounded.History, "No transactions", "Nothing was sent to these addresses yet.") }
                    items(state.transactions, key = { it.txid }) { TxLine(model, it, entry.net) }
                }
                Section.DETAILS -> {
                    item { DescriptorBox(model, "Receiving descriptor", entry.external, entry) }
                    entry.change?.let { c -> item { DescriptorBox(model, "Change descriptor", c, entry) } }
                    item { Panel("Server") { Mono(model.settings.server(entry.net).url); Text("Block height ${state.tip}", color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                }
            }
        }
    }
    address?.let { AddressSheet(model, it, entry) { address = null } }
    if (deleting) ConfirmDelete("“${entry.name}”", "This removes the descriptor from the app. It does not touch any coins.", { deleting = false }) { model.deleteWallet(id) }
}

@Composable
private fun DescriptorBox(model: AppModel, label: String, d: String, w: WalletEntry) {
    val context = LocalContext.current
    ValueBox(label, d, { copy(context, model, label, d) }, { model.qr = QrContent(label, d) }, { model.ticket = Tickets.descriptor(d, w.net, "${w.name}: $label") }, 12)
}

@Composable
private fun BalanceCard(w: WalletEntry, open: OpenWallet?, checked: Int, onSync: () -> Unit) = Column(
    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(Brush.linearGradient(w.net.colors.toList())).padding(20.dp), Arrangement.spacedBy(8.dp),
) {
    val s = open?.state?.takeIf { w.lastSync != 0L } // before the first sync a zero would be a guess
    Row(verticalAlignment = Alignment.CenterVertically) {
        Badge(w.net.label, Color.Black.copy(alpha = .3f))
        Spacer(Modifier.weight(1f))
        if (open?.syncing == true) Box(Modifier.size(48.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(22.dp), Color.White, 2.dp) }
        else IconButton(onSync) { Icon(Icons.Rounded.Sync, "Sync", tint = Color.White) }
    }
    Text(if (s == null) "…" else formatBtc(s.total), color = Color.White, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
    Text(if (s == null) w.net.unit else "${w.net.unit}  ·  ${formatSats(s.total)} sats", color = Color.White.copy(alpha = .8f))
    if (s != null && s.pending != 0L) Badge("In mempool ${formatBtc(s.pending)}", Color(0xFFFFC857), Color(0xFF2B1D00))
    Text(when {
        open?.syncing == true -> if (checked == 0) "Connecting to the Electrum server…" else "Syncing, $checked addresses checked…"
        w.lastSync == 0L -> "Not synced yet"
        else -> "Synced " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(w.lastSync))
    }, color = Color.White.copy(alpha = .8f), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun TableHeader() = Row(Modifier.padding(horizontal = 14.dp), Arrangement.spacedBy(10.dp)) {
    val c = MaterialTheme.colorScheme.onSurfaceVariant
    val t = MaterialTheme.typography.labelMedium
    Text("#", Modifier.width(30.dp), c, style = t)
    Text("Address", Modifier.weight(1f), c, style = t)
    Text("Status / balance", color = c, style = t)
}

@Composable
private fun AddressLine(r: AddressRow, known: Boolean, onClick: () -> Unit) = Surface(onClick, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerLow) {
    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Text("${r.index}", Modifier.width(30.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Mono(shorten(r.address, 9, 7), Modifier.weight(1f), 1)
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (known) UsageBadge(r.usage) else Badge("Not checked", MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
            if (r.usage != Usage.UNUSED) Text(formatBtc(r.balance), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun UsageBadge(u: Usage) = when (u) {
    Usage.UNUSED -> Badge("Not used", Color(0xFF1E7D4F))
    Usage.MEMPOOL -> Badge("In mempool", Color(0xFFFFC857), Color(0xFF2B1D00))
    Usage.USED -> Badge("Used", MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun TxLine(model: AppModel, t: TxRow, net: Net) {
    val context = LocalContext.current
    Surface({ copy(context, model, "Transaction id", t.txid) }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.padding(14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(if (t.delta >= 0) Icons.Rounded.SouthWest else Icons.Rounded.NorthEast, null, tint = if (t.delta >= 0) Color(0xFF3CB878) else MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Mono(shorten(t.txid, 8, 8), maxLines = 1)
                Text(t.height?.let { h -> "Block $h" + t.time?.let { " · " + DateFormat.getDateInstance(DateFormat.SHORT).format(Date(it * 1000)) }.orEmpty() } ?: "In mempool",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text((if (t.delta > 0) "+" else "") + formatBtc(t.delta), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddressSheet(model: AppModel, r: AddressRow, w: WalletEntry, onDismiss: () -> Unit) = ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(true)) {
    val context = LocalContext.current
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp), Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${if (r.change) "Change" else "Receiving"} address ${r.index}", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            if (w.lastSync != 0L) UsageBadge(r.usage)
        }
        if (r.usage != Usage.UNUSED) Banner("This address was already used. A new one is better for your privacy.", Icons.Rounded.Info, false)
        QrImage("bitcoin:${r.address}", Modifier.align(Alignment.CenterHorizontally).widthIn(max = 280.dp))
        ValueBox("Address", r.address, { copy(context, model, "Address", r.address) }, null, {
            onDismiss(); model.ticket = Tickets.address(r.address, w.net, "${w.name} ${if (r.change) "change" else "receiving"} #${r.index}")
        })
        if (r.usage != Usage.UNUSED) Panel {
            Text("Received ${formatBtc(r.received)} ${w.net.unit}"); Text("Balance ${formatBtc(r.balance)} ${w.net.unit}")
            Text(if (r.txids.size == 1) "1 transaction" else "${r.txids.size} transactions")
        }
    }
}
