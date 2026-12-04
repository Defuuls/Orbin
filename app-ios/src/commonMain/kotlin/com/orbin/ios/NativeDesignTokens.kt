package com.orbin.ios

import com.orbin.core.designsystem.theme.OrbinDesignTokens
import com.orbin.core.designsystem.theme.OrbinFlatColors

/**
 * Orbin Flat design tokens exposed to Swift via `OrbinKit`.
 * Reads directly from [OrbinDesignTokens] so Android and iOS share identical colors and metrics.
 */
data class NativeFlatColors(
    val background: Long,
    val card: Long,
    val raised: Long,
    val divider: Long,
    val text: Long,
    val textSecondary: Long,
    val disabled: Long,
    val accent: Long,
    val accentFill: Long,
    val onAccent: Long,
    val link: Long,
    val quote: Long,
    val opBadge: Long,
    val error: Long,
    val onError: Long,
    val mediaBackdrop: Long,
    val dark: Boolean,
)

private fun OrbinFlatColors.toNative(): NativeFlatColors =
    NativeFlatColors(
        background = background,
        card = card,
        raised = raised,
        divider = divider,
        text = text,
        textSecondary = textSecondary,
        disabled = disabled,
        accent = accent,
        accentFill = accentFill,
        onAccent = onAccent,
        link = link,
        quote = quote,
        opBadge = opBadge,
        error = error,
        onError = onError,
        mediaBackdrop = mediaBackdrop,
        dark = dark,
    )

object NativeDesignTokens {
    val Dark: NativeFlatColors = OrbinDesignTokens.Dark.toNative()
    val Light: NativeFlatColors = OrbinDesignTokens.Light.toNative()
    val Amoled: NativeFlatColors = OrbinDesignTokens.Amoled.toNative()

    fun colors(
        dark: Boolean,
        amoled: Boolean = false,
    ): NativeFlatColors = OrbinDesignTokens.colors(dark = dark, amoled = amoled).toNative()

    val cardCorner: Float = OrbinDesignTokens.CARD_CORNER
    val controlCorner: Float = OrbinDesignTokens.CONTROL_CORNER
    val pillCorner: Float = OrbinDesignTokens.PILL_CORNER
    val hairline: Float = OrbinDesignTokens.HAIRLINE
    val spaceXs: Float = OrbinDesignTokens.SPACE_XS
    val spaceS: Float = OrbinDesignTokens.SPACE_S
    val spaceM: Float = OrbinDesignTokens.SPACE_M
    val spaceL: Float = OrbinDesignTokens.SPACE_L
    val spaceXl: Float = OrbinDesignTokens.SPACE_XL
    val snapMs: Int = OrbinDesignTokens.SNAP_MS
    val chromeMs: Int = OrbinDesignTokens.CHROME_MS
    val reducedMotionMs: Int = OrbinDesignTokens.REDUCED_MOTION_MS
}
