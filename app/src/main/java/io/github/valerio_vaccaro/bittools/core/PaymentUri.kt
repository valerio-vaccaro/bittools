package io.github.valerio_vaccaro.bittools.core

import java.math.BigDecimal
import java.net.URLDecoder

/** An address as it is found in QR codes: bare, or as a BIP21 link with an amount. */
data class PaymentUri(val address: String, val sats: Long?) {
    companion object {
        fun parse(text: String): PaymentUri {
            val t = text.trim()
            if (!t.startsWith("bitcoin:", ignoreCase = true)) return PaymentUri(fixCase(t), null)
            val rest = t.substring(8).removePrefix("//")
            val params = rest.substringAfter('?', "").split('&').filter { '=' in it }
                .associate { it.substringBefore('=').lowercase() to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
            params.keys.firstOrNull { it.startsWith("req-") }?.let { throw IllegalArgumentException("This payment request needs “$it”, which is not supported") }
            return PaymentUri(fixCase(rest.substringBefore('?')), params["amount"]?.let(::btcToSats))
        }

        /** Bech32 addresses are often written in capitals to make the QR code smaller. */
        private fun fixCase(a: String) = if (a == a.uppercase() && Regex("^(BC|TB|BCRT)1").containsMatchIn(a)) a.lowercase() else a
    }
}

/** Exact, or null when it is not an amount. */
fun btcToSats(btc: String): Long? = try {
    BigDecimal(btc.trim().replace(',', '.')).movePointRight(8).longValueExact().takeIf { it in 0..2_100_000_000_000_000 }
} catch (_: ArithmeticException) { null } catch (_: NumberFormatException) { null }

fun formatBtc(sats: Long): String = BigDecimal.valueOf(sats, 8).toPlainString()
fun formatSats(sats: Long): String = "%,d".format(java.util.Locale.US, sats).replace(',', ' ')
fun shorten(s: String, head: Int = 10, tail: Int = 8) = if (s.length <= head + tail + 1) s else s.take(head) + "…" + s.takeLast(tail)
