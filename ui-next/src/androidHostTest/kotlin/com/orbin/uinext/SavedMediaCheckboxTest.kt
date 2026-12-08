package com.orbin.uinext

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.orbin.uinext.components.NextTheme
import com.orbin.uinext.components.reader
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.pow

/** A checked saved-media box is the violet fill with a white check, in every appearance. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w200dp-h200dp-xhdpi")
class SavedMediaCheckboxTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun lightCheckedBoxIsVioletWithAWhiteCheck() = assertCheckedBox(dark = false, amoled = false)

    @Test
    fun darkCheckedBoxIsVioletWithAWhiteCheck() = assertCheckedBox(dark = true, amoled = false)

    @Test
    fun amoledCheckedBoxIsVioletWithAWhiteCheck() = assertCheckedBox(dark = true, amoled = true)

    private fun assertCheckedBox(
        dark: Boolean,
        amoled: Boolean,
    ) {
        val configured = arrayOfNulls<Color>(2)
        composeRule.setContent {
            NextTheme(darkTheme = dark, amoled = amoled) {
                configured[0] = reader.accentFill
                configured[1] = reader.onAccent
                Box(Modifier.size(48.dp)) {
                    Checkbox(
                        checked = true,
                        onCheckedChange = null,
                        modifier = Modifier.testTag("saved-checkbox"),
                        colors =
                            CheckboxDefaults.colors(
                                checkedColor = reader.accentFill,
                                checkmarkColor = reader.onAccent,
                            ),
                    )
                }
            }
        }
        assertEquals(VIOLET, configured[0])
        assertEquals(Color.White, configured[1])
        val image = composeRule.onNodeWithTag("saved-checkbox").captureToImage().toPixelMap()
        var fill: Color? = null
        var check: Color? = null
        var checkDistance = Float.MAX_VALUE
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                val pixel = image[x, y]
                if (pixel.alpha < 0.9f) continue
                if (channel(pixel.red) == 0x7C && channel(pixel.green) == 0x3A && channel(pixel.blue) == 0xED) {
                    fill = pixel
                }
                val onFill =
                    (x > 0 && isViolet(image[x - 1, y])) ||
                        (x + 1 < image.width && isViolet(image[x + 1, y]))
                val fromWhite = distance(pixel, Color.White)
                if (onFill && fromWhite < checkDistance) {
                    checkDistance = fromWhite
                    check = pixel
                }
            }
        }
        val fillPixel = requireNotNull(fill) { "no #7C3AED fill pixel" }
        val checkPixel = requireNotNull(check) { "no check pixel on the fill" }
        assertEquals(0x7C, channel(fillPixel.red))
        assertEquals(0x3A, channel(fillPixel.green))
        assertEquals(0xED, channel(fillPixel.blue))
        assertEquals(true, channel(checkPixel.red) >= 250)
        assertEquals(true, channel(checkPixel.green) >= 250)
        assertEquals(true, channel(checkPixel.blue) >= 250)
        assertEquals(5.70, contrast(Color.White, VIOLET), 0.01)
        assertEquals(true, contrast(checkPixel, fillPixel) >= 4.5)
    }
}

private val VIOLET = Color(0xFF7C3AED)

private fun channel(value: Float): Int = (value * 255f).toInt()

private fun isViolet(pixel: Color): Boolean = distance(pixel, VIOLET) < 18f

private fun distance(
    pixel: Color,
    target: Color,
): Float {
    val red = (pixel.red - target.red) * 255f
    val green = (pixel.green - target.green) * 255f
    val blue = (pixel.blue - target.blue) * 255f
    return (red * red + green * green + blue * blue).pow(0.5f)
}

private fun contrast(
    foreground: Color,
    background: Color,
): Double {
    fun channel(value: Float): Double {
        val scaled = value.toDouble()
        return if (scaled <= 0.04045) scaled / 12.92 else ((scaled + 0.055) / 1.055).pow(2.4)
    }

    fun luminance(color: Color): Double =
        0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    val lighter = maxOf(luminance(foreground), luminance(background))
    val darker = minOf(luminance(foreground), luminance(background))
    return (lighter + 0.05) / (darker + 0.05)
}
