package io.github.valerio_vaccaro.bittools.ui

import android.content.Intent
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.launch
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

private data class Output(val address: String = "", val amount: String = "", val key: Int)

@Composable
fun PsbtScreen(model: AppModel, id: String) {
    val entry = model.wallets.firstOrNull { it.id == id } ?: return
    val state = model.open?.state
    var outputs by remember { mutableStateOf(listOf(Output(key = 0))) }
    var next by remember { mutableIntStateOf(1) }
    var sweep by remember { mutableStateOf(false) }
    var rate by remember { mutableStateOf("1") }
    var fees by remember { mutableStateOf<List<Double?>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<PsbtResult?>(null) }
    var scanFor by remember { mutableIntStateOf(0) }
    LaunchedEffect(id) { fees = model.fees(entry.net) }

    fun edit(key: Int, change: (Output) -> Output) { outputs = outputs.map { if (it.key == key) change(it) else it } }
    val scan = rememberScanner { text ->
        try {
            val p = PaymentUri.parse(text)
            WatchWallet.parseAddress(p.address, entry.net)
            edit(scanFor) { o -> o.copy(address = p.address, amount = p.sats?.let(::formatBtc) ?: o.amount) }
        } catch (e: Exception) { model.message = e.text() }
    }

    result?.let { r -> PsbtDone(model, entry, r) { result = null }; return }

    Page("Create PSBT", model::back) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Available ${state?.let { formatBtc(it.total) } ?: "…"} ${entry.net.unit}", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Badge(entry.net.label, entry.net.colors.first)
            }
            outputs.forEachIndexed { i, o ->
                key(o.key) {
                    Panel("Recipient ${i + 1}", action = {
                        if (outputs.size > 1) IconButton({ outputs = outputs.filter { it.key != o.key } }) { Icon(Icons.Rounded.Close, "Remove recipient ${i + 1}") }
                    }) {
                        OutlinedTextField(o.address, { v -> edit(o.key) { it.copy(address = v) } }, Modifier.fillMaxWidth(), label = { Text("Address") }, maxLines = 3,
                            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
                            trailingIcon = { IconButton({ scanFor = o.key; scan() }) { Icon(Icons.Rounded.QrCodeScanner, "Scan address", tint = MaterialTheme.colorScheme.primary) } })
                        if (!sweep) OutlinedTextField(o.amount, { v -> edit(o.key) { it.copy(amount = v) } }, Modifier.fillMaxWidth(), singleLine = true,
                            label = { Text("Amount in ${entry.net.unit}") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            isError = o.amount.isNotEmpty() && btcToSats(o.amount) == null, supportingText = { btcToSats(o.amount)?.let { Text("${formatSats(it)} sats") } })
                    }
                }
            }
            if (!sweep) OutlinedButton({ outputs = outputs + Output(key = next++) }, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text("Add recipient") }
            if (outputs.size == 1) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Send the whole balance", Modifier.weight(1f)); Switch(sweep, { sweep = it })
            }
            Panel("Fee") {
                OutlinedTextField(rate, { rate = it }, Modifier.fillMaxWidth(), label = { Text("sat/vB") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                val known = fees
                when {
                    known == null -> Text("Asking the server for fee rates…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    known.all { it == null } -> Text("The server has no suggestion. 1 sat/vB is usually enough on test networks.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Next block", "1 hour", "6 hours").zip(known).forEach { (l, f) ->
                            if (f != null) { val v = "%.1f".format(java.util.Locale.US, f); SuggestionChip({ rate = v }, { Text("$l · $v") }) }
                        }
                    }
                }
            }
            val fee = rate.replace(',', '.').toDoubleOrNull()
            val ready = state != null && fee != null && fee > 0 && outputs.all { it.address.isNotBlank() && (sweep || (btcToSats(it.amount) ?: 0) > 0) }
            BusyButton("Create PSBT", Icons.Rounded.Check, busy, ready) {
                busy = true
                val to = try {
                    // A pasted payment link works too, but its amount never replaces the one on the screen.
                    outputs.map { Recipient(PaymentUri.parse(it.address).address, if (sweep) 0 else btcToSats(it.amount)!!) }
                } catch (e: IllegalArgumentException) { model.message = e.text(); busy = false; return@BusyButton }
                model.createPsbt(id, to, fee!!, sweep) { result = it; busy = false }
            }
        }
    }
}

@Composable
private fun PsbtDone(model: AppModel, entry: WalletEntry, r: PsbtResult, onBack: () -> Unit) = Page("Unsigned PSBT", onBack) { pad ->
    androidx.activity.compose.BackHandler { onBack() }
    Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(14.dp)) {
        Panel("Check before you sign", action = { Badge(entry.net.label, entry.net.colors.first) }) {
            r.recipients.forEach { Amount(it.address, it.sats) }
            r.change?.let { HorizontalDivider(); Text("Change, back to this wallet", color = MaterialTheme.colorScheme.onSurfaceVariant); Amount(it.address, it.sats) }
            HorizontalDivider()
            Row { Text("Fee", Modifier.weight(1f)); Text("${formatBtc(r.fee)} ${entry.net.unit}", fontWeight = FontWeight.SemiBold) }
            Text(if (r.inputs == 1) "Spends 1 coin" else "Spends ${r.inputs} coins", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        PsbtExport(model, r.base64, "unsigned-${r.txid.take(8)}.psbt") { model.ticket = Tickets.psbt(r, entry.net) }
        Text("This wallet holds no keys. Sign the PSBT with your hardware wallet or signing app, then broadcast it from there.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Amount(address: String, sats: Long) = Column {
    Mono(address)
    Text(formatBtc(sats), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

/** The ways out of the app for a PSBT: animated QR code, file, text and paper. */
@Composable
fun ColumnScope.PsbtExport(model: AppModel, base64: String, file: String, onPrint: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) scope.launch {
            if (model.tryIo { context.contentResolver.openOutputStream(uri)!!.use { it.write(Base64.decode(base64, Base64.DEFAULT)) } } != null) model.message = "Saved"
        }
    }
    BusyButton("Show as QR code", Icons.Rounded.QrCode2, false) { model.qr = QrContent("PSBT", base64, true) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton({ save.launch(file) }, Modifier.weight(1f)) { Text("Save file") }
        OutlinedButton({ context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, base64), "Share PSBT")) }, Modifier.weight(1f)) { Text("Share") }
    }
    ValueBox("PSBT", base64, { copy(context, model, "PSBT", base64) }, null, onPrint)
}
