package com.orbin.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

/** The mirrored roles stay equal to the `:ui` `Accents.Violet` token values. */
class VioletRolesTest {
    @Test
    fun fillMarkAndTextMatchTheUiTokens() {
        assertEquals(0xFF7C3AED, VioletRoles.FILL_ARGB)
        assertEquals(0xFF6B28D0, VioletRoles.TEXT_ON_LIGHT_ARGB)
        assertEquals(0xFFA78BFA, VioletRoles.TEXT_ON_DARK_ARGB)
        assertEquals(0xFF8B5CF6, VioletRoles.MARK_ARGB)
        assertEquals(0x1F8B5CF6, VioletRoles.UNREAD_HIGHLIGHT_ARGB)
        assertEquals(Color(0xFF7C3AED), VioletRoles.fill)
        assertEquals(Color(0xFF6B28D0), VioletRoles.textOnLight)
        assertEquals(Color(0xFFA78BFA), VioletRoles.textOnDark)
        assertEquals(Color(0xFF8B5CF6), VioletRoles.mark)
        assertEquals(Color.White, VioletRoles.onFill)
        assertEquals(Color(0x1F8B5CF6), VioletRoles.unreadHighlight)
        assertEquals(0xFF0E0B24, MirroredGround.DARK_ARGB)
        assertEquals(Color(0xFF0E0B24), MirroredGround.dark)
        assertEquals(Color.White, inkOnFill(VioletRoles.fill))
        // Mid-grey band, relative luminance about 0.183–0.195. White clears 4.5 only below it.
        assertEquals(Color.White, inkOnFill(Color(0xFF767676)))
        assertEquals(MirroredGround.dark, inkOnFill(Color(0xFF777777)))
        assertEquals(MirroredGround.dark, inkOnFill(Color(0xFF7A7A7A)))
    }
}
