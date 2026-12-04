import OrbinKit
import SwiftUI
import UIKit

/// The colour for a shared swipe colour token (`SwipeColorToken` in Kotlin).
func nativeSwipeColor(_ token: String) -> Color {
    switch token {
    case "INFO": return .blue
    case "POSITIVE": return .green
    case "WARNING": return .orange
    case "DESTRUCTIVE": return .red
    case "ACCENT": return .accentColor
    default: return .gray
    }
}

/// The SF Symbol for a shared swipe icon key.
func nativeSwipeSymbol(_ iconKey: String) -> String {
    switch iconKey {
    case "watch": return "eye"
    case "save": return "bookmark"
    case "hide": return "eye.slash"
    case "collapse": return "arrow.up.and.down.text.horizontal"
    case "share": return "square.and.arrow.up"
    case "media": return "photo"
    case "link": return "link"
    case "text": return "doc.on.doc"
    case "browser": return "globe"
    case "board": return "number"
    default: return "circle"
    }
}

/// Short and long swipes on both edges of a post or reply, read from the shared swipe settings, with
/// the coloured background and icon of the action a release would run.
struct NativeRowSwipe: ViewModifier {
    let isReply: Bool
    var inThread: Bool = false
    let perform: (NativeGestureAction) -> Void

    @State private var offsetX: CGFloat = 0
    @State private var state: NativeSwipeState?
    @GestureState private var isDragging = false

    func body(content: Content) -> some View {
        content
            .offset(x: offsetX)
            .background { swipeBackground }
            .gesture(
                DragGesture(minimumDistance: 24)
                    .updating($isDragging) { _, active, _ in active = true }
                    .onChanged(changed)
                    .onEnded { _ in
                        if let action = state?.action { perform(action) }
                        withAnimation(.spring(response: 0.28, dampingFraction: 0.82)) { offsetX = 0 }
                        state = nil
                    }
            )
            .onChange(of: isDragging) { dragging in
                if !dragging && (offsetX != 0 || state != nil) {
                    withAnimation(.spring(response: 0.28, dampingFraction: 0.82)) { offsetX = 0 }
                    state = nil
                }
            }
    }

    private var swipeBackground: some View {
        let action = state?.action
        return ZStack(alignment: offsetX >= 0 ? .leading : .trailing) {
            action.map { nativeSwipeColor($0.colorToken) } ?? Color.secondary.opacity(0.2)
            if let action {
                Image(systemName: nativeSwipeSymbol(action.iconKey))
                    .font(.title3.weight(.semibold))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 20)
                    .accessibilityLabel(action.label)
            }
        }
        .opacity(offsetX == 0 ? 0 : 1)
    }

    private func changed(_ value: DragGesture.Value) {
        let dx = value.translation.width
        guard abs(dx) > abs(value.translation.height) * 1.5 else { return }
        let gestures = NativeGestureController.shared
        guard gestures.edgeHasActions(isReply: isReply, inThread: inThread, leading: dx > 0) else {
            offsetX = 0
            state = nil
            return
        }
        let next = gestures.swipeState(isReply: isReply, inThread: inThread, offset: Float(dx))
        if next.action != nil, next.action?.name != state?.action?.name || next.isLong != state?.isLong {
            if next.isLong {
                NativeReaderBridge.shared.triggerLongSwipeHaptic()
            } else {
                NativeReaderBridge.shared.triggerShortSwipeHaptic()
            }
        }
        state = next
        offsetX = dx * 0.65
    }
}

/// The context-menu items for a post or reply: its swipe actions first, then the rest.
struct NativeContextMenuItems: View {
    let isReply: Bool
    let hasMedia: Bool
    let perform: (NativeGestureAction) -> Void

    var body: some View {
        let actions = NativeGestureController.shared.contextMenu(isReply: isReply, hasMedia: hasMedia)
        ForEach(actions, id: \.name) { action in
            Button(role: action.name == "HIDE" ? .destructive : nil) {
                perform(action)
            } label: {
                Label(action.label, systemImage: nativeSwipeSymbol(action.iconKey))
            }
        }
    }
}

/// The system share sheet for [items], on the topmost presented screen.
func nativePresentShare(_ items: [Any], anchorRect: CGRect? = nil) {
    let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
    let activeScene = scenes.first(where: { $0.activationState == .foregroundActive }) ?? scenes.first
    let normalWindows = activeScene?.windows.filter { $0.windowLevel == .normal } ?? []
    guard let root = (normalWindows.first(where: { $0.isKeyWindow }) ?? normalWindows.first)?.rootViewController
    else { return }
    var presenter = root
    while let presented = presenter.presentedViewController {
        presenter = presented
    }
    guard !presenter.isBeingDismissed,
          presenter.presentedViewController == nil,
          let sourceView = presenter.view,
          sourceView.window != nil
    else { return }
    let sheet = UIActivityViewController(activityItems: items, applicationActivities: nil)
    if let popover = sheet.popoverPresentationController {
        popover.sourceView = sourceView
        if let anchorRect {
            popover.sourceRect = anchorRect
            popover.permittedArrowDirections = .any
        } else {
            popover.sourceRect = CGRect(
                x: sourceView.bounds.midX,
                y: sourceView.bounds.midY,
                width: 0,
                height: 0
            )
            popover.permittedArrowDirections = []
        }
    }
    presenter.present(sheet, animated: true)
}

extension View {
    /// A rightward swipe anywhere goes back when "Swipe anywhere to go back" is on.
    func nativeSwipeAnywhereBack(_ dismiss: DismissAction, enabled: Bool = true) -> some View {
        simultaneousGesture(
            DragGesture(minimumDistance: 30).onEnded { value in
                guard enabled, value.startLocation.x > 44 else { return }
                if NativeGestureController.shared.backSwipeCommits(
                    translationX: Float(value.translation.width),
                    translationY: Float(value.translation.height)
                ) {
                    dismiss()
                }
            }
        )
    }

    /// Tap the status bar to go to the top, and tap again to return to where you were.
    func nativeStatusBarReturn(enabled: Bool = true) -> some View {
        background(NativeStatusBarReturn(enabled: enabled).frame(width: 1, height: 1))
    }
}

/// A tiny scroll view that takes the status-bar tap for the list it sits behind: the list's own
/// scroll-to-top is turned off, and this one asks the shared `NativeScrollReturn` where to go.
private struct NativeStatusBarReturn: UIViewRepresentable {
    let enabled: Bool

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> UIScrollView {
        let sentinel = NativeSentinelScrollView()
        sentinel.coordinator = context.coordinator
        sentinel.delegate = context.coordinator
        sentinel.scrollsToTop = enabled
        sentinel.showsVerticalScrollIndicator = false
        sentinel.contentSize = CGSize(width: 1, height: 3)
        sentinel.contentOffset = CGPoint(x: 0, y: 1)
        sentinel.backgroundColor = .clear
        return sentinel
    }

    func updateUIView(_ uiView: UIScrollView, context: Context) {
        if uiView.scrollsToTop != enabled {
            uiView.scrollsToTop = enabled
        }
    }

    final class Coordinator: NSObject, UIScrollViewDelegate {
        let model = NativeScrollReturn()
        weak var list: UIScrollView?
        private var tracking: NSKeyValueObservation?
        private var wasTracking = false

        func attach(to list: UIScrollView) {
            guard self.list !== list else { return }
            self.list = list
            list.scrollsToTop = false
            tracking = list.observe(\.contentOffset) { [weak self] scroll, _ in
                guard let self else { return }
                let isTracking = scroll.isTracking
                if isTracking && !self.wasTracking {
                    self.model.onUserScroll()
                }
                self.wasTracking = isTracking
            }
        }

        func scrollViewShouldScrollToTop(_ scrollView: UIScrollView) -> Bool {
            guard let list else { return false }
            wasTracking = false
            let top = -list.adjustedContentInset.top
            let target = model.onStatusBarTap(offset: Double(list.contentOffset.y), top: Double(top))
            list.setContentOffset(CGPoint(x: list.contentOffset.x, y: CGFloat(target)), animated: true)
            return false
        }
    }
}

private final class NativeSentinelScrollView: UIScrollView {
    weak var coordinator: NativeStatusBarReturn.Coordinator?

    override func didMoveToWindow() {
        super.didMoveToWindow()
        guard window != nil else { return }
        attachIfReady(retriesRemaining: 3)
    }

    private func attachIfReady(retriesRemaining: Int) {
        DispatchQueue.main.async { [weak self] in
            guard let self, self.window != nil else { return }
            if let list = self.nearestList() {
                self.coordinator?.attach(to: list)
            } else if retriesRemaining > 0 {
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) { [weak self] in
                    self?.attachIfReady(retriesRemaining: retriesRemaining - 1)
                }
            }
        }
    }

    /// The closest large scroll view around this one: the list it was placed behind.
    private func nearestList() -> UIScrollView? {
        var ancestor = superview
        for _ in 0..<6 {
            guard let current = ancestor else { return nil }
            if let found = Self.largeScrollView(in: current, excluding: self) { return found }
            ancestor = current.superview
        }
        return nil
    }

    private static func largeScrollView(in view: UIView, excluding sentinel: UIView) -> UIScrollView? {
        for child in view.subviews where child !== sentinel {
            if let scroll = child as? UIScrollView, scroll.bounds.height > 100 { return scroll }
            if let found = largeScrollView(in: child, excluding: sentinel) { return found }
        }
        return nil
    }
}

/// Copies text to the device pasteboard without syncing to nearby devices via Universal Clipboard.
func nativeCopyLocalOnly(_ text: String?) {
    guard let text, !text.isEmpty else { return }
    UIPasteboard.general.setItems(
        [["public.utf8-plain-text": text]],
        options: [
            .localOnly: true,
            .expirationDate: Date(timeIntervalSinceNow: 60),
        ]
    )
}

/// Applies card-boundary snapping to a vertical feed: `.scrollTargetBehavior(.viewAligned(limitBehavior: .always))`
/// on iOS 17+, and a `UICollectionView`/`UIScrollView` `targetContentOffset` snapping delegate on iOS 16.
struct OrbinFeedSnapModifier: ViewModifier {
    let enabled: Bool
    let flingSkipsCards: Bool
    let cardHeight: CGFloat
    let reduceMotion: Bool
    @Binding var activeIndex: Int

    @ViewBuilder
    func body(content: Content) -> some View {
        if #available(iOS 17.0, *) {
            if enabled && !reduceMotion {
                content
                    .scrollTargetBehavior(.viewAligned(limitBehavior: flingSkipsCards ? .automatic : .always))
            } else {
                content
            }
        } else {
            content.background(
                OrbinLegacySnapBridge(
                    enabled: enabled && !reduceMotion,
                    flingSkipsCards: flingSkipsCards,
                    cardHeight: cardHeight,
                    activeIndex: $activeIndex
                )
                .frame(width: 1, height: 1)
            )
        }
    }
}

private struct OrbinLegacySnapBridge: UIViewRepresentable {
    let enabled: Bool
    let flingSkipsCards: Bool
    let cardHeight: CGFloat
    @Binding var activeIndex: Int

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIView(context: Context) -> OrbinSnapSentinelView {
        let view = OrbinSnapSentinelView()
        view.coordinator = context.coordinator
        view.backgroundColor = .clear
        view.isUserInteractionEnabled = false
        return view
    }

    func updateUIView(_ uiView: OrbinSnapSentinelView, context: Context) {
        context.coordinator.parent = self
        uiView.coordinator = context.coordinator
    }

    final class Coordinator: NSObject, UIScrollViewDelegate {
        var parent: OrbinLegacySnapBridge
        weak var attachedScrollView: UIScrollView?
        private weak var forwardedDelegate: UIScrollViewDelegate?

        init(_ parent: OrbinLegacySnapBridge) {
            self.parent = parent
        }

        func attachIfNeeded(to scrollView: UIScrollView) {
            guard attachedScrollView !== scrollView else { return }
            attachedScrollView = scrollView
            if scrollView.delegate !== self {
                forwardedDelegate = scrollView.delegate
                scrollView.delegate = self
            }
        }

        func scrollViewDidScroll(_ scrollView: UIScrollView) {
            forwardedDelegate?.scrollViewDidScroll?(scrollView)
            let stride = max(parent.cardHeight, 1)
            let index = max(0, Int(round(scrollView.contentOffset.y / stride)))
            if parent.activeIndex != index {
                DispatchQueue.main.async {
                    self.parent.activeIndex = index
                }
            }
        }

        func scrollViewWillEndDragging(
            _ scrollView: UIScrollView,
            withVelocity velocity: CGPoint,
            targetContentOffset: UnsafeMutablePointer<CGPoint>
        ) {
            forwardedDelegate?.scrollViewWillEndDragging?(
                scrollView,
                withVelocity: velocity,
                targetContentOffset: targetContentOffset
            )
            guard parent.enabled, parent.cardHeight > 0 else { return }
            let stride = parent.cardHeight
            let currentIdx = Int(round(scrollView.contentOffset.y / stride))
            var targetIdx = Int(round(targetContentOffset.pointee.y / stride))
            if !parent.flingSkipsCards {
                targetIdx = max(currentIdx - 1, min(currentIdx + 1, targetIdx))
            }
            let maxY = max(0, scrollView.contentSize.height - scrollView.bounds.height)
            let snappedY = min(maxY, max(0, CGFloat(targetIdx) * stride))
            targetContentOffset.pointee.y = snappedY
        }
    }
}

private final class OrbinSnapSentinelView: UIView {
    weak var coordinator: OrbinLegacySnapBridge.Coordinator?

    override func didMoveToWindow() {
        super.didMoveToWindow()
        guard window != nil else { return }
        DispatchQueue.main.async { [weak self] in
            guard let self else { return }
            if let scroll = self.findScrollView() {
                self.coordinator?.attachIfNeeded(to: scroll)
            }
        }
    }

    private func findScrollView() -> UIScrollView? {
        var ancestor = superview
        for _ in 0..<6 {
            guard let current = ancestor else { return nil }
            if let found = Self.firstScrollView(in: current) { return found }
            ancestor = current.superview
        }
        return nil
    }

    private static func firstScrollView(in view: UIView) -> UIScrollView? {
        if let collection = view as? UICollectionView { return collection }
        if let scroll = view as? UIScrollView, scroll.bounds.height > 120 { return scroll }
        for child in view.subviews {
            if let found = firstScrollView(in: child) { return found }
        }
        return nil
    }
}

/// Compact orange `n-of-N` rail indicator for card-snapped feeds.
struct OrbinIndexRail: View {
    let currentIndex: Int
    let totalCount: Int
    @Environment(\.orbinPalette) private var palette

    var body: some View {
        if totalCount > 1 {
            let clamped = max(1, min(currentIndex + 1, totalCount))
            Text("\(clamped) of \(totalCount)")
                .font(.caption.weight(.bold).monospacedDigit())
                .foregroundStyle(palette.onAccent)
                .padding(.horizontal, 10)
                .padding(.vertical, 5)
                .background(Capsule().fill(palette.accentFill))
                .accessibilityLabel("Card \(clamped) of \(totalCount)")
        }
    }
}
