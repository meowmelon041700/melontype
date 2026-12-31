package com.kingzcheung.xime.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class T9EnglishLiteralChoiceTest {
    @Test fun onlyTheCompleteManualLowercaseSpellingBypassesAutomaticCaps() {
        assertTrue(isT9EnglishLiteralChoice("u'p's", "ups"))
        assertFalse(isT9EnglishLiteralChoice("u'p'7", "ups"))
        assertFalse(isT9EnglishLiteralChoice("877", "ups"))
        assertFalse(isT9EnglishLiteralChoice("u'p's", "UPS"))
        assertFalse(isT9EnglishLiteralChoice("i", "i"))
    }
}
