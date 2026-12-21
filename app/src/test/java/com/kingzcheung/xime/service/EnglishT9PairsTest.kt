package com.kingzcheung.xime.service

import com.kingzcheung.xime.association.WordPickCounts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EnglishT9PairsTest {
    private val connection = Any()
    private val editor = EnglishT9PairHistory.Editor(connection, 1, 0)

    @Test fun separateWordAndSpaceCommitsCountThePairOnce() {
        val history = EnglishT9PairHistory()
        assertEquals(emptyList<String>(), history.accept(editor, "Good"))
        val unspaced = history.anchor(editor)!!
        assertEquals("Good", unspaced.word)
        assertEquals(" morning", unspaced.continuation("morning", autoSpace = false))
        assertEquals(" morning ", unspaced.continuation("morning", autoSpace = true))
        assertEquals(emptyList<String>(), history.accept(editor, " "))
        val spaced = history.anchor(editor)!!
        assertEquals("morning", spaced.continuation("morning", autoSpace = false))
        assertNull(history.anchor(editor.copy(boundary = 1)))
        assertEquals(listOf("good morning"), history.accept(editor, "morning "))
        assertEquals(emptyList<String>(), history.accept(editor, " "))
        assertEquals(listOf("morning everyone"), history.accept(editor, "everyone"))
    }

    @Test fun punctuationEditorChangesAndForgettingTheChainBreakAdjacency() {
        val history = EnglishT9PairHistory()
        assertEquals(emptyList<String>(), history.accept(editor, "one. "))
        assertNull(history.anchor(editor))
        assertEquals(emptyList<String>(), history.accept(editor, "two "))
        assertEquals(emptyList<String>(), history.accept(editor.copy(session = 2), "three "))
        assertEquals(emptyList<String>(), history.accept(editor.copy(session = 2, boundary = 1), "four "))
        history.clear()
        assertEquals(emptyList<String>(), history.accept(editor, "five "))
        assertEquals(listOf("five six", "seven eight"), history.accept(editor, "six. Seven eight"))
    }

    @Test fun repeatedPairsSurviveReloadAndLeadTheNextWordList() {
        val counts = WordPickCounts()
        counts.record("good morning")
        counts.record("good luck")
        assertEquals(emptyList<String>(), EnglishT9Pairs.next(counts, "good"))
        counts.record("good morning")
        val reopened = WordPickCounts.decode(counts.encode())
        assertEquals(listOf("morning", "night", "luck"), EnglishNextWords.merge(
            EnglishT9Pairs.next(reopened, "Good"), listOf("night", "luck", "morning")))
    }

    @Test fun contextOrdersExactKeyMatchesWithTheirNativeActions() {
        val counts = WordPickCounts()
        repeat(2) { counts.record("come home") }
        val words = listOf("gone", "goodbye", "home", "hood")
        val actions = words.indices.map(CandidateAction::engine)
        val order = EnglishT9Pairs.order(counts, "4663", "come", words, actions)!!
        assertEquals(listOf(2, 1, 0, 3), order)
        val ranked = EnglishWordsCandidates.apply(words, words, actions, order, emptyList())!!
        assertEquals(listOf("home", "goodbye", "gone", "hood"), ranked.texts)
        assertEquals(actions[2], ranked.actions.first())
        assertNull(EnglishT9Pairs.order(counts, "466", "come", words, actions))
        assertNull(EnglishT9Pairs.order(counts, "4663", "have", words, actions))
    }
}
