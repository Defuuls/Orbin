package com.orbin.presentation.copy

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MessageCatalogTest {
    @Test
    fun catalogCoversEveryMessageKeyAndNothingElse() {
        val keys = MessageKey.entries.map { it.id }.toSet()
        assertEquals(keys, MessageCatalog.ids())
        MessageKey.entries.forEach { key ->
            assertTrue(key.text().isNotBlank(), key.id)
        }
    }
}
