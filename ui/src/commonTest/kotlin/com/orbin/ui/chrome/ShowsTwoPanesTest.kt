package com.orbin.ui.chrome

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShowsTwoPanesTest {
    @Test
    fun justUnder700StaysOnePane() {
        assertFalse(showsTwoPanes(699.5.dp, 800.dp))
        assertFalse(showsTwoPanes(699.6.dp, 800.dp))
    }

    @Test
    fun sevenHundredIsTwoPanes() {
        assertTrue(showsTwoPanes(700.0.dp, 800.dp))
        assertTrue(showsTwoPanes(700.dp, 600.dp))
    }

    @Test
    fun aShortWindowStaysOnePane() {
        assertFalse(showsTwoPanes(800.dp, 599.dp))
        assertFalse(showsTwoPanes(1024.dp, 599.9.dp))
    }
}
