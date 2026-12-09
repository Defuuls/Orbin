import OrbinKit
import SwiftUI
import UIKit

/// Presents the shared catalog.
///
/// Kotlin decides cover or sheet from the hosting window's size in points. One point is one dp.
/// This file does not compare a width of its own, and it does not look at the device idiom.
/// The choice is latched in `onChange`, one update after the item appears. Nothing is presented
/// until that latch exists. A window that is still unmeasured stays unlatched, and the next
/// main-queue turn latches with the helper anyway. Zero gives the phone sheet. The cover stays
/// in this SwiftUI tree, so the parent's color scheme, environment values, and environment
/// objects reach the catalog.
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
    /// Cover or sheet for the item that is up now. Nil until latched, including while the window
    /// size is still zero. Latched in `onChange`, one update after the item appears.
    @State private var presentedFull: Bool?

    func body(content: Content) -> some View {
        content
            .background(WindowSizeReader(size: $windowSize))
            .fullScreenCover(item: binding(fullCover: true), content: sheet)
            .sheet(item: binding(fullCover: false), content: sheet)
            .onAppear { latch(id: item?.id) }
            .onChange(of: item?.id) { id in latch(id: id) }
            .onChange(of: windowSize) { size in
                guard presentedFull == nil, item != nil, size != .zero else { return }
                presentedFull = usesFullSize(size)
            }
    }

    /// Getters only read the latched choice. While `presentedFull` is nil, both presenters get nil,
    /// so nothing presents until the latch exists. There is no phone-sheet fallback before that.
    /// The choice is latched in `onChange`, one update after the item appears, and `onAppear` runs
    /// the same latch when the item is already up. A zero window leaves the latch unset until a
    /// measured size arrives. The next main-queue turn latches with the helper anyway, so it cannot
    /// hang. A later resize only updates `windowSize`. It does not change `presentedFull`, so the
    /// open cover is not dismissed and re-presented. The inactive presenter's setter does not clear
    /// `item`.
    private func binding(fullCover: Bool) -> Binding<Item?> {
        Binding<Item?>(
            get: { presentedFull == fullCover ? item : nil },
            set: { newValue in
                guard presentedFull == fullCover else { return }
                item = newValue
            }
        )
    }

    /// A new non-nil id latches cover or sheet when the window has been measured. Nil clears it.
    /// A zero size leaves `presentedFull` nil and tries once more on the next main-queue turn.
    private func latch(id: Item.ID?) {
        guard id != nil else {
            presentedFull = nil
            return
        }
        guard windowSize != .zero else {
            presentedFull = nil
            DispatchQueue.main.async {
                guard self.presentedFull == nil, self.item != nil else { return }
                self.presentedFull = self.usesFullSize(self.windowSize)
            }
            return
        }
        presentedFull = usesFullSize(windowSize)
    }

    private func usesFullSize(_ size: CGSize) -> Bool {
        IosSheetPresentationKt.iosSheetUsesFullSize(
            widthDp: Double(size.width),
            heightDp: Double(size.height)
        )
    }
}

/// Reports the hosting window's bounds in points. The view's own size is not the window.
private struct WindowSizeReader: UIViewRepresentable {
    @Binding var size: CGSize

    func makeUIView(context: Context) -> WindowSizeProbe {
        let probe = WindowSizeProbe()
        let sizeBinding = size
        probe.onSize = { next in
            DispatchQueue.main.async {
                if sizeBinding.wrappedValue != next {
                    sizeBinding.wrappedValue = next
                }
            }
        }
        return probe
    }

    func updateUIView(_ probe: WindowSizeProbe, context: Context) {
        let sizeBinding = size
        probe.onSize = { next in
            DispatchQueue.main.async {
                if sizeBinding.wrappedValue != next {
                    sizeBinding.wrappedValue = next
                }
            }
        }
    }
}

/// The probe reports after the current SwiftUI update. The reader writes the size on the next turn.
private final class WindowSizeProbe: UIView {
    var onSize: ((CGSize) -> Void)?

    override func didMoveToWindow() {
        super.didMoveToWindow()
        DispatchQueue.main.async { [weak self] in
            self?.report()
        }
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        DispatchQueue.main.async { [weak self] in
            self?.report()
        }
    }

    private func report() {
        guard let window else { return }
        onSize?(window.bounds.size)
    }
}
