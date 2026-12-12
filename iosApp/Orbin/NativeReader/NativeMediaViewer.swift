import AVFoundation
import OrbinKit
import SwiftUI
import UIKit

struct NativeMediaItem: Identifiable, Hashable {
    let id: String
    let url: URL
    let isVideo: Bool
    /// A `NativeViewerMediaKind` name from Kotlin (IMAGE, ANIMATED_IMAGE, VIDEO, WEBM, AUDIO).
    var kind: String = ""
    /// Spoilered by the site, or covered by the violent-media cover: hidden until tapped.
    var isSpoiler: Bool = false
    var postId: Int64 = 0
    /// [ThreadFile.key] when the shared viewer should keep a spoiler reveal. Empty on the current viewer.
    var fileKey: String = ""
    /// The thumbnail the shared viewer draws as a video's still. Empty draws none, and Play still shows.
    var thumbnail: String = ""
}

extension NativeMediaItem {
    init(_ record: NativeViewerMediaItem) {
        self.init(
            id: record.id,
            url: URL(string: record.url) ?? URL(fileURLWithPath: "/"),
            isVideo: record.kind == "VIDEO" || record.kind == "WEBM" || record.kind == "AUDIO",
            kind: record.kind,
            isSpoiler: record.isSpoiler,
            postId: record.postId,
            thumbnail: record.thumbnail
        )
    }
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

    @State private var currentIndex: Int
    @StateObject private var controls: NativeViewerControls
    @State private var isDownloading: Bool = false
    @State private var shareTask: NativeUiTask?
    @State private var sharedFileURL: String?
    @State private var coveredByLock = false
    @State private var lockObservation: (() -> Void)?
    @State private var isScrubbing = false
    @State private var scrubStart: Double = 0
    @State private var activeDragKind: NativeViewerDrag?
    @State private var lastScrubSeekTime: Date = .distantPast
    @State private var lastScrubTarget: Double = 0
    @State private var closeDragOffset: CGFloat = 0
    @State private var wasPlayingBeforeInterruption = false
    @Environment(\.scenePhase) private var scenePhase
    @State private var saveBannerText: String?
    @State private var saveBannerTask: Task<Void, Never>?
    @State private var confirmingSave = false
    @State private var showChrome: Bool = true
    @State private var isZoomed: Bool = false
    @State private var shareButtonFrame: CGRect = .zero
    @State private var viewerWidth: CGFloat = 0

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
        _controls = StateObject(wrappedValue: NativeViewerControls(providerId: providerId, boardCode: boardCode))
    }

    private var currentItem: NativeMediaItem? {
        guard currentIndex >= 0 && currentIndex < items.count else { return items.first }
        return items[currentIndex]
    }

    private var isCurrentItemVideo: Bool {
        guard let item = currentItem else { return false }
        let kind = NativeViewerPlaybackKt.nativeViewerMediaKind(
            url: item.url.absoluteString,
            isVideo: item.isVideo,
            isAnimated: item.kind == "ANIMATED_IMAGE"
        )
        return kind == .video || kind == .webm || kind == .audio
    }

    private func dismissViewer() {
        onDismiss()
    }

    var body: some View {
        ZStack(alignment: .top) {
            Color.black.ignoresSafeArea()

            if !items.isEmpty {
                NativeVerticalMediaPager(
                    items: items,
                    currentIndex: $currentIndex,
                    isScrollEnabled: !isZoomed && !isScrubbing && closeDragOffset == 0,
                    controls: controls,
                    onZoomChanged: { zoomed in isZoomed = zoomed },
                    onToggleChrome: {
                        withAnimation(.easeInOut(duration: 0.18)) {
                            showChrome.toggle()
                        }
                    },
                    onSave: { downloadMedia() },
                    onDismiss: dismissViewer
                )
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .simultaneousGesture(viewerDrag)
            }

            topBar

            if let banner = saveBannerText {
                VStack {
                    Text(banner)
                        .font(.footnote.weight(.semibold))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(Capsule().fill(Color.black.opacity(0.55)))
                        .padding(.top, 64)
                    Spacer()
                }
                .transition(.opacity)
                .allowsHitTesting(false)
            }
        }
        .background(
            GeometryReader { geo in
                Color.clear
                    .onAppear { viewerWidth = geo.size.width }
                    .onChange(of: geo.size.width) { viewerWidth = $0 }
            }
        )
        .alert("Save to Photos?", isPresented: $confirmingSave) {
            Button("Save") { requestSave(confirmed: true) }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("This file will be added to your Photos library.")
        }
        .offset(y: closeDragOffset)
        .overlay(alignment: .bottom) {
            if showChrome, isCurrentItemVideo {
                NativeViewerTransportBar(controls: controls, progress: controls.progress)
                    .transition(.opacity)
            }
        }
        .background(keyboardShortcuts)
        .onChange(of: currentIndex) { _ in
            isZoomed = false
            controls.progress.position = 0
            controls.progress.duration = 0
            controls.isPlaying = false
            controls.playRequested = controls.options.autoplay
        }
        .onChange(of: scenePhase) { phase in
            controls.suspended = phase != .active || coveredByLock
        }
        // A play or mute tap is the reader acting in the foreground: only the lock or the app
        // leaving the foreground keeps playback suspended, not an interruption that never ended.
        .onChange(of: controls.resumeRequest) { _ in
            controls.suspended = coveredByLock || scenePhase != .active
        }
        .onAppear {
            NativeUiPlayback.shared.applyAudioSession(muted: controls.isMuted)
            if !controls.isMuted {
                try? AVAudioSession.sharedInstance().setActive(true)
            }
            lockObservation = NativeUiPlayback.shared.observeCovered { covered in
                coveredByLock = covered.boolValue
                controls.suspended = covered.boolValue || scenePhase != .active
            }
        }
        .onDisappear {
            lockObservation?()
            lockObservation = nil
            shareTask?.cancel()
        }
        // A call or Siri pauses playback; when it ends with a resume hint, carry on if the reader
        // had asked for playback.
        .onReceive(NotificationCenter.default.publisher(for: AVAudioSession.interruptionNotification)) { note in
            guard let raw = note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt,
                  let type = AVAudioSession.InterruptionType(rawValue: raw)
            else { return }
            switch type {
            case .began:
                wasPlayingBeforeInterruption = controls.playRequested
                controls.suspended = true
            case .ended:
                let optionsRaw = note.userInfo?[AVAudioSessionInterruptionOptionKey] as? UInt ?? 0
                let shouldResume = AVAudioSession.InterruptionOptions(rawValue: optionsRaw).contains(.shouldResume)
                controls.suspended = coveredByLock || scenePhase != .active
                if shouldResume, wasPlayingBeforeInterruption { controls.playRequested = true }
            @unknown default:
                break
            }
        }
        .onReceive(NotificationCenter.default.publisher(for: .nativeViewerStep)) { note in
            if let delta = note.object as? Int { step(Int32(delta)) }
        }
    }

    /// Horizontal drags on a video scrub it (they no longer close the viewer); a downward drag on
    /// the first file closes. Kotlin (`nativeViewerDrag`) decides which one a drag is.
    private var viewerDrag: some Gesture {
        DragGesture(minimumDistance: 12)
            .onChanged { value in
                guard !isZoomed else { return }
                if activeDragKind == nil {
                    activeDragKind = dragKind(value.translation)
                }
                switch activeDragKind {
                case .scrub:
                    if value.startLocation.x <= 44 && value.translation.width > 0 { break }
                    if !isScrubbing {
                        isScrubbing = true
                        controls.progress.isScrubbing = true
                        scrubStart = controls.progress.position
                        lastScrubSeekTime = .distantPast
                    }
                    let target = NativeViewerPlaybackKt.nativeViewerScrubTarget(
                        startSeconds: scrubStart,
                        dx: Float(value.translation.width),
                        width: Float(max(viewerWidth, 1)),
                        durationSeconds: controls.progress.duration
                    )
                    controls.progress.position = target
                    lastScrubTarget = target
                    let now = Date()
                    if now.timeIntervalSince(lastScrubSeekTime) >= 0.06 {
                        lastScrubSeekTime = now
                        controls.seek(to: target)
                    }
                case .close:
                    closeDragOffset = max(0, value.translation.height)
                default:
                    break
                }
            }
            .onEnded { value in
                let endedScrub = isScrubbing
                defer {
                    activeDragKind = nil
                    isScrubbing = false
                    controls.progress.isScrubbing = false
                }
                if endedScrub {
                    let finalTarget = NativeViewerPlaybackKt.nativeViewerScrubTarget(
                        startSeconds: scrubStart,
                        dx: Float(value.translation.width),
                        width: Float(max(viewerWidth, 1)),
                        durationSeconds: controls.progress.duration
                    )
                    controls.progress.holdPositionUntil = Date().addingTimeInterval(0.4)
                    controls.progress.position = finalTarget
                    controls.seek(to: finalTarget)
                }
                if closeDragOffset > 0 {
                    let commits = NativeViewerPlaybackKt.nativeViewerCloseCommits(
                        dy: Float(value.translation.height),
                        velocityY: Float(value.predictedEndTranslation.height - value.translation.height) * 4
                    )
                    if commits {
                        dismissViewer()
                    } else {
                        withAnimation(.spring()) { closeDragOffset = 0 }
                    }
                }
            }
    }

    private func dragKind(_ translation: CGSize) -> NativeViewerDrag {
        NativeViewerPlaybackKt.nativeViewerDrag(
            dx: Float(translation.width),
            dy: Float(translation.height),
            isVideo: isCurrentItemVideo,
            zoomed: isZoomed,
            pageIndex: Int32(currentIndex)
        )
    }

    /// iPad keyboard: Space plays or pauses, Left/Right move between files, Esc closes.
    private var keyboardShortcuts: some View {
        Group {
            Button("Play or Pause") { controls.togglePlay() }
                .keyboardShortcut(.space, modifiers: [])
            Button("Next File") { step(1) }
                .keyboardShortcut(.rightArrow, modifiers: [])
            Button("Previous File") { step(-1) }
                .keyboardShortcut(.leftArrow, modifiers: [])
            Button("Close Viewer", action: dismissViewer)
                .keyboardShortcut(.escape, modifiers: [])
        }
        .opacity(0)
        .accessibilityHidden(true)
    }

    private func step(_ delta: Int32) {
        let target = Int(NativeViewerPlaybackKt.nativeViewerPageStep(
            index: Int32(currentIndex),
            delta: delta,
            count: Int32(items.count)
        ))
        if target >= 0 { currentIndex = target }
    }

    private var topBar: some View {
        HStack(spacing: 8) {
            Button(action: dismissViewer) {
                Image(systemName: "xmark")
                    .font(.headline)
                    .foregroundStyle(.white)
                    .frame(minWidth: 44, minHeight: 44)
                    .background(Circle().fill(Color.black.opacity(0.55)))
                    .contentShape(Rectangle())
            }
            .accessibilityLabel("Close")
            .hoverEffect(.highlight)

            if showChrome {
                if items.count > 1 {
                    Text("\(currentIndex + 1) / \(items.count)")
                        .font(.caption.weight(.semibold).monospacedDigit())
                        .foregroundStyle(.white)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(Capsule().fill(Color.black.opacity(0.55)))
                        .accessibilityLabel("Item \(currentIndex + 1) of \(items.count)")
                }

                Spacer(minLength: 8)

            if isCurrentItemVideo {
                Button {
                    controls.toggleMute()
                } label: {
                    Image(systemName: controls.isMuted ? "speaker.slash.fill" : "speaker.wave.2.fill")
                        .font(.headline)
                        .foregroundStyle(.white)
                        .frame(minWidth: 44, minHeight: 44)
                        .background(Circle().fill(Color.black.opacity(0.55)))
                        .contentShape(Rectangle())
                }
                .accessibilityLabel(controls.isMuted ? "Unmute" : "Mute")
                .hoverEffect(.highlight)
            }

            Button {
                shareMedia()
            } label: {
                Image(systemName: "square.and.arrow.up")
                    .font(.headline)
                    .foregroundStyle(.white)
                    .frame(minWidth: 44, minHeight: 44)
                    .background(Circle().fill(Color.black.opacity(0.55)))
                    .contentShape(Rectangle())
            }
            .background(
                GeometryReader { geo in
                    Color.clear
                        .onAppear { shareButtonFrame = geo.frame(in: .global) }
                        .onChange(of: geo.frame(in: .global)) { shareButtonFrame = $0 }
                }
            )
            .accessibilityLabel("Share")
            .hoverEffect(.highlight)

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

                if isCurrentItemVideo {
                    Button {
                        controls.loop.toggle()
                    } label: {
                        Label(controls.loop ? "Loop: On" : "Loop: Off", systemImage: "repeat")
                    }

                    Section("Playback Speed") {
                        ForEach(0..<Int(NativeViewerPlaybackKt.nativeViewerSpeedCount()), id: \.self) { index in
                            let rate = NativeViewerPlaybackKt.nativeViewerSpeedAt(index: Int32(index))
                            Button {
                                controls.rate = rate
                            } label: {
                                if controls.rate == rate {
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
                .background(Circle().fill(Color.black.opacity(0.55)))
                .contentShape(Rectangle())
            }
            .accessibilityLabel("More options")
            .hoverEffect(.highlight)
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

    /// Shares the file itself: Kotlin fetches a copy through the app's client and stages it, so
    /// the recipient gets the file even under Strict DNS or when the post is gone. Only when no
    /// copy can be made does the sheet get the link.
    private func shareMedia() {
        guard let item = currentItem else { return }
        shareTask?.cancel()
        releaseSharedFileIfNeeded()
        shareTask = NativeUiPlayback.shared.shareFile(sourceUrl: item.url.absoluteString) { fileUrl in
            if let fileUrl, let local = URL(string: fileUrl) {
                sharedFileURL = fileUrl
                presentShare([local])
            } else {
                presentShare([item.url])
            }
        }
    }

    private func releaseSharedFileIfNeeded() {
        if let sharedFileURL {
            NativeUiPlayback.shared.releaseSharedFile(fileUrl: sharedFileURL)
            self.sharedFileURL = nil
        }
    }

    private func presentShare(_ activityItems: [Any]) {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        let scene = scenes.first(where: { $0.activationState == .foregroundActive }) ?? scenes.first
        guard let scene,
              let root = (scene.windows.first(where: { $0.isKeyWindow && $0.windowLevel == .normal })
                  ?? scene.windows.first(where: { $0.windowLevel == .normal }))?.rootViewController
        else {
            releaseSharedFileIfNeeded()
            return
        }
        var presenter = root
        while let presented = presenter.presentedViewController {
            presenter = presented
        }
        guard !presenter.isBeingDismissed,
              presenter.presentedViewController == nil,
              let sourceView = presenter.view,
              sourceView.window != nil
        else {
            releaseSharedFileIfNeeded()
            return
        }
        let sheet = UIActivityViewController(activityItems: activityItems, applicationActivities: nil)
        if let popover = sheet.popoverPresentationController {
            // Anchor to the Share button in the top bar (close, counter, mute, share, more).
            popover.sourceView = sourceView
            if shareButtonFrame != .zero, let window = sourceView.window {
                popover.sourceRect = sourceView.convert(shareButtonFrame, from: window)
            } else {
                let safeTop = sourceView.safeAreaInsets.top
                popover.sourceRect = CGRect(x: sourceView.bounds.maxX - 112, y: safeTop + 8, width: 44, height: 44)
            }
            popover.permittedArrowDirections = .up
        }
        sheet.completionWithItemsHandler = { _, _, _, _ in
            self.releaseSharedFileIfNeeded()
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
    let controls: NativeViewerControls
    let onZoomChanged: (Bool) -> Void
    let onToggleChrome: () -> Void
    let onSave: () -> Void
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
            if !context.coordinator.isInteractiveTransition,
               visible.index != currentIndex,
               let target = context.coordinator.controller(for: currentIndex) {
                visible.updatePage(isActive: false)
                target.updatePage(isActive: true)
                let direction: UIPageViewController.NavigationDirection =
                    currentIndex >= visible.index ? .forward : .reverse
                pager.setViewControllers([target], direction: direction, animated: true)
            } else {
                visible.updatePage(isActive: true)
            }
        }
    }

    final class Coordinator: NSObject, UIPageViewControllerDataSource, UIPageViewControllerDelegate, UIGestureRecognizerDelegate {
        var parent: NativeVerticalMediaPager
        var isInteractiveTransition = false
        weak var scrollView: UIScrollView?
        /// Kept while the pager lives, so swiping back to a file does not rebuild (and restart) it.
        private var cache: [Int: NativeMediaPageHostingController] = [:]

        init(_ parent: NativeVerticalMediaPager) {
            self.parent = parent
        }

        func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool {
            guard parent.isScrollEnabled else {
                return false
            }
            guard let pan = gestureRecognizer as? UIPanGestureRecognizer,
                  let view = pan.view
            else {
                return false
            }
            let velocity = pan.velocity(in: view)
            let isLeftEdge = pan.location(in: view).x <= 44
            if isLeftEdge && velocity.x > 25 && abs(velocity.x) > abs(velocity.y) {
                return true
            }
            let isVideo = parent.items.indices.contains(parent.currentIndex) && parent.items[parent.currentIndex].isVideo
            if !isVideo && abs(velocity.x) > abs(velocity.y) * 1.25 && abs(velocity.x) > 30 {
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
                view.transform = CGAffineTransform(translationX: translation.x, y: 0)
                view.alpha = max(0.35, 1.0 - abs(translation.x) / 360.0)
            case .ended, .cancelled:
                let shouldDismiss = abs(translation.x) > 90 || abs(velocity.x) > 450
                let targetX = (translation.x >= 0 ? 1.0 : -1.0) * max(view.bounds.width, 320.0)
                let targetTransform = CGAffineTransform(translationX: targetX, y: 0)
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
            if let cached = cache[index] { return cached }
            let controller = NativeMediaPageHostingController(
                index: index,
                item: parent.items[index],
                isActive: index == parent.currentIndex,
                controls: parent.controls,
                onZoomChanged: parent.onZoomChanged,
                onToggleChrome: parent.onToggleChrome,
                onSave: parent.onSave
            )
            cache[index] = controller
            // Drop pages far from this one so a long thread does not keep every player alive.
            for key in cache.keys where abs(key - index) > 2 {
                cache[key] = nil
            }
            return controller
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
                    prevPage.updatePage(isActive: false)
                }
            }
            current.updatePage(isActive: true)
            parent.currentIndex = current.index
        }
    }
}

private final class NativeMediaPageState: ObservableObject {
    @Published var isActive: Bool

    init(isActive: Bool) {
        self.isActive = isActive
    }
}

private final class NativeMediaPageHostingController: UIHostingController<NativeMediaPageView> {
    let index: Int
    private let pageState: NativeMediaPageState

    init(
        index: Int,
        item: NativeMediaItem,
        isActive: Bool,
        controls: NativeViewerControls,
        onZoomChanged: @escaping (Bool) -> Void,
        onToggleChrome: @escaping () -> Void,
        onSave: @escaping () -> Void
    ) {
        self.index = index
        let state = NativeMediaPageState(isActive: isActive)
        self.pageState = state
        super.init(
            rootView: NativeMediaPageView(
                item: item,
                pageState: state,
                controls: controls,
                onZoomChanged: onZoomChanged,
                onToggleChrome: onToggleChrome,
                onSave: onSave
            )
        )
        view.backgroundColor = .black
    }

    @available(*, unavailable)
    required init?(coder aDecoder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    func updatePage(isActive: Bool) {
        if pageState.isActive != isActive { pageState.isActive = isActive }
    }
}

private struct NativeMediaPageView: View {
    let item: NativeMediaItem
    @ObservedObject var pageState: NativeMediaPageState
    @ObservedObject var controls: NativeViewerControls
    let onZoomChanged: (Bool) -> Void
    let onToggleChrome: () -> Void
    let onSave: () -> Void

    @State private var scale: CGFloat = 1.0
    @State private var lastScale: CGFloat = 1.0
    @State private var panOffset: CGSize = .zero
    @State private var lastPanOffset: CGSize = .zero
    @State private var containerSize: CGSize = .zero
    @State private var oneHandedZoomArmed: Bool = false
    @State private var oneHandedZoomBase: CGFloat?
    @State private var avPlayback: NativeAVPlayback?
    @State private var webmPlayer: NativeWebMPlayer?
    @State private var playback: NativePlaybackState?
    @State private var playbackTask: NativeUiTask?
    @State private var playbackGeneration = UUID()
    @State private var playerFailed = false
    @State private var isBuffering = false
    @State private var didHandleEnd = false
    @State private var failedAttempts = 0
    @State private var retryWork: DispatchWorkItem?
    @State private var revealed = false
    @State private var animatedImage: UIImage?
    @State private var animatedImageFailed = false
    @State private var animatedTask: NativeUiTask?
    @State private var webmPoll: Timer?
    @State private var holdActive = false

    private var kind: NativeViewerMediaKind {
        NativeViewerPlaybackKt.nativeViewerMediaKind(
            url: item.url.absoluteString,
            isVideo: item.isVideo,
            isAnimated: item.kind == "ANIMATED_IMAGE"
        )
    }

    private var isVideo: Bool {
        let kind = kind
        return kind == .video || kind == .webm || kind == .audio
    }

    /// The player for the prepared address: Kotlin's engine, which sends WebM to the WebKit page
    /// on iOS 17.4+ and to AVPlayer as a converted MP4 before that.
    private var engine: NativeViewerEngine {
        playback?.engine ?? .systemVideo
    }

    private var covered: Bool { item.isSpoiler && !revealed }

    var body: some View {
        ZStack {
            Color.black

            if !covered {
                Group {
                    if isVideo && (playback?.readyUrl == nil || playerFailed) {
                        stagedStatus
                    } else if isVideo, engine == .webmPage, let webmPlayer {
                        NativeWebMHostView(player: webmPlayer)
                    } else if isVideo, let avPlayback {
                        ZStack {
                            NativeVideoSurface(player: avPlayback.player)
                            if isBuffering {
                                ProgressView().tint(.white)
                            }
                        }
                    } else if isVideo {
                        ProgressView().tint(.white)
                    } else if kind == .animatedImage {
                        if let animatedImage {
                            NativeAnimatedImageView(image: animatedImage, animate: pageState.isActive && !controls.suspended)
                        } else if animatedImageFailed {
                            NativeViewerErrorView(message: "Couldn\u{2019}t load this image.") {
                                loadAnimatedImage()
                            }
                        } else {
                            ProgressView().tint(.white)
                        }
                    } else {
                        OrbinRemoteImage(url: item.url) { phase in
                            switch phase {
                            case let .success(image):
                                image
                                    .resizable()
                                    .scaledToFit()
                            case .failure:
                                NativeViewerErrorView(message: "Couldn\u{2019}t load this image.") {
                                    imageRetry()
                                }
                            case .empty:
                                ProgressView().tint(.white)
                            }
                        }
                        .id(imageRetryToken)
                    }
                }
                .scaleEffect(scale)
                .offset(panOffset)
            }

            if covered {
                NativeSpoilerCover {
                    revealed = true
                    if isVideo { controls.playRequested = controls.options.autoplay }
                }
            }

            if controls.holdSpeed, isVideo, pageState.isActive {
                VStack {
                    Text("2\u{00D7}")
                        .font(.headline.monospacedDigit())
                        .foregroundStyle(.white)
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(Capsule().fill(Color.black.opacity(0.6)))
                        .padding(.top, 72)
                    Spacer()
                }
                .allowsHitTesting(false)
            }
        }
        .contentShape(Rectangle())
        // No long-press context menu here: it would win the long press that hold-for-2x uses.
        // Save and Share stay in the top bar.
        .gesture(zoomGestures)
        .simultaneousGesture(magnifyGesture)
        .simultaneousGesture(panGesture, including: (oneHandedZoomArmed || scale > 1.01) ? .all : .none)
        .onLongPressGesture(minimumDuration: 0.45, maximumDistance: 20) {
            if isVideo, !covered { startHoldSpeed() }
        } onPressingChanged: { pressing in
            if !pressing { endHoldSpeed() }
        }
        .background(
            GeometryReader { geo in
                Color.clear
                    .onAppear { containerSize = geo.size }
                    .onChange(of: geo.size) { containerSize = $0 }
            }
        )
        .onAppear {
            if pageState.isActive { activate() }
        }
        .onChange(of: pageState.isActive) { active in
            if active { activate() } else { deactivate() }
        }
        .onChange(of: controls.isMuted) { _ in applyControls() }
        .onChange(of: controls.rate) { _ in applyControls() }
        .onChange(of: controls.holdSpeed) { _ in applyControls() }
        .onChange(of: controls.loop) { _ in applyControls() }
        .onChange(of: controls.playRequested) { requested in
            if requested { didHandleEnd = false }
            applyControls()
        }
        .onChange(of: controls.suspended) { _ in applyControls() }
        .onChange(of: controls.resumeRequest) { _ in
            didHandleEnd = false
            applyControls()
            // The system can pause the player a moment after the audio session switches; apply
            // again once it has settled so an unmuted video keeps playing.
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) {
                if pageState.isActive { applyControls() }
            }
        }
        .onChange(of: controls.seekRequest) { request in
            guard let request, pageState.isActive else { return }
            didHandleEnd = false
            controls.progress.holdPositionUntil = Date().addingTimeInterval(0.4)
            avPlayback?.seek(to: request.seconds)
            webmPlayer?.seek(seconds: request.seconds)
        }
        .onChange(of: revealed) { isRevealed in
            if isRevealed && pageState.isActive {
                activate()
            } else {
                applyControls()
            }
        }
        .onDisappear {
            deactivate()
        }
        .accessibilityElement(children: .contain)
        .accessibilityAction(named: "Next file") { NotificationCenter.default.post(name: .nativeViewerStep, object: 1) }
        .accessibilityAction(named: "Previous file") { NotificationCenter.default.post(name: .nativeViewerStep, object: -1) }
    }

    @State private var imageRetryToken = UUID()

    private func imageRetry() {
        imageRetryToken = UUID()
    }

    // MARK: Zoom (images and video alike)

    private var zoomGestures: some Gesture {
        TapGesture(count: 2)
            .onEnded {
                let zoomingIn = scale <= 1.01
                if zoomingIn {
                    oneHandedZoomArmed = true
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.8) {
                        if oneHandedZoomBase == nil {
                            oneHandedZoomArmed = false
                        }
                    }
                } else {
                    oneHandedZoomArmed = false
                    oneHandedZoomBase = nil
                }
                withAnimation(.spring()) {
                    scale = zoomingIn ? 2.2 : 1.0
                    lastScale = scale
                    if scale <= 1.01 {
                        panOffset = .zero
                        lastPanOffset = .zero
                    }
                    onZoomChanged(scale > 1.01)
                }
            }
            .exclusively(before: TapGesture(count: 1).onEnded {
                onToggleChrome()
            })
    }

    private var magnifyGesture: some Gesture {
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
    }

    private var panGesture: some Gesture {
        DragGesture(minimumDistance: 6)
            .onChanged { value in
                if oneHandedZoomArmed && oneHandedZoomBase == nil &&
                    abs(value.translation.width) > abs(value.translation.height) {
                    oneHandedZoomArmed = false
                }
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

    // MARK: Hold for 2x

    private func startHoldSpeed() {
        guard !holdActive else { return }
        holdActive = true
        controls.holdSpeed = true
        controls.playRequested = true
    }

    private func endHoldSpeed() {
        guard holdActive else { return }
        holdActive = false
        controls.holdSpeed = false
    }

    // MARK: Playback lifecycle

    private var shouldPlay: Bool {
        pageState.isActive && controls.playRequested && !controls.suspended && !covered
    }

    private func activate() {
        guard !covered else { return }
        if isVideo {
            if playback == nil && playbackTask == nil {
                startPlayback()
            } else {
                applyControls()
            }
        } else if kind == .animatedImage, animatedImage == nil, animatedTask == nil {
            loadAnimatedImage()
        }
    }

    private func deactivate() {
        endHoldSpeed()
        stopPlayback()
        animatedTask?.cancel()
        animatedTask = nil
        animatedImage = nil
        scale = 1.0
        lastScale = 1.0
        panOffset = .zero
        lastPanOffset = .zero
        oneHandedZoomArmed = false
        oneHandedZoomBase = nil
        onZoomChanged(false)
    }

    private func applyControls() {
        let play = shouldPlay
        avPlayback?.apply(play: play, muted: controls.isMuted, loop: controls.loop, rate: controls.effectiveRate)
        if let webmPlayer {
            webmPlayer.setMuted(muted: controls.isMuted)
            webmPlayer.setLoop(loop: controls.loop)
            webmPlayer.setRate(rate: controls.effectiveRate)
            if play {
                webmPlayer.play()
                if webmPoll == nil {
                    startWebMPolling(webmPlayer, generation: playbackGeneration)
                }
                let gen = playbackGeneration
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) {
                    if gen == playbackGeneration, pageState.isActive {
                        readWebMStateOnce(webmPlayer, generation: gen)
                    }
                }
            } else {
                webmPlayer.pause()
                if controls.isPlaying { controls.isPlaying = false }
                webmPoll?.invalidate()
                webmPoll = nil
                readWebMStateOnce(webmPlayer, generation: playbackGeneration)
            }
        }
    }

    private func stopPlayback() {
        playbackGeneration = UUID()
        retryWork?.cancel()
        retryWork = nil
        avPlayback?.stop()
        avPlayback = nil
        webmPoll?.invalidate()
        webmPoll = nil
        webmPlayer?.close()
        webmPlayer = nil
        playback = nil
        playbackTask?.cancel()
        playbackTask = nil
        playerFailed = false
        isBuffering = false
        didHandleEnd = false
    }

    private func startPlayback() {
        guard isVideo else { return }
        stopPlayback()
        let generation = playbackGeneration
        playbackTask = NativeUiMedia.shared.preparePlayback(url: item.url.absoluteString) { state in
            guard generation == playbackGeneration else { return }
            playback = state
            if state.failed {
                scheduleAutoRetry()
                return
            }
            guard let ready = state.readyUrl, pageState.isActive else { return }
            attachPlayer(ready: ready, generation: generation)
        }
    }

    private func attachPlayer(ready: String, generation: UUID) {
        if engine == .webmPage {
            guard webmPlayer == nil else { return }
            guard let player = NativeUiMedia.shared.makeWebMPlayer(
                playableUrl: ready,
                muted: controls.isMuted,
                loop: controls.loop
            ) else {
                // The bridge refused the address (strict DNS with a remote file): say so.
                playerFailed = true
                return
            }
            webmPlayer = player
            applyControls()
            return
        }
        guard avPlayback == nil else { return }
        guard let playable = URL(string: ready) else {
            playerFailed = true
            return
        }
        let playback = NativeAVPlayback(playable: playable)
        playback.onState = { playing, position, duration in
            guard generation == playbackGeneration, pageState.isActive else { return }
            if controls.isPlaying != playing { controls.isPlaying = playing }
            if !controls.progress.isScrubbing && Date() >= controls.progress.holdPositionUntil &&
                abs(controls.progress.position - position) > 0.05 {
                controls.progress.position = position
            }
            if controls.progress.duration != duration { controls.progress.duration = duration }
        }
        playback.onBuffering = { buffering in
            guard generation == playbackGeneration, pageState.isActive else { return }
            if isBuffering != buffering { isBuffering = buffering }
        }
        playback.onFailure = {
            guard generation == playbackGeneration else { return }
            isBuffering = false
            playerFailed = true
            scheduleAutoRetry()
        }
        playback.onEnded = {
            guard generation == playbackGeneration, pageState.isActive else { return }
            handlePlaybackEnded()
        }
        avPlayback = playback
        applyControls()
    }

    private func handlePlaybackEnded() {
        guard !didHandleEnd else { return }
        didHandleEnd = true
        controls.playRequested = false
        controls.isPlaying = false
        if controls.options.autoAdvance && !controls.loop {
            NotificationCenter.default.post(name: .nativeViewerStep, object: 1)
        }
    }

    private func readWebMStateOnce(_ player: NativeWebMPlayer, generation: UUID) {
        player.readPlaybackState { state in
            guard generation == playbackGeneration, pageState.isActive else { return }
            if state.failed {
                playerFailed = true
                scheduleAutoRetry()
                return
            }
            if controls.isPlaying != state.playing { controls.isPlaying = state.playing }
            if state.position >= 0 && !controls.progress.isScrubbing && Date() >= controls.progress.holdPositionUntil {
                controls.progress.position = state.position
            }
            if state.duration >= 0 { controls.progress.duration = state.duration }
            if state.ended && !controls.loop {
                handlePlaybackEnded()
                return
            }
            if !shouldPlay && state.playing {
                player.pause()
                if controls.isPlaying { controls.isPlaying = false }
            } else if shouldPlay && !state.playing && !state.ended {
                player.play()
            }
        }
    }

    /// Reads the WebM page's state twice a second while the page is on screen (the page reports
    /// nothing by itself), and catches a video element error.
    private func startWebMPolling(_ player: NativeWebMPlayer, generation: UUID) {
        webmPoll?.invalidate()
        webmPoll = Timer.scheduledTimer(withTimeInterval: 0.5, repeats: true) { _ in
            guard generation == playbackGeneration, pageState.isActive else { return }
            readWebMStateOnce(player, generation: generation)
        }
    }

    /// Automatic retries with Kotlin's backoff, then the Retry button.
    private func scheduleAutoRetry() {
        guard retryWork == nil else { return }
        failedAttempts += 1
        let delay = NativeViewerPlaybackKt.nativeViewerRetryDelayMillis(failedAttempts: Int32(failedAttempts))
        guard delay >= 0 else { return }
        let work = DispatchWorkItem {
            retryWork = nil
            guard pageState.isActive else { return }
            startPlayback()
        }
        retryWork = work
        DispatchQueue.main.asyncAfter(deadline: .now() + Double(delay) / 1000.0, execute: work)
    }

    private func loadAnimatedImage() {
        animatedImageFailed = false
        animatedTask?.cancel()
        animatedTask = NativeUiMedia.shared.loadImage(url: item.url.absoluteString) { data in
            guard let data else {
                animatedTask = nil
                if pageState.isActive {
                    animatedImageFailed = true
                }
                return
            }
            DispatchQueue.global(qos: .userInitiated).async {
                let image = NativeAnimatedImageDecoder.animatedImage(from: data, maxPixelSize: 800)
                    ?? UIImage(data: data)
                DispatchQueue.main.async {
                    animatedTask = nil
                    guard pageState.isActive else { return }
                    if let image {
                        animatedImage = image
                    } else {
                        animatedImageFailed = true
                    }
                }
            }
        }
    }

    @ViewBuilder private var stagedStatus: some View {
        if playback?.failed == true || playerFailed {
            let reason = playback?.failureReason ?? ""
            NativeViewerErrorView(
                message: reason.isEmpty ? "This video couldn\u{2019}t be loaded. You can still save it." : reason
            ) {
                failedAttempts = 0
                playerFailed = false
                startPlayback()
            } onSave: {
                onSave()
            }
        } else if let progress = playback?.progress, progress >= 0 {
            VStack(spacing: 10) {
                ProgressView(value: Double(progress)).tint(.white).padding(.horizontal, 48)
                if engine == .convertedVideo {
                    Text("Preparing video\u{2026}").font(.footnote).foregroundStyle(.white)
                }
            }
        } else {
            ProgressView().tint(.white)
        }
    }
}

extension Notification.Name {
    static let nativeViewerStep = Notification.Name("OrbinNativeViewerStep")
}

/// "Couldn't load" with Retry, and Save when the file can still be saved.
private struct NativeViewerErrorView: View {
    let message: String
    let onRetry: () -> Void
    var onSave: (() -> Void)?

    var body: some View {
        VStack(spacing: 12) {
            Image(systemName: "exclamationmark.triangle")
                .font(.largeTitle)
                .foregroundStyle(.white)
            Text(message)
                .font(.body)
                .foregroundStyle(.white)
                .multilineTextAlignment(.center)
            HStack(spacing: 12) {
                Button("Retry", action: onRetry)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.black)
                    .padding(.horizontal, 18)
                    .padding(.vertical, 8)
                    .background(Capsule().fill(Color.white))
                if let onSave {
                    Button("Save", action: onSave)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 18)
                        .padding(.vertical, 8)
                        .background(Capsule().stroke(Color.white))
                }
            }
        }
        .padding(24)
    }
}

/// Opaque cover over a spoilered file until the reader taps it.
private struct NativeSpoilerCover: View {
    let onReveal: () -> Void

    var body: some View {
        Button(action: onReveal) {
            ZStack {
                Color.black
                VStack(spacing: 8) {
                    Image(systemName: "eye.slash.fill")
                        .font(.title)
                    Text("Spoiler")
                        .font(.headline)
                    Text("Tap to reveal")
                        .font(.subheadline)
                }
                .foregroundStyle(.white)
            }
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Spoiler. Tap to reveal")
    }
}

/// Hosts the WebM page Kotlin builds (`NativeWebMPlayer`). The page takes no touches, so the
/// viewer's gestures work over it; a refused address is reported before this view is built.
private struct NativeWebMHostView: UIViewRepresentable {
    let player: NativeWebMPlayer

    func makeUIView(context: Context) -> UIView {
        let view = player.view
        view.isAccessibilityElement = true
        view.accessibilityLabel = "Video"
        return view
    }

    func updateUIView(_ view: UIView, context: Context) {}
}
