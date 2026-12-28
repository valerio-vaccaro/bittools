package io.github.valerio_vaccaro.bittools.core

/** One key of the entry pad and the bits it stands for. */
data class Choice(val label: String, val bits: String)

/** Choices under one heading, such as a suit. */
data class ChoiceGroup(val title: String, val choices: List<Choice>)

/** What to do at one point of a word: roll, flip or draw. */
data class Step(val prompt: String, val groups: List<ChoiceGroup>)

/**
 * The physical methods of TRMG, https://valerio-vaccaro.github.io/TRMG/
 *
 * Every word is built from the left out of whole results until it has 11 bits; what is too much in
 * the last result is dropped, and nothing is carried to the next word.
 */
enum class Trmg(val title: String, val summary: String, val hint: String, private val steps: List<Step>) {
    COIN("Coin", "11 flips per word", "Flip a fair coin 11 times for each word. Heads is 0, tails is 1.",
        listOf(coin("Flip the coin"))),

    D6("D6", "6 to 11 rolls per word", "1 to 4 give two bits, 5 and 6 give one bit. Roll until the word is full.",
        listOf(Step("Roll the six-sided die", listOf(ChoiceGroup("",
            listOf("00", "01", "10", "11", "0", "1").mapIndexed { i, b -> Choice("${i + 1}", b) }))))),

    D8("D8", "4 rolls per word", "Each roll gives three bits. The last bit of the fourth roll is dropped.",
        listOf(die("Roll the eight-sided die", 8))),

    D8D16D16("D8 / D16 / D16", "3 rolls per word", "Roll one D8 and two D16, always in the same order.",
        listOf(die("First die: D8", 8), die("Second die: D16", 16), die("Third die: D16", 16))),

    D8D8D8CC("D8 / D8 / D8 / coin / coin", "3 rolls and 2 flips per word", "Roll three D8 and flip two coins, always in the same order.",
        listOf(die("First D8", 8), die("Second D8", 8), die("Third D8", 8), coin("First coin"), coin("Second coin"))),

    POKER("Poker cards", "3 to 6 draws per word", "Use 52 cards without jokers. Put each card back and shuffle before the next draw.",
        listOf(cards(listOf("♠ Spades", "♥ Hearts", "♣ Clubs", "♦ Diamonds"),
            listOf("A") + (2..10).map { "$it" } + listOf("J", "Q", "K"), listOf(32 to 5, 16 to 4, 4 to 2)))),

    PIACENTINE("Piacentine cards", "3 to 4 draws per word", "Use a 40-card Italian deck. Put each card back and shuffle before the next draw.",
        listOf(cards(listOf("Coppe", "Denari", "Bastoni", "Spade"),
            listOf("A") + (2..7).map { "$it" } + listOf("8 Fante", "9 Donna", "10 Re"), listOf(32 to 5, 8 to 3)))),

    TAROT("Tarot", "2 to 11 draws per word", "Use all 78 cards. Put each card back and shuffle before the next draw.",
        listOf(tarot()));

    /** The step that follows after [results] have been entered for the current word. */
    fun step(results: Int) = steps[results % steps.size]
}

private fun coin(prompt: String) = Step(prompt, listOf(ChoiceGroup("", listOf(Choice("Heads", "0"), Choice("Tails", "1")))))

private fun die(prompt: String, sides: Int) =
    Step(prompt, listOf(ChoiceGroup("", (0 until sides).map { Choice("${it + 1}", it.bits(Integer.numberOfTrailingZeros(sides))) })))

/** Numbers all cards in order; [tiers] says how many cards in a row get how many bits. */
private fun cards(suits: List<String>, ranks: List<String>, tiers: List<Pair<Int, Int>>): Step {
    val values = tiers.flatMap { (count, bits) -> (0 until count).map { it.bits(bits) } }
    check(values.size == suits.size * ranks.size)
    return Step("Draw a card", suits.mapIndexed { s, suit ->
        ChoiceGroup(suit, ranks.mapIndexed { r, rank -> Choice(rank, values[s * ranks.size + r]) })
    })
}

private fun tarot(): Step {
    val major = listOf("0 The Fool", "I The Magician", "II The High Priestess", "III The Empress", "IV The Emperor",
        "V The Hierophant", "VI The Lovers", "VII The Chariot", "VIII Strength", "IX The Hermit", "X Wheel of Fortune",
        "XI Justice", "XII The Hanged Man", "XIII Death", "XIV Temperance", "XV The Devil", "XVI The Tower",
        "XVII The Star", "XVIII The Moon", "XIX The Sun", "XX Judgement", "XXI The World")
    val majorBits = (0 until 8).map { it.bits(6) } + (0 until 8).map { it.bits(3) } +
        (0 until 4).map { it.bits(2) } + (0 until 2).map { it.bits(1) }
    val ranks = listOf("Ace") + (2..10).map { "$it" } + listOf("Page", "Knight", "Queen", "King")
    return Step("Draw a card", listOf(ChoiceGroup("Major Arcana", major.zip(majorBits) { n, b -> Choice(n, b) })) +
        listOf("Wands", "Cups", "Swords", "Pentacles").mapIndexed { s, suit ->
            ChoiceGroup(suit, ranks.mapIndexed { r, rank -> Choice(rank, (8 + s * 14 + r).bits(6)) })
        })
}

internal fun Int.bits(width: Int) = toString(2).padStart(width, '0')

/** The results entered so far. Immutable, so that undo is just dropping the last one. */
data class TrmgSession(val method: Trmg, val wordCount: Int, val words: List<List<Choice>> = listOf(emptyList())) {
    private fun full(word: List<Choice>) = word.sumOf { it.bits.length } >= WORD_BITS
    private fun bitsOf(word: List<Choice>) = word.joinToString("") { it.bits }.take(WORD_BITS)

    val complete get() = words.size == wordCount && full(words.last())
    val currentBits get() = if (full(words.last())) "" else bitsOf(words.last())
    val currentResults get() = if (full(words.last())) emptyList() else words.last()
    val doneWords get() = words.filter(::full).map { bitsOf(it).toInt(2) }
    val step get() = method.step(currentResults.size)
    val empty get() = words.all { it.isEmpty() }

    fun add(c: Choice): TrmgSession = when {
        complete -> this
        full(words.last()) -> copy(words = words + listOf(listOf(c)))
        else -> copy(words = words.dropLast(1) + listOf(words.last() + c))
    }

    fun undo(): TrmgSession {
        val last = words.last()
        return when {
            last.size > 1 || words.size == 1 -> copy(words = words.dropLast(1) + listOf(last.dropLast(1)))
            else -> copy(words = words.dropLast(1))
        }
    }

    companion object { const val WORD_BITS = 11 }
}
