package io.github.valerio_vaccaro.bittools.core

import java.security.MessageDigest

/** English BIP39 words and the checksum of the final word. */
object Bip39 {
    val words: List<String> by lazy {
        Bip39::class.java.getResourceAsStream("/bip39-english.txt")!!.bufferedReader().readLines().filter { it.isNotBlank() }
            .also { check(it.size == 2048) }
    }

    val numbers: Map<String, Int> by lazy { words.withIndex().associate { it.value to it.index } }

    /** The words that begin with [start], in the order of the list. */
    fun startingWith(start: String): List<String> {
        if (start.isEmpty()) return emptyList()
        val from = words.binarySearch(start).let { if (it < 0) -it - 1 else it }
        return words.subList(from, words.size).takeWhile { it.startsWith(start) }
    }

    /** The word meant by [start]: the word itself, or the only one that begins like it. */
    fun complete(start: String): String? = if (start in numbers) start else startingWith(start).singleOrNull()

    val lengths = listOf(12, 15, 18, 21, 24)

    /** Every word that completes a mnemonic whose last word is missing: 128 after 11 words, 8 after 23. */
    fun finalWords(indices: List<Int>): List<Int> {
        val checksumBits = (indices.size + 1) / 3
        return (0 until (1 shl (11 - checksumBits))).map { correctFinalWord(indices + (it shl checksumBits)).last() }
    }

    /**
     * Turns provisional word numbers into a valid mnemonic. Only the final word changes: its first
     * 7 bits (12 words) to 3 bits (24 words) stay, the rest becomes the checksum.
     */
    fun correctFinalWord(indices: List<Int>): List<Int> {
        require(indices.size in lengths)
        val checksumBits = indices.size / 3
        val bits = indices.joinToString("") { it.bits(11) }
        val entropyBits = bits.dropLast(checksumBits)
        val entropy = ByteArray(entropyBits.length / 8) { entropyBits.substring(it * 8, it * 8 + 8).toInt(2).toByte() }
        val hash = MessageDigest.getInstance("SHA-256").digest(entropy)
        val checksum = (hash[0].toInt() and 0xff).bits(8).take(checksumBits)
        return indices.dropLast(1) + (entropyBits + checksum).takeLast(11).toInt(2)
    }

    fun phrase(indices: List<Int>) = indices.joinToString(" ") { words[it] }

    fun normalize(text: String) = text.trim().lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.joinToString(" ")
}
