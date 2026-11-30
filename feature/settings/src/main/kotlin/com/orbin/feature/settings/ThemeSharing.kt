package com.orbin.feature.settings

import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AppSettings
import com.orbin.core.model.ReaderFont
import com.orbin.core.model.ReaderFonts
import com.orbin.uisync.theme.ReaderThemeConfig

/**
 * Saving, sharing and importing the Android reader's look. A theme travels as [ReaderThemeConfig]'s
 * JSON text: plain text that can be pasted anywhere, shared through the system share sheet, and
 * pasted back into Settings. Nothing about it touches the network.
 */
internal object ThemeSharing {
    /** The longest name a saved theme keeps. */
    const val MAX_NAME_LENGTH = 40

    /** The most themes kept; saving one more drops the oldest. */
    const val MAX_SAVED_THEMES = 20

    /** The reader's current look as a shareable theme called [name]. */
    fun current(
        settings: AppSettings,
        name: String,
    ): ReaderThemeConfig {
        val picked = settings.customColorArgb
        return ReaderThemeConfig(
            name = name.trim().take(MAX_NAME_LENGTH).ifBlank { DEFAULT_NAME },
            dynamicColor = settings.syncDynamicColor,
            amoled = settings.amoled,
            seedArgb = picked ?: ReaderThemeConfig().seedArgb,
            accent = settings.accentTheme.name,
            customColor = picked != null,
            titleFont = settings.readerFonts.titles.name,
            bodyFont = settings.readerFonts.body.name,
            replyFont = settings.readerFonts.replies.name,
        )
    }

    /** A pasted theme, or null when the text is not one. */
    fun parse(raw: String): ReaderThemeConfig? =
        raw
            .trim()
            .takeIf { it.startsWith("{") }
            ?.let { ReaderThemeConfig.fromJson(it).getOrNull() }

    /** [themes] with [theme] added, replacing a saved theme of the same name and keeping the newest. */
    fun withSaved(
        themes: List<String>,
        theme: ReaderThemeConfig,
    ): List<String> = (themes.filterNot { parse(it)?.name == theme.name } + theme.toJson()).takeLast(MAX_SAVED_THEMES)

    /** The saved themes that still read, in the order they were saved. */
    fun saved(themes: List<String>): List<ReaderThemeConfig> = themes.mapNotNull(::parse)

    /** What applying [theme] sets: each part of the look it carries. */
    data class Applied(
        val amoled: Boolean,
        val dynamicColor: Boolean,
        val accent: AccentTheme,
        val customColorArgb: Long?,
        val fonts: ReaderFonts,
    )

    fun applied(theme: ReaderThemeConfig): Applied =
        Applied(
            amoled = theme.amoled,
            dynamicColor = theme.dynamicColor,
            accent = AccentTheme.entries.firstOrNull { it.name == theme.accent } ?: AccentTheme.ORBIN,
            customColorArgb = if (theme.customColor) theme.seedArgb and ARGB_MASK else null,
            fonts =
                ReaderFonts(
                    titles = font(theme.titleFont),
                    body = font(theme.bodyFont),
                    replies = font(theme.replyFont),
                ),
        )

    private fun font(name: String): ReaderFont =
        ReaderFont.entries.firstOrNull { it.name == name } ?: ReaderFont.DEFAULT

    private const val DEFAULT_NAME = "My theme"
    private const val ARGB_MASK = 0xFFFFFFFFL
}
