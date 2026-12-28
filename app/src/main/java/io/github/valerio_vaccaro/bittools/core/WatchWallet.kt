package io.github.valerio_vaccaro.bittools.core

import androidx.annotation.VisibleForTesting
import org.bitcoindevkit.Address
import org.bitcoindevkit.Amount
import org.bitcoindevkit.ChainPosition
import org.bitcoindevkit.Descriptor
import org.bitcoindevkit.ElectrumClient
import org.bitcoindevkit.FeeRate
import org.bitcoindevkit.KeychainKind
import org.bitcoindevkit.FullScanScriptInspector
import org.bitcoindevkit.Persister
import org.bitcoindevkit.Psbt
import org.bitcoindevkit.Script
import org.bitcoindevkit.ScriptAmount
import org.bitcoindevkit.TxBuilder
import org.bitcoindevkit.Update
import org.bitcoindevkit.Wallet
import java.io.File
import kotlin.math.max
import kotlin.math.roundToLong

enum class Usage { UNUSED, MEMPOOL, USED }

data class AddressRow(
    val index: Int, val address: String, val change: Boolean, val usage: Usage,
    val received: Long, val balance: Long, val txids: List<String>,
)

data class TxRow(val txid: String, val delta: Long, val height: Int?, val time: Long?)

/** Everything the screens show, read in one go so that they never touch the wallet itself. */
data class WalletState(
    val confirmed: Long, val pending: Long, val total: Long, val tip: Int,
    val receiving: List<AddressRow>, val change: List<AddressRow>, val hasChange: Boolean, val ranged: Boolean,
    val transactions: List<TxRow>,
)

data class Recipient(val address: String, val sats: Long)

data class PsbtResult(
    val base64: String, val txid: String, val fee: Long, val inputs: Int, val vsizeUnsigned: Long,
    val recipients: List<Recipient>, val change: Recipient?,
)

/** A watch-only BDK wallet kept in an SQLite file. Calls block; use them away from the main thread. */
class WatchWallet(private val external: String, private val change: String?, private val net: Net, file: File) {
    private val persister: Persister
    @VisibleForTesting internal val wallet: Wallet

    init {
        val exists = file.length() > 0
        file.parentFile?.mkdirs()
        persister = Persister.newSqlite(file.path)
        val e = Descriptor(external, net.kind)
        val c = change?.let { Descriptor(it, net.kind) }
        wallet = when {
            exists && c != null -> Wallet.load(e, c, persister)
            exists -> Wallet.loadSingle(e, persister)
            c != null -> Wallet(e, c, net.bdk, persister)
            else -> Wallet.createSingle(e, net.bdk, persister)
        }
        if (!exists) wallet.persist(persister)
    }

    /**
     * Only the short parts lock the wallet, so it can be used while the network is slow.
     *
     * @param checked is told how many addresses were looked up so far, on the calling thread
     */
    fun sync(server: ServerConfig, gap: Int, checked: (Int) -> Unit) = connect(server, net) { client ->
        var n = 0
        val inspector = object : FullScanScriptInspector {
            override fun inspect(keychain: KeychainKind, index: UInt, script: Script) = checked(++n)
        }
        client.populateTxCache(wallet.transactions().map { it.transaction })
        apply(client.fullScan(synchronized(this) { wallet.startFullScan().inspectSpksForAllKeychains(inspector).build() }, gap.toULong(), BATCH, false))
        // A full scan only adds. This second pass also notices transactions that left the mempool.
        if (wallet.transactions().any { it.chainPosition is ChainPosition.Unconfirmed }) {
            apply(client.sync(synchronized(this) { wallet.startSyncWithRevealedSpks().build() }, BATCH, false))
        }
    }

    @Synchronized
    private fun apply(update: Update) {
        wallet.applyUpdate(update)
        wallet.persist(persister)
    }

    /** @param extra how many addresses to list after the last used one */
    @Synchronized
    fun state(extra: Int): WalletState {
        val txs = wallet.transactions()
        val spentIn = HashMap<String, MutableList<String>>()
        val mempoolTxs = HashSet<String>()
        val rows = txs.map { t ->
            val id = t.transaction.computeTxid().toString()
            val pos = t.chainPosition
            if (pos is ChainPosition.Unconfirmed) mempoolTxs += id
            t.transaction.input().forEach { spentIn.getOrPut("${it.previousOutput.txid}:${it.previousOutput.vout}") { ArrayList() } += id }
            val v = wallet.sentAndReceived(t.transaction)
            val confirmed = pos as? ChainPosition.Confirmed
            TxRow(id, v.received.toSat().toLong() - v.sent.toSat().toLong(),
                confirmed?.confirmationBlockTime?.blockId?.height?.toInt(),
                confirmed?.confirmationBlockTime?.confirmationTime?.toLong() ?: (pos as? ChainPosition.Unconfirmed)?.timestamp?.toLong())
        }.sortedWith(compareByDescending<TxRow> { it.height ?: Int.MAX_VALUE }.thenByDescending { it.time ?: Long.MAX_VALUE })

        val outputs = wallet.listOutput().groupBy { it.keychain to it.derivationIndex.toInt() }
        val ranged = Descriptor(external, net.kind).hasWildcard()

        fun table(k: KeychainKind): List<AddressRow> {
            val lastUsed = outputs.keys.filter { it.first == k }.maxOfOrNull { it.second } ?: -1
            val revealed = wallet.derivationIndex(k)?.toInt() ?: -1
            val count = if (ranged) max(lastUsed, revealed) + 1 + extra else 1
            return (0 until count).map { i ->
                val outs = outputs[k to i].orEmpty()
                val ids = outs.flatMap { o ->
                    val id = o.outpoint.txid.toString()
                    listOf(id) + spentIn["$id:${o.outpoint.vout}"].orEmpty()
                }.distinct()
                AddressRow(i, wallet.peekAddress(k, i.toUInt()).address.toString(), k == KeychainKind.INTERNAL,
                    when { outs.isEmpty() -> Usage.UNUSED; ids.any { it in mempoolTxs } -> Usage.MEMPOOL; else -> Usage.USED },
                    outs.sumOf { it.txout.value.toSat().toLong() },
                    outs.filter { !it.isSpent }.sumOf { it.txout.value.toSat().toLong() }, ids)
            }
        }

        val b = wallet.balance()
        return WalletState(
            b.confirmed.toSat().toLong(),
            (b.trustedPending.toSat() + b.untrustedPending.toSat() + b.immature.toSat()).toLong(),
            b.total.toSat().toLong(), wallet.latestCheckpoint().height.toInt(),
            table(KeychainKind.EXTERNAL), if (change != null) table(KeychainKind.INTERNAL) else emptyList(),
            change != null, ranged, rows,
        )
    }

    /** @param sweep send everything to the only recipient, whose amount is then ignored */
    @Synchronized
    fun createPsbt(recipients: List<Recipient>, satPerVb: Double, sweep: Boolean): PsbtResult {
        require(recipients.isNotEmpty()) { "Add at least one recipient" }
        require(satPerVb > 0) { "Enter a fee rate" }
        var b = TxBuilder().feeRate(feeRate(satPerVb))
        val scripts = recipients.map { parseAddress(it.address, net).scriptPubkey() }
        b = if (sweep) {
            require(recipients.size == 1) { "Sending everything needs exactly one recipient" }
            b.drainWallet().drainTo(scripts[0])
        } else {
            b.setRecipients(recipients.mapIndexed { i, r -> ScriptAmount(scripts[i], Amount.fromSat(r.sats.toULong())) })
        }
        val psbt = b.finish(wallet)
        wallet.persist(persister) // remembers the change address, so the next PSBT takes a new one
        return describe(psbt, scripts.map { it.toBytes().toList() })
    }

    private fun describe(psbt: Psbt, wanted: List<List<Byte>>): PsbtResult {
        val tx = psbt.extractTxUncheckedFeeRate()
        val left = wanted.toMutableList()
        val sent = ArrayList<Recipient>()
        var change: Recipient? = null
        tx.output().forEach {
            val r = Recipient(Address.fromScript(it.scriptPubkey, net.bdk).toString(), it.value.toSat().toLong())
            if (left.remove(it.scriptPubkey.toBytes().toList())) sent += r else change = r
        }
        return PsbtResult(psbt.serialize(), tx.computeTxid().toString(), psbt.fee().toLong(), tx.input().size, tx.vsize().toLong(), sent, change)
    }

    companion object {
        private const val BATCH: ULong = 10u

        // BDK takes whole sat/vB only, but also sat per 1000 weight units, which is 250 times finer.
        fun feeRate(satPerVb: Double): FeeRate = FeeRate.fromSatPerKwu((satPerVb * 250).roundToLong().toULong())

        fun parseAddress(address: String, net: Net): Address = try {
            Address(address, net.bdk)
        } catch (e: Exception) {
            throw IllegalArgumentException("Not a valid ${net.label} address: ${shorten(address)}", e)
        }

        fun <T> connect(server: ServerConfig, net: Net, block: (ElectrumClient) -> T): T =
            ElectrumClient(server.url, null, 20u, 2u, server.verify).use { client ->
                val genesis = client.serverFeatures().genesisHash.toString()
                check(genesis == net.genesis) { "${server.url} is not a ${net.label} server" }
                block(client)
            }

        /** Suggested sat/vB for confirmation in about [blocks] blocks, or null when the server has none. */
        fun estimateFee(server: ServerConfig, net: Net, blocks: Int): Double? = connect(server, net) {
            (it.estimateFee(blocks.toULong()) * 100_000).takeIf { r -> r > 0 }
        }
    }
}

data class ServerConfig(val url: String, val verify: Boolean)
