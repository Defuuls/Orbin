package com.orbin.presentation.copy

import kotlin.test.Test
import kotlin.test.assertEquals

class JvmMessageResourceTest {
    @Test
    fun jvmResourcePathMatchesTheCatalog() {
        val xml =
            checkNotNull(
                Thread.currentThread().contextClassLoader.getResourceAsStream("copy/messages.xml"),
            ) { "messages.xml is not on the JVM resource path" }
                .bufferedReader()
                .use { it.readText() }
        val ids =
            Regex("""<message id="([a-z0-9_]+)">""")
                .findAll(xml)
                .map { it.groupValues[1] }
                .toSet()
        assertEquals(MessageCatalog.ids(), ids)
    }
}
