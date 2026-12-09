package com.orbin.app.navigation

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import com.orbin.ui.chrome.showsTwoPanes
import org.junit.Test

class BoardScreenTest {
    @Test
    fun theRedesignCatalogOwnsTheBoardAt699And700WhenItsFlagIsOn() {
        assertThat(showsTwoPanes(699.5.dp, 800.dp)).isFalse()
        assertThat(showsTwoPanes(700.dp, 800.dp)).isTrue()
        assertThat(route(699.5.dp, catalog = true)).isEqualTo(BoardScreen.RedesignCatalog)
        assertThat(route(700.dp, catalog = true)).isEqualTo(BoardScreen.RedesignCatalog)
        assertThat(route(699.dp, catalog = false)).isEqualTo(BoardScreen.LegacyBoard)
        assertThat(route(700.dp, catalog = false)).isEqualTo(BoardScreen.LegacyTwoPane)
    }

    @Test
    fun aShortWindowDoesNotOpenTheOldTwoPane() {
        assertThat(showsTwoPanes(900.dp, 599.dp)).isFalse()
        assertThat(route(900.dp, catalog = false, height = 599.dp)).isEqualTo(BoardScreen.LegacyBoard)
        assertThat(route(900.dp, catalog = true, height = 599.dp)).isEqualTo(BoardScreen.RedesignCatalog)
    }

    private fun route(
        width: Dp,
        catalog: Boolean,
        height: Dp = 800.dp,
    ) = boardScreen(catalogEnabled = catalog, feedEnabled = false, twoPane = showsTwoPanes(width, height))
}
