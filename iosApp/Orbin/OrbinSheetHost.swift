import OrbinKit
import SwiftUI
import UIKit

/// Presents the shared catalog.
///
/// Kotlin decides cover or sheet from the hosting window's size in points. One point is one dp.
/// This file does not compare a width of its own, and it does not look at the device idiom.
/// A window that has not been measured yet is passed as zero, which the helper treats as a phone
/// sheet. The cover stays in this SwiftUI tree, so the parent's color scheme, environment values,
/// and environment objects reach the catalog.
extension View {
    func orbinScreenCover<Item: Identifiable, Sheet: View>(
        item: Binding<Item?>,
        @ViewBuilder content: @escaping (Item) -> Sheet
    ) -> some View {
        modifier(OrbinScreenCover(item: item, sheet: content))
    }
}

private struct OrbinScreenCover<Item: Identifiable, Sheet: View>: ViewModifier {
    @Binding var item: Item?
    let sheet: (Item) -> Sheet
    /// Latest hosting-window size in points. Zero until the window is measured.
    @State private var windowSize: CGSize = .zero
    /// Cover or sheet for the item that is up now. Nil when nothing is presented.
    /// Latched when the item appears, so a resize does not swap presenters.
    @State private var presentedFull: Bool?

    func body(content: Content) -> some View {
        content
            .background(WindowSizeReader(size: $windowSize))
            .fullScreenCover(item: binding(fullCover: true), content: sheet)
            .sheet(item: binding(fullCover: false), content: sheet)
    }

    /// The same item is offered to one presenter. The choice is fixed before this returns a value,
    /// so the first frame already routes correctly. A later window resize only updates `windowSize`.
    /// It does not change `presentedFull`, so the open cover is not dismissed and re-presented.
    /// The next presentation reads the new size. The inactive presenter's setter does not clear
    /// `item`, which keeps the item alive if that presenter reports a dismiss during a resize.
    private func binding(fullCover: Bool) -> Binding<Item?> {
        Binding<Item?>(
            get: {
                guard let item else {
                    if presentedFull != nil {
                        presentedFull = nil
                    }
                    return nil
                }
                if presentedFull == nil {
                    presentedFull = IosSheetPresentationKt.iosSheetUsesFullSize(
                        widthDp: Double(windowSize.width),
                        heightDp: Double(windowSize.height)
                    )
                }
                return presentedFull == fullCover ? item : nil
            },
            set: { newValue in
                guard presentedFull == fullCover else { return }
                item = newValue
                if newValue == nil {
                    presentedFull = nil
                }
            }
        )
    }
}

/// Reports the hosting window's bounds in points. The view's own size is not the window.
private struct WindowSizeReader: UIViewRepresentable {
    @Binding var size: CGSize

    func makeUIView(context: Context) -> WindowSizeProbe {
        let probe = WindowSizeProbe()
        probe.onSize = { next in
            if size != next {
                size = next
            }
        }
        return probe
    }

    func updateUIView(_ probe: WindowSizeProbe, context: Context) {
        probe.onSize = { next in
            if size != next {
                size = next
            }
        }
        probe.report()
    }
}

private final class WindowSizeProbe: UIView {
    var onSize: ((CGSize) -> Void)?

    override func didMoveToWindow() {
        super.didMoveToWindow()
        report()
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        report()
    }

    func report() {
        guard let window else { return }
        onSize?(window.bounds.size)
    }
}
