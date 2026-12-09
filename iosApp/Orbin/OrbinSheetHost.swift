import OrbinKit
import SwiftUI
import UIKit

/// Presents the shared catalog.
///
/// Kotlin decides cover or sheet from the hosting window's size in points. One point is one dp.
/// This file does not compare a width of its own, and it does not look at the device idiom.
/// The choice is latched in `onChange`, one update after the item appears. Nothing is presented
/// until that latch exists. The latch reads the stored size, or the probe's window when that
/// store is still zero. The next main-queue turn latches from that same read. The size is zero,
/// and the helper picks the phone sheet, only when the probe has no window. The cover stays in
/// this SwiftUI tree, so the parent's color scheme, environment values, and environment objects
/// reach the catalog.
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
    /// Latest hosting-window size in points. Zero until the probe's deferred report writes it.
    @State private var windowSize: CGSize = .zero
    /// The live probe. A class, so pointing it at the view is not a state write.
    @State private var probeRef = WindowProbeRef()
    /// Cover or sheet for the item that is up now. Nil until latched. Latched in `onChange`, one
    /// update after the item appears, and kept until that item is dismissed.
    @State private var presentedFull: Bool?

    func body(content: Content) -> some View {
        content
            .background(WindowSizeReader(size: $windowSize, probeRef: probeRef))
            .fullScreenCover(item: binding(fullCover: true), content: sheet)
            .sheet(item: binding(fullCover: false), content: sheet)
            .onAppear { latch(id: item?.id) }
            .onChange(of: item?.id) { id in latch(id: id) }
            .onChange(of: windowSize) { _ in
                guard presentedFull == nil, item != nil else { return }
                let size = currentWindowSize()
                guard size != .zero else { return }
                presentedFull = usesFullSize(size)
            }
    }

    /// Getters only read the latched choice. While `presentedFull` is nil, both presenters get nil,
    /// so nothing presents until the latch exists. There is no phone-sheet fallback before that.
    /// The choice is latched in `onChange`, one update after the item appears, and `onAppear` runs
    /// the same latch when the item is already up. A non-nil id latches only while nothing is
    /// latched, so a later id keeps the open cover. The size comes from `currentWindowSize()`.
    /// A zero size waits one main-queue turn, then latches for that same id. That size is the phone
    /// sheet only when the probe has no window. A later resize only updates `windowSize`. It does
    /// not change `presentedFull`. The inactive presenter's setter does not clear `item`.
    private func binding(fullCover: Bool) -> Binding<Item?> {
        Binding<Item?>(
            get: { presentedFull == fullCover ? item : nil },
            set: { newValue in
                guard presentedFull == fullCover else { return }
                item = newValue
            }
        )
    }

    /// Stored size when the probe has already reported, otherwise the probe's window bounds.
    /// Zero only when that probe has no window.
    private func currentWindowSize() -> CGSize {
        if windowSize != .zero {
            return windowSize
        }
        return probeRef.probe?.window?.bounds.size ?? .zero
    }

    /// Nil clears the latch. A non-nil id latches once, and only while `presentedFull` is nil.
    /// A zero `currentWindowSize()` waits one turn and then latches for this id from the same read.
    private func latch(id: Item.ID?) {
        guard let capturedId = id else {
            presentedFull = nil
            return
        }
        guard presentedFull == nil else { return }
        let size = currentWindowSize()
        guard size != .zero else {
            DispatchQueue.main.async {
                guard self.presentedFull == nil, self.item?.id == capturedId else { return }
                self.presentedFull = self.usesFullSize(self.currentWindowSize())
            }
            return
        }
        presentedFull = usesFullSize(size)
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
    let probeRef: WindowProbeRef

    func makeUIView(context: Context) -> WindowSizeProbe {
        let probe = WindowSizeProbe()
        probeRef.probe = probe
        let sizeBinding = $size
        probe.onSize = { next in
            if sizeBinding.wrappedValue != next {
                sizeBinding.wrappedValue = next
            }
        }
        return probe
    }

    func updateUIView(_ probe: WindowSizeProbe, context: Context) {
        probeRef.probe = probe
        let sizeBinding = $size
        probe.onSize = { next in
            if sizeBinding.wrappedValue != next {
                sizeBinding.wrappedValue = next
            }
        }
    }
}

/// The probe reports on the next main-queue turn. The reader writes that size directly.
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

/// Holds the probe so the modifier can read its window without a state write.
private final class WindowProbeRef {
    weak var probe: WindowSizeProbe?
}
