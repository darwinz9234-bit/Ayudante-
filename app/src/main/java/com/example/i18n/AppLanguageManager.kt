package com.example.i18n

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.example.R
import java.util.Locale

data class SupportedLanguage(
    val code: String,
    val nativeName: String,
    val ttsTag: String
)

object AppLanguageManager {
    const val SYSTEM_CODE = "system"

    val supportedLanguages: List<SupportedLanguage> = listOf(
        SupportedLanguage("es", "Español", "es-ES"),
        SupportedLanguage("en", "English", "en-US"),
        SupportedLanguage("pt", "Português", "pt-BR"),
        SupportedLanguage("fr", "Français", "fr-FR"),
        SupportedLanguage("de", "Deutsch", "de-DE"),
        SupportedLanguage("it", "Italiano", "it-IT"),
        SupportedLanguage("ca", "Català", "ca-ES"),
        SupportedLanguage("ja", "日本語", "ja-JP"),
        SupportedLanguage("ko", "한국어", "ko-KR"),
        SupportedLanguage("zh-CN", "简体中文", "zh-CN"),
        SupportedLanguage("ar", "العربية", "ar-SA"),
        SupportedLanguage("hi", "हिन्दी", "hi-IN")
    )

    fun normalizeCode(rawCode: String?): String {
        if (rawCode.isNullOrBlank() || rawCode.equals(SYSTEM_CODE, ignoreCase = true)) {
            return SYSTEM_CODE
        }
        val lower = rawCode.trim().lowercase(Locale.ROOT)
        if (lower.startsWith("zh")) return "zh-CN"
        val exact = supportedLanguages.firstOrNull { it.code.equals(rawCode, ignoreCase = true) }
        if (exact != null) return exact.code
        val base = lower.substringBefore('-').substringBefore('_')
        return supportedLanguages.firstOrNull { it.code.equals(base, ignoreCase = true) }?.code
            ?: SYSTEM_CODE
    }

    fun currentLanguageCode(): String {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) return SYSTEM_CODE
        val tag = locales.get(0)?.toLanguageTag()
        return normalizeCode(tag)
    }

    fun applyLanguage(code: String) {
        val normalized = normalizeCode(code)
        val current = currentLanguageCode()
        if (normalized == current) return
        val localeList = if (normalized == SYSTEM_CODE) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(normalized)
        }
        AppCompatDelegate.setApplicationLocales(localeList)
    }

    fun displayNameFor(context: Context, code: String): String {
        val normalized = normalizeCode(code)
        if (normalized == SYSTEM_CODE) {
            return context.getString(R.string.language_system_default)
        }
        return supportedLanguages.firstOrNull { it.code == normalized }?.nativeName
            ?: context.getString(R.string.language_system_default)
    }

    fun resolvedTtsLanguageTag(code: String): String {
        val normalized = normalizeCode(code)
        if (normalized == SYSTEM_CODE) {
            return Locale.getDefault().toLanguageTag()
        }
        return supportedLanguages.firstOrNull { it.code == normalized }?.ttsTag
            ?: Locale.getDefault().toLanguageTag()
    }
}
