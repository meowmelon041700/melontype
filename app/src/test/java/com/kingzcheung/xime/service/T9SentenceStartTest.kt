package com.kingzcheung.xime.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 英文九键自己判断句首（自定义版）：不问应用，只看光标前的字。 */
class T9SentenceStartTest {
    @Test
    fun startOfFieldAndAfterSentenceEnd() {
        assertTrue(t9SentenceStartIn(""))
        assertTrue(t9SentenceStartIn("   "))
        assertTrue(t9SentenceStartIn("Hello.\n"))
        assertTrue(t9SentenceStartIn("Done. "))
        assertTrue(t9SentenceStartIn("Really?\" "))
        assertTrue(t9SentenceStartIn("好的。 "))
    }

    @Test
    fun midSentenceIsNotStart() {
        assertFalse(t9SentenceStartIn("Hello "))
        assertFalse(t9SentenceStartIn("hello world "))
        assertFalse(t9SentenceStartIn("a, "))
        assertFalse(t9SentenceStartIn("Done."))
        assertFalse(t9SentenceStartIn("word"))
    }
}
