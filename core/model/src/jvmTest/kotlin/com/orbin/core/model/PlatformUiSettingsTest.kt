package com.orbin.core.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformUiSettingsTest {
    @Test
    fun legacySettingsJsonDefaultsPlatformUiPreferencesSafely() {
        val decoded = Json.decodeFromString<AppSettings>("{}")
        assertEquals(SyncViewMode.CARDS, decoded.syncViewMode)
        assertEquals(SyncNavigationStyle.BOTTOM_BAR, decoded.syncNavigationStyle)
        assertEquals(SyncFabAction.MORE_ACTIONS, decoded.syncFabAction)
        assertTrue(decoded.syncDynamicColor)
        assertEquals(ApolloSwipeConfig(), decoded.apolloSwipeConfig)
        // Off until the native iOS reader is complete; a reader who never chose it stays on Compose.
        assertFalse(decoded.usePlatformNativeUi)
    }

    @Test
    fun syncAndApolloPreferencesRoundTrip() {
        val settings =
            AppSettings(
                syncViewMode = SyncViewMode.SLIDES,
                syncNavigationStyle = SyncNavigationStyle.DRAWER_ONLY,
                syncFabAction = SyncFabAction.CHANGE_VIEW,
                syncDynamicColor = false,
                apolloSwipeConfig =
                    ApolloSwipeConfig(
                        shortRight = ApolloSwipeAction.SAVE,
                        longRight = ApolloSwipeAction.WATCH,
                        shortLeft = ApolloSwipeAction.HIDE,
                        longLeft = ApolloSwipeAction.OPEN_BOARD,
                    ),
                usePlatformNativeUi = true,
            )
        val encoded = Json.encodeToString(settings)
        assertEquals(settings, Json.decodeFromString<AppSettings>(encoded))
    }
}
