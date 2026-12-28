package com.sparrowwallet.hummingbird.fountain

/** Opens the library's choice of fragments, which only its own package may call. */
internal fun fragmentsOf(part: FountainEncoder.Part): Set<Int> = FountainUtils.chooseFragments(part.seqNum, part.seqLen, part.checksum).toSet()
