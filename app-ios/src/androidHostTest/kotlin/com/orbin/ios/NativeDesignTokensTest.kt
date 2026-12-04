package com.orbin.ios

import com.orbin.core.model.MediaLibraryRecord
import com.orbin.core.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NativeDesignTokensTest {
    @Test
    fun flatTokensMatchLockedPaletteValues() {
        assertEquals(0xFF0A1628, NativeDesignTokens.Dark.background)
        assertEquals(0xFF122440, NativeDesignTokens.Dark.card)
        assertEquals(0xFF1A3558, NativeDesignTokens.Dark.raised)
        assertEquals(0xFFFF7A1A, NativeDesignTokens.Dark.accentFill)
        assertEquals(0xFF0A1628, NativeDesignTokens.Dark.onAccent)

        assertEquals(0xFFF3EBDD, NativeDesignTokens.Light.background)
        assertEquals(0xFFFBF6EC, NativeDesignTokens.Light.card)
        assertEquals(0xFFEDE4D4, NativeDesignTokens.Light.raised)
        assertEquals(0xFF0B1F3F, NativeDesignTokens.Light.text)
        assertEquals(0xFFB13A08, NativeDesignTokens.Light.accentFill)
        assertEquals(0xFFFFFFFF, NativeDesignTokens.Light.onAccent)

        assertEquals(0xFF000000, NativeDesignTokens.Amoled.background)
        assertEquals(0xFF0A1628, NativeDesignTokens.Amoled.card)
        assertEquals(0xFF122440, NativeDesignTokens.Amoled.raised)
        assertTrue(NativeDesignTokens.colors(dark = true, amoled = true).dark)
        assertFalse(NativeDesignTokens.colors(dark = false, amoled = true).dark)
    }

    @Test
    fun failedPlaybackCarriesTypedFailureReason() {
        val state = NativePlaybackState.failed("Strict encrypted DNS blocks remote WebM playback.")
        assertTrue(state.failed)
        assertNull(state.readyUrl)
        assertEquals("Strict encrypted DNS blocks remote WebM playback.", state.failureReason)
    }

    @Test
    fun downloadsSectionMapsMediaLibraryRecords() {
        val records =
            nativeLibraryRecords(
                section = NativeLibraryKind.DOWNLOADS,
                bookmarks = emptyList(),
                history = emptyList(),
                sites = emptyMap(),
                nowMillis = 10_000L,
                downloads =
                    listOf(
                        MediaLibraryRecord(
                            id = "dl-1",
                            providerId = "4chan",
                            boardId = "g",
                            threadId = 123L,
                            sourceUrl = "https://i.4cdn.org/g/123.webm",
                            fileName = "123.webm",
                            mediaType = MediaType.VIDEO,
                            savedAtMillis = 9_000L,
                            storageKey = "key-1",
                        ),
                    ),
            )
        assertEquals(1, records.size)
        assertEquals("123.webm", records.first().title)
        assertEquals("g", records.first().boardCode)
    }
}
