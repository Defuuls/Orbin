import AVKit
import OrbinKit
import SwiftUI
import UIKit

struct NativeMediaItem: Identifiable, Hashable {
    let id: String
    let url: URL
    let isVideo: Bool
}

/// Native full-screen media viewer with:
/// - Vertical paging (scroll up/down) across all photos and videos in the thread
/// - Safe-area-respecting top bar above the video player so native maximize and ellipses controls are never cut off
/// - Horizontal drag-to-scrub on MP4/MOV videos
/// - Inline WebKit streaming for WebM videos
/// - One-handed double-tap + vertical drag zoom on images
/// - Mute toggle, Playback speed, Save/Download, and Share actions
///
/// Every fetch goes through Kotlin (`NativeUiMedia`): video reaches the system players only when
/// Orbin's media policy allows it and is otherwise played from a copy the app fetched itself,
/// images come through the app's client, and saves go through the app's downloads.
struct NativeMediaViewer: View {
    let items: [NativeMediaItem]
    let initialIndex: Int
    /// The thread the file belongs to, so a save is recorded with it like any other.
    let providerId: String
    let boardCode: String
    let threadId: Int64
    let onDismiss: () -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var currentIndex: Int
    @State private var isMuted: Bool = true
    @State private var isDownloading: Bool = false
    @State private var saveBannerText: String?
    @State private var saveBannerTask: Task<Void, Never>?
    @State private var confirmingSave = false
    @State private var playbackRate: Float = 1.0
    @State private var showChrome: Bool = true
    @State private var isZoomed: Bool = false

    init(
        items: [NativeMediaItem],
        initialIndex: Int = 0,
        providerId: String,
        boardCode: String,
        threadId: Int64,
        onDismiss: @escaping () -> Void
    ) {
        self.items = items
        let clamped = items.isEmpty ? 0 : max(0, min(initialIndex, items.count - 1))
        self.initialIndex = clamped
        self.providerId = providerId
        self.boardCode = boardCode
        self.threadId = threadId
        self.onDismiss = onDismiss
        _currentIndex = State(initialValue: clamped)
    }

    init(
        url: URL,
        isVideo: Bool,
        providerId: String,
        boardCode: String,
        threadId: Int64,
        onDismiss: @escaping () -> Void
    ) {
        self.init(
            items: [NativeMediaItem(id: url.absoluteString, url: url, isVideo: isVideo)],
            initialIndex: 0,
            providerId: providerId,
            boardCode: boardCode,
            threadId: threadId,
            onDismiss: onDismiss
        )
    }

    private var currentItem: NativeMediaItem? {
        guard currentIndex >= 0 && currentIndex < items.count else { return items.first }
        return items[currentIndex]
    }

    private func dismissViewer() {
        onDismiss()
        dismiss()
    }

    var body: some View {
        ZStack(alignment: .top) {
            Color.black.ignoresSafeArea()

            if !items.isEmpty {
                NativeVerticalMediaPager(
                    items: items,
                    currentIndex: $currentIndex,
                    isScrollEnabled: !isZoomed,
                    isMuted: isMuted,
                    playbackRate: playbackRate,
                    onZoomChanged: { zoomed in isZoomed = zoomed },
                    onSave: { downloadMedia() },
                    onShare: { shareMedia() },
                    onDismiss: dismissViewer
                )
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .contentShape(Rectangle())
                .onTapGesture {
                    withAnimation(.easeInOut(duration: 0.18)) {
                        showChrome.toggle()
                    }
                }
            }

            topBar

            if let banner = saveBannerText {
                VStack {
                    Text(banner)
                        .font(.footnote.weight(.semibold))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(Capsule().fill(.ultraThinMaterial))
                        .padding(.top, 64)
                    Spacer()
                }
                .transition(.opacity)
                .allowsHitTesting(false)
            }
        }
        .alert("Save to Photos?", isPresented: $confirmingSave) {
            Button("Save") { requestSave(confirmed: true) }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("This file will be added to your Photos library.")
        }
        .onChange(of: currentIndex) { _ in
            isZoomed = false
        }
    }

    private var topBar: some View {
        HStack(spacing: 8) {
            Button(action: dismissViewer) {
                Image(systemName: "xmark")
                    .font(.headline)
                    .foregroundStyle(.white)
                    .frame(minWidth: 44, minHeight: 44)
                    .background(Circle().fill(.ultraThinMaterial))
                    .contentShape(Rectangle())
            }
            .accessibilityLabel("Close")

            if showChrome {
                if items.count > 1 {
                    Text("\(currentIndex + 1) / \(items.count)")
                        .font(.caption.weight(.semibold).monospacedDigit())
                        .foregroundStyle(.white)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(Capsule().fill(.ultraThinMaterial))
                        .accessibilityLabel("Item \(currentIndex + 1) of \(items.count)")
                }

                Spacer(minLength: 8)

            if currentItem?.isVideo == true {
                Button {
                    isMuted.toggle()
                } label: {
                    Image(systemName: isMuted ? "speaker.slash.fill" : "speaker.wave.2.fill")
                        .font(.headline)
                        .foregroundStyle(.white)
                        .frame(minWidth: 44, minHeight: 44)
                        .background(Circle().fill(.ultraThinMaterial))
                        .contentShape(Rectangle())
                }
                .accessibilityLabel(isMuted ? "Unmute" : "Mute")
            }

            Button {
                shareMedia()
            } label: {
                Image(systemName: "square.and.arrow.up")
                    .font(.headline)
                    .foregroundStyle(.white)
                    .frame(minWidth: 44, minHeight: 44)
                    .background(Circle().fill(.ultraThinMaterial))
                    .contentShape(Rectangle())
            }
            .accessibilityLabel("Share")

            Menu {
                Button {
                    downloadMedia()
                } label: {
                    Label(isDownloading ? "Saving\u{2026}" : "Save Media", systemImage: "square.and.arrow.down")
                }
                .disabled(isDownloading)

                if let url = currentItem?.url {
                    Button {
                        nativeCopyLocalOnly(url.absoluteString)
                        showSaveBanner("Link copied", duration: 1.5)
                    } label: {
                        Label("Copy Link", systemImage: "link")
                    }
                }

                if currentItem?.isVideo == true && currentItem?.url.pathExtension.lowercased() != "webm" {
                    Section("Playback Speed") {
                        ForEach([0.5, 1.0, 1.25, 1.5, 2.0] as [Float], id: \.self) { rate in
                            Button {
                                playbackRate = rate
                            } label: {
                                if playbackRate == rate {
                                    Label(String(format: "%.2g×", rate), systemImage: "checkmark")
                                } else {
                                    Text(String(format: "%.2g×", rate))
                                }
                            }
                        }
                    }
                }
            } label: {
                Group {
                    if isDownloading {
                        ProgressView().tint(.white)
                    } else {
                        Image(systemName: "ellipsis")
                            .font(.headline)
                            .foregroundStyle(.white)
                    }
                }
                .frame(minWidth: 44, minHeight: 44)
                .background(Circle().fill(.ultraThinMaterial))
                .contentShape(Rectangle())
            }
            .accessibilityLabel("More options")
            } else {
                Spacer(minLength: 8)
            }
        }
        .padding(.horizontal, 16)
        .padding(.top, 8)
        .padding(.bottom, 12)
        .background(
            LinearGradient(
                colors: [Color.black.opacity(showChrome ? 0.45 : 0), Color.clear],
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea(edges: .top)
        )
    }

    private func downloadMedia() {
        requestSave(confirmed: false)
    }

    /// Saves through the app's downloads, which keep private saves out of Photos and list the
    /// file in Downloads; "Ask before saving to Photos" comes back as a confirmation to show.
    private func requestSave(confirmed: Bool) {
        guard let item = currentItem else { return }
        isDownloading = true
        NativeUiMedia.shared.save(
            providerId: providerId,
            boardCode: boardCode,
            threadId: threadId,
            sourceUrl: item.url.absoluteString,
            confirmed: confirmed
        ) { result in
            isDownloading = false
            if result == NativeSaveResult.needsConfirmation {
                confirmingSave = true
            } else if result == NativeSaveResult.saved {
                showSaveBanner("Saving\u{2026} See Downloads")
            } else {
                showSaveBanner("This file can\u{2019}t be saved")
            }
        }
    }

    private func shareMedia() {
        guard let item = currentItem else { return }
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        let scene = scenes.first(where: { $0.activationState == .foregroundActive }) ?? scenes.first
        guard let scene,
              let root = (scene.windows.first(where: { $0.isKeyWindow && $0.windowLevel == .normal })
                  ?? scene.windows.first(where: { $0.windowLevel == .normal }))?.rootViewController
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
        let sheet = UIActivityViewController(activityItems: [item.url], applicationActivities: nil)
        if let popover = sheet.popoverPresentationController {
            popover.sourceView = sourceView
            popover.sourceRect = CGRect(x: sourceView.bounds.maxX - 88, y: 64, width: 44, height: 44)
            popover.permittedArrowDirections = .up
        }
        presenter.present(sheet, animated: true)
    }

    private func showSaveBanner(_ text: String, duration: TimeInterval = 2.2) {
        saveBannerTask?.cancel()
        withAnimation { saveBannerText = text }
        saveBannerTask = Task { @MainActor in
            try? await Task.sleep(nanoseconds: UInt64(duration * 1_000_000_000))
            guard !Task.isCancelled else { return }
            withAnimation { saveBannerText = nil }
        }
    }
}

/// Vertical `UIPageViewController` pager so users can scroll up or down through all thread media on iOS 16+.
private struct NativeVerticalMediaPager: UIViewControllerRepresentable {
    let items: [NativeMediaItem]
    @Binding var currentIndex: Int
    let isScrollEnabled: Bool
    let isMuted: Bool
    let playbackRate: Float
    let onZoomChanged: (Bool) -> Void
    let onSave: () -> Void
    let onShare: () -> Void
    let onDismiss: () -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(self)
    }

    func makeUIViewController(context: Context) -> UIPageViewController {
        let pager = UIPageViewController(
            transitionStyle: .scroll,
            navigationOrientation: .vertical,
            options: [.interPageSpacing: 12]
        )
        pager.dataSource = context.coordinator
        pager.delegate = context.coordinator
        pager.view.backgroundColor = .black
        context.coordinator.scrollView = pager.view.subviews.first(where: { $0 is UIScrollView }) as? UIScrollView
        let horizontalDismiss = UIPanGestureRecognizer(
            target: context.coordinator,
            action: #selector(Coordinator.handleHorizontalDismiss(_:))
        )
        horizontalDismiss.delegate = context.coordinator
        pager.view.addGestureRecognizer(horizontalDismiss)
        if let initial = context.coordinator.controller(for: currentIndex) {
            pager.setViewControllers([initial], direction: .forward, animated: false)
        }
        return pager
    }

    func updateUIViewController(_ pager: UIPageViewController, context: Context) {
        context.coordinator.parent = self
        let shouldScroll = isScrollEnabled && items.count > 1
        if context.coordinator.scrollView == nil {
            context.coordinator.scrollView = pager.view.subviews.first(where: { $0 is UIScrollView }) as? UIScrollView
        }
        if let scroll = context.coordinator.scrollView, scroll.isScrollEnabled != shouldScroll {
            scroll.isScrollEnabled = shouldScroll
        }
        if let visible = pager.viewControllers?.first as? NativeMediaPageHostingController {
            visible.updatePage(isActive: true, isMuted: isMuted, playbackRate: playbackRate)
            if !context.coordinator.isInteractiveTransition,
               visible.index != currentIndex,
               let target = context.coordinator.controller(for: currentIndex) {
                let direction: UIPageViewController.NavigationDirection =
                    currentIndex >= visible.index ? .forward : .reverse
                pager.setViewControllers([target], direction: direction, animated: true)
            }
        }
    }

    final class Coordinator: NSObject, UIPageViewControllerDataSource, UIPageViewControllerDelegate, UIGestureRecognizerDelegate {
        var parent: NativeVerticalMediaPager
        var isInteractiveTransition = false
        weak var scrollView: UIScrollView?

        private enum DismissAxis {
            case horizontal
            case verticalDown
        }

        private var activeDismissAxis: DismissAxis = .horizontal

        init(_ parent: NativeVerticalMediaPager) {
            self.parent = parent
        }

        func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool {
            guard let pan = gestureRecognizer as? UIPanGestureRecognizer,
                  let view = pan.view
            else {
                return false
            }
            let velocity = pan.velocity(in: view)
            let isLeftEdge = pan.location(in: view).x <= 44
            if isLeftEdge && velocity.x > 25 && abs(velocity.x) > abs(velocity.y) {
                activeDismissAxis = .horizontal
                return true
            }
            guard parent.isScrollEnabled else {
                return false
            }
            if abs(velocity.x) > abs(velocity.y) * 1.25 && abs(velocity.x) > 30 {
                activeDismissAxis = .horizontal
                return true
            }
            if parent.items.count <= 1 && velocity.y > abs(velocity.x) * 1.25 && velocity.y > 30 {
                activeDismissAxis = .verticalDown
                return true
            }
            return false
        }

        func gestureRecognizer(
            _ gestureRecognizer: UIGestureRecognizer,
            shouldRecognizeSimultaneouslyWith otherGestureRecognizer: UIGestureRecognizer
        ) -> Bool {
            false
        }

        func gestureRecognizer(
            _ gestureRecognizer: UIGestureRecognizer,
            shouldBeRequiredToFailBy otherGestureRecognizer: UIGestureRecognizer
        ) -> Bool {
            otherGestureRecognizer !== scrollView?.panGestureRecognizer && otherGestureRecognizer is UIPanGestureRecognizer
        }

        @objc func handleHorizontalDismiss(_ pan: UIPanGestureRecognizer) {
            guard let view = pan.view else { return }
            let translation = pan.translation(in: view)
            let velocity = pan.velocity(in: view)
            switch pan.state {
            case .changed:
                switch activeDismissAxis {
                case .horizontal:
                    view.transform = CGAffineTransform(translationX: translation.x, y: 0)
                    view.alpha = max(0.35, 1.0 - abs(translation.x) / 360.0)
                case .verticalDown:
                    let dy = max(0, translation.y)
                    view.transform = CGAffineTransform(translationX: 0, y: dy)
                    view.alpha = max(0.35, 1.0 - dy / 360.0)
                }
            case .ended, .cancelled:
                let shouldDismiss: Bool
                let targetTransform: CGAffineTransform
                switch activeDismissAxis {
                case .horizontal:
                    shouldDismiss = abs(translation.x) > 90 || abs(velocity.x) > 450
                    let targetX = (translation.x >= 0 ? 1.0 : -1.0) * max(view.bounds.width, 320.0)
                    targetTransform = CGAffineTransform(translationX: targetX, y: 0)
                case .verticalDown:
                    shouldDismiss = translation.y > 90 || velocity.y > 450
                    let targetY = max(view.bounds.height, 480.0)
                    targetTransform = CGAffineTransform(translationX: 0, y: targetY)
                }
                if shouldDismiss {
                    UIView.animate(
                        withDuration: 0.18,
                        delay: 0,
                        options: [.curveEaseOut]
                    ) {
                        view.transform = targetTransform
                        view.alpha = 0
                    } completion: { _ in
                        self.parent.onDismiss()
                    }
                } else {
                    UIView.animate(
                        withDuration: 0.25,
                        delay: 0,
                        usingSpringWithDamping: 0.85,
                        initialSpringVelocity: 0.4
                    ) {
                        view.transform = .identity
                        view.alpha = 1
                    }
                }
            default:
                break
            }
        }

        func controller(for index: Int) -> NativeMediaPageHostingController? {
            guard index >= 0 && index < parent.items.count else { return nil }
            let item = parent.items[index]
            return NativeMediaPageHostingController(
                index: index,
                item: item,
                isActive: index == parent.currentIndex,
                isMuted: parent.isMuted,
                playbackRate: parent.playbackRate,
                onZoomChanged: parent.onZoomChanged,
                onSave: parent.onSave,
                onShare: parent.onShare,
                onDismiss: parent.onDismiss
            )
        }

        func pageViewController(
            _ pageViewController: UIPageViewController,
            willTransitionTo pendingViewControllers: [UIViewController]
        ) {
            isInteractiveTransition = true
        }

        func pageViewController(
            _ pageViewController: UIPageViewController,
            viewControllerBefore viewController: UIViewController
        ) -> UIViewController? {
            guard let current = viewController as? NativeMediaPageHostingController else { return nil }
            return controller(for: current.index - 1)
        }

        func pageViewController(
            _ pageViewController: UIPageViewController,
            viewControllerAfter viewController: UIViewController
        ) -> UIViewController? {
            guard let current = viewController as? NativeMediaPageHostingController else { return nil }
            return controller(for: current.index + 1)
        }

        func pageViewController(
            _ pageViewController: UIPageViewController,
            didFinishAnimating finished: Bool,
            previousViewControllers: [UIViewController],
            transitionCompleted completed: Bool
        ) {
            isInteractiveTransition = false
            guard completed, let current = pageViewController.viewControllers?.first as? NativeMediaPageHostingController else {
                return
            }
            for prev in previousViewControllers {
                if let prevPage = prev as? NativeMediaPageHostingController, prevPage.index != current.index {
                    prevPage.updatePage(isActive: false, isMuted: parent.isMuted, playbackRate: parent.playbackRate)
                }
            }
            current.updatePage(isActive: true, isMuted: parent.isMuted, playbackRate: parent.playbackRate)
            parent.currentIndex = current.index
        }
    }
}

private final class NativeMediaPageState: ObservableObject {
    @Published var isActive: Bool
    @Published var isMuted: Bool
    @Published var playbackRate: Float

    init(isActive: Bool, isMuted: Bool, playbackRate: Float) {
        self.isActive = isActive
        self.isMuted = isMuted
        self.playbackRate = playbackRate
    }
}

private final class NativeMediaPageHostingController: UIHostingController<NativeMediaPageView> {
    let index: Int
    private let pageState: NativeMediaPageState

    init(
        index: Int,
        item: NativeMediaItem,
        isActive: Bool,
        isMuted: Bool,
        playbackRate: Float,
        onZoomChanged: @escaping (Bool) -> Void,
        onSave: @escaping () -> Void,
        onShare: @escaping () -> Void,
        onDismiss: @escaping () -> Void
    ) {
        self.index = index
        let state = NativeMediaPageState(isActive: isActive, isMuted: isMuted, playbackRate: playbackRate)
        self.pageState = state
        super.init(
            rootView: NativeMediaPageView(
                item: item,
                pageState: state,
                onZoomChanged: onZoomChanged,
                onSave: onSave,
                onShare: onShare,
                onDismiss: onDismiss
            )
        )
        view.backgroundColor = .black
    }

    @available(*, unavailable)
    required init?(coder aDecoder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    func updatePage(isActive: Bool, isMuted: Bool, playbackRate: Float) {
        if pageState.isActive != isActive { pageState.isActive = isActive }
        if pageState.isMuted != isMuted { pageState.isMuted = isMuted }
        if pageState.playbackRate != playbackRate { pageState.playbackRate = playbackRate }
    }
}

private struct NativeMediaPageView: View {
    let item: NativeMediaItem
    @ObservedObject var pageState: NativeMediaPageState
    let onZoomChanged: (Bool) -> Void
    let onSave: () -> Void
    let onShare: () -> Void
    let onDismiss: () -> Void

    @State private var scale: CGFloat = 1.0
    @State private var lastScale: CGFloat = 1.0
    @State private var panOffset: CGSize = .zero
    @State private var lastPanOffset: CGSize = .zero
    @State private var containerSize: CGSize = .zero
    @State private var oneHandedZoomArmed: Bool = false
    @State private var oneHandedZoomBase: CGFloat?
    @State private var player: AVPlayer?
    @State private var playback: NativePlaybackState?
    @State private var playbackTask: NativeUiTask?
    @State private var playbackGeneration = UUID()
    @State private var imageRetryToken = UUID()

    private var isWebM: Bool {
        item.url.pathExtension.lowercased() == "webm"
    }

    var body: some View {
        ZStack {
            Color.black

            if item.isVideo && playback?.readyUrl == nil {
                stagedStatus
            } else if item.isVideo && isWebM, let ready = playback?.readyUrl {
                if pageState.isActive {
                    NativeWebMPlayerView(url: ready, isMuted: pageState.isMuted)
                        .contextMenu {
                            Button(action: onSave) {
                                Label("Save", systemImage: "square.and.arrow.down")
                            }
                            Button(action: onShare) {
                                Label("Share", systemImage: "square.and.arrow.up")
                            }
                        }
                } else {
                    Color.black
                }
            } else if item.isVideo {
                VideoPlayer(player: player)
                    .contextMenu {
                        Button(action: onSave) {
                            Label("Save", systemImage: "square.and.arrow.down")
                        }
                        Button(action: onShare) {
                            Label("Share", systemImage: "square.and.arrow.up")
                        }
                    }
            } else {
                OrbinRemoteImage(url: item.url) { phase in
                    switch phase {
                    case let .success(image):
                        image
                            .resizable()
                            .scaledToFit()
                            .scaleEffect(scale)
                            .offset(panOffset)
                    case .failure:
                        VStack(spacing: 12) {
                            Text("Couldn\u{2019}t load this image.")
                                .font(.body)
                                .foregroundStyle(.white)
                            Button("Retry") {
                                imageRetryToken = UUID()
                            }
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 8)
                            .background(Capsule().fill(.ultraThinMaterial))
                        }
                    case .empty:
                        ProgressView().tint(.white)
                    }
                }
                .id(imageRetryToken)
                .contextMenu {
                    Button(action: onSave) {
                        Label("Save", systemImage: "square.and.arrow.down")
                    }
                    Button(action: onShare) {
                        Label("Share", systemImage: "square.and.arrow.up")
                    }
                }
                .gesture(
                    TapGesture(count: 2)
                        .onEnded {
                            oneHandedZoomArmed = true
                            DispatchQueue.main.asyncAfter(deadline: .now() + 0.8) {
                                if oneHandedZoomBase == nil {
                                    oneHandedZoomArmed = false
                                }
                            }
                            withAnimation(.spring()) {
                                scale = scale > 1.0 ? 1.0 : 2.2
                                lastScale = scale
                                if scale <= 1.01 {
                                    panOffset = .zero
                                    lastPanOffset = .zero
                                }
                                onZoomChanged(scale > 1.01)
                            }
                        }
                )
                .simultaneousGesture(
                    MagnificationGesture()
                        .onChanged { value in
                            scale = max(1.0, min(5.0, lastScale * value))
                            if scale <= 1.01 {
                                panOffset = .zero
                                lastPanOffset = .zero
                            } else {
                                panOffset = clampedPan(panOffset, scale: scale)
                            }
                            onZoomChanged(scale > 1.01)
                        }
                        .onEnded { _ in
                            lastScale = scale
                            lastPanOffset = panOffset
                        }
                )
                .simultaneousGesture(
                    DragGesture(minimumDistance: 6)
                        .onChanged { value in
                            if oneHandedZoomArmed {
                                let base = oneHandedZoomBase ?? scale
                                if oneHandedZoomBase == nil { oneHandedZoomBase = base }
                                let delta = value.translation.height / 140.0
                                scale = max(1.0, min(5.0, base + delta))
                                lastScale = scale
                                if scale <= 1.01 {
                                    panOffset = .zero
                                    lastPanOffset = .zero
                                } else {
                                    panOffset = clampedPan(panOffset, scale: scale)
                                }
                                onZoomChanged(scale > 1.01)
                            } else if scale > 1.01 {
                                panOffset = clampedPan(
                                    CGSize(
                                        width: lastPanOffset.width + value.translation.width,
                                        height: lastPanOffset.height + value.translation.height
                                    ),
                                    scale: scale
                                )
                            }
                        }
                        .onEnded { _ in
                            if oneHandedZoomArmed {
                                oneHandedZoomBase = nil
                                oneHandedZoomArmed = false
                            } else {
                                lastPanOffset = panOffset
                            }
                        },
                    including: (oneHandedZoomArmed || scale > 1.01) ? .all : .none
                )
            }
        }
        .background(
            GeometryReader { geo in
                Color.clear
                    .onAppear { containerSize = geo.size }
                    .onChange(of: geo.size) { containerSize = $0 }
            }
        )
        .onAppear {
            if pageState.isActive {
                startPlayback()
            }
        }
        .onChange(of: pageState.isActive) { active in
            if active {
                if isWebM {
                    if playback == nil && playbackTask == nil {
                        startPlayback()
                    }
                } else if let player {
                    player.isMuted = pageState.isMuted
                    player.playImmediately(atRate: pageState.playbackRate)
                } else if playbackTask == nil {
                    startPlayback()
                }
            } else {
                stopPlayback()
            }
        }
        .onChange(of: pageState.isMuted) { muted in
            player?.isMuted = muted
        }
        .onChange(of: pageState.playbackRate) { rate in
            if let player, player.timeControlStatus != .paused {
                player.rate = rate
            }
        }
        .onDisappear {
            stopPlayback()
        }
    }

    private func clampedPan(_ offset: CGSize, scale: CGFloat) -> CGSize {
        guard scale > 1.01, containerSize.width > 0, containerSize.height > 0 else { return .zero }
        let maxX = (containerSize.width * (scale - 1.0)) / 2.0
        let maxY = (containerSize.height * (scale - 1.0)) / 2.0
        return CGSize(
            width: max(-maxX, min(maxX, offset.width)),
            height: max(-maxY, min(maxY, offset.height))
        )
    }

    @ViewBuilder private var stagedStatus: some View {
        if playback?.failed == true {
            VStack(spacing: 12) {
                Text("This video couldn\u{2019}t be loaded. You can still save it.")
                    .font(.body)
                    .foregroundStyle(.white)
                    .multilineTextAlignment(.center)
                Button("Retry") {
                    startPlayback()
                }
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(.white)
                .padding(.horizontal, 16)
                .padding(.vertical, 8)
                .background(Capsule().fill(.ultraThinMaterial))
            }
            .padding(24)
        } else if let progress = playback?.progress, progress >= 0 {
            ProgressView(value: Double(progress)).tint(.white).padding(.horizontal, 48)
        } else {
            ProgressView().tint(.white)
        }
    }

    private func stopPlayback() {
        playbackGeneration = UUID()
        player?.pause()
        player?.replaceCurrentItem(with: nil)
        player = nil
        playback = nil
        playbackTask?.cancel()
        playbackTask = nil
    }

    private func startPlayback() {
        guard item.isVideo else { return }
        stopPlayback()
        let generation = playbackGeneration
        playbackTask = NativeUiMedia.shared.preparePlayback(url: item.url.absoluteString) { state in
            guard generation == playbackGeneration, pageState.isActive else { return }
            playback = state
            guard !isWebM, player == nil, let ready = state.readyUrl, let playable = URL(string: ready) else { return }
            let avPlayer = AVPlayer(url: playable)
            avPlayer.isMuted = pageState.isMuted
            avPlayer.playImmediately(atRate: pageState.playbackRate)
            player = avPlayer
        }
    }

    private func seekPlayer(toProgress progress: Double) {
        guard let item = player?.currentItem else { return }
        let duration = item.duration.seconds
        guard duration.isFinite && duration > 0 else { return }
        let target = CMTime(seconds: duration * progress, preferredTimescale: 600)
        player?.seek(to: target, toleranceBefore: .zero, toleranceAfter: .zero)
    }
}

/// The WebM page Kotlin builds (`NativeWebMPlayer`), in Orbin's in-memory media store and under its
/// navigation rule, for an address `preparePlayback` has cleared.
private struct NativeWebMPlayerView: UIViewRepresentable {
    let url: String
    let isMuted: Bool

    final class Coordinator {
        var player: NativeWebMPlayer?
        var lastMuted: Bool?
    }

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> UIView {
        guard let player = NativeUiMedia.shared.makeWebMPlayer(playableUrl: url, muted: isMuted) else {
            return UIView()
        }
        context.coordinator.player = player
        context.coordinator.lastMuted = isMuted
        Self.disableScrolling(in: player.view)
        return player.view
    }

    private static func disableScrolling(in view: UIView) {
        if let scroll = view as? UIScrollView {
            scroll.isScrollEnabled = false
            scroll.bounces = false
        }
        for subview in view.subviews {
            disableScrolling(in: subview)
        }
    }

    func updateUIView(_ view: UIView, context: Context) {
        guard context.coordinator.lastMuted != isMuted else { return }
        context.coordinator.lastMuted = isMuted
        context.coordinator.player?.setMuted(muted: isMuted)
    }

    static func dismantleUIView(_ view: UIView, coordinator: Coordinator) {
        coordinator.player?.close()
        coordinator.player = nil
        coordinator.lastMuted = nil
    }
}
