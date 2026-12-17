package com.kingzcheung.xime.settings

import android.content.Context

/**
 * 英文九键和九键字母串的设置（自定义版），在「语言与方案 › 英文输入 › 英文九键」里。
 * 都默认开，关了就和原版一样。引擎里的部分经 ImeSessionController.applyCandidateOptions 写成 Rime 选项。
 */
object T9EnglishSettings {
    /** 英文九键左栏列出字母，点一个定一位。 */
    const val LETTER_RAIL_KEY = "t9_english_letter_rail"
    /** 英文九键选过的词，下次同样的键排第一（lua/cyime_t9_en_memory.lua 读 cyime_t9_en_picks.txt）。 */
    const val LEARN_PICKS_KEY = "t9_english_learn_picks"
    /** 英文九键的 0 键当 Shift（点一下首字母大写，再点锁定），0 在上滑。关了 0 键照原样（打 0、下一项）。 */
    const val SHIFT_KEY = "t9_english_shift_key"
    /** 英文九键句首自动大写，不跟 26 键共用的「首字母大写」。 */
    const val SENTENCE_CAPS_KEY = "t9_english_sentence_caps"
    /** 中文九键里点左栏拼出、回车上屏的字母串（两个字母起）记住，下次按同样的键给出。 */
    const val CHINESE_T9_LETTERS_KEY = "t9_chinese_enter_letters"

    val KEYS = setOf(LETTER_RAIL_KEY, LEARN_PICKS_KEY, SHIFT_KEY, SENTENCE_CAPS_KEY, CHINESE_T9_LETTERS_KEY)

    private fun on(context: Context, key: String) = SettingsPreferences.getPrefsPublic(context).getBoolean(key, true)

    fun letterRail(context: Context) = on(context, LETTER_RAIL_KEY)
    fun learnPicks(context: Context) = on(context, LEARN_PICKS_KEY)
    fun shiftKey(context: Context) = on(context, SHIFT_KEY)
    fun sentenceCaps(context: Context) = on(context, SENTENCE_CAPS_KEY)
    fun chineseT9Letters(context: Context) = on(context, CHINESE_T9_LETTERS_KEY)

    fun set(context: Context, key: String, value: Boolean) =
        SettingsPreferences.getPrefsPublic(context).edit().putBoolean(key, value).apply()
}
