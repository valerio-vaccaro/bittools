package io.github.valerio_vaccaro.bittools.core

import org.bitcoindevkit.Descriptor

/** What the user typed or scanned, as public descriptors for the two branches. */
data class DescriptorInput(val external: String, val change: String?, val hadPrivateKeys: Boolean) {
    companion object {
        // Accepts a multipath descriptor (<0;1>), a receiving descriptor whose change branch is worked
        // out from it (branch 0 becomes 1), a single descriptor, or receiving and change separated by a space.
        fun parse(text: String, net: Net): DescriptorInput {
            val parts = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            require(parts.isNotEmpty()) { "Enter a descriptor" }
            require(parts.size <= 2) { "Enter one descriptor, or the receiving and the change descriptor separated by a space" }
            require(parts.all { '(' in it }) { "This is not a descriptor. It should look like wpkh([…]xpub…/<0;1>/*)" }
            val parsed = (if (parts.size == 1) splitPrivate(parts[0]) else parts).map { Descriptor(it, net.kind) }
            val private = parsed.any { it.toStringWithSecret() != it.asPublic().toString() }
            val public = parsed.map { it.asPublic() }

            if (public.size == 2) {
                require(public.none { it.isMultipath() }) { "Two descriptors were entered, and one already holds both branches" }
                require(public[0].toString() != public[1].toString()) { "The receiving and the change descriptor are the same" }
                return DescriptorInput(public[0].toString(), public[1].toString(), private)
            }
            val d = public[0]
            if (d.isMultipath()) {
                val branches = d.toSingleDescriptors()
                require(branches.size == 2) { "Only descriptors with two branches, such as <0;1>, are supported" }
                return DescriptorInput(branches[0].toString(), branches[1].toString(), private)
            }
            return DescriptorInput(d.toString(), changeOf(d.toString())?.let { Descriptor(it, net.kind).toString() }, private)
        }

        // BDK reads two branches in one descriptor only for public keys, so private ones are split here.
        private fun splitPrivate(d: String): List<String> {
            val branches = Regex("<([0-9]+[h']?);([0-9]+[h']?)>")
            if ("prv" !in d || !branches.containsMatchIn(d)) return listOf(d)
            val body = d.substringBefore('#')
            require('#' !in d || withChecksum(body) == d) { "The checksum of the descriptor is wrong" }
            return listOf(1, 2).map { n -> branches.replace(body) { it.groupValues[n] } }
        }

        // The matching change descriptor when every key ends in branch 0 and a wildcard.
        fun changeOf(external: String): String? {
            val body = external.substringBefore('#')
            val wildcards = Regex("/\\*").findAll(body).count()
            return if (wildcards > 0 && Regex("/0/\\*").findAll(body).count() == wildcards) body.replace("/0/*", "/1/*") else null
        }
    }
}

/** Adds the checksum of BIP380. */
fun withChecksum(descriptor: String): String {
    val input = "0123456789()[],'/*abcdefgh@:$%{}IJKLMNOPQRSTUVWXYZ&+-.;<=>?!^_|~ijklmnopqrstuvwxyzABCDEFGH`#\"\\ "
    val output = "qpzry9x8gf2tvdw0s3jn54khce6mua7l"
    val generator = longArrayOf(0xf5dee51989, 0xa9fdca3312, 0x1bab10e32d, 0x3706b1677a, 0x644d626ffd)
    var c = 1L
    fun add(v: Int) {
        val top = (c shr 35).toInt()
        c = ((c and 0x7ffffffff) shl 5) xor v.toLong()
        for (i in 0 until 5) if (top shr i and 1 == 1) c = c xor generator[i]
    }
    var group = 0
    var count = 0
    for (ch in descriptor) {
        val i = input.indexOf(ch)
        require(i >= 0) { "The descriptor contains the character “$ch”, which is not allowed" }
        add(i and 31)
        group = group * 3 + (i shr 5)
        if (++count == 3) { add(group); group = 0; count = 0 }
    }
    if (count > 0) add(group)
    repeat(8) { add(0) }
    c = c xor 1
    return descriptor + "#" + (0 until 8).map { output[(c shr (5 * (7 - it)) and 31).toInt()] }.joinToString("")
}
