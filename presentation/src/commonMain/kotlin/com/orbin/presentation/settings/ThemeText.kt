package com.orbin.presentation.settings

import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AppSettings
import com.orbin.core.model.ReaderFont
import com.orbin.core.model.ReaderFonts
import com.orbin.presentation.flags.ScreenFlags

/** A saved look, as text the reader can share. One line per field, with a fixed header. */
internal object ThemeText {
    private const val HEADER = "orbin-theme"
    private const val LINES = 8

    fun capture(
        settings: AppSettings,
        name: String,
        redesign: Boolean = ScreenFlags.SETTINGS,
    ): String {
        val fonts = settings.readerFonts
        val lines =
            mutableListOf(
                HEADER,
                name.trim(),
                settings.amoled.toString(),
            )
        if (!redesign) {
            lines += settings.accentTheme.name
            lines += settings.customColorArgb?.toString().orEmpty()
        }
        lines += fonts.titles.name
        lines += fonts.body.name
        lines += fonts.replies.name
        return lines.joinToString("\n")
    }

    fun parse(
        raw: String,
        redesign: Boolean = ScreenFlags.SETTINGS,
    ): Parsed? {
        if (redesign) return parseWithoutAccent(raw)
        val lines = raw.trim().lines()
        val accent = lines.getOrNull(ACCENT)?.let { name -> AccentTheme.entries.firstOrNull { it.name == name } }
        val titles = lines.getOrNull(TITLES)?.let(::font)
        val body = lines.getOrNull(BODY)?.let(::font)
        val replies = lines.getOrNull(REPLIES)?.let(::font)
        val headerOk = lines.size >= LINES && lines.firstOrNull() == HEADER
        val named = !lines.getOrNull(1).isNullOrBlank()
        val fontsOk = listOf(accent, titles, body, replies).all { it != null }
        if (!listOf(headerOk, named, fontsOk).all { it }) return null
        return Parsed(
            name = lines[1],
            amoled = lines[AMOLED] == "true",
            accent = accent!!,
            color = lines[COLOR].toLongOrNull(),
            fonts = ReaderFonts(titles!!, body!!, replies!!),
        )
    }

    /** Old files still carry accent and custom colour. They are skipped, and a missing pair is fine. */
    private fun parseWithoutAccent(raw: String): Parsed? {
        val lines = raw.trim().lines()
        val name = lines.getOrNull(1)
        val fontAt = if (lines.size >= LINES) TITLES else FONTS_WITHOUT_ACCENT
        val titles = lines.getOrNull(fontAt)?.let(::font)
        val body = lines.getOrNull(fontAt + 1)?.let(::font)
        val replies = lines.getOrNull(fontAt + 2)?.let(::font)
        val headerOk = lines.firstOrNull() == HEADER && !name.isNullOrBlank()
        val fontsOk = titles != null && body != null && replies != null
        if (!headerOk || !fontsOk) return null
        return Parsed(
            name = name,
            amoled = lines.getOrNull(AMOLED) == "true",
            accent = AccentTheme.ORBIN,
            color = null,
            fonts = ReaderFonts(titles, body, replies),
        )
    }

    fun withSaved(
        existing: List<String>,
        text: String,
        name: String,
    ): List<String> = existing.filterNot { parse(it)?.name == name } + text

    private fun font(name: String): ReaderFont? = ReaderFont.entries.firstOrNull { it.name == name }

    data class Parsed(
        val name: String,
        val amoled: Boolean,
        val accent: AccentTheme,
        val color: Long?,
        val fonts: ReaderFonts,
    )

    private const val AMOLED = 2
    private const val ACCENT = 3
    private const val COLOR = 4
    private const val FONTS_WITHOUT_ACCENT = 3
    private const val TITLES = 5
    private const val BODY = 6
    private const val REPLIES = 7
}
