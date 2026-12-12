package com.orbin.ui.chrome

import androidx.compose.ui.unit.dp
import com.orbin.presentation.catalog.CatalogKeys
import com.orbin.presentation.nav.RootTab
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WindowStateTest {
    private val rows = listOf(10L, 20L, 30L)

    @Test
    fun aSecondWindowKeepsItsOwnTabFavouriteAndOpenItem() {
        val windows = WindowDirectory()
        val first = windows.attach("pad", 1024.dp, 800.dp, RootTab.Boards)
        windows.selectFavorite("pad", "fourchan/g")
        windows.move("pad", rows, forward = true)
        val second = windows.attach("phone", 390.dp, 800.dp, RootTab.Library)

        assertTrue(windows.isPrimary("pad"))
        assertFalse(windows.isPrimary("phone"))
        assertEquals(RootTab.Boards, windows.session("pad")?.tab)
        assertEquals("fourchan/g", windows.session("pad")?.favoriteKey)
        assertEquals(10L, windows.session("pad")?.keys?.openId)
        assertEquals(RootTab.Library, second.tab)
        assertNull(second.favoriteKey)
        assertNull(second.keys.openId)
        assertEquals(RootTab.Boards, first.tab)

        windows.selectTab("phone", RootTab.Settings)
        windows.move("phone", rows, forward = true)
        assertEquals(RootTab.Boards, windows.session("pad")?.tab)
        assertEquals(10L, windows.session("pad")?.keys?.openId)
        assertEquals(RootTab.Settings, windows.session("phone")?.tab)
        assertNull(windows.session("phone")?.keys?.openId)
        assertEquals(10L, windows.session("phone")?.keys?.focusId)
    }

    @Test
    fun resizeKeepsTheSelectionAndOnlyChangesTheChrome() {
        val windows = WindowDirectory()
        windows.attach("pad", 1024.dp, 800.dp, RootTab.Library)
        windows.selectFavorite("pad", "fourchan/g")
        windows.move("pad", rows, forward = false)
        val open = windows.session("pad")?.keys

        val phone = checkNotNull(windows.resize("pad", 699.6.dp, 800.dp))
        assertEquals(WindowChrome.Phone, phone.chrome)
        assertFalse(phone.split)
        assertEquals(open, phone.keys)
        assertEquals(RootTab.Library, phone.tab)
        assertEquals("fourchan/g", phone.favoriteKey)

        val short = checkNotNull(windows.resize("pad", 1024.dp, 599.9.dp))
        assertEquals(WindowChrome.Phone, short.chrome)
        assertEquals(open, short.keys)

        val rail = checkNotNull(windows.resize("pad", 700.dp, 600.dp))
        assertEquals(WindowChrome.Rail, rail.chrome)
        assertTrue(rail.split)
        assertEquals(open, rail.keys)

        val sidebar = checkNotNull(windows.resize("pad", 840.dp, 600.dp))
        assertEquals(WindowChrome.Sidebar, sidebar.chrome)
        assertEquals(open, sidebar.keys)

        val wide = checkNotNull(windows.resize("pad", 1200.dp, 800.dp))
        assertEquals(WindowChrome.WideSidebar, wide.chrome)
        assertEquals(open, wide.keys)
        assertEquals(RootTab.Library, wide.tab)
        assertEquals("fourchan/g", wide.favoriteKey)
    }

    @Test
    fun theDetailFloorFlipsWithoutClearingTheOpenItem() {
        val windows = WindowDirectory()
        windows.attach("pad", 840.dp, 800.dp)
        windows.move("pad", rows, forward = true)
        val atSidebar = windows.session("pad")
        assertEquals(WindowChrome.Sidebar, atSidebar?.chrome)
        assertFalse(atSidebar!!.detailSharesTheRow())
        assertEquals(10L, atSidebar.keys.openId)

        val atRail = windows.resize("pad", 700.dp, 800.dp)
        assertTrue(atRail!!.detailSharesTheRow())
        assertEquals(10L, atRail.keys.openId)

        val wide = windows.resize("pad", 1200.dp, 800.dp)
        assertTrue(wide!!.detailSharesTheRow())
        assertEquals(10L, wide.keys.openId)

        val phone = windows.resize("pad", 640.dp, 800.dp)
        assertFalse(phone!!.detailSharesTheRow())
        assertEquals(10L, phone.keys.openId)
        assertEquals(WindowChrome.Phone, phone.chrome)
    }

    @Test
    fun aPhoneMoveDoesNotOpenBesideAndClosingTheDetailLeavesTheRing() {
        val windows = WindowDirectory()
        windows.attach("phone", 390.dp, 800.dp)
        windows.move("phone", rows, forward = true)
        assertEquals(CatalogKeys(focusId = 10L, focusToken = 1), windows.session("phone")?.keys)

        windows.resize("phone", 1024.dp, 800.dp)
        windows.move("phone", rows, forward = true)
        assertEquals(20L, windows.session("phone")?.keys?.openId)
        windows.closeDetail("phone")
        assertEquals(20L, windows.session("phone")?.keys?.focusId)
        assertNull(windows.session("phone")?.keys?.openId)
    }

    @Test
    fun selectingATabClearsTheFavouriteAndTheOpenItemStays() {
        val windows = WindowDirectory()
        windows.attach("pad", 1024.dp, 800.dp, RootTab.Home)
        windows.move("pad", rows, forward = true)
        windows.selectFavorite("pad", "fourchan/g")
        val picked = windows.selectTab("pad", RootTab.Boards)
        assertEquals(RootTab.Boards, picked?.tab)
        assertNull(picked?.favoriteKey)
        assertEquals(10L, picked?.keys?.openId)
        assertEquals(RootTab.Boards, windows.selectFavorite("pad", "fourchan/v")?.tab)
        assertEquals(10L, windows.session("pad")?.keys?.openId)
    }

    @Test
    fun attachingAgainKeepsTheOpenItemAndClosingThePrimaryPromotesTheNext() {
        val windows = WindowDirectory()
        windows.attach("pad", 1024.dp, 800.dp, RootTab.Settings)
        windows.move("pad", rows, forward = true)
        val again = windows.attach("pad", 700.dp, 600.dp, RootTab.Home)
        assertEquals(RootTab.Settings, again.tab)
        assertEquals(10L, again.keys.openId)
        assertEquals(WindowChrome.Rail, again.chrome)

        windows.attach("phone", 390.dp, 800.dp, RootTab.Library)
        windows.detach("pad")
        assertTrue(windows.isPrimary("phone"))
        assertNull(windows.session("pad"))
        assertNull(windows.resize("gone", 800.dp, 800.dp))
    }
}
