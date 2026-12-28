package io.github.valerio_vaccaro.bittools.print

import io.github.valerio_vaccaro.bittools.BuildConfig
import io.github.valerio_vaccaro.bittools.core.AddressRow
import io.github.valerio_vaccaro.bittools.core.Net
import io.github.valerio_vaccaro.bittools.core.PsbtResult
import io.github.valerio_vaccaro.bittools.core.SignedPsbt
import io.github.valerio_vaccaro.bittools.core.Usage
import io.github.valerio_vaccaro.bittools.core.formatBtc
import io.github.valerio_vaccaro.bittools.core.shorten
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class Item {
    data class Text(val text: String, val size: Int = 1, val bold: Boolean = false, val center: Boolean = false) : Item()
    data class Columns(val left: String, val right: String) : Item()
    data class Qr(val data: String) : Item()
    data object Line : Item()
    data object Logo : Item()
}

/** Content for paper, independent of the printer. */
data class Ticket(val name: String, val items: List<Item>) {
    /** The document format of the thprnt app. */
    fun toThprnt(): String = JSONArray(items.map {
        when (it) {
            is Item.Text -> JSONObject().put("type", "text").put("text", it.text).put("size", it.size)
                .put("bold", it.bold).put("align", if (it.center) "center" else "left")
            is Item.Columns -> JSONObject().put("type", "columns").put("left", it.left).put("right", it.right)
            is Item.Qr -> JSONObject().put("type", "qr").put("data", it.data).put("align", "center")
                .apply { if (it.data.length > 150) put("width", 576) } // thprnt limits this to the paper
            Item.Logo -> JSONObject().put("type", "image").put("base64", Logo.png).put("width", Logo.SIZE).put("align", "center")
                .put("orientation", "portrait").put("dither", "none").put("threshold", 50).put("brightness", 0).put("contrast", 0)
                .put("auto_contrast", false).put("invert", false).put("mirror", false).put("sharpen", 0)
            Item.Line -> JSONObject().put("type", "line")
        }
    }).toString()
}

const val TEST_ONLY = "ONLY FOR TESTNET AND SIGNET. Never use it with real funds on mainnet."

/** Up to here a module is at least two dots wide on 58 mm paper; smaller ones do not scan. */
const val MAX_PRINT_QR = 2000

object Tickets {
    private fun build(name: String, title: String, subtitle: String, body: MutableList<Item>.() -> Unit) = Ticket(name, buildList {
        add(Item.Logo)
        add(Item.Text(title, 2, bold = true, center = true))
        add(Item.Text(subtitle, center = true))
        add(Item.Line)
        body()
        add(Item.Line)
        add(Item.Text("BitTools ${BuildConfig.VERSION_NAME}  " + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()), center = true))
    })

    private fun MutableList<Item>.qr(data: String) {
        if (data.length <= MAX_PRINT_QR) add(Item.Qr(data)) else add(Item.Text("(too long for a printed QR code)", center = true))
    }

    fun address(address: String, net: Net, label: String) = build("Address", "ADDRESS", net.label) {
        qr("bitcoin:$address"); add(Item.Text(address, bold = true, center = true)); add(Item.Text(label, center = true))
    }

    fun descriptor(descriptor: String, net: Net?, label: String, secret: Boolean = false) = build("Descriptor", "DESCRIPTOR", net?.label ?: "Test networks") {
        add(Item.Text(label, bold = true, center = true))
        if (secret) add(Item.Text("Contains the private key! $TEST_ONLY", bold = true, center = true))
        qr(descriptor); add(Item.Text(descriptor))
    }

    fun addressTable(rows: List<AddressRow>, net: Net, label: String) = build("Address table", if (rows.firstOrNull()?.change == true) "CHANGE" else "RECEIVING", "$label, ${net.label}") {
        rows.forEach {
            add(Item.Columns("#${it.index}  ${it.usage.word()}", if (it.usage == Usage.UNUSED) "" else formatBtc(it.balance)))
            add(Item.Text(it.address))
        }
    }

    fun balance(name: String, net: Net, confirmed: Long, pending: Long, total: Long) = build("Balance", "BALANCE", net.label) {
        add(Item.Text(name, bold = true, center = true))
        add(Item.Columns("Confirmed", formatBtc(confirmed))); add(Item.Columns("Pending", formatBtc(pending)))
        add(Item.Columns("Total ${net.unit}", formatBtc(total)))
    }

    fun psbt(p: PsbtResult, net: Net) = build("PSBT", "PSBT", net.label) {
        p.recipients.forEach { add(Item.Text(it.address)); add(Item.Columns("", formatBtc(it.sats))) }
        p.change?.let { add(Item.Columns("Change ${shorten(it.address, 6, 6)}", formatBtc(it.sats))) }
        add(Item.Columns("Fee", formatBtc(p.fee))); add(Item.Text("txid (before signing) ${p.txid}"))
        qr(p.base64)
    }

    fun signedPsbt(s: SignedPsbt) = build("PSBT", "PSBT", if (s.rawTx != null) "Signed, test networks" else "Partly signed, test networks") {
        s.view.outputs.forEach {
            add(Item.Text(it.address)); add(Item.Columns(when { it.own == null -> ""; it.own.change -> "Change"; else -> "Own address" }, formatBtc(it.sats)))
        }
        s.view.fee?.let { add(Item.Columns("Fee", formatBtc(it))) }
        add(Item.Text("txid ${s.view.txid}"))
        qr(s.view.base64)
    }

    fun mnemonic(name: String, words: String, fingerprint: String, origin: String, withQr: Boolean) = build("Mnemonic", "MNEMONIC", name) {
        add(Item.Text(TEST_ONLY, bold = true, center = true)); add(Item.Line)
        val w = words.split(' ')
        val half = (w.size + 1) / 2
        for (i in 0 until half) add(Item.Columns("%2d %s".format(i + 1, w[i]), w.getOrNull(half + i)?.let { "%2d %-8s".format(half + i + 1, it) } ?: ""))
        add(Item.Line)
        add(Item.Text("Fingerprint $fingerprint")); if (origin.isNotEmpty()) add(Item.Text(origin))
        if (withQr) qr(words)
    }

    fun test() = build("Test page", "BITTOOLS", "Printer test") {
        add(Item.Columns("Left", "Right")); add(Item.Text("The quick brown fox jumps over the lazy dog 0123456789"))
        qr("https://github.com/bitcoin/bips")
    }

    private fun Usage.word() = when (this) { Usage.UNUSED -> "unused"; Usage.MEMPOOL -> "mempool"; Usage.USED -> "used" }
}
