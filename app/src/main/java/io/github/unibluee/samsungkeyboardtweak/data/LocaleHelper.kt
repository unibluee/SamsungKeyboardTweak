package io.github.unibluee.samsungkeyboardtweak.data

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

data class AppLanguageOption(
    val tag: String,
    val nativeName: String,
)

object LocaleHelper {
    private const val UI_PREFS = "skt_ui_prefs"
    private const val KEY_LANG = "ui_lang_tag"

    val supportedLanguages: List<AppLanguageOption> = listOf(
        AppLanguageOption("", "System Default"),
        AppLanguageOption("zh-HK", "繁體中文 (香港)"),
        AppLanguageOption("zh-CN", "简体中文"),
        AppLanguageOption("en", "English"),
        AppLanguageOption("es", "Español"),
        AppLanguageOption("ja", "日本語"),
        AppLanguageOption("ko", "한국어"),
        AppLanguageOption("fr", "Français"),
        AppLanguageOption("de", "Deutsch"),
        AppLanguageOption("ru", "Русский"),
        AppLanguageOption("pt-BR", "Português (Brasil)"),
        AppLanguageOption("ar", "العربية"),
        AppLanguageOption("vi", "Tiếng Việt"),
    )

    fun getLanguageTag(context: Context): String {
        return context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LANG, "") ?: ""
    }

    fun setLanguageTag(context: Context, tag: String) {
        context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANG, tag)
            .apply()
    }

    fun wrapContext(base: Context): Context {
        val tag = getLanguageTag(base)
        if (tag.isBlank()) return base
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    fun displayNameForTag(tag: String, systemDefaultLabel: String): String {
        if (tag.isBlank()) return systemDefaultLabel
        return supportedLanguages.firstOrNull { it.tag == tag }?.nativeName ?: tag
    }
}
