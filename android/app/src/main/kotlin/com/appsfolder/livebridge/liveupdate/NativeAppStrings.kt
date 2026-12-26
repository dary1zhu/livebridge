package com.appsfolder.livebridge.liveupdate

import android.content.Context

internal object NativeAppStrings {
    fun language(context: Context): String = AppUiLanguage.resolve(
        ConverterPrefs(context).getAppLanguageTag(),
        context.resources.configuration.locales.get(0)?.language.orEmpty()
    )

    fun text(
        context: Context,
        en: String,
        ru: String = en,
        es: String = en,
        de: String = en,
        tr: String = en,
        zh: String = en
    ): String {
        val lang = language(context)
        return when {
            lang == "ru" -> ru
            lang == "es" -> es
            lang == "de" -> de
            lang == "tr" -> tr
            lang.startsWith("zh") -> zh
            else -> en
        }
    }
}
