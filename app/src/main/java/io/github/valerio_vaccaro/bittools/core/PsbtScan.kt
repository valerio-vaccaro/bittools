package io.github.valerio_vaccaro.bittools.core

import com.sparrowwallet.hummingbird.Bytewords
import com.sparrowwallet.hummingbird.fountain.FountainEncoder
import com.sparrowwallet.hummingbird.fountain.fragmentsOf
import java.util.zip.CRC32
import kotlin.experimental.xor

/**
 * Collects a PSBT from one QR code or from the frames of an animated one, in any order.
 *
 * It understands UR (`crypto-psbt`, `psbt` and `bytes`), Base64 and hex. The decoder of the UR library
 * needs Android 7, so the parts are put together here.
 */
class PsbtScan {
    private var first: FountainEncoder.Part? = null
    private val seen = HashSet<Long>()
    private val simple = HashMap<Int, ByteArray>()
    private val mixed = ArrayList<Pair<Set<Int>, ByteArray>>()

    val total get() = first?.seqLen ?: 1
    val received get() = simple.size

    /** @return the PSBT once it is complete, and null while parts are missing */
    fun add(text: String): ByteArray? {
        val t = text.trim()
        if (!t.startsWith("ur:", true)) return checked(plain(t))
        val s = t.lowercase().substring(3).split('/')
        require(s.size in 2..3 && s[0] in TYPES) { "This QR code is not a PSBT" }
        val data = try {
            Bytewords.decode(s.last(), Bytewords.Style.MINIMAL)
        } catch (e: Exception) { throw IllegalArgumentException("This part cannot be read", e) }
        if (s.size == 2) return checked(cborBytes(data))
        return receive(try { FountainEncoder.Part.fromCborBytes(data) } catch (e: Exception) { throw IllegalArgumentException("This part cannot be read", e) })
    }

    private fun receive(part: FountainEncoder.Part): ByteArray? {
        require(part.seqLen in 1..MAX_PARTS && part.messageLen in 1..part.seqLen.toLong() * part.data.size) { "This part cannot be read" }
        val f = first
        if (f == null || f.checksum != part.checksum || f.seqLen != part.seqLen || f.messageLen != part.messageLen || f.data.size != part.data.size) {
            // Another animation: start over.
            first = part; seen.clear(); simple.clear(); mixed.clear()
        }
        if (seen.add(part.seqNum)) reduce(fragmentsOf(part) to part.data)
        if (simple.size < part.seqLen) return null
        val message = ByteArray(part.messageLen)
        for (i in message.indices) message[i] = simple.getValue(i / part.data.size)[i % part.data.size]
        if (CRC32().apply { update(message) }.value != part.checksum) {
            first = null
            throw IllegalArgumentException("The parts do not fit together, scan again")
        }
        return checked(cborBytes(message))
    }

    /** Later frames hold several fragments combined with XOR; known ones are taken out until one remains. */
    private fun reduce(new: Pair<Set<Int>, ByteArray>) {
        val queue = ArrayDeque(listOf(new))
        while (queue.isNotEmpty()) {
            var (ids, data) = queue.removeFirst()
            for (i in ids) simple[i]?.let { data = xor(data, it); ids = ids - i }
            for ((other, d) in mixed) if (other.size < ids.size && ids.containsAll(other)) { data = xor(data, d); ids = ids - other }
            when {
                ids.isEmpty() || mixed.any { it.first == ids } -> {}
                ids.size == 1 -> { simple[ids.single()] = data; queue += mixed; mixed.clear() }
                else -> {
                    val larger = mixed.filter { it.first.containsAll(ids) }
                    mixed.removeAll(larger.toSet()); mixed += ids to data; queue += larger
                }
            }
        }
    }

    private fun xor(a: ByteArray, b: ByteArray) = ByteArray(a.size) { a[it] xor b[it] }

    companion object {
        private val TYPES = listOf("crypto-psbt", "psbt", "bytes")
        private const val MAX_PARTS = 5000
        private val MAGIC = byteArrayOf(0x70, 0x73, 0x62, 0x74, -1)

        private fun checked(b: ByteArray): ByteArray {
            require(b.size > 5 && b.copyOf(5).contentEquals(MAGIC)) { "This is not a PSBT" }
            return b
        }

        private fun plain(t: String): ByteArray {
            val s = t.filterNot { it.isWhitespace() }
            return when {
                s.startsWith("70736274ff", true) && s.length % 2 == 0 && s.all { it.digitToIntOrNull(16) != null } ->
                    ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
                s.startsWith("cHNidP") -> fromBase64(s)
                else -> throw IllegalArgumentException("This is not a PSBT")
            }
        }

        private fun fromBase64(s: String): ByteArray {
            val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
            val out = java.io.ByteArrayOutputStream(s.length * 3 / 4)
            var bits = 0; var n = 0
            for (c in s.trimEnd('=')) {
                val v = alphabet.indexOf(c)
                require(v >= 0) { "The PSBT has a wrong character: $c" }
                bits = (bits shl 6 or v) and 0xffff; n += 6
                if (n >= 8) { n -= 8; out.write(bits shr n) }
            }
            return out.toByteArray()
        }

        /** The content of a CBOR byte string. */
        private fun cborBytes(b: ByteArray): ByteArray {
            fun u(i: Int) = b.getOrElse(i) { 0 }.toInt() and 0xff
            val extra = when (u(0)) { in 0x40..0x57 -> 0; 0x58 -> 1; 0x59 -> 2; 0x5a -> 4; else -> throw IllegalArgumentException("This is not a PSBT") }
            val length = if (extra == 0) (u(0) and 0x1f).toLong() else (1..extra).fold(0L) { n, i -> n shl 8 or u(i).toLong() }
            require(length == b.size - 1L - extra) { "The PSBT is incomplete" }
            return b.copyOfRange(1 + extra, b.size)
        }
    }
}
