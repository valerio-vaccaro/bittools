package io.github.valerio_vaccaro.bittools.core

import org.bitcoindevkit.Network
import org.bitcoindevkit.NetworkKind

/** The networks the app knows, with a public Electrum server for each. */
enum class Net(val label: String, val bdk: Network, val defaultServer: String) {
    MAINNET("Mainnet", Network.BITCOIN, "ssl://electrum.blockstream.info:50002"),
    TESTNET3("Testnet3", Network.TESTNET, "ssl://electrum.blockstream.info:60002"),
    TESTNET4("Testnet4", Network.TESTNET4, "ssl://mempool.space:40002"),
    SIGNET("Signet", Network.SIGNET, "ssl://mempool.space:60602");

    val isTest get() = this != MAINNET
    val kind get() = if (isTest) NetworkKind.TEST else NetworkKind.MAIN
    val unit get() = if (isTest) "tBTC" else "BTC"

    /** What the server must answer, so that a server of another network is never used by mistake. */
    val genesis get() = when (this) {
        MAINNET -> "000000000019d6689c085ae165831e934ff763ae46a2a6c172b3f1b60a8ce26f"
        TESTNET3 -> "000000000933ea01ad0ee984209779baaec3ced90fa3f408719526f8d77f4943"
        TESTNET4 -> "00000000da84f2bafbbc53dee25a72ae507ff4914b867c565be350b0da8bf043"
        SIGNET -> "00000008819873e925422c1ff0f99f7cc9bbb232af63a077a480a3633bee1ef6"
    }

    companion object {
        val tests = entries.filter { it.isTest }
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: TESTNET4
    }
}
