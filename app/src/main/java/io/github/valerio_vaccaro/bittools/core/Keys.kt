package io.github.valerio_vaccaro.bittools.core

import org.bitcoindevkit.DerivationPath
import org.bitcoindevkit.Descriptor
import org.bitcoindevkit.DescriptorSecretKey
import org.bitcoindevkit.Mnemonic
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

enum class ScriptType(val label: String, val purpose: Int, private val open: String, private val close: String) {
    SEGWIT("Native SegWit", 84, "wpkh(", ")"),
    TAPROOT("Taproot", 86, "tr(", ")"),
    NESTED("Nested SegWit", 49, "sh(wpkh(", "))"),
    LEGACY("Legacy", 44, "pkh(", ")");

    fun wrap(key: String) = open + key + close
}

/** Descriptors of one account, with both the receiving and the change branch. */
data class AccountDescriptors(
    val path: String, val external: String, val change: String, val multipath: String, val privateMultipath: String,
)

/** A mnemonic with its optional passphrase, only for the test networks. */
class Seed(words: String, passphrase: String, private val net: Net) {
    init { require(net.isTest) { "Mnemonics made here are for testnet and signet only" } }

    private val root = DescriptorSecretKey(net.kind, Mnemonic.fromString(words), passphrase.ifEmpty { null })
    val fingerprint: String = root.asPublic().masterFingerprint()

    internal fun key(path: String) = root.derive(DerivationPath(path))

    fun account(type: ScriptType, account: Int): AccountDescriptors {
        val path = "m/${type.purpose}h/1h/${account}h"
        val key = root.derive(DerivationPath(path))
        val pub = key.asPublic().toString()
        fun pub(branch: String) = Descriptor(type.wrap("$pub/$branch/*"), net.kind).toString()
        return AccountDescriptors(path, pub("0"), pub("1"), pub("<0;1>"),
            withChecksum(type.wrap("$key/<0;1>/*"))) // BDK cannot read private keys with two branches
    }

    /** BIP85 child mnemonic in English. */
    fun bip85(wordCount: Int, index: Int) = Bip85.mnemonic(root, wordCount, index)
}

fun deriveAddresses(descriptor: String, net: Net, from: Int, count: Int): List<String> {
    val d = Descriptor(descriptor, net.kind)
    return (from until from + count).map { d.deriveAddress(it.toUInt(), net.bdk).toString() }
}

object Bip85 {
    fun path(wordCount: Int, index: Int) = "m/83696968h/39h/0h/${wordCount}h/${index}h"

    fun mnemonic(root: DescriptorSecretKey, wordCount: Int, index: Int): String {
        require(wordCount in listOf(12, 18, 24) && index >= 0)
        val key = root.derive(DerivationPath(path(wordCount, index))).secretBytes()
        check(key.size == 32)
        return Mnemonic.fromEntropy(entropy(key).copyOf(wordCount / 3 * 4)).toString()
    }

    fun entropy(key: ByteArray): ByteArray = Mac.getInstance("HmacSHA512").run {
        init(SecretKeySpec("bip-entropy-from-k".toByteArray(), algorithm))
        doFinal(key)
    }
}
