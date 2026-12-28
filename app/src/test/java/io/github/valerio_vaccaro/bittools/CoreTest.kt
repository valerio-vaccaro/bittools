package io.github.valerio_vaccaro.bittools

import io.github.valerio_vaccaro.bittools.core.*
import io.github.valerio_vaccaro.bittools.print.EscPos
import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    private fun table(name: String) = javaClass.getResourceAsStream("/trmg/$name.tbl")!!.bufferedReader().readLines()
        .map { l -> l.trim().trim('|').split('|').map { it.trim() } }

    private fun run(m: Trmg, vararg labels: String) = labels.fold(TrmgSession(m, 12)) { s, l ->
        s.add(s.step.groups.flatMap { it.choices }.first { it.label == l })
    }

    /** The card tables copied from the TRMG pages against the ones the app works out. */
    @Test fun pokerAndPiacentineMatchTheSite() {
        for ((m, size) in listOf(Trmg.POKER to 52, Trmg.PIACENTINE to 40)) {
            val site = table(m.name.lowercase()).drop(1).map { it[2] }
            assertEquals(size, site.size)
            assertEquals(site, m.step(0).groups.flatMap { g -> g.choices.map { it.bits } })
        }
        val names = table("poker").drop(1).map { it[0] to it[1] }
        assertEquals(names, Trmg.POKER.step(0).groups.flatMap { g -> g.choices.map { g.title.drop(2) to it.label } })
        val italian = table("piacentine").drop(1).map { it[0] to it[1].substringBefore('/') }
        assertEquals(italian, Trmg.PIACENTINE.step(0).groups.flatMap { g -> g.choices.map { g.title to it.label.substringBefore(' ') } })
    }

    @Test fun tarotMatchesTheSite() {
        val bits = Regex("[01]{1,6}")
        val site = table("tarot").mapNotNull { r ->
            when {
                r.size == 4 && r[0] in listOf("Wands", "Cups", "Swords", "Pentacles") -> "${r[0]} ${r[1]}" to r[3]
                r.size == 3 && r[2].matches(bits) -> r[0] to r[2]
                else -> null
            }
        }.toMap()
        assertEquals(78, site.size)
        val app = Trmg.TAROT.step(0).groups.flatMap { g ->
            g.choices.map { (if (g.title == "Major Arcana") it.label else "${g.title} ${it.label}") to it.bits }
        }.toMap()
        assertEquals(site, app)
    }

    @Test fun diceFormulasFromTheSite() {
        // (First - 1) * 256 + (Second - 1) * 16 + (Third - 1)
        for (a in 1..8) for (b in 1..16) for (c in 1..16)
            assertEquals((a - 1) * 256 + (b - 1) * 16 + c - 1, run(Trmg.D8D16D16, "$a", "$b", "$c").doneWords.single())
        // (D1 - 1) * 256 + (D2 - 1) * 32 + (D3 - 1) * 4 + coin1 * 2 + coin2
        for (a in 1..8) for (b in 1..8) for (c in 1..8) for ((i, x) in listOf("Heads", "Tails").withIndex()) for ((j, y) in listOf("Heads", "Tails").withIndex())
            assertEquals((a - 1) * 256 + (b - 1) * 32 + (c - 1) * 4 + i * 2 + j, run(Trmg.D8D8D8CC, "$a", "$b", "$c", x, y).doneWords.single())
    }

    @Test fun wordsAreCutAtElevenBits() {
        assertEquals("11111111111".toInt(2), run(Trmg.D8, "8", "8", "8", "8").doneWords.single())
        assertEquals("11111111111".toInt(2), run(Trmg.D8, "8", "8", "8", "7").doneWords.single()) // 110, last bit dropped
        // 10 bits, then a two-bit roll of which only the first bit counts
        val s = run(Trmg.D6, "1", "1", "1", "1", "1", "3")
        assertEquals(1, s.doneWords.single())
        assertEquals("", s.currentBits)
        assertEquals("01", run(Trmg.D6, "1", "1", "1", "1", "1", "3", "2").currentBits) // nothing carried over
    }

    @Test fun undoGoesBackOneResultAtATime() {
        var s = TrmgSession(Trmg.D8D16D16, 12)
        val seen = ArrayList<TrmgSession>()
        while (!s.complete) { seen += s; s = s.add(s.step.groups[0].choices[seen.size % 8]) }
        assertEquals(36, seen.size)
        assertEquals(s, s.add(s.step.groups[0].choices[0]))
        while (seen.isNotEmpty()) { s = s.undo(); assertEquals(seen.removeAt(seen.size - 1), s) }
        assertTrue(s.empty)
        assertEquals(s, s.undo())
    }

    @Test fun finalWordGetsItsChecksum() {
        fun fix(vararg i: Int) = Bip39.phrase(Bip39.correctFinalWord(i.toList()))
        assertEquals("abandon ".repeat(11) + "about", fix(*IntArray(12)))
        assertEquals("abandon ".repeat(23) + "art", fix(*IntArray(24)))
        assertEquals("zoo ".repeat(11) + "wrong", fix(*IntArray(12) { 2047 }))
        assertEquals("zoo ".repeat(23) + "vote", fix(*IntArray(24) { 2047 }))
        val r = java.util.Random(1)
        for (n in listOf(12, 24)) repeat(200) {
            val w = List(n) { r.nextInt(2048) }
            val f = Bip39.correctFinalWord(w)
            assertEquals(w.dropLast(1), f.dropLast(1))
            val drop = if (n == 12) 4 else 8
            assertEquals(w.last() shr drop, f.last() shr drop) // the group of the site stays
            assertEquals(f, Bip39.correctFinalWord(f))
        }
    }

    @Test fun missingFinalWord() {
        val r = java.util.Random(2)
        for ((n, count) in listOf(11 to 128, 14 to 64, 17 to 32, 20 to 16, 23 to 8)) {
            val w = List(n) { r.nextInt(2048) }
            // The slow way: every one of the 2048 words, kept when its checksum is already right.
            val all = (0 until 2048).filter { Bip39.correctFinalWord(w + it) == w + it }
            assertEquals(count, all.size)
            assertEquals(all, Bip39.finalWords(w))
        }
        val known = Bip39.finalWords(List(23) { 0 }).map { Bip39.words[it] }
        assertTrue("$known", "art" in known)
        assertTrue("about" in Bip39.finalWords(List(11) { 0 }).map { Bip39.words[it] })
    }

    /** A real encoder makes the frames; only the reading side is new. */
    @Test fun animatedPsbtInAnyOrder() {
        val r = java.util.Random(3)
        for (size in listOf(6, 90, 700, 3000)) {
            val psbt = byteArrayOf(0x70, 0x73, 0x62, 0x74, -1) + ByteArray(size).also(r::nextBytes)
            fun encoder() = com.sparrowwallet.hummingbird.UREncoder(com.sparrowwallet.hummingbird.registry.CryptoPSBT(psbt).toUR(), 120, 10, 0)
            val n = encoder().seqLen
            fun frames(count: Int) = encoder().let { e -> List(count) { e.nextPart().let { p -> if (it % 2 == 0) p.uppercase() else p } } }
            fun read(f: List<String>) = PsbtScan().run { f.firstNotNullOfOrNull(::add) }
            assertArrayEquals("$size in order", psbt, read(frames(n)))
            assertArrayEquals("$size shuffled", psbt, read(frames(n).shuffled(r)))
            assertArrayEquals("$size twice", psbt, read(frames(n).flatMap { listOf(it, it) }))
            if (n == 1) continue
            assertNull(read(frames(n).drop(1)))
            repeat(20) { assertArrayEquals("$size with every third frame lost", psbt, read(frames(n * 6).filterIndexed { i, _ -> i % 3 != it % 3 }.shuffled(r))) }
            assertArrayEquals("$size only combined frames", psbt, read(frames(n * 8).drop(n)))
            // Half of another animation first.
            val other = com.sparrowwallet.hummingbird.UREncoder(com.sparrowwallet.hummingbird.registry.CryptoPSBT(ByteArray(size + 5)).toUR(), 120, 10, 0)
            assertArrayEquals(psbt, read(List(2) { other.nextPart() } + frames(n)))
        }
    }

    @Test fun stillPsbt() {
        val psbt = byteArrayOf(0x70, 0x73, 0x62, 0x74, -1, 1, 2, 3)
        for (pad in 0..2) {
            val p = psbt + ByteArray(pad) { 9 }
            assertArrayEquals(p, PsbtScan().add(java.util.Base64.getEncoder().encodeToString(p) + "\n"))
            assertArrayEquals(p, PsbtScan().add(p.toHex()))
        }
        for (bad in listOf("", "tb1qabc", "ur:crypto-seed/oyadgdaawzwplr", "ur:crypto-psbt/zzzz", "ur:crypto-psbt/1-2/aeae", "cHNidA==", "70736274ffzz"))
            assertThrows(bad, IllegalArgumentException::class.java) { PsbtScan().add(bad) }
    }

    @Test fun wordsAreCompleted() {
        assertEquals(listOf("act", "action", "actor", "actress", "actual"), Bip39.startingWith("act"))
        assertEquals("act", Bip39.complete("act")) // a word of its own, although others begin like it
        assertNull(Bip39.complete("acti".dropLast(2)))
        assertEquals("zoo", Bip39.complete("zoo")); assertEquals("zone", Bip39.complete("zon")); assertEquals("abandon", Bip39.complete("aba"))
        for (none in listOf("", "x", "zzz", "abandonx")) { assertTrue(none, Bip39.startingWith(none).isEmpty()); assertNull(Bip39.complete(none)) }
        for (w in Bip39.words) {
            assertEquals("four letters are enough", w, Bip39.complete(w.take(4)))
            for (n in 1..w.length) assertEquals(Bip39.words.filter { it.startsWith(w.take(n)) }, Bip39.startingWith(w.take(n)))
        }
    }

    @Test fun paymentUris() {
        assertEquals(PaymentUri("tb1qabc", 150_000), PaymentUri.parse("bitcoin:tb1qabc?label=a%20b&amount=0.0015"))
        assertEquals(PaymentUri("tb1qabc", null), PaymentUri.parse(" TB1QABC\n"))
        assertEquals(PaymentUri("2NByiBUaEXrhmqAsg7BbLpcQSAQs1EDwt5w", null), PaymentUri.parse("BITCOIN:2NByiBUaEXrhmqAsg7BbLpcQSAQs1EDwt5w"))
        assertThrows(IllegalArgumentException::class.java) { PaymentUri.parse("bitcoin:tb1q?req-x=1") }
    }

    @Test fun amounts() {
        assertEquals(1L, btcToSats("0.00000001"))
        assertEquals(123_000_000L, btcToSats("1,23"))
        for (bad in listOf("0.000000001", "-1", "x", "", "21000001")) assertNull(bad, btcToSats(bad))
        assertEquals("0.00000001", formatBtc(1))
        assertEquals("1 234 567", formatSats(1234567))
    }

    @Test fun changeBranch() {
        assertEquals("wpkh(tpub/1/*)", DescriptorInput.changeOf("wpkh(tpub/0/*)#abcdefgh"))
        assertEquals("wsh(sortedmulti(2,a/1/*,b/1/*))", DescriptorInput.changeOf("wsh(sortedmulti(2,a/0/*,b/0/*))"))
        assertNull(DescriptorInput.changeOf("wsh(sortedmulti(2,a/0/*,b/2/*))"))
        assertNull(DescriptorInput.changeOf("wpkh(02ab)"))
    }

    @Test fun checksumOfBip380() = assertEquals("raw(deadbeef)#89f8spxm", withChecksum("raw(deadbeef)"))

    @Test fun rasterBytes() {
        val black = 0xff000000.toInt(); val white = -1
        val b = EscPos.image(intArrayOf(black, white, white, white, white, white, white, white, white, black), 10)
        assertArrayEquals(byteArrayOf(0x1b, 0x40, 0x1d, 0x76, 0x30, 0, 2, 0, 1, 0, 0x80.toByte(), 0x40, 0x1b, 0x64, 4), b)
    }
}
