package com.kingzcheung.xime.service

import android.content.Context
import com.kingzcheung.xime.association.DirectWordLearning
import com.kingzcheung.xime.association.WordPickCounts
import com.kingzcheung.xime.settings.CellDictionaryEnglish

/** Holds only text successfully entered by this keyboard in the current editor. */
internal class EnglishT9PairHistory {
    data class Editor(val connection: Any, val session: Long, val boundary: Long)
    data class Anchor(val editor: Editor, val revision: Long, val word: String, val hasSpace: Boolean) {
        fun continuation(next: String, autoSpace: Boolean): String =
            (if (hasSpace) "" else " ") + next + (if (autoSpace) " " else "")
    }

    private var editor: Editor? = null
    private var tail = ""
    private var revision = 0L

    fun clear() {
        editor = null
        tail = ""
        revision++
    }

    fun anchor(owner: Editor): Anchor? {
        if (editor != owner || tail.isEmpty()) return null
        return Anchor(owner, revision, tail.trimEnd(' '), tail.endsWith(' '))
    }

    fun accept(owner: Editor, text: String): List<String> {
        if (editor != owner) tail = ""
        editor = owner
        revision++
        val start = tail.length
        val typed = tail + text
        val pairs = mutableListOf<String>()
        var previous: MatchResult? = null
        for (word in wordPattern.findAll(typed)) {
            val left = previous
            if (left != null && word.range.first >= start &&
                typed.substring(left.range.last + 1, word.range.first).isWordSpace()) {
                EnglishT9Pairs.key(left.value, word.value)?.let(pairs::add)
            }
            previous = word
        }
        tail = previous?.let { word ->
            val after = typed.substring(word.range.last + 1)
            if (word.value.length <= 40 && (after.isEmpty() || after.isWordSpace()))
                word.value + after.takeLast(2) else ""
        }.orEmpty()
        return pairs
    }

    private fun String.isWordSpace() = isNotEmpty() && all { it == ' ' }

    companion object {
        private val wordPattern = Regex("(?<![A-Za-z0-9'’])[A-Za-z]+(?:['’][A-Za-z]+)*(?![A-Za-z0-9'’])")
    }
}

internal object EnglishT9Pairs {
    private const val TABLE = "en_t9_pairs"
    private const val REPEAT = 2
    private val englishWord = Regex("[a-z]+(?:'[a-z]+)*")

    private fun normalize(word: String): String? =
        word.lowercase().replace('’', '\'').takeIf(englishWord::matches)

    fun warm(context: Context) { DirectWordLearning.counts(context, TABLE) }

    fun record(context: Context, pairs: List<String>) = DirectWordLearning.recordAll(context, TABLE, pairs)

    fun key(previous: String, word: String): String? {
        val left = normalize(previous) ?: return null
        val right = normalize(word) ?: return null
        return "$left $right".takeIf { it.length <= 40 }
    }

    fun next(context: Context, previous: String): List<String> =
        next(DirectWordLearning.counts(context, TABLE), previous)

    fun next(counts: WordPickCounts, previous: String): List<String> {
        val left = normalize(previous) ?: return emptyList()
        return counts.startingWith("$left ").map { pair -> pair.substringAfter(' ') to counts.count(pair) }
            .filter { (_, count) -> count >= REPEAT }
            .sortedByDescending { (_, count) -> count }
            .map { (word, _) -> if (word == "i") "I" else word }
    }

    fun order(input: String, previous: String, words: List<String>, actions: List<CandidateAction>): List<Int>? {
        val counts = DirectWordLearning.cachedCounts(TABLE) ?: return null
        return order(counts, input, previous, words, actions)
    }

    /** Reorders only whole words the user actually spelled, keeping actions attached to their native indices. */
    fun order(counts: WordPickCounts, input: String, previous: String, words: List<String>,
        actions: List<CandidateAction>): List<Int>? {
        if (input.isEmpty() || input.any { it !in '2'..'9' }) return null
        val matches = words.indices.filter { index ->
            actions.getOrNull(index)?.isPluginCandidate != true &&
                key(previous, words[index]) != null &&
                CellDictionaryEnglish.code(CellDictionaryEnglish.Kind.T9, words[index]) == input
        }
        if (matches.size < 2) return null
        val ranks = matches.associateWith { counts.count(checkNotNull(key(previous, words[it]))) }
        val sorted = matches.sortedByDescending { ranks.getValue(it).takeIf { count -> count >= REPEAT } ?: 0 }
        if (sorted == matches) return null
        return words.indices.toMutableList().apply {
            matches.forEachIndexed { i, slot -> this[slot] = sorted[i] }
        }
    }
}
