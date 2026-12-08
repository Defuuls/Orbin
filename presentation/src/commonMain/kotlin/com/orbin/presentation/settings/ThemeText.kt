package com.orbin.presentation.settings

import com.orbin.core.model.AccentTheme
import com.orbin.core.model.AppSettings
import com.orbin.core.model.ReaderFont
import com.orbin.core.model.ReaderFonts

/** A saved look, as text the reader can share. One line per field, with a fixed header. */
internal object ThemeText {
    private const val HEADER = "orbin-theme"
    private const val LINES = 8

    fun capture(
        settings: AppSettings,
        name: String,
    ): String {
        val fonts = settings.readerFonts
        return listOf(
            HEADER,
            name.trim(),
            settings.amoled.toString(),
            settings.accentTheme.name,
            settings.customColorArgb?.toString().orEmpty(),
            fonts.titles.name,
            fonts.body.name,
            fonts.replies.name,
        ).joinToString("\n")
    }

    fun parse(raw: String): Parsed? {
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
    private const val TITLES = 5
    private const val BODY = 6
    private const val REPLIES = 7
}
