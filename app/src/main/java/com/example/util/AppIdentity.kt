package com.example.util

import android.content.Context
import androidx.annotation.StringRes
import androidx.core.os.ConfigurationCompat
import com.example.BuildConfig

/**
 * Pure, reflection-free, zero-static-Context centralized identity resolver.
 * Backed at compile time by [BuildConfig] constants generated from `app_identity.properties`.
 *
 * Strictly isolated from `applicationId`, Room database name, Firebase/Firestore IDs,
 * AdMob IDs, SharedPreferences keys, Stealth Cover names, publisher brand names, and export filenames.
 */
object AppIdentity {

    const val MAX_PLAY_TITLE_LENGTH: Int = 30

    enum class SupportedLocale(val code: String) {
        EN("en"),
        BN("bn"),
        HI("hi"),
        TA("ta"),
        AR("ar"),
    }

    enum class BrandTextStyle {
        CANONICAL,
        LOCALIZED_DISPLAY,
    }

    /**
     * Branded string surfaces and their preserved per-locale brand-style rules.
     * Matches existing 5-language wording convention byte-for-byte via `%1$s`.
     */
    enum class BrandedTextSurface {
        PDF_INFO_NOTE,
        SLIP_SHARE_FOOTER,
        PDF_GENERATED_BY,
        UPDATE_FORCE_DESC_FALLBACK,
        UPDATE_OPTIONAL_DESC_FALLBACK,
        NOTIF_REMINDER_1_SUBTEXT,
        NOTIF_REMINDER_2_SUBTEXT,
        PRIVACY_SECURITY_DIALOG_DESC,
    }

    data class Config(
        val canonicalName: String,
        val displayNames: Map<SupportedLocale, String>,
    ) {
        fun displayNameFor(locale: SupportedLocale): String =
            displayNames[locale] ?: canonicalName
    }

    val defaultConfig: Config = Config(
        canonicalName = BuildConfig.APP_NAME,
        displayNames = mapOf(
            SupportedLocale.EN to BuildConfig.APP_DISPLAY_NAME_EN,
            SupportedLocale.BN to BuildConfig.APP_DISPLAY_NAME_BN,
            SupportedLocale.HI to BuildConfig.APP_DISPLAY_NAME_HI,
            SupportedLocale.TA to BuildConfig.APP_DISPLAY_NAME_TA,
            SupportedLocale.AR to BuildConfig.APP_DISPLAY_NAME_AR,
        ),
    )

    val canonicalName: String
        get() = defaultConfig.canonicalName

    fun normalizeLocale(rawTag: String?): SupportedLocale {
        if (rawTag.isNullOrBlank()) return SupportedLocale.EN
        val primary = rawTag.trim()
            .replace('_', '-')
            .substringBefore('-')
            .lowercase()
        return SupportedLocale.entries.firstOrNull { it.code == primary } ?: SupportedLocale.EN
    }

    fun displayNameFor(
        langTag: String?,
        config: Config = defaultConfig,
    ): String = config.displayNameFor(normalizeLocale(langTag))

    fun styleFor(
        surface: BrandedTextSurface,
        locale: SupportedLocale,
    ): BrandTextStyle = when (surface) {
        BrandedTextSurface.NOTIF_REMINDER_1_SUBTEXT,
        BrandedTextSurface.NOTIF_REMINDER_2_SUBTEXT,
        BrandedTextSurface.PRIVACY_SECURITY_DIALOG_DESC -> BrandTextStyle.CANONICAL

        BrandedTextSurface.SLIP_SHARE_FOOTER -> when (locale) {
            SupportedLocale.BN,
            SupportedLocale.HI,
            SupportedLocale.TA -> BrandTextStyle.LOCALIZED_DISPLAY
            SupportedLocale.EN,
            SupportedLocale.AR -> BrandTextStyle.CANONICAL
        }

        BrandedTextSurface.PDF_INFO_NOTE,
        BrandedTextSurface.PDF_GENERATED_BY,
        BrandedTextSurface.UPDATE_FORCE_DESC_FALLBACK,
        BrandedTextSurface.UPDATE_OPTIONAL_DESC_FALLBACK -> when (locale) {
            SupportedLocale.BN,
            SupportedLocale.HI -> BrandTextStyle.LOCALIZED_DISPLAY
            SupportedLocale.EN,
            SupportedLocale.TA,
            SupportedLocale.AR -> BrandTextStyle.CANONICAL
        }
    }

    fun brandNameFor(
        surface: BrandedTextSurface,
        langTag: String?,
        config: Config = defaultConfig,
    ): String {
        val locale = normalizeLocale(langTag)
        return when (styleFor(surface, locale)) {
            BrandTextStyle.CANONICAL -> config.canonicalName
            BrandTextStyle.LOCALIZED_DISPLAY -> config.displayNameFor(locale)
        }
    }

    /**
     * Safely injects [brandName] into a `%1$s` template.
     * - Leaves templates without `%1$s` untouched (e.g., non-EN privacy dialog copy).
     * - Uses literal replacement instead of `String.format` so standalone `%` characters
     *   or `$`/`\` characters in brand names can never crash formatting at runtime.
     */
    fun formatTemplate(template: String, brandName: String): String {
        if (!template.contains("%1\$s")) return template
        return template.replace("%1\$s", brandName)
    }

    fun resolveString(
        context: Context,
        @StringRes resId: Int,
        surface: BrandedTextSurface,
        config: Config = defaultConfig,
    ): String {
        val activeLocaleTag = ConfigurationCompat
            .getLocales(context.resources.configuration)[0]
            ?.toLanguageTag()
        val template = context.resources.getString(resId)
        val brandName = brandNameFor(surface, activeLocaleTag, config)
        return formatTemplate(template, brandName)
    }

    /**
     * Validates an app title against Google Play metadata rules and build safety checks.
     * Returns `null` if valid, or a clear human-readable reason string if invalid.
     */
    fun validateTitle(value: String): String? {
        if (value.isBlank()) return "Title must not be blank."
        if (value != value.trim()) return "Title must not have leading or trailing whitespace."
        val codePoints = value.codePointCount(0, value.length)
        if (codePoints !in 1..MAX_PLAY_TITLE_LENGTH || value.length > MAX_PLAY_TITLE_LENGTH) {
            return "Title exceeds Google Play $MAX_PLAY_TITLE_LENGTH-character limit (chars=${value.length}, codePoints=$codePoints)."
        }
        var i = 0
        while (i < value.length) {
            val cp = value.codePointAt(i)
            if (Character.isISOControl(cp) || cp == '\n'.code || cp == '\r'.code || cp == '\t'.code) {
                return "Title contains forbidden control character or newline."
            }
            val type = Character.getType(cp)
            val isEmojiLike =
                type == Character.OTHER_SYMBOL.toInt() ||
                    type == Character.SURROGATE.toInt() ||
                    cp in 0x1F000..0x1FAFF ||
                    cp in 0x2600..0x27BF ||
                    cp in 0xFE00..0xFE0F ||
                    cp == 0x200D
            if (isEmojiLike) {
                return "Title contains forbidden emoji or symbol character."
            }
            i += Character.charCount(cp)
        }
        return null
    }
}
