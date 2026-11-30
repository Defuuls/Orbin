package com.orbin.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontFamily
import com.orbin.core.model.NightSchedule
import com.orbin.core.model.ReaderFont
import com.orbin.core.model.ReaderFonts
import com.orbin.uinext.components.rememberReaderCondensedFontFamily
import com.orbin.uisync.theme.ReaderElementFonts
import kotlinx.coroutines.delay
import java.time.LocalTime

/**
 * Whether the timed night mode says it is night now, rechecked every minute; null while the timer
 * is off, so the theme setting decides.
 */
@Composable
internal fun rememberNightModeNow(schedule: NightSchedule): Boolean? {
    if (!schedule.enabled) return null
    var minute by remember { mutableStateOf(currentMinuteOfDay()) }
    LaunchedEffect(schedule) {
        while (true) {
            minute = currentMinuteOfDay()
            delay(NIGHT_CHECK_INTERVAL_MS)
        }
    }
    return schedule.isNight(minute)
}

private fun currentMinuteOfDay(): Int = LocalTime.now().let { it.hour * MINUTES_PER_HOUR + it.minute }

private const val MINUTES_PER_HOUR = 60
private const val NIGHT_CHECK_INTERVAL_MS = 30_000L

/** The picked fonts as families: the feed's titles and body text, and thread replies. */
@Immutable
internal data class ResolvedReaderFonts(
    val feed: ReaderElementFonts,
    val replies: FontFamily?,
)

/**
 * Maps each font choice to a face. Default and condensed are the Roboto files Orbin bundles (Apache
 * 2.0); serif and monospace are the platform's open-licence faces. Default resolves to null, which
 * leaves that part of the reader exactly as it was.
 */
@Composable
internal fun rememberReaderElementFonts(fonts: ReaderFonts): ResolvedReaderFonts {
    val condensed = rememberReaderCondensedFontFamily()
    return remember(fonts, condensed) {
        fun ReaderFont.family(): FontFamily? =
            when (this) {
                ReaderFont.DEFAULT -> null
                ReaderFont.CONDENSED -> condensed
                ReaderFont.SERIF -> FontFamily.Serif
                ReaderFont.MONOSPACE -> FontFamily.Monospace
            }
        ResolvedReaderFonts(
            feed = ReaderElementFonts(titles = fonts.titles.family(), body = fonts.body.family()),
            replies = fonts.replies.family(),
        )
    }
}
