package io.github.valerio_vaccaro.bittools.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.valerio_vaccaro.bittools.*
import io.github.valerio_vaccaro.bittools.core.*
import io.github.valerio_vaccaro.bittools.print.Tickets
import kotlinx.coroutines.launch

private const val UNIT = "tBTC"
private val Change = Color(0xFF2E9E6B)
private val Mine = Color(0xFF2B8CB3)
private val Away = Color(0xFFF7931A)
private val FeeColor = Color(0xFFD9534F)
private val Foreign = Color(0xFF7D8394)

@Composable
fun SignPsbtScreen(model: AppModel, id: String) {
    SecureScreen()
    val entry = model.mnemonics.firstOrNull { it.id == id } ?: return
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var passphrase by remember { mutableStateOf("") }
    var psbt by remember { mutableStateOf<String?>(null) }
    var view by remember { mutableStateOf<TxView?>(null) }
    var signed by remember { mutableStateOf<SignedPsbt?>(null) }
    var busy by remember { mutableStateOf(false) }
    /** Only on request: Android 5 would open the keyboard for a text field by itself. */
    var askPassphrase by remember { mutableStateOf(false) }

    fun close() { psbt = null; view = null; signed = null; text = "" }
    fun signer() = PsbtSigner(Seed(entry.words, passphrase, Net.TESTNET4))
    val scan = rememberLauncherForActivityResult(PsbtScanActivity.Contract()) { if (it != null) { view = null; signed = null; psbt = it } }

    // Read again when the passphrase changes, because it decides which addresses belong to the mnemonic.
    LaunchedEffect(psbt, passphrase) {
        val p = psbt ?: return@LaunchedEffect
        val v = model.tryIo { signer().read(p) }
        if (v == null && view == null) psbt = null else view = v ?: view
    }
    BackHandler(psbt != null) { close() }

    val done = signed
    val scroll = rememberScrollState()
    LaunchedEffect(psbt, signed) { scroll.scrollTo(0) }
    val v = done?.view ?: view
    Page(if (done != null) "Signed PSBT" else "Sign a PSBT", { if (psbt != null) close() else model.back() }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(scroll).padding(16.dp), Arrangement.spacedBy(14.dp)) {
            if (v == null) {
                TestOnlyBanner()
                Panel("Import with ${entry.name}") {
                    Text("Scan a still or an animated QR code, for example from a watch-only wallet of this app on another phone.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    BusyButton("Scan the PSBT", Icons.Rounded.QrCodeScanner, psbt != null) { scan.launch(Unit) }
                    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Or paste it here") }, minLines = 3, maxLines = 6,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii))
                    OutlinedButton({
                        try {
                            psbt = android.util.Base64.encodeToString(PsbtScan().add(text) ?: throw IllegalArgumentException("This is only one part of an animated code"), android.util.Base64.NO_WRAP)
                        } catch (e: IllegalArgumentException) { model.message = e.text() }
                    }, Modifier.fillMaxWidth().height(52.dp), enabled = text.isNotBlank() && psbt == null) { Text("Open") }
                }
                return@Column
            }

            if (v.mainnet) Banner("This PSBT is for mainnet. Mnemonics here only sign for test networks, so it cannot be signed. Its addresses are shown in their testnet form.")
            if (done != null) Banner(if (done.rawTx != null) "Fully signed: ${done.signedNow} of ${v.inputs.size} coins signed now." else "${done.signedNow} of ${v.inputs.size} coins signed. Others still have to sign.",
                Icons.Rounded.CheckCircle, false)
            Panel("Transaction", action = { Badge("Test networks", Color(0xFF1C6E8C)) }) {
                TxGraph(v)
                HorizontalDivider()
                v.spent?.let { if (v.inputs.any { i -> i.own != null }) Line("Leaves this mnemonic", amount(it)) }
                Line("Fee", v.fee?.let(::amount) ?: "unknown")
                done?.vsize?.let { size -> v.fee?.let { Line("Fee rate", "%.1f sat/vB".format(java.util.Locale.US, it.toDouble() / size)) } }
                if (v.lockTime != 0L) Line("Lock time", "${v.lockTime}")
            }
            if (v.fee != null && v.fee > v.outputs.filter { it.own == null }.sumOf { it.sats }.coerceAtLeast(1000) / 4) Banner("The fee is high compared with the amount sent.")

            if (done == null) {
                if (askPassphrase || passphrase.isNotEmpty()) PassphraseField(passphrase) { passphrase = it }
                else TextButton({ askPassphrase = true }) { Text("This mnemonic has a passphrase") }
                if (v.signable == 0) Banner(if (v.inputs.any { it.own != null && it.signed }) "The coins of this mnemonic are already signed."
                    else "No coin in this PSBT can be signed with this mnemonic. Check the mnemonic and the passphrase.", Icons.Rounded.Info, false)
                BusyButton(if (v.signable == 1) "Sign 1 coin" else "Sign ${v.signable} coins", Icons.Rounded.Draw, busy, v.signable > 0 && !v.mainnet) {
                    busy = true
                    scope.launch { signed = model.tryIo { signer().sign(v.base64) }; busy = false }
                }
            } else {
                PsbtExport(model, v.base64, "signed-${v.txid.take(8)}.psbt") { model.ticket = Tickets.signedPsbt(done) }
                done.rawTx?.let { raw ->
                    val context = LocalContext.current
                    ValueBox("Transaction to broadcast", raw, { copy(context, model, "Transaction", raw) }, { model.qr = QrContent("Transaction", raw) }, null)
                    Text("The app does not send it. Give the PSBT back to the wallet that made it, or broadcast the transaction with any node or explorer of the right test network.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Panel(if (v.inputs.size == 1) "1 input" else "${v.inputs.size} inputs") {
                v.inputs.forEachIndexed { i, x ->
                    if (i > 0) HorizontalDivider()
                    Entry(i, if (x.own != null) "Yours" else "Not yours", if (x.own != null) Mine else Foreign, x.sats, x.address, x.own)
                    if (x.signed) Small("Signed")
                    Small("Coin ${shorten(x.outpoint, 10, 10)}")
                    x.problem?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            }
            Panel(if (v.outputs.size == 1) "1 output" else "${v.outputs.size} outputs") {
                v.outputs.forEachIndexed { i, x -> if (i > 0) HorizontalDivider(); Entry(i, x.label, x.color, x.sats, x.address, x.own) }
            }
            ValueBox("Transaction id", v.txid, LocalContext.current.let { c -> { copy(c, model, "Transaction id", v.txid) } }, null, null)
        }
    }
}

private val TxOutput.label get() = when { !spendable -> "Data"; own == null -> "Recipient"; own.change -> "Change"; else -> "Your address" }
private val TxOutput.color get() = when { !spendable -> Foreign; own == null -> Away; own.change -> Change; else -> Mine }
private fun amount(sats: Long) = "${if (sats < 0) "-" else ""}${formatBtc(kotlin.math.abs(sats))} $UNIT"

@Composable
private fun PassphraseField(value: String, onChange: (String) -> Unit) = OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text("Passphrase, if the mnemonic has one") },
    supportingText = { Text("Not saved") }, singleLine = true, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password))

@Composable
private fun Line(label: String, value: String) = Row { Text(label, Modifier.weight(1f)); Text(value, fontWeight = FontWeight.SemiBold) }

@Composable
private fun Small(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)

@Composable
private fun Entry(i: Int, label: String, color: Color, sats: Long?, address: String, own: Own?) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$i", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Badge(label, color)
        Spacer(Modifier.weight(1f))
        Text(sats?.let(::formatBtc) ?: "?", fontWeight = FontWeight.SemiBold)
    }
    Mono(address)
    if (own != null) Small("${own.type.label}, ${own.path}")
}

private class Node(val label: String, val sats: Long?, val color: Color)

/** Keeps at most [max] boxes; the rest share the last one. */
private fun List<Node>.folded(max: Int): List<Node> {
    if (size <= max) return this
    val rest = drop(max - 1)
    return take(max - 1) + Node("${rest.size} more", if (rest.all { it.sats != null }) rest.sumOf { it.sats!! } else null, Foreign)
}

/** Coins flow from the left through the transaction to the right; the thicker a stream, the more it carries. */
@Composable
fun TxGraph(v: TxView) {
    val left = v.inputs.map { Node(if (it.own != null) "Your coin" else "Other coin", it.sats, if (it.own != null) Mine else Foreign) }.folded(6)
    val right = v.outputs.map { Node(it.label, it.sats, it.color) }.folded(6) + Node("Fee", v.fee, FeeColor)
    val slot = 58.dp
    val height = slot * maxOf(left.size, right.size)
    val total = maxOf(left.sumOf { it.sats ?: 0 }, right.sumOf { it.sats ?: 0 }, 1).toFloat()
    val hub = MaterialTheme.colorScheme.outline
    Row(Modifier.fillMaxWidth().height(height), verticalAlignment = Alignment.CenterVertically) {
        Nodes(left, slot, Modifier.weight(1.25f))
        Canvas(Modifier.weight(1f).fillMaxHeight()) {
            val mid = size.width / 2
            val bar = 7.dp.toPx()
            val flow = minOf(44.dp.toPx(), size.height * .7f)
            fun side(nodes: List<Node>, from: Float, to: Float) {
                val widths = nodes.map { maxOf(1.5.dp.toPx(), (it.sats ?: 0) / total * flow) }
                var at = (size.height - widths.sum()) / 2
                val top = (size.height - slot.toPx() * nodes.size) / 2
                nodes.forEachIndexed { i, n ->
                    val y = top + slot.toPx() * (i + .5f)
                    val hubY = at + widths[i] / 2
                    at += widths[i]
                    val path = Path().apply { moveTo(from, y); cubicTo((from + to) / 2, y, (from + to) / 2, hubY, to, hubY) }
                    drawPath(path, n.color.copy(alpha = .75f), style = Stroke(widths[i]))
                }
            }
            side(left, 0f, mid)
            side(right, size.width, mid)
            val h = flow + 14.dp.toPx()
            drawRoundRect(hub, Offset(mid - bar / 2, (size.height - h) / 2), Size(bar, h), CornerRadius(bar / 2))
        }
        Nodes(right, slot, Modifier.weight(1.25f))
    }
}

@Composable
private fun Nodes(nodes: List<Node>, slot: androidx.compose.ui.unit.Dp, modifier: Modifier) = Column(modifier) {
    nodes.forEach { n ->
        Box(Modifier.height(slot).padding(vertical = 4.dp), Alignment.Center) {
            Row(Modifier.fillMaxSize().clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                Box(Modifier.width(4.dp).fillMaxHeight().background(n.color))
                Column(Modifier.padding(horizontal = 8.dp).fillMaxHeight(), Arrangement.Center) {
                    Text(n.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(n.sats?.let(::formatBtc) ?: "unknown", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}
