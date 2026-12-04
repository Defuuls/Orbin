import OrbinKit
import SwiftUI

extension Color {
    /// Constructs an opaque SwiftUI `Color` from a Kotlin `OrbinDesignTokens` ARGB `Int64`.
    init(argb: Int64) {
        let r = Double((argb >> 16) & 0xFF) / 255.0
        let g = Double((argb >> 8) & 0xFF) / 255.0
        let b = Double(argb & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: 1.0)
    }
}

/// Resolved Orbin Flat color palette backed by `NativeDesignTokens` in `OrbinKit`.
struct OrbinFlatPalette: Equatable {
    let background: Color
    let card: Color
    let raised: Color
    let divider: Color
    let text: Color
    let textSecondary: Color
    let disabled: Color
    let accent: Color
    let accentFill: Color
    let onAccent: Color
    let link: Color
    let quote: Color
    let opBadge: Color
    let error: Color
    let onError: Color
    let mediaBackdrop: Color
    let isDark: Bool

    init(colors: NativeFlatColors) {
        self.background = Color(argb: colors.background)
        self.card = Color(argb: colors.card)
        self.raised = Color(argb: colors.raised)
        self.divider = Color(argb: colors.divider)
        self.text = Color(argb: colors.text)
        self.textSecondary = Color(argb: colors.textSecondary)
        self.disabled = Color(argb: colors.disabled)
        self.accent = Color(argb: colors.accent)
        self.accentFill = Color(argb: colors.accentFill)
        self.onAccent = Color(argb: colors.onAccent)
        self.link = Color(argb: colors.link)
        self.quote = Color(argb: colors.quote)
        self.opBadge = Color(argb: colors.opBadge)
        self.error = Color(argb: colors.error)
        self.onError = Color(argb: colors.onError)
        self.mediaBackdrop = Color(argb: colors.mediaBackdrop)
        self.isDark = colors.dark
    }

    static func resolve(dark: Bool, amoled: Bool) -> OrbinFlatPalette {
        OrbinFlatPalette(colors: NativeDesignTokens.shared.colors(dark: dark, amoled: amoled))
    }

    static let dark = OrbinFlatPalette(colors: NativeDesignTokens.shared.Dark)
    static let light = OrbinFlatPalette(colors: NativeDesignTokens.shared.Light)
    static let amoled = OrbinFlatPalette(colors: NativeDesignTokens.shared.Amoled)
}

private struct OrbinPaletteKey: EnvironmentKey {
    static let defaultValue: OrbinFlatPalette = .dark
}

private struct OrbinRoundedCornersKey: EnvironmentKey {
    static let defaultValue: Bool = true
}

extension EnvironmentValues {
    var orbinPalette: OrbinFlatPalette {
        get { self[OrbinPaletteKey.self] }
        set { self[OrbinPaletteKey.self] = newValue }
    }

    var orbinRoundedCorners: Bool {
        get { self[OrbinRoundedCornersKey.self] }
        set { self[OrbinRoundedCornersKey.self] = newValue }
    }
}

/// Flat card container with solid tone step and 1pt divider hairline (zero shadow, zero blur).
struct OrbinFlatCardModifier: ViewModifier {
    @Environment(\.orbinPalette) private var palette
    @Environment(\.orbinRoundedCorners) private var roundedCorners
    var isSelected: Bool = false

    func body(content: Content) -> some View {
        let corner = roundedCorners ? CGFloat(NativeDesignTokens.shared.cardCorner) : 0
        content
            .background(
                RoundedRectangle(cornerRadius: corner, style: .continuous)
                    .fill(palette.card)
            )
            .overlay(
                RoundedRectangle(cornerRadius: corner, style: .continuous)
                    .stroke(isSelected ? palette.accent : palette.divider, lineWidth: isSelected ? 2 : 1)
            )
    }
}

extension View {
    func orbinFlatCard(isSelected: Bool = false) -> some View {
        modifier(OrbinFlatCardModifier(isSelected: isSelected))
    }
}
