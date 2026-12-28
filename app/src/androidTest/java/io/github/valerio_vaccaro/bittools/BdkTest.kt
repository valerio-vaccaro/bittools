package io.github.valerio_vaccaro.bittools

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.valerio_vaccaro.bittools.core.*
import io.github.valerio_vaccaro.bittools.data.Vault
import io.github.valerio_vaccaro.bittools.print.*
import io.github.valerio_vaccaro.bittools.ui.UrFrames
import org.bitcoindevkit.*
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Runs BDK itself, so it needs a device. Published test vectors wherever there are some. */
@RunWith(AndroidJUnit4::class)
class BdkTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val abandon = "abandon ".repeat(11) + "about"

    @Test fun bip85Vectors() {
        // https://github.com/bitcoin/bips/blob/master/bip-0085.mediawiki
        val root = DescriptorSecretKey.fromString("xprv9s21ZrQH143K2LBWUUQRFXhucrQqBpKdRRxNVq2zBqsx8HVqFk2uYo8kmbaLLHRdqtQpUm98uKfu3vca1LqdGhUtyoFnCNkfmXRyPXLjbKb")
        assertEquals("girl mad pet galaxy egg matter matrix prison refuse sense ordinary nose", Bip85.mnemonic(root, 12, 0))
        assertEquals("near account window bike charge season chef number sketch tomorrow excuse sniff circle vital hockey outdoor supply token", Bip85.mnemonic(root, 18, 0))
        assertEquals("puppy ocean match cereal symbol another shed magic wrap hammer bulb intact gadget divorce twin tonight reason outdoor destroy simple truth cigar social volcano", Bip85.mnemonic(root, 24, 0))
    }

    @Test fun accountDescriptors() {
        val seed = Seed(abandon, "", Net.SIGNET)
        assertEquals("73c5da0a", seed.fingerprint)
        val a = seed.account(ScriptType.SEGWIT, 0)
        assertEquals("tb1q6rz28mcfaxtmd6v789l9rrlrusdprr9pqcpvkl", deriveAddresses(a.external, Net.SIGNET, 0, 1).single())
        assertEquals("tb1q9u62588spffmq4dzjxsr5l297znf3z6j5p2688", deriveAddresses(a.change, Net.SIGNET, 0, 1).single())
        assertTrue(a.external, a.external.startsWith("wpkh([73c5da0a/84'/1'/0']tpub") || a.external.startsWith("wpkh([73c5da0a/84h/1h/0h]tpub"))
        val t = seed.account(ScriptType.TAPROOT, 0)
        assertTrue(deriveAddresses(t.external, Net.SIGNET, 0, 1).single().startsWith("tb1p"))
        assertEquals("mkpZhYtJu2r87Js3pDiWJDmPte2NRZ8bJV", deriveAddresses(seed.account(ScriptType.LEGACY, 0).external, Net.TESTNET3, 0, 1).single())
        assertEquals("2Mww8dCYPUpKHofjgcXcBCEGmniw9CoaiD2", deriveAddresses(seed.account(ScriptType.NESTED, 0).external, Net.TESTNET3, 0, 1).single())
        assertNotEquals(a.external, seed.account(ScriptType.SEGWIT, 1).external)
        assertNotEquals("73c5da0a", Seed(abandon, "x", Net.SIGNET).fingerprint)
        assertThrows(IllegalArgumentException::class.java) { Seed(abandon, "", Net.MAINNET) }
    }

    @Test fun descriptorForms() {
        val a = Seed(abandon, "", Net.SIGNET).account(ScriptType.SEGWIT, 0)
        val want = DescriptorInput(a.external, a.change, false)
        assertEquals(want, DescriptorInput.parse(a.multipath, Net.SIGNET))
        assertEquals(want, DescriptorInput.parse(" ${a.external}\n", Net.SIGNET))
        assertEquals(want, DescriptorInput.parse(a.external + "\n" + a.change, Net.SIGNET))
        for (d in listOf(a.external, a.change, a.multipath)) assertEquals(d, withChecksum(d.substringBefore('#')))
        assertThrows(Exception::class.java) { DescriptorInput.parse(a.privateMultipath.dropLast(1) + "!", Net.SIGNET) }
        val private = DescriptorInput.parse(a.privateMultipath, Net.SIGNET)
        assertTrue(a.privateMultipath, "tprv" in a.privateMultipath)
        assertEquals(want.copy(hadPrivateKeys = true), private)
        assertFalse("tprv" in private.external + private.change)
        for (bad in listOf("", "tb1qxyz", a.external.dropLast(1) + "!")) assertThrows(bad, Exception::class.java) { DescriptorInput.parse(bad, Net.SIGNET) }
        assertThrows(Exception::class.java) { DescriptorInput.parse(a.multipath, Net.MAINNET) }
    }

    @Test fun walletIsReopened() {
        val file = File(context.cacheDir, "test.sqlite").apply { delete() }
        val a = Seed(abandon, "", Net.TESTNET4).account(ScriptType.SEGWIT, 0)
        val first = WatchWallet(a.external, a.change, Net.TESTNET4, file).state(20)
        assertEquals(20, first.receiving.size)
        assertEquals("tb1q6rz28mcfaxtmd6v789l9rrlrusdprr9pqcpvkl", first.receiving[0].address)
        assertTrue((first.receiving + first.change).all { it.usage == Usage.UNUSED })
        assertEquals(first, WatchWallet(a.external, a.change, Net.TESTNET4, file).state(20))
        file.delete()
    }

    @Test fun vaultRoundTrip() {
        val v = Vault(context)
        val secret = abandon.toByteArray()
        val box = v.encrypt(secret)
        assertFalse(String(box, Charsets.ISO_8859_1).contains("abandon"))
        assertArrayEquals(secret, Vault(context).decrypt(box))
        assertFalse(box.contentEquals(v.encrypt(secret)))
        box[box.size - 1] = (box.last() + 1).toByte()
        assertThrows(Exception::class.java) { v.decrypt(box) }
    }

    /** A transaction from nowhere that pays [outputs]; good enough for the mempool of a test wallet. */
    private fun incoming(net: Net, vararg outputs: Pair<String, Long>): Transaction {
        val b = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(2).put(1).put(ByteArray(32) { 7 }).putInt(0).put(0).putInt(-1).put(outputs.size.toByte())
        for ((address, sats) in outputs) {
            val script = Address(address, net.bdk).scriptPubkey().toBytes()
            b.putLong(sats).put(script.size.toByte()).put(script)
        }
        b.putInt(0)
        return Transaction(b.array().copyOf(b.position()))
    }

    @Test fun mempoolCoinsPsbtAndSigning() {
        for (type in ScriptType.entries) {
            val file = File(context.cacheDir, "psbt.sqlite").apply { delete() }
            val a = Seed(abandon, "", Net.SIGNET).account(type, 0)
            val w = WatchWallet(a.external, a.change, Net.SIGNET, file)
            val mine = deriveAddresses(a.external, Net.SIGNET, 0, 4)
            w.wallet.applyUnconfirmedTxs(listOf(UnconfirmedTx(incoming(Net.SIGNET, mine[0] to 50_000, mine[3] to 30_000), 1_700_000_000u)))

            val s = w.state(5)
            assertEquals(80_000, s.total); assertEquals(80_000, s.pending); assertEquals(0, s.confirmed)
            assertEquals(listOf(Usage.MEMPOOL, Usage.UNUSED, Usage.UNUSED, Usage.MEMPOOL), s.receiving.take(4).map { it.usage })
            assertEquals(listOf(50_000L, 0L, 0L, 30_000L), s.receiving.take(4).map { it.balance })
            assertTrue(s.change.all { it.usage == Usage.UNUSED })

            val to = deriveAddresses(Seed(abandon, "other", Net.SIGNET).account(ScriptType.TAPROOT, 0).external, Net.SIGNET, 0, 2)
            val p = w.createPsbt(listOf(Recipient(to[0], 20_000), Recipient(to[1], 35_000)), 2.5, false)
            assertEquals(setOf(Recipient(to[0], 20_000), Recipient(to[1], 35_000)), p.recipients.toSet())
            assertEquals(2, p.inputs)
            assertTrue(p.change!!.address in s.change.map { it.address })
            assertEquals(80_000, 55_000 + p.fee + p.change!!.sats)

            val keys = a.privateMultipath.substringBefore('#').replace("<0;1>", "0")
            val signed = Psbt(p.base64).apply { sign(listOf(Descriptor(keys, Net.SIGNET.kind))) }.finalize()
            assertTrue("$type ${signed.errors}", signed.couldFinalize)
            val rate = p.fee.toDouble() / signed.psbt.extractTx().vsize().toDouble()
            assertEquals(type.name, 2.5, rate, 0.1)

            signsWithTheMnemonic(p, type, mine, rate)

            val sweep = w.createPsbt(listOf(Recipient(to[0], 0)), 1.0, true)
            assertNull(sweep.change)
            assertEquals(80_000, sweep.fee + sweep.recipients.single().sats)
            for (bad in listOf<() -> Any>(
                { w.createPsbt(listOf(Recipient(to[0], 90_000)), 1.0, false) },
                { w.createPsbt(emptyList(), 1.0, false) },
                { w.createPsbt(listOf(Recipient("bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4", 1000)), 1.0, false) },
            )) assertThrows(Exception::class.java) { bad() }

            qrCodesCanBeRead(p)
            file.delete()
        }
    }

    private fun signsWithTheMnemonic(p: PsbtResult, type: ScriptType, mine: List<String>, rate: Double) {
        val signer = PsbtSigner(Seed(abandon, "", Net.SIGNET))
        val v = signer.read(p.base64)
        assertFalse(v.mainnet)
        assertEquals(setOf(mine[0] to 0L, mine[3] to 3L), v.inputs.map { it.address to it.own!!.index }.toSet())
        assertTrue(v.inputs.all { it.own!!.type == type && it.own.branch == 0L && it.sats in listOf(50_000L, 30_000L) && !it.signed })
        val change = v.outputs.single { it.own != null }
        assertTrue(change.own!!.change)
        assertEquals(p.change, Recipient(change.address, change.sats))
        assertEquals("m/${type.purpose}h/1h/0h/1/${change.own.index}", change.own.path)
        assertEquals(p.recipients.toSet(), v.outputs.filter { it.own == null }.map { Recipient(it.address, it.sats) }.toSet())
        assertEquals(p.fee, v.fee); assertEquals(55_000 + p.fee, v.spent); assertEquals(2, v.signable)

        val s = signer.sign(p.base64)
        assertEquals(2, s.signedNow)
        assertTrue(s.view.inputs.all { it.signed }); assertEquals(0, s.view.signable)
        val tx = Transaction(s.rawTx!!.chunked(2).map { it.toInt(16).toByte() }.toByteArray())
        assertEquals(s.view.txid, tx.computeTxid().toString())
        assertEquals(rate, s.view.fee!! / s.vsize!!.toDouble(), 0.05)
        assertEquals(v.outputs, s.view.outputs)
        assertEquals(v.inputs.map { it.own }, s.view.inputs.map { it.own })
        assertEquals("owners of a finished PSBT", v.inputs.map { it.own }, signer.read(s.view.base64).inputs.map { it.own })
        assertThrows(IllegalArgumentException::class.java) { signer.sign(s.view.base64) }

        // Another passphrase is another wallet: here it owns one recipient, but nothing it could sign.
        val stranger = PsbtSigner(Seed(abandon, "other", Net.SIGNET))
        assertTrue(stranger.read(p.base64).inputs.all { it.own == null })
        assertThrows(IllegalArgumentException::class.java) { stranger.sign(p.base64) }
    }

    /** Changes the raw bytes of a PSBT, as a careless or hostile wallet could. */
    private fun edited(base64: String, change: (String) -> String): String {
        val hex = change(android.util.Base64.decode(base64, 0).toHex())
        return android.util.Base64.encodeToString(hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray(), android.util.Base64.NO_WRAP)
    }

    @Test fun oddPsbts() {
        val file = File(context.cacheDir, "odd.sqlite").apply { delete() }
        val a = Seed(abandon, "", Net.SIGNET).account(ScriptType.SEGWIT, 0)
        val w = WatchWallet(a.external, a.change, Net.SIGNET, file)
        w.wallet.applyUnconfirmedTxs(listOf(UnconfirmedTx(incoming(Net.SIGNET, deriveAddresses(a.external, Net.SIGNET, 0, 1)[0] to 50_000), 1_700_000_000u)))
        val to = deriveAddresses(Seed(abandon, "other", Net.SIGNET).account(ScriptType.SEGWIT, 0).external, Net.SIGNET, 0, 1)[0]
        val p = w.createPsbt(listOf(Recipient(to, 20_000)), 1.0, false).base64
        val signer = PsbtSigner(Seed(abandon, "", Net.SIGNET))
        val plain = signer.read(p)
        val path = "73c5da0a" + "54000080" + "01000080" + "00000080"
        fun count(s: String, part: String) = s.windowed(part.length).count { it == part }
        assertEquals(2, count(android.util.Base64.decode(p, 0).toHex(), path))

        // An output that claims to be ours at a place where another address belongs is not called change.
        val change = plain.outputs.single { it.own != null }.own!!
        fun place(i: Long) = path + "01000000" + "%02x000000".format(i)
        // Its true place is still found by searching the account.
        assertEquals(change, signer.read(edited(p) { it.replace(place(change.index), place(9)) }).outputs.single { it.own != null }.own)
        val foreign = edited(p) { it.replace(path + "01000000", "deadbeef" + path.drop(8) + "01000000") }
        assertEquals("unmarked change", change, signer.read(foreign).outputs.single { it.own != null }.own)

        // A coin of ours whose key is not named is recognised, but cannot be signed.
        val unnamed = signer.read(edited(p) { it.replace(path + "00000000", "deadbeef" + path.drop(8) + "00000000") })
        assertEquals("a key of someone else is named", null, unnamed.inputs.single().own)
        assertEquals(0, unnamed.signable)

        // Keys of mainnet are refused, also when the fingerprint is ours.
        val main = edited(p) { it.replace("5400008001000080", "5400008000000080") }
        assertTrue(signer.read(main).mainnet)
        assertThrows(IllegalArgumentException::class.java) { signer.sign(main) }

        // The previous transaction must be the one that is spent: 50000 becomes 50001.
        val wrong = edited(p) { it.replace("50c3000000000000", "51c3000000000000") }
        assertThrows(Exception::class.java) { signer.read(wrong) }
        for (bad in listOf("", "cHNidP8=", p.dropLast(8))) assertThrows(bad, Exception::class.java) { signer.read(bad) }
        file.delete()
    }

    private fun qrCodesCanBeRead(p: PsbtResult) {
        for (width in listOf(384, 576)) assertEquals(p.base64, decode(TicketBitmap.render(Tickets.psbt(p, Net.SIGNET), width)))
        val frames = UrFrames(p.base64)
        val parts = List(frames.count) { frames.next().also { f -> assertEquals(f, decode(frame(f))) } }
        assertArrayEquals(android.util.Base64.decode(p.base64, 0), PsbtScan().run { parts.firstNotNullOf(::add) })
    }

    private fun frame(text: String) = TicketBitmap.render(Ticket("", listOf(Item.Qr(text))), 576)

    /**
     * Reads the code as a camera would: with the margins of the paper, from several distances and slightly tilted.
     * ZXing misses a few codes in a hundred in one exactly aligned picture, on every version of Android.
     */
    private fun decode(ticket: Bitmap): String {
        val paper = Bitmap.createBitmap(ticket.width + 96, ticket.height + 48, Bitmap.Config.ARGB_8888)
        Canvas(paper).apply { drawColor(Color.WHITE); drawBitmap(ticket, 48f, 24f, null) }
        for (angle in listOf(0f, 1.5f, -2.5f, 4f)) for (scale in listOf(1f, 1.5f, 2f, 3f)) {
            val b = Bitmap.createBitmap((paper.width * scale).toInt(), (paper.height * scale).toInt(), Bitmap.Config.ARGB_8888)
            Canvas(b).apply {
                drawColor(Color.WHITE); scale(scale, scale); rotate(angle, paper.width / 2f, paper.height / 2f)
                drawBitmap(paper, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
            }
            val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
            try {
                return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(b.width, b.height, px))), mapOf(DecodeHintType.TRY_HARDER to true)).text
            } catch (_: ReaderException) {
            }
        }
        throw AssertionError("QR code cannot be read, ticket ${ticket.width} x ${ticket.height}")
    }
}
