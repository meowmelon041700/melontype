package com.kingzcheung.xime.service

import androidx.compose.runtime.mutableIntStateOf

/**
 * 英文九键的大小写（自定义版）：右边一列原来「重输」的位置换成 Shift。
 * 点一下：下一个词首字母大写；再点：锁定大写（整词大写）；再点：关。
 * 候选栏照这个显示（KeyboardView），上屏时照这个改（ImeKeyRouter.englishT9Case），首字母大写上屏一次后自动关。
 */
object T9EnglishShift {
    const val OFF = 0
    const val ONCE = 1
    const val LOCK = 2

    val state = mutableIntStateOf(OFF)

    fun tap() {
        state.intValue = when (state.intValue) { OFF -> ONCE; ONCE -> LOCK; else -> OFF }
    }

    val active: Boolean get() = state.intValue != OFF

    /** 只改带字母的词；标点、数字原样。 */
    fun apply(word: String): String {
        if (word.none { it.isLetter() }) return word
        return when (state.intValue) {
            LOCK -> word.uppercase()
            ONCE -> word.replaceFirstChar { it.uppercaseChar() }
            else -> word
        }
    }

    /** 上屏一个词以后：首字母大写只管一个词，锁定大写不变。 */
    fun afterCommit() {
        if (state.intValue == ONCE) state.intValue = OFF
    }
}

/** Full lowercase letter choices bypass sentence capitalization, while Shift still applies at commit. */
internal fun isT9EnglishLiteralChoice(input: String, candidate: String): Boolean =
    candidate.length in 2..32 && candidate.all { it in 'a'..'z' } &&
        input.filterNot { it == '\'' || it == ' ' } == candidate
