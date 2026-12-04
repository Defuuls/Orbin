package com.orbin.uinext.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.orbin.uinext.components.NextAccentTheme

/*
 * The reader design's tokens, copied from docs/design-system/README.md.
 *
 * That document is the source of truth. scripts/tests/test_design_spec.py reads its tables and
 * the canonical token files and fails when a value differs, so change the document first and this file with it.
 * Keep one token per line in the shapes used below; the test reads them line by line.
 */

/** One theme's colors. The three instances below are the document's Light, Dark and AMOLED columns. */
@Immutable
data class ReaderColors(
    /** App bar ground. */
    val appBar: Color,
    /** Status bar ground, distinct from the app bar in Clover's default palette. */
    val statusBar: Color,
    /** App bar title and icons. */
    val onAppBar: Color,
    /** Page ground under grouped cards and content. */
    val background: Color,
    /** Solid grouped-card ground, thumbnail placeholder and skeleton bars. */
    val surfaceVariant: Color,
    /** Open thread's row in the two-pane catalog. */
    val selected: Color,
    /** Titles and post bodies. */
    val ink: Color,
    /** Generic secondary UI text, distinct from post details. */
    val inkSecondary: Color,
    /** Post numbers, dates, file details, helper text. */
    val inkMuted: Color,
    /** Row and post dividers. */
    val hairline: Color,
    /** Progress bar and text buttons. */
    val accent: Color,
    /** Text on an accent-filled control. */
    val onAccent: Color,
    /** Quoted (greentext) lines. */
    val quote: Color,
    /** Post author name. */
    val author: Color,
    /** Post and catalog subject text. */
    val subject: Color,
    /** Post reference links and backlinks. */
    val quoteLink: Color,
    /** Error state title, error text and the error icon; always shown with the icon, never color alone. */
    val error: Color,
    /** Text and icons on an error-filled control. */
    val onError: Color,
)

val ReaderLightColors =
    ReaderColors(
        appBar = Color(0xFFF3EBDD),
        statusBar = Color(0xFFF3EBDD),
        onAppBar = Color(0xFF0B1F3F),
        background = Color(0xFFF3EBDD),
        surfaceVariant = Color(0xFFFBF6EC),
        selected = Color(0xFFEDE4D4),
        ink = Color(0xFF0B1F3F),
        inkSecondary = Color(0xFF3A4F6C),
        inkMuted = Color(0xFF3A4F6C),
        hairline = Color(0xFFC8BBA4),
        accent = Color(0xFFB13A08),
        onAccent = Color(0xFFFFFFFF),
        quote = Color(0xFF166534),
        author = Color(0xFF0B1F3F),
        subject = Color(0xFF0B1F3F),
        quoteLink = Color(0xFF0B4F8A),
        error = Color(0xFFBE185D),
        onError = Color(0xFFFFFFFF),
    )

val ReaderDarkColors =
    ReaderColors(
        appBar = Color(0xFF0A1628),
        statusBar = Color(0xFF0A1628),
        onAppBar = Color(0xFFF5F7FA),
        background = Color(0xFF0A1628),
        surfaceVariant = Color(0xFF122440),
        selected = Color(0xFF1A3558),
        ink = Color(0xFFF5F7FA),
        inkSecondary = Color(0xFFA8B8CC),
        inkMuted = Color(0xFFA8B8CC),
        hairline = Color(0xFF2E5A86),
        accent = Color(0xFFFF7A1A),
        onAccent = Color(0xFF0A1628),
        quote = Color(0xFF34D399),
        author = Color(0xFFFF7A1A),
        subject = Color(0xFFF5F7FA),
        quoteLink = Color(0xFF7DD3FC),
        error = Color(0xFFF472B6),
        onError = Color(0xFF500724),
    )

val ReaderAmoledColors =
    ReaderColors(
        appBar = Color(0xFF000000),
        statusBar = Color(0xFF000000),
        onAppBar = Color(0xFFF5F7FA),
        background = Color(0xFF000000),
        surfaceVariant = Color(0xFF0A1628),
        selected = Color(0xFF122440),
        ink = Color(0xFFF5F7FA),
        inkSecondary = Color(0xFFA8B8CC),
        inkMuted = Color(0xFFA8B8CC),
        hairline = Color(0xFF1A3558),
        accent = Color(0xFFFF7A1A),
        onAccent = Color(0xFF0A1628),
        quote = Color(0xFF34D399),
        author = Color(0xFFFF7A1A),
        subject = Color(0xFFF5F7FA),
        quoteLink = Color(0xFF7DD3FC),
        error = Color(0xFFF472B6),
        onError = Color(0xFF500724),
    )

/** The colors for a brightness mode; AMOLED applies only when [dark]. */
fun readerColors(
    dark: Boolean,
    amoled: Boolean,
    accentTheme: NextAccentTheme = NextAccentTheme.ORBIN,
): ReaderColors {
    val base =
        when {
            dark && amoled -> ReaderAmoledColors
            dark -> ReaderDarkColors
            else -> ReaderLightColors
        }
    return accentedReaderColors(base, dark, dark && amoled, accentTheme)
}

object ReaderSpace {
    /** Left and right screen edge inset. */
    val gutter: Dp = 16.dp

    /** Top and bottom padding of a catalog row. */
    val rowPadY: Dp = 12.dp

    /** Top and bottom padding of a post. */
    val postPadY: Dp = 12.dp

    /** Clover post text inset: the configured text size minus six dp. */
    val postInset: Dp = 8.dp

    val postInsetWide: Dp = 10.dp

    /** Clover's album container padding and individual cell margin. */
    val albumPadding: Dp = 1.dp

    val albumCellMargin: Dp = 1.dp

    /** Padding around the text block of a grid card. */
    val cardPad: Dp = 8.dp

    /** Between grid cards: the two adjacent 2dp card margins. */
    val gridGap: Dp = 4.dp

    /** Outside margin of catalog grid cards, matching Clover v3.0.2 on API 21+. */
    val gridOuter: Dp = 2.dp

    /** Thumbnail to text column. */
    val gap: Dp = 12.dp

    /** Text to pill, and between blocks inside a post. */
    val gapSmall: Dp = 8.dp

    /** Between title, meta line, and preview in a row. */
    val line: Dp = 4.dp
}

object ReaderSize {
    /** App bar height. */
    val appBar: Dp = 62.dp

    /** Clover toolbar leading navigation control width. */
    val appBarNavigation: Dp = 48.dp

    /** Clover toolbar regular action width. */
    val appBarAction: Dp = 48.dp

    /** Clover toolbar overflow control width. */
    val appBarOverflow: Dp = 48.dp

    /** Minimum size of anything that can be tapped. */
    val touchTarget: Dp = 48.dp

    /** App bar icon. */
    val icon: Dp = 19.dp

    /** Cell thumbnail width and height in a window that is not wide. */
    val thumbnail: Dp = 72.dp

    /** Cell thumbnail width and height in a wide window. */
    val thumbnailWide: Dp = 100.dp

    /** Minimum height of a cell that has a thumbnail. */
    val cellMin: Dp = 96.dp

    /** The same minimum in a wide window. */
    val cellMinWide: Dp = 124.dp

    /** Thread Files columns are the pane width over this, rounded down; also the minimum grid image height. */
    val gridCardMin: Dp = 120.dp

    /** Minimum height of a grid card's text block, so cards on one line stay level. */
    val gridCardText: Dp = 76.dp

    /** Catalog card elevation, matching Clover v3.0.2. */
    val cardElevation: Dp = 2.dp

    /** Thread footer that reports reply and image counts. */
    val threadStatus: Dp = 88.dp

    /** The album cell adds this metadata strip to its width to determine its height. */
    val albumDetails: Dp = 32.dp

    /** Reply count pill height. */
    val pillHeight: Dp = 36.dp

    /** Reply count pill minimum width. */
    val pillMinWidth: Dp = 48.dp

    /** Row and post divider thickness. */
    val hairline: Dp = 1.dp

    /** Refresh progress bar height. */
    val progress: Dp = 4.dp

    /** Maximum post text width in a wide pane. */
    val readingMax: Dp = 720.dp

    /** Maximum navigation drawer width. */
    val drawerMax: Dp = 336.dp

    /** Both window sides must reach this to count as wide. */
    val wideMin: Dp = 600.dp

    /**
     * Wide windows at least this wide show two panes. ui-next may not depend on core:model, so
     * this mirrors TWO_PANE_MIN_WIDTH_DP there; TwoPaneThresholdTest keeps the two equal.
     */
    val twoPaneMinWidth: Dp = 700.dp

    /** Maximum catalog pane width in two panes. */
    val listPaneMax: Dp = 420.dp

    /** Divider between the two panes. */
    val paneDivider: Dp = 1.dp
}

/** Proportions the reader layout derives from its viewport. */
object ReaderRatio {
    /** A grid card's image height as a fraction of the grid viewport's height: two lines per screen. */
    val gridImageHeight: Float get() = 1f / 2f
}
