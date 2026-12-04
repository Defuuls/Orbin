package com.orbin.core.designsystem.theme

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * One flat theme's colors as ARGB [Long]s.
 *
 * Plain values with no Compose types, so Swift reads the same numbers through OrbinKit.
 * Separation is solid tone steps plus a solid 1dp [divider]: no shadows, blur, gradients or translucency.
 */
data class OrbinFlatColors(
    /** Page background. */
    val background: Long,
    /** Card and list surface, one solid step up from [background]. */
    val card: Long,
    /** Bars, sheets and dialogs. */
    val raised: Long,
    /** Solid 1dp separator; not a text surface. */
    val divider: Long,
    /** Primary text. */
    val text: Long,
    /** Secondary and meta text. */
    val textSecondary: Long,
    /** Disabled controls; not a body colour. */
    val disabled: Long,
    /** Orange text and icons on this theme's surfaces. */
    val accent: Long,
    /** Orange fill for buttons, the rail and selected icons. */
    val accentFill: Long,
    /** Text and icons on [accentFill]. */
    val onAccent: Long,
    val link: Long,
    val quote: Long,
    val opBadge: Long,
    /** Errors, always paired with the error icon. */
    val error: Long,
    val onError: Long,
    /** Viewer backdrop; stays dark in every theme. */
    val mediaBackdrop: Long,
    val dark: Boolean,
)

/** The Orbin Flat design values shared by Android and iOS. Change these and `docs/design-system` together. */
object OrbinDesignTokens {
    val Dark =
        OrbinFlatColors(
            background = 0xFF0A1628,
            card = 0xFF122440,
            raised = 0xFF1A3558,
            divider = 0xFF2E5A86,
            text = 0xFFF5F7FA,
            textSecondary = 0xFFA8B8CC,
            disabled = 0xFF708399,
            accent = 0xFFFF7A1A,
            accentFill = 0xFFFF7A1A,
            onAccent = 0xFF0A1628,
            link = 0xFF7DD3FC,
            quote = 0xFF34D399,
            opBadge = 0xFFA5B4FC,
            error = 0xFFF472B6,
            onError = 0xFF500724,
            mediaBackdrop = 0xFF000000,
            dark = true,
        )

    val Amoled =
        Dark.copy(
            background = 0xFF000000,
            card = 0xFF0A1628,
            raised = 0xFF122440,
            divider = 0xFF1A3558,
        )

    val Light =
        OrbinFlatColors(
            background = 0xFFF3EBDD,
            card = 0xFFFBF6EC,
            raised = 0xFFEDE4D4,
            divider = 0xFFC8BBA4,
            text = 0xFF0B1F3F,
            textSecondary = 0xFF3A4F6C,
            disabled = 0xFF8B8070,
            accent = 0xFFB13A08,
            accentFill = 0xFFB13A08,
            onAccent = 0xFFFFFFFF,
            link = 0xFF0B4F8A,
            quote = 0xFF166534,
            opBadge = 0xFF5B21B6,
            error = 0xFFBE185D,
            onError = 0xFFFFFFFF,
            mediaBackdrop = 0xFF000000,
            dark = false,
        )

    /** The palette for a brightness mode; AMOLED applies only when [dark]. */
    fun colors(
        dark: Boolean,
        amoled: Boolean = false,
    ): OrbinFlatColors =
        when {
            dark && amoled -> Amoled
            dark -> Dark
            else -> Light
        }

    // Type, in sp/pt before the reader's text-size scale.
    const val TITLE_SIZE = 20f
    const val TITLE_LINE = 26f
    const val BODY_SIZE = 16f
    const val BODY_LINE = 24f
    const val META_SIZE = 14f
    const val META_LINE = 20f
    const val CAPTION_SIZE = 12f
    const val CAPTION_LINE = 16f

    // Space, 4-based, in dp/pt.
    const val SPACE_XS = 4f
    const val SPACE_S = 8f
    const val SPACE_M = 12f
    const val SPACE_L = 16f
    const val SPACE_XL = 24f
    const val SPACE_XXL = 32f
    const val SPACE_XXXL = 48f
    const val GUTTER = 16f
    const val CARD_INSET = 8f

    // Corners and lines, in dp/pt.
    const val CARD_CORNER = 12f
    const val CONTROL_CORNER = 8f
    const val PILL_CORNER = 999f
    const val HAIRLINE = 1f
    const val ELEVATION = 0f
    const val TOUCH_TARGET_DP = 48f
    const val TOUCH_TARGET_PT = 44f

    // Motion, in milliseconds.
    const val SNAP_MS = 200
    const val CHROME_MS = 140
    const val REDUCED_MOTION_MS = 80

    /** Minimum contrast for text and icons that carry meaning. */
    const val MIN_TEXT_CONTRAST = 4.5
    const val MIN_PRIMARY_CONTRAST = 7.0

    /** WCAG 2 contrast ratio between two opaque ARGB colors. */
    fun contrast(
        foreground: Long,
        background: Long,
    ): Double {
        val a = luminance(foreground)
        val b = luminance(background)
        return (max(a, b) + LUMINANCE_OFFSET) / (min(a, b) + LUMINANCE_OFFSET)
    }

    private const val LUMINANCE_OFFSET = 0.05
    private const val CHANNEL_MAX = 255.0
    private const val CHANNEL_MASK = 0xFFL
    private const val RED_SHIFT = 16
    private const val GREEN_SHIFT = 8
    private const val LINEAR_THRESHOLD = 0.03928
    private const val LINEAR_DIVISOR = 12.92
    private const val GAMMA_OFFSET = 0.055
    private const val GAMMA_DIVISOR = 1.055
    private const val GAMMA = 2.4
    private const val RED_WEIGHT = 0.2126
    private const val GREEN_WEIGHT = 0.7152
    private const val BLUE_WEIGHT = 0.0722

    private fun luminance(argb: Long): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and CHANNEL_MASK).toDouble() / CHANNEL_MAX
            return if (c <= LINEAR_THRESHOLD) c / LINEAR_DIVISOR else ((c + GAMMA_OFFSET) / GAMMA_DIVISOR).pow(GAMMA)
        }
        return RED_WEIGHT * channel(RED_SHIFT) + GREEN_WEIGHT * channel(GREEN_SHIFT) + BLUE_WEIGHT * channel(0)
    }
}
