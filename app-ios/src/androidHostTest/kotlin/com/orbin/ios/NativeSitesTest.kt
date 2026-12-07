package com.orbin.ios

import com.orbin.core.model.ProviderId
import com.orbin.domain.sites.AddSiteResult
import com.orbin.domain.sites.SiteListEntry
import com.orbin.domain.sites.SiteListState
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.SiteAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NativeSitesTest {
    @Test
    fun theSharedStateReachesSwiftAsPlainRecords() {
        val address = (SiteAddress.parse("pick.org") as SiteAddress.Parsed.Valid).address
        val state =
            SiteListState(
                sites =
                    listOf(
                        SiteListEntry(ProviderId("site:a.org"), "a.org", EngineKind.LYNXCHAN, readable = true),
                        SiteListEntry(ProviderId("site:b.org"), "b.org", EngineKind.WAKABA, readable = false),
                    ),
                removedHosts = listOf("old.org"),
                adding = true,
                choice = AddSiteResult.ChooseEngine(address, listOf(EngineKind.VICHAN, EngineKind.LYNXCHAN)),
                message = "Added a.org (LynxChan).",
            )

        val native = state.toNative()

        assertEquals(
            listOf(
                NativeSiteRecord("site:a.org", "a.org", "LynxChan", readable = true),
                NativeSiteRecord("site:b.org", "b.org", UNREADABLE_SITE, readable = false),
            ),
            native.sites,
        )
        assertEquals(listOf("old.org"), native.removedHosts)
        assertTrue(native.adding)
        assertEquals(
            listOf(NativeEngineChoice("VICHAN", "vichan"), NativeEngineChoice("LYNXCHAN", "LynxChan")),
            native.choices,
        )
        assertEquals("Added a.org (LynxChan).", native.message)
    }

    @Test
    fun withNoPendingPickThereAreNoChoices() {
        assertTrue(SiteListState().toNative().choices.isEmpty())
        assertNull(SiteListState().toNative().message)
    }
}
