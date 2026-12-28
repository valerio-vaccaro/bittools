package io.github.valerio_vaccaro.bittools.core

import org.bitcoindevkit.Address
import org.bitcoindevkit.Descriptor
import org.bitcoindevkit.KeySource
import org.bitcoindevkit.Network
import org.bitcoindevkit.NetworkKind
import org.bitcoindevkit.Psbt
import org.bitcoindevkit.Script

/** Where an address sits in the wallet of a mnemonic. Always checked by deriving the address again. */
data class Own(val type: ScriptType, val account: String, val branch: Long, val index: Long) {
    val path get() = "$account/$branch/$index"
    val change get() = branch == 1L
}

data class TxInput(val outpoint: String, val address: String, val sats: Long?, val own: Own?, val signed: Boolean, val problem: String?)

/** @param spendable false for data outputs, which have no address */
data class TxOutput(val address: String, val sats: Long, val own: Own?, val spendable: Boolean)

/** What a PSBT does, seen by one mnemonic. [mainnet] is set when it names keys of mainnet. */
data class TxView(
    val base64: String, val txid: String, val inputs: List<TxInput>, val outputs: List<TxOutput>,
    val fee: Long?, val lockTime: Long, val mainnet: Boolean,
) {
    val signable get() = inputs.count { it.own != null && !it.signed && it.problem == null }
    /** What leaves the wallet, fee included; null when an amount is unknown. */
    val spent: Long? get() = if (inputs.any { it.own != null && it.sats == null }) null
        else inputs.sumOf { if (it.own != null) it.sats!! else 0 } - outputs.sumOf { if (it.own != null) it.sats else 0 }
}

/** @param rawTx the finished transaction in hex, or null while signatures of others are missing */
data class SignedPsbt(val view: TxView, val signedNow: Int, val rawTx: String?, val vsize: Long?)

/** Reads and signs PSBTs with the single-key addresses of a mnemonic, on the test networks only. */
class PsbtSigner(private val seed: Seed) {
    private val keys = HashMap<String, String>()
    private val descriptors = HashMap<String, Descriptor>()
    private val searched = HashMap<String, Map<List<Byte>, Own>>()

    fun read(base64: String): TxView {
        val psbt = Psbt(base64)
        val tx = psbt.extractTxUncheckedFeeRate()
        var mainnet = false

        fun own(script: Script, origins: Collection<KeySource>): Own? = origins.firstNotNullOfOrNull { o ->
            val path = o.path.toU32Vec().map { it.toLong() }
            if (path.size > 2 && path[0] - HARD in PURPOSES && path[1] == HARD) mainnet = true
            if (o.fingerprint != seed.fingerprint || path.size < 2 || path.takeLast(2).any { it >= HARD }) return@firstNotNullOfOrNull null
            val account = path.dropLast(2).joinToString("") { "/" + if (it >= HARD) "${it - HARD}h" else "$it" }
            typeOf(script.toBytes())?.let { Own(it, "m$account", path[path.size - 2], path.last()) }?.takeIf { matches(it, script) }
        }

        val inputs = tx.input().zip(psbt.input()).map { (i, p) ->
            val out = i.previousOutput
            val previous = p.nonWitnessUtxo?.let {
                require(it.computeTxid().toString() == out.txid.toString()) { "The PSBT holds the wrong transaction for one of its coins" }
                it.output().getOrNull(out.vout.toInt()) ?: throw IllegalArgumentException("The PSBT spends a coin that does not exist")
            }
            val utxo = previous ?: p.witnessUtxo
            p.witnessUtxo?.let { require(previous == null || it.value.toSat() == previous.value.toSat()) { "The PSBT gives two amounts for one coin" } }
            val origins = p.bip32Derivation.values + p.tapKeyOrigins.values.map { it.keySource }
            val named = utxo?.let { own(it.scriptPubkey, origins) }
            // Finished inputs no longer name their keys, so look in the first account.
            val own = named ?: utxo?.takeIf { origins.isEmpty() }?.let { u ->
                typeOf(u.scriptPubkey.toBytes())?.let { find(u.scriptPubkey, listOf(it to "m/${it.purpose}h/1h/0h")) }
            }
            val signed = p.finalScriptSig != null || p.finalScriptWitness != null || p.tapKeySig != null || p.partialSigs.isNotEmpty()
            TxInput("${out.txid}:${out.vout}", utxo?.let { address(it.scriptPubkey) } ?: "Unknown address", utxo?.value?.toSat()?.toLong(), own, signed,
                when {
                    utxo == null -> "The PSBT does not say what this coin is worth"
                    own == null && origins.any { it.fingerprint == seed.fingerprint } -> "Names a key of this mnemonic, but is multisig or another kind of script that cannot be signed here"
                    own != null && p.sighashType.let { it != null && it !in SAFE } -> "Asks for the unusual signature type ${p.sighashType}, which is not signed here"
                    own != null && named == null && !signed -> "The PSBT does not name the key of this coin, so it cannot be signed"
                    else -> null
                })
        }
        val accounts = inputs.mapNotNull { it.own }.map { it.type to it.account }.distinct()

        val outputs = tx.output().zip(psbt.output()).map { (o, p) ->
            val bytes = o.scriptPubkey.toBytes()
            TxOutput(address(o.scriptPubkey), o.value.toSat().toLong(),
                own(o.scriptPubkey, p.bip32Derivation.values + p.tapKeyOrigins.values.map { it.keySource }) ?: find(o.scriptPubkey, accounts), // some wallets do not mark their change
                bytes.firstOrNull() != OP_RETURN)
        }
        val total = if (inputs.all { it.sats != null }) inputs.sumOf { it.sats!! } else null
        val fee = total?.minus(outputs.sumOf { it.sats })
        require(fee == null || fee >= 0) { "The PSBT pays out more than it spends" }
        return TxView(base64, tx.computeTxid().toString(), inputs, outputs, fee, tx.lockTime().toLong(), mainnet)
    }

    fun sign(base64: String): SignedPsbt {
        val before = read(base64)
        require(!before.mainnet) { "This PSBT is for mainnet. Mnemonics here only sign for test networks." }
        val mine = before.inputs.filter { it.own != null && !it.signed }
        mine.firstOrNull { it.problem != null }?.let { throw IllegalArgumentException(it.problem) }
        require(mine.isNotEmpty()) { "Nothing here can be signed with this mnemonic" }
        val psbt = Psbt(base64)
        val result = psbt.sign(mine.map { it.own!! }.distinctBy { Triple(it.type, it.account, it.branch) }.map {
            Descriptor(it.type.wrap("${seed.key(it.account)}/${it.branch}/*"), NetworkKind.TEST)
        })
        check(result.signedInputs.size == mine.size) { "Only ${result.signedInputs.size} of ${mine.size} coins could be signed" }
        val final = psbt.finalize()
        // With signatures still missing the PSBT stays open, so that it can be combined with the others.
        val done = if (final.couldFinalize) final.psbt else psbt
        val tx = if (final.couldFinalize) done.extractTxUncheckedFeeRate() else null
        // Finishing removes the key origins, so what is known about the owners comes from before.
        val after = read(done.serialize())
        val view = after.copy(outputs = before.outputs, inputs = after.inputs.zip(before.inputs) { a, b -> b.copy(signed = a.signed) })
        return SignedPsbt(view, mine.size, tx?.serialize()?.toHex(), tx?.vsize()?.toLong())
    }

    /** Looks for a script among the first addresses of [accounts]. */
    private fun find(script: Script, accounts: List<Pair<ScriptType, String>>): Own? {
        val wanted = script.toBytes().toList()
        return accounts.filter { it.first == typeOf(script.toBytes()) }.firstNotNullOfOrNull { (type, account) ->
            searched.getOrPut("$type $account") {
                (0L..1L).flatMap { b -> (0L until SEARCH).map { Own(type, account, b, it) } }.associateBy { script(it).toBytes().toList() }
            }[wanted]
        }
    }

    private fun script(o: Own) = descriptors.getOrPut("${o.type} ${o.account}/${o.branch}") {
        val key = keys.getOrPut(o.account) { seed.key(o.account).asPublic().toString() }
        Descriptor(o.type.wrap("$key/${o.branch}/*"), NetworkKind.TEST)
    }.deriveAddress(o.index.toUInt(), NET).scriptPubkey()

    private fun matches(o: Own, script: Script) = script(o).toBytes().contentEquals(script.toBytes())

    companion object {
        private const val HARD = 0x80000000L
        private val PURPOSES = listOf(44L, 48L, 49L, 84L, 86L)
        private const val SEARCH = 100L
        private const val OP_RETURN: Byte = 0x6a
        private val SAFE = listOf("SIGHASH_ALL", "SIGHASH_DEFAULT")
        private val NET = Network.TESTNET4 // addresses look the same on all three test networks

        private fun typeOf(s: ByteArray) = when {
            s.size == 22 && s[0].toInt() == 0 -> ScriptType.SEGWIT
            s.size == 34 && s[0].toInt() == 0x51 -> ScriptType.TAPROOT
            s.size == 23 && s[0] == 0xa9.toByte() -> ScriptType.NESTED
            s.size == 25 && s[0].toInt() == 0x76 -> ScriptType.LEGACY
            else -> null
        }

        private fun address(s: Script): String {
            val b = s.toBytes()
            if (b.firstOrNull() == OP_RETURN) {
                val data = b.drop(if (b.size > 77) 3 else 2).toByteArray()
                return "Data: " + if (data.isNotEmpty() && data.all { it in 32..126 }) String(data, Charsets.US_ASCII) else data.toHex()
            }
            return try { Address.fromScript(s, NET).toString() } catch (_: Exception) { "Script ${b.toHex()}" }
        }
    }
}

fun ByteArray.toHex() = joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
