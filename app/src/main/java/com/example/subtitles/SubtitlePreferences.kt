package com.example.subtitles

import android.content.Context
import android.content.SharedPreferences

object SubtitlePreferences {
    private const val PREFS_NAME = "subtitles_preferences"
    private const val KEY_ENABLED = "subtitles_enabled"
    private const val KEY_DEFAULT_LANG_TAG = "subtitles_default_lang_tag"
    private const val KEY_DEFAULT_LANG_NAME = "subtitles_default_lang_name"
    private const val KEY_OFFSET_MS = "subtitles_offset_ms"
    private const val KEY_AUTO_TRANSLATE_ENABLED = "auto_translate_enabled"
    private const val KEY_AUTO_TRANSLATE_LANG_TAG = "auto_translate_lang_tag"
    private const val KEY_AUTO_TRANSLATE_LANG_NAME = "auto_translate_lang_name"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun isAutoTranslateEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_AUTO_TRANSLATE_ENABLED, false)
    }

    fun setAutoTranslateEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_AUTO_TRANSLATE_ENABLED, enabled).apply()
    }

    fun getAutoTranslateLanguageTag(context: Context): String {
        return getPrefs(context).getString(KEY_AUTO_TRANSLATE_LANG_TAG, "it") ?: "it"
    }

    fun getAutoTranslateLanguageName(context: Context): String {
        return getPrefs(context).getString(KEY_AUTO_TRANSLATE_LANG_NAME, "Italiano") ?: "Italiano"
    }

    fun setAutoTranslateLanguage(context: Context, langTag: String, langName: String) {
        getPrefs(context).edit()
            .putString(KEY_AUTO_TRANSLATE_LANG_TAG, langTag)
            .putString(KEY_AUTO_TRANSLATE_LANG_NAME, langName)
            .apply()
    }

    fun isSubtitlesEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_ENABLED, false)
    }

    fun setSubtitlesEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun getDefaultLanguageTag(context: Context): String {
        return getPrefs(context).getString(KEY_DEFAULT_LANG_TAG, "it") ?: "it"
    }

    fun getDefaultLanguageName(context: Context): String {
        return getPrefs(context).getString(KEY_DEFAULT_LANG_NAME, "Italiano") ?: "Italiano"
    }

    fun setDefaultLanguage(context: Context, langTag: String, langName: String) {
        getPrefs(context).edit()
            .putString(KEY_DEFAULT_LANG_TAG, langTag)
            .putString(KEY_DEFAULT_LANG_NAME, langName)
            .apply()
    }

    fun getSubtitleOffsetMs(context: Context): Long {
        return getPrefs(context).getLong(KEY_OFFSET_MS, 0L)
    }

    fun setSubtitleOffsetMs(context: Context, offsetMs: Long) {
        getPrefs(context).edit().putLong(KEY_OFFSET_MS, offsetMs).apply()
    }
}
