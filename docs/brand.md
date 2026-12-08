# Orbin brand

Orbin is a privacy-focused, read-only imageboard reader for Android, iPhone, and iPad. The interface is one Compose Multiplatform design system, documented in [the design system](design-system/README.md).

Dark is the reference. Ground is `#0E0B24`, raised surfaces step lighter, and text is `#F3F1FF`. Light and AMOLED are the other two appearances. AMOLED and the media viewer use true black. The accent is violet: text `#A78BFA` on dark, `#6B28D0` on light, button fill `#7C3AED` with white text, and `#8B5CF6` only for icons, the focus ring, and the violet end of the gradient. Live and new states use cyan, `#22D3EE` on dark and `#0E7490` on light. Cyan does not change when the accent changes.

The violet-to-cyan gradient is reserved for the active tab, the focus ring, and the immersive progress bar. Depth comes from lighter surfaces. There is no shadow.

Latin type is Inter. CJK and emoji use the platform fonts. The type scale, spacing, and radii are in [OrbinMetrics.kt](../ui/src/commonMain/kotlin/com/orbin/ui/tokens/OrbinMetrics.kt). The palette is in [OrbinPalette.kt](../ui/src/commonMain/kotlin/com/orbin/ui/tokens/OrbinPalette.kt).

The wordmark is the name Orbin set in that type, in `color.text`, on `color.ground`.
