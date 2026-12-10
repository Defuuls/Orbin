package com.orbin.ios

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The MIME type [shareFile] hands the sheet. An unknown extension stays null, never an empty string. */
class ShareMimeTypeTest {
    @Test
    fun aKnownExtensionUsesItsMediaType() {
        assertEquals("image/png", mimeTypeForSharedPath("/tmp/orbin/photo.PNG"))
        assertEquals("video/webm", mimeTypeForSharedPath("clip.webm"))
        assertEquals("application/json", mimeTypeForSharedPath("backup.json"))
    }

    @Test
    fun anUnknownExtensionIsOmitted() {
        assertNull(mimeTypeForSharedPath("/tmp/orbin/page"))
        assertNull(mimeTypeForSharedPath("notes.bin"))
    }
}
