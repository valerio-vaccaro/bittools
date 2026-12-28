package io.github.valerio_vaccaro.bittools.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.valerio_vaccaro.bittools.AppModel
import io.github.valerio_vaccaro.bittools.core.Bip39

/** One field for each word, completed from the English BIP39 list. */
@Composable
fun ImportMnemonicScreen(model: AppModel) = Page("Enter a test mnemonic", model::back) { pad ->
    SecureScreen()
    var fields by remember { mutableStateOf(List(12) { "" }) }
    var focused by remember { mutableIntStateOf(-1) }
    var name by remember { mutableStateOf("") }
    /** The words before a last word that was picked from the list, which then stays open. */
    var stem by remember { mutableStateOf<List<String>?>(null) }
    /** The mnemonic whose last word the app worked out. */
    var repaired by remember { mutableStateOf<List<String>?>(null) }
    /** Leaving the last word goes to the line with the result: Android 5 answers clearFocus() by opening another word. */
    val result = remember { FocusRequester() }
    // Only once the new words are on the screen: a field that loses the focus reports its old text again.
    var leave by remember { mutableIntStateOf(0) }
    LaunchedEffect(leave) { if (leave > 0) result.requestFocus() }
    val requesters = remember { List(24) { FocusRequester() } }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    fun resize(count: Int) { fields = List(count) { fields.getOrElse(it) { "" } } }
    fun set(i: Int, word: String) { fields = fields.toMutableList().also { it[i] = word } }

    /** Spreads several words over the fields; a whole mnemonic also sets the number of fields. */
    fun fill(words: List<String>, from: Int) {
        if (words.size > 24) { model.message = "These are ${words.size} words; a mnemonic has at most 24"; return }
        val whole = words.size in Bip39.lengths || words.size == 11 || words.size == 23
        val start = if (whole) 0 else from
        val count = when { words.size in Bip39.lengths -> words.size; start + words.size > 12 -> 24; whole -> 12; else -> fields.size }
        val old = if (whole) emptyList() else fields
        fields = List(count) { i -> words.getOrNull(i - start) ?: old.getOrElse(i) { "" } }
        leave++
    }

    fun next(i: Int) { if (i + 1 < fields.size) requesters[i + 1].requestFocus() else leave++ }

    /** Completes the word and goes on; stays when it is not clear which word is meant. */
    fun accept(i: Int) {
        val word = Bip39.complete(fields[i])
        if (word != null) set(i, word)
        if (word != null || fields[i].isEmpty()) next(i)
    }

    fun type(i: Int, text: String) {
        val words = Bip39.normalize(text).split(' ').filter { it.isNotEmpty() }
        when {
            words.size > 1 -> fill(words, i)
            else -> {
                set(i, words.firstOrNull().orEmpty())
                if (words.isNotEmpty() && text.last().isWhitespace()) accept(i)
            }
        }
    }

    val scan = rememberScanner { text -> fill(Bip39.normalize(text).split(' ').filter { it.isNotEmpty() }, 0) }
    val known = fields.count { it in Bip39.numbers }
    val indices = if (known == fields.size) fields.map { Bip39.numbers.getValue(it) } else null
    val fixed = remember(indices) { indices?.let(Bip39::correctFinalWord) }
    val valid = fixed != null && fixed == indices
    val before = fields.dropLast(1)
    val open = before.takeIf { it.all { w -> w in Bip39.numbers } && (fields.last().isEmpty() || it == stem) }

    Column(Modifier.padding(pad).fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(14.dp)) {
            TestOnlyBanner()
            Panel("How many words?", action = { FilledTonalButton(scan) { Icon(Icons.Rounded.QrCodeScanner, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Scan") } }) {
                // Other lengths appear only when such a mnemonic was scanned or pasted.
                Chips((listOf(12, 24) + fields.size).distinct(), fields.size, { "$it words" }, ::resize)
                fields.indices.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { i ->
                            val w = fields[i]
                            // While typing only an impossible beginning is wrong, afterwards every unfinished word.
                            val wrong = w.isNotEmpty() && if (i == focused) Bip39.startingWith(w).isEmpty() else w !in Bip39.numbers
                            OutlinedTextField(w, { type(i, it) }, Modifier.weight(1f).focusRequester(requesters[i]).semantics { contentDescription = "Word ${i + 1}" }.onFocusChanged {
                                if (it.isFocused) focused = i
                                else if (focused == i) { focused = -1; fields.getOrNull(i)?.let(Bip39::complete)?.let { c -> set(i, c) } }
                            }, singleLine = true, isError = wrong, shape = MaterialTheme.shapes.small,
                                prefix = { Text("${i + 1}", Modifier.padding(end = 8.dp), muted, style = MaterialTheme.typography.bodySmall) },
                                keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, false, KeyboardType.Password, if (i + 1 < fields.size) ImeAction.Next else ImeAction.Done),
                                keyboardActions = KeyboardActions { accept(i) })
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                Text(when {
                    valid -> "All ${fields.size} words, checksum is right"
                    fixed != null -> "All ${fields.size} words, but the checksum is wrong"
                    open != null -> "Only the last word is missing"
                    else -> "$known of ${fields.size} words"
                }, Modifier.focusRequester(result).focusable(), if (fixed != null && !valid) MaterialTheme.colorScheme.error else muted)
            }
            val unknown = fields.filterIndexed { i, w -> i != focused && w.isNotEmpty() && w !in Bip39.numbers }
            if (unknown.isNotEmpty()) Banner("Not in the English BIP39 word list: ${unknown.joinToString()}")
            if (fixed != null && !valid) Panel("Not a valid BIP39 mnemonic") {
                BusyButton("Fix the checksum", Icons.Rounded.Build, false) { fields = fixed.map { Bip39.words[it] }; repaired = fields }
                Text("Changes the last word from “${fields.last()}” to “${Bip39.words[fixed.last()]}”.", color = muted, style = MaterialTheme.typography.bodySmall)
                Text("Restoring an existing mnemonic? Then look for a mistake in all of the words first, because the fixed one opens a different wallet.", color = muted, style = MaterialTheme.typography.bodySmall)
            }
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name (optional)") }, singleLine = true)
            BusyButton("Save encrypted on this device", Icons.Rounded.Lock, false, valid) {
                model.saveMnemonic(name, fields.joinToString(" "), if (fields == repaired) "Entered by hand, last word calculated" else "Entered by hand")
            }
            if (open != null) LastWords(open, fields.last()) { stem = open; set(fields.size - 1, it); repaired = fields; leave++ }
        }
        // Right above the keyboard, so that it never covers the suggestions.
        val typed = fields.getOrNull(focused).orEmpty()
        val matches = remember(typed) { Bip39.startingWith(typed) }
        if (focused >= 0 && matches.isNotEmpty() && matches != listOf(typed)) Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(Modifier.fillMaxWidth().horizontalScroll(remember(typed) { ScrollState(0) }).padding(horizontal = 12.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
                matches.take(30).forEach { w -> SuggestionChip({ val i = focused; set(i, w); next(i) }, { Text(w, style = MaterialTheme.typography.bodyLarge) }) }
            }
        }
    }
}

@Composable
private fun LastWords(before: List<String>, chosen: String, onPick: (String) -> Unit) {
    val last = remember(before) { Bip39.finalWords(before.map { Bip39.numbers.getValue(it) }).map { Bip39.words[it] } }
    Panel("${last.size} possible last words") {
        Text("Each of these completes the ${before.size} words to a valid mnemonic, and each opens a different wallet. Tap one to use it.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        last.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { w ->
                    Surface({ onPick(w) }, Modifier.weight(1f), shape = MaterialTheme.shapes.small,
                        color = if (w == chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest) {
                        Text(w, Modifier.padding(horizontal = 10.dp, vertical = 12.dp), maxLines = 1, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
