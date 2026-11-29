package com.orbin.core.reader

import com.orbin.core.model.BoardId
import com.orbin.core.model.ProviderId
import com.orbin.core.model.ThreadId
import com.orbin.core.model.ThreadKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenThreadTabsTest {
    private val first = ThreadKey(ProviderId("fourchan"), BoardId("g"), ThreadId(100L))
    private val second = ThreadKey(ProviderId("fourchan"), BoardId("v"), ThreadId(200L))

    @Test
    fun openingAndClosingTabsUpdatesActiveSelection() {
        val tabs = OpenThreadTabs()
        tabs.open(first, "Tech thread", unreadCount = 3)
        tabs.open(second, "Games thread")

        assertEquals(listOf(first, second), tabs.tabs.value.map { it.key })
        assertEquals(second, tabs.activeKey.value)

        val next = tabs.close(second)
        assertEquals(first, next)
        assertEquals(first, tabs.activeKey.value)
        assertEquals(listOf(first), tabs.tabs.value.map { it.key })

        assertNull(tabs.close(first))
        assertEquals(emptyList<OpenThreadTab>(), tabs.tabs.value)
    }
}
