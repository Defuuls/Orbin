import AVFoundation
import AVKit
import OrbinKit
import SwiftUI
import UIKit

struct NativeMediaItem: Identifiable, Hashable {
    let id: String
    let url: URL
    let isVideo: Bool
    var isSpoiler: Bool = false
}

/// Native full-screen media viewer with:
/// - Vertical Reels-style paging across all photos and videos in the thread
/// - Solid flat chrome (`OrbinDesignTokens.Dark`), zero blur/shadows/gradients, dark backdrop in all themes
/// - Right Rail (Save, Share, Thread, Mute, Speed, Download), X close, bottom scrubber & `⋯` sheet
/// - Bounded 3-player `NativeMediaViewerPool` (`MediaViewerPlayerPool`) + `AVAudioSession` management
/// - Typed WebM/AVPlayer failure UI with Retry/Save, spoiler cover, pinch zoom on all media,
///   animated GIF playback, VoiceOver Next/Previous actions, and iPad keyboard shortcuts & popover anchoring.
struct NativeMediaViewer: View {
    let items: [NativeMediaItem]
    let initialIndex: Int
    let providerId: String
    let boardCode: String
    let threadId: Int64
    var startMuted: Bool = true
    var loopVideos: Bool = true
    let onDismiss: () -> Void

    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    @State private var currentIndex: Int
    @State private var isMuted: Bool
    @State private var isLooping: Bool
    @State private var isDownloading: Bool = false
    @State private var saveBannerText: String?
    @State private var saveBannerTask: Task<Void, Never>?
    @State private var confirmingSave = false
    @State private var playbackRate: Float = 1.0
    @State private var showChrome: Bool = true
    @State private var isZoomed: Bool = false
    @State private var showMoreSheet: Bool = false
    @State private var isPausedByUser: Bool = false
    @State private var pipEnabled: Bool = false
    @State private var qualityLabel: String = "Original"
    @State private var revealedSpoilers: Set<String> = []
    @State private var shareAnchorRect: CGRect?
    @StateObject private var poolHolder = MediaViewerPoolHolder()

    private var darkTokens: OrbinFlatPalette { .dark }

    init(
        items: [NativeMediaItem],
        initialIndex: Int = 0,
        providerId: String,
        boardCode: String,
        threadId: Int64,
        startMuted: Bool = true,
        loopVideos: Bool = true,
        onDismiss: @escaping () -> Void
    ) {
        self.items = items
        let clamped = items.isEmpty ? 0 : max(0, min(initialIndex, items.count - 1))
        self.initialIndex = clamped
        self.providerId = providerId
        self.boardCode = boardCode
        self.threadId = threadId
        self.startMuted = startMuted
        self.loopVideos = loopVideos
        self.onDismiss = onDismiss
        _currentIndex = State(initialValue: clamped)
        _isMuted = State(initialValue: startMuted)
        _isLooping = State(initialValue: loopVideos)
    }

    init(
        url: URL,
        isVideo: Bool,
        isSpoiler: Bool = false,
        providerId: String,
        boardCode: String,
        threadId: Int64,
        startMuted: Bool = true,
        loopVideos: Bool = true,
        onDismiss: @escaping () -> Void
    ) {
        self.init(
            items: [NativeMediaItem(id: url.absoluteString, url: url, isVideo: isVideo, isSpoiler: isSpoiler)],
            initialIndex: 0,
            providerId: providerId,
            boardCode: boardCode,
            threadId: threadId,
            startMuted: startMuted,
            loopVideos: loopVideos,
            onDismiss: onDismiss
        )
    }

    private var currentItem: NativeMediaItem? {
        guard currentIndex >= 0 && currentIndex < items.count else { return items.first }
        return items[currentIndex]
    }

    var body: some View {
        ZStack {
            darkTokens.mediaBackdrop.ignoresSafeArea()

            if !items.isEmpty {
                NativeVerticalMediaPager(
                    items: items,
                    currentIndex: $currentIndex,
                    isScrollEnabled: !isZoomed,
                    isMuted: isMuted,
                    playbackRate: playbackRate,
                    isLooping: isLooping,
                    isPausedByUser: isPausedByUser,
                    revealedSpoilers: $revealedSpoilers,
                    poolHolder: poolHolder,
                    onZoomChanged: { zoomed in isZoomed = zoomed },
                    onSave: { downloadMedia() },
                    onShare: { shareMedia() },
                    onDismiss: onDismiss
                )
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .contentShape(Rectangle())
                .onTapGesture {
                    withAnimation(.easeInOut(duration: 0.14)) {
                        showChrome.toggle()
                    }
                }
                .accessibilityAction(named: "Next file") {
                    advanceIndex(by: 1)
                }
                .accessibilityAction(named: "Previous file") {
                    advanceIndex(by: -1)
                }
            }

            if showChrome {
                chromeOverlay
                    .transition(.opacity)
            }

            if let banner = saveBannerText {
                VStack {
                    Text(banner)
                        .font(.footnote.weight(.semibold))
                        .foregroundStyle(darkTokens.text)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(Capsule().fill(darkTokens.raised))
                        .overlay(Capsule().stroke(darkTokens.divider, lineWidth: 1))
                        .padding(.top, 64)
                    Spacer()
                }
                .transition(.opacity)
                .allowsHitTesting(false)
            }
        }
        .background { viewerKeyboardShortcuts }
        .onAppear {
            NativeAudioSession.shared.configure(muted: isMuted)
            poolHolder.installInterruptionObserver(isMuted: { isMuted }, isPaused: { isPausedByUser })
        }
        .onDisappear {
            poolHolder.releaseAll()
            NativeAudioSession.shared.deactivate()
        }
        .onChange(of: isMuted) { muted in
            NativeAudioSession.shared.configure(muted: muted)
            poolHolder.pool.setMuted(muted: muted)
        }
        .onChange(of: playbackRate) { rate in
            poolHolder.pool.setRate(rate: rate)
        }
        .onChange(of: isLooping) { looping in
            poolHolder.pool.setLoop(loop: looping)
        }
        .onChange(of: currentIndex) { _ in
            isZoomed = false
            isPausedByUser = false
        }
        .alert("Save to Photos?", isPresented: $confirmingSave) {
            Button("Save") { requestSave(confirmed: true) }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("This file will be added to your Photos library.")
        }
        .sheet(isPresented: $showMoreSheet) {
            moreOptionsSheet
                .presentationDetents([.medium])
        }
    }

    @ViewBuilder
    private var chromeOverlay: some View {
        VStack(spacing: 0) {
            // Top bar: X close + n / N counter
            HStack(spacing: 10) {
                Button(action: onDismiss) {
                    Image(systemName: "xmark")
                        .font(.headline.weight(.semibold))
                        .foregroundStyle(darkTokens.text)
                        .frame(width: 44, height: 44)
                        .background(Circle().fill(darkTokens.raised))
                        .overlay(Circle().stroke(darkTokens.divider, lineWidth: 1))
                }
                .hoverEffect(.highlight)
                .accessibilityLabel("Close")

                if items.count > 1 {
                    Text("\(currentIndex + 1) / \(items.count)")
                        .font(.caption.weight(.bold).monospacedDigit())
                        .foregroundStyle(darkTokens.onAccent)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(Capsule().fill(darkTokens.accentFill))
                        .accessibilityLabel("Item \(currentIndex + 1) of \(items.count)")
                }

                Spacer()
            }
            .padding(.horizontal, 16)
            .padding(.top, 8)

            Spacer()

            // Right Rail (Reels-style vertical actions)
            HStack(alignment: .bottom) {
                if currentItem?.isVideo == true && currentItem?.url.pathExtension.lowercased() != "webm" {
                    bottomScrubber
                } else {
                    Spacer()
                }
                rightRail
            }
            .padding(.horizontal, 16)
            .padding(.bottom, horizontalSizeClass == .regular ? 24 : 16)
        }
    }

    private var rightRail: some View {
        VStack(spacing: 12) {
            railButton(icon: "bookmark", label: "Save") {
                downloadMedia()
            }

            GeometryReader { geo in
                Button {
                    shareAnchorRect = geo.frame(in: .global)
                    shareMedia()
                } label: {
                    Image(systemName: "square.and.arrow.up")
                        .font(.headline)
                        .foregroundStyle(darkTokens.text)
                        .frame(width: 44, height: 44)
                        .background(Circle().fill(darkTokens.raised))
                        .overlay(Circle().stroke(darkTokens.divider, lineWidth: 1))
                }
                .hoverEffect(.highlight)
                .accessibilityLabel("Share")
            }
            .frame(width: 44, height: 44)

            railButton(icon: "bubble.left.and.bubble.right", label: "Thread") {
                onDismiss()
            }

            if currentItem?.isVideo == true {
                railButton(
                    icon: isMuted ? "speaker.slash.fill" : "speaker.wave.2.fill",
                    label: isMuted ? "Unmute" : "Mute"
                ) {
                    isMuted.toggle()
                }

                Button {
                    cyclePlaybackSpeed()
                } label: {
                    Text(String(format: "%.2g×", playbackRate))
                        .font(.caption.weight(.bold).monospacedDigit())
                        .foregroundStyle(darkTokens.text)
                        .frame(width: 44, height: 44)
                        .background(Circle().fill(darkTokens.raised))
                        .overlay(Circle().stroke(darkTokens.divider, lineWidth: 1))
                }
                .hoverEffect(.highlight)
                .accessibilityLabel("Playback speed \(String(format: "%.2g", playbackRate))x")
            }

            railButton(
                icon: isDownloading ? "arrow.down.circle.fill" : "square.and.arrow.down",
                label: isDownloading ? "Saving" : "Download"
            ) {
                if !isDownloading { downloadMedia() }
            }

            railButton(icon: "ellipsis", label: "More options") {
                showMoreSheet = true
            }
        }
    }

    private func railButton(icon: String, label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon)
                .font(.headline)
                .foregroundStyle(darkTokens.text)
                .frame(width: 44, height: 44)
                .background(Circle().fill(darkTokens.raised))
                .overlay(Circle().stroke(darkTokens.divider, lineWidth: 1))
        }
        .hoverEffect(.highlight)
        .accessibilityLabel(label)
    }

    private var bottomScrubber: some View {
        HStack(spacing: 10) {
            Button {
                isPausedByUser.toggle()
                if let player = poolHolder.pool.playerFor(index: Int32(currentIndex)) {
                    if isPausedByUser {
                        player.pause()
                    } else {
                        player.playImmediately(atRate: playbackRate)
                    }
                }
            } label: {
                Image(systemName: isPausedByUser ? "play.fill" : "pause.fill")
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(darkTokens.text)
                    .frame(width: 44, height: 44)
                    .background(Circle().fill(darkTokens.raised))
                    .overlay(Circle().stroke(darkTokens.divider, lineWidth: 1))
            }
            .hoverEffect(.highlight)
            .accessibilityLabel(isPausedByUser ? "Play" : "Pause")

            if let player = poolHolder.pool.playerFor(index: Int32(currentIndex)) {
                NativeVideoScrubberBar(player: player, tokens: darkTokens)
                    .frame(maxWidth: horizontalSizeClass == .regular ? 420 : .infinity)
            } else {
                Spacer()
            }
        }
        .padding(.trailing, 12)
    }

    private var moreOptionsSheet: some View {
        NavigationStack {
            List {
                if currentItem?.isVideo == true {
                    Section("Playback") {
                        Picker("Speed", selection: $playbackRate) {
                            ForEach([0.5, 1.0, 1.25, 1.5, 2.0] as [Float], id: \.self) { rate in
                                Text(String(format: "%.2g×", rate)).tag(rate)
                            }
                        }
                        Toggle("Loop video", isOn: $isLooping)
                        Toggle("Picture in Picture", isOn: $pipEnabled)
                        Picker("Quality", selection: $qualityLabel) {
                            Text("Original").tag("Original")
                            Text("Data Saver").tag("Data Saver")
                        }
                    }
                }
                Section("File") {
                    Button {
                        showMoreSheet = false
                        downloadMedia()
                    } label: {
                        Label("Save Media", systemImage: "square.and.arrow.down")
                    }
                    if let url = currentItem?.url {
                        Button {
                            nativeCopyLocalOnly(url.absoluteString)
                            showMoreSheet = false
                            showSaveBanner("Link copied", duration: 1.5)
                        } label: {
                            Label("Copy Link", systemImage: "link")
                        }
                    }
                }
            }
            .navigationTitle("Media Options")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { showMoreSheet = false }
                }
            }
        }
    }

    @ViewBuilder
    private var viewerKeyboardShortcuts: some View {
        Group {
            Button("Play or Pause") {
                isPausedByUser.toggle()
                if let player = poolHolder.pool.playerFor(index: Int32(currentIndex)) {
                    if isPausedByUser { player.pause() } else { player.playImmediately(atRate: playbackRate) }
                }
            }
            .keyboardShortcut(.space, modifiers: [])

            Button("Next File") { advanceIndex(by: 1) }
                .keyboardShortcut(.downArrow, modifiers: [])
            Button("Previous File") { advanceIndex(by: -1) }
                .keyboardShortcut(.upArrow, modifiers: [])
            Button("Next File J") { advanceIndex(by: 1) }
                .keyboardShortcut("j", modifiers: [])
            Button("Previous File K") { advanceIndex(by: -1) }
                .keyboardShortcut("k", modifiers: [])
            Button("Toggle Mute") { isMuted.toggle() }
                .keyboardShortcut("m", modifiers: [])
            Button("Close Viewer") { onDismiss() }
                .keyboardShortcut(.escape, modifiers: [])
        }
        .frame(width: 0, height: 0)
        .opacity(0)
    }

    private func advanceIndex(by delta: Int) {
        let next = max(0, min(items.count - 1, currentIndex + delta))
        if next != currentIndex {
            currentIndex = next
        }
    }

    private func cyclePlaybackSpeed() {
        let speeds: [Float] = [1.0, 1.25, 1.5, 2.0, 0.5]
        if let idx = speeds.firstIndex(of: playbackRate) {
            playbackRate = speeds[(idx + 1) % speeds.count]
        } else {
            playbackRate = 1.0
        }
    }

    private func downloadMedia() {
        requestSave(confirmed: false)
    }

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
        let anchor = shareAnchorRect
        NativeReaderController.shared.shareUrlForMedia(sourceUrl: item.url.absoluteString) { resolved in
            let shareItem: Any = URL(string: resolved) ?? item.url
            nativePresentShare([shareItem], anchorRect: anchor)
        }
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

private final class MediaViewerPoolHolder: ObservableObject {
    let pool = NativeMediaViewerPool()
    private var readyUrls: [Int: String] = [:]
    private var interruptionObserver: NSObjectProtocol?

    func setReadyUrl(_ url: String?, at index: Int, totalCount: Int, currentIndex: Int, muted: Bool, rate: Float, loop: Bool) {
        if let url {
            readyUrls[index] = url
        } else {
            readyUrls.removeValue(forKey: index)
        }
        let urlList: [String?] = (0..<totalCount).map { readyUrls[$0] }
        pool.update(
            current: Int32(currentIndex),
            readyUrls: urlList,
            muted: muted,
            rate: rate,
            loop: loop,
            settled: true
        )
    }

    func installInterruptionObserver(isMuted: @escaping () -> Bool, isPaused: @escaping () -> Bool) {
        guard interruptionObserver == nil else { return }
        interruptionObserver = NotificationCenter.default.addObserver(
            forName: AVAudioSession.interruptionNotification,
            object: AVAudioSession.sharedInstance(),
            queue: .main
        ) { _ in
            if !isPaused() {
                NativeAudioSession.shared.configure(muted: isMuted())
            }
        }
    }

    func releaseAll() {
        if let observer = interruptionObserver {
            NotificationCenter.default.removeObserver(observer)
            interruptionObserver = nil
        }
        pool.release()
    }

    deinit {
        releaseAll()
    }
}

private struct NativeVideoScrubberBar: View {
    let player: AVPlayer
    let tokens: OrbinFlatPalette

    @State private var progress: Double = 0
    @State private var durationText: String = "0:00"
    @State private var currentText: String = "0:00"

    var body: some View {
        HStack(spacing: 8) {
            Text(currentText)
                .font(.caption2.monospacedDigit())
                .foregroundStyle(tokens.textSecondary)
            Slider(
                value: $progress,
                in: 0...1,
                onEditingChanged: { editing in
                    if !editing, let item = player.currentItem {
                        let dur = item.duration.seconds
                        if dur.isFinite && dur > 0 {
                            let target = CMTime(seconds: dur * progress, preferredTimescale: 600)
                            player.seek(to: target, toleranceBefore: .zero, toleranceAfter: .zero)
                        }
                    }
                }
            )
            .tint(tokens.accentFill)
            Text(durationText)
                .font(.caption2.monospacedDigit())
                .foregroundStyle(tokens.textSecondary)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 6)
        .background(Capsule().fill(tokens.raised))
        .overlay(Capsule().stroke(tokens.divider, lineWidth: 1))
        .onReceive(Timer.publish(every: 0.25, on: .main, in: .common).autoconnect()) { _ in
            guard let item = player.currentItem else { return }
            let dur = item.duration.seconds
            let cur = player.currentTime().seconds
            if dur.isFinite && dur > 0 && cur.isFinite {
                progress = max(0, min(1, cur / dur))
                currentText = formatTime(cur)
                durationText = formatTime(dur)
            }
        }
    }

    private func formatTime(_ seconds: Double) -> String {
        let s = max(0, Int(seconds))
        return String(format: "%d:%02d", s / 60, s % 60)
    }
}

private struct NativeVerticalMediaPager: UIViewControllerRepresentable {
    let items: [NativeMediaItem]
    @Binding var currentIndex: Int
    let isScrollEnabled: Bool
    let isMuted: Bool
    let playbackRate: Float
    let isLooping: Bool
    let isPausedByUser: Bool
    @Binding var revealedSpoilers: Set<String>
    let poolHolder: MediaViewerPoolHolder
    let onZoomChanged: (Bool) -> Void
    let onSave: () -> Void
    let onShare: () -> Void
    let onDismiss: () -> Void

    func makeCoordinator() -> Coordinator { Coordinator(self) }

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
            visible.updatePage(
                isActive: true,
                isMuted: isMuted,
                playbackRate: playbackRate,
                isLooping: isLooping,
                isPausedByUser: isPausedByUser
            )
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

        init(_ parent: NativeVerticalMediaPager) {
            self.parent = parent
        }

        func gestureRecognizerShouldBegin(_ gestureRecognizer: UIGestureRecognizer) -> Bool {
            guard parent.isScrollEnabled,
                  let pan = gestureRecognizer as? UIPanGestureRecognizer,
                  let view = pan.view
            else { return false }
            let velocity = pan.velocity(in: view)
            return abs(velocity.x) > abs(velocity.y) * 1.25 && abs(velocity.x) > 30
        }

        func gestureRecognizer(
            _ gestureRecognizer: UIGestureRecognizer,
            shouldRecognizeSimultaneouslyWith otherGestureRecognizer: UIGestureRecognizer
        ) -> Bool {
            false
        }

        @objc func handleHorizontalDismiss(_ pan: UIPanGestureRecognizer) {
            guard let view = pan.view else { return }
            let dx = pan.translation(in: view).x
            switch pan.state {
            case .changed:
                view.transform = CGAffineTransform(translationX: dx, y: 0)
                view.alpha = max(0.35, 1.0 - abs(dx) / 360.0)
            case .ended, .cancelled:
                let vx = pan.velocity(in: view).x
                let shouldDismiss = abs(dx) > 90 || abs(vx) > 450
                if shouldDismiss {
                    let targetX = (dx >= 0 ? 1.0 : -1.0) * max(view.bounds.width, 320.0)
                    UIView.animate(withDuration: 0.18, delay: 0, options: [.curveEaseOut]) {
                        view.transform = CGAffineTransform(translationX: targetX, y: 0)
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
                totalCount: parent.items.count,
                item: item,
                isActive: index == parent.currentIndex,
                isMuted: parent.isMuted,
                playbackRate: parent.playbackRate,
                isLooping: parent.isLooping,
                isPausedByUser: parent.isPausedByUser,
                revealedSpoilers: parent.$revealedSpoilers,
                poolHolder: parent.poolHolder,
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
                    prevPage.updatePage(
                        isActive: false,
                        isMuted: parent.isMuted,
                        playbackRate: parent.playbackRate,
                        isLooping: parent.isLooping,
                        isPausedByUser: parent.isPausedByUser
                    )
                }
            }
            current.updatePage(
                isActive: true,
                isMuted: parent.isMuted,
                playbackRate: parent.playbackRate,
                isLooping: parent.isLooping,
                isPausedByUser: parent.isPausedByUser
            )
            parent.currentIndex = current.index
        }
    }
}

private final class NativeMediaPageState: ObservableObject {
    @Published var isActive: Bool
    @Published var isMuted: Bool
    @Published var playbackRate: Float
    @Published var isLooping: Bool
    @Published var isPausedByUser: Bool

    init(isActive: Bool, isMuted: Bool, playbackRate: Float, isLooping: Bool, isPausedByUser: Bool) {
        self.isActive = isActive
        self.isMuted = isMuted
        self.playbackRate = playbackRate
        self.isLooping = isLooping
        self.isPausedByUser = isPausedByUser
    }
}

private final class NativeMediaPageHostingController: UIHostingController<NativeMediaPageView> {
    let index: Int
    private let pageState: NativeMediaPageState

    init(
        index: Int,
        totalCount: Int,
        item: NativeMediaItem,
        isActive: Bool,
        isMuted: Bool,
        playbackRate: Float,
        isLooping: Bool,
        isPausedByUser: Bool,
        revealedSpoilers: Binding<Set<String>>,
        poolHolder: MediaViewerPoolHolder,
        onZoomChanged: @escaping (Bool) -> Void,
        onSave: @escaping () -> Void,
        onShare: @escaping () -> Void,
        onDismiss: @escaping () -> Void
    ) {
        self.index = index
        let state = NativeMediaPageState(
            isActive: isActive,
            isMuted: isMuted,
            playbackRate: playbackRate,
            isLooping: isLooping,
            isPausedByUser: isPausedByUser
        )
        self.pageState = state
        super.init(
            rootView: NativeMediaPageView(
                index: index,
                totalCount: totalCount,
                item: item,
                pageState: state,
                revealedSpoilers: revealedSpoilers,
                poolHolder: poolHolder,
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

    func updatePage(isActive: Bool, isMuted: Bool, playbackRate: Float, isLooping: Bool, isPausedByUser: Bool) {
        if pageState.isActive != isActive { pageState.isActive = isActive }
        if pageState.isMuted != isMuted { pageState.isMuted = isMuted }
        if pageState.playbackRate != playbackRate { pageState.playbackRate = playbackRate }
        if pageState.isLooping != isLooping { pageState.isLooping = isLooping }
        if pageState.isPausedByUser != isPausedByUser { pageState.isPausedByUser = isPausedByUser }
    }
}

private struct NativeMediaPageView: View {
    let index: Int
    let totalCount: Int
    let item: NativeMediaItem
    @ObservedObject var pageState: NativeMediaPageState
    @Binding var revealedSpoilers: Set<String>
    let poolHolder: MediaViewerPoolHolder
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
    @State private var webMErrorReason: String?
    @State private var playerItemFailed: Bool = false
    @State private var statusObservation: NSKeyValueObservation?

    private var darkTokens: OrbinFlatPalette { .dark }

    private var isWebM: Bool {
        item.url.pathExtension.lowercased() == "webm"
    }

    private var isSpoilerHidden: Bool {
        item.isSpoiler && !revealedSpoilers.contains(item.id)
    }

    var body: some View {
        ZStack {
            darkTokens.mediaBackdrop

            if isSpoilerHidden {
                spoilerCover
            } else if item.isVideo && playback?.readyUrl == nil {
                stagedStatus
            } else if item.isVideo && isWebM, let ready = playback?.readyUrl {
                if let webMErrorReason {
                    errorCard(message: webMErrorReason) {
                        self.webMErrorReason = nil
                        startPlayback()
                    }
                } else if pageState.isActive {
                    NativeWebMPlayerView(
                        url: ready,
                        isMuted: pageState.isMuted,
                        playbackRate: pageState.playbackRate,
                        isLooping: pageState.isLooping,
                        onError: { reason in
                            webMErrorReason = reason
                        }
                    )
                    .scaleEffect(scale)
                    .offset(panOffset)
                    .simultaneousGesture(pinchZoomGesture)
                    .contextMenu { mediaContextMenu }
                } else {
                    darkTokens.mediaBackdrop
                }
            } else if item.isVideo {
                if playerItemFailed {
                    errorCard(message: "Playback failed for this video. You can retry or save it.") {
                        playerItemFailed = false
                        startPlayback()
                    }
                } else {
                    VideoPlayer(player: player)
                        .scaleEffect(scale)
                        .offset(panOffset)
                        .simultaneousGesture(pinchZoomGesture)
                        .contextMenu { mediaContextMenu }
                }
            } else {
                OrbinRemoteMediaImage(url: item.url, failureView: {
                    errorCard(message: "Couldn\u{2019}t load this image.") {
                        imageRetryToken = UUID()
                    }
                }, loadingView: {
                    ProgressView().tint(darkTokens.text)
                })
                .scaleEffect(scale)
                .offset(panOffset)
                .id(imageRetryToken)
                .contextMenu { mediaContextMenu }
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
                .simultaneousGesture(pinchZoomGesture)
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
            if pageState.isActive && !isSpoilerHidden {
                startPlayback()
            }
        }
        .onChange(of: pageState.isActive) { active in
            if active && !isSpoilerHidden {
                if isWebM {
                    if playback == nil && playbackTask == nil {
                        startPlayback()
                    }
                } else if let player {
                    player.isMuted = pageState.isMuted
                    if !pageState.isPausedByUser {
                        player.playImmediately(atRate: pageState.playbackRate)
                    }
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

    private var spoilerCover: some View {
        VStack(spacing: 14) {
            Image(systemName: "eye.slash.fill")
                .font(.largeTitle)
                .foregroundStyle(darkTokens.accent)
            Text("Spoiler Media")
                .font(.headline)
                .foregroundStyle(darkTokens.text)
            Text("Tap to reveal")
                .font(.subheadline)
                .foregroundStyle(darkTokens.textSecondary)
        }
        .padding(24)
        .background(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .fill(darkTokens.raised)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .stroke(darkTokens.divider, lineWidth: 1)
        )
        .onTapGesture {
            revealedSpoilers.insert(item.id)
            if pageState.isActive {
                startPlayback()
            }
        }
    }

    private var pinchZoomGesture: some Gesture {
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

    @ViewBuilder
    private var mediaContextMenu: some View {
        Button(action: onSave) {
            Label("Save", systemImage: "square.and.arrow.down")
        }
        Button(action: onShare) {
            Label("Share", systemImage: "square.and.arrow.up")
        }
    }

    private func errorCard(message: String, retry: @escaping () -> Void) -> some View {
        VStack(spacing: 14) {
            Image(systemName: "exclamationmark.triangle.fill")
                .font(.title2)
                .foregroundStyle(darkTokens.error)
            Text(message)
                .font(.body)
                .foregroundStyle(darkTokens.text)
                .multilineTextAlignment(.center)
            HStack(spacing: 12) {
                Button("Retry", action: retry)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(darkTokens.onAccent)
                    .padding(.horizontal, 18)
                    .padding(.vertical, 9)
                    .background(Capsule().fill(darkTokens.accentFill))

                Button("Save", action: onSave)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(darkTokens.text)
                    .padding(.horizontal, 18)
                    .padding(.vertical, 9)
                    .background(Capsule().fill(darkTokens.raised))
                    .overlay(Capsule().stroke(darkTokens.divider, lineWidth: 1))
            }
        }
        .padding(24)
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
            errorCard(
                message: playback?.failureReason ?? "This video couldn\u{2019}t be loaded. You can still save it."
            ) {
                startPlayback()
            }
        } else if let progress = playback?.progress, progress >= 0 {
            ProgressView(value: Double(progress))
                .tint(darkTokens.accentFill)
                .padding(.horizontal, 48)
        } else {
            ProgressView().tint(darkTokens.text)
        }
    }

    private func stopPlayback() {
        playbackGeneration = UUID()
        statusObservation?.invalidate()
        statusObservation = nil
        player?.pause()
        player = nil
        playback = nil
        playbackTask?.cancel()
        playbackTask = nil
    }

    private func startPlayback() {
        guard item.isVideo, !isSpoilerHidden else { return }
        stopPlayback()
        webMErrorReason = nil
        playerItemFailed = false
        let generation = playbackGeneration
        playbackTask = NativeUiMedia.shared.preparePlayback(url: item.url.absoluteString) { state in
            guard generation == playbackGeneration, pageState.isActive else { return }
            playback = state
            guard !isWebM, player == nil, let ready = state.readyUrl, let playable = URL(string: ready) else { return }
            poolHolder.setReadyUrl(
                ready,
                at: index,
                totalCount: totalCount,
                currentIndex: index,
                muted: pageState.isMuted,
                rate: pageState.playbackRate,
                loop: pageState.isLooping
            )
            let avPlayer = poolHolder.pool.playerFor(index: Int32(index)) ?? AVPlayer(url: playable)
            avPlayer.isMuted = pageState.isMuted
            if !pageState.isPausedByUser {
                avPlayer.playImmediately(atRate: pageState.playbackRate)
            }
            if let currentItem = avPlayer.currentItem {
                statusObservation = currentItem.observe(\.status, options: [.new]) { observed, _ in
                    if observed.status == .failed {
                        DispatchQueue.main.async {
                            playerItemFailed = true
                        }
                    }
                }
            }
            player = avPlayer
        }
    }
}

private struct NativeWebMPlayerView: UIViewRepresentable {
    let url: String
    let isMuted: Bool
    let playbackRate: Float
    let isLooping: Bool
    let onError: (String) -> Void

    final class Coordinator {
        var player: NativeWebMPlayer?
        var lastMuted: Bool?
        var lastRate: Float?
        var lastLoop: Bool?
    }

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> UIView {
        let result = NativeUiMedia.shared.makeWebMPlayerResult(playableUrl: url, muted: isMuted)
        guard let player = result.player else {
            let reason = result.failureReason ?? "WebM playback isn\u{2019}t available for this file."
            DispatchQueue.main.async { onError(reason) }
            return UIView()
        }
        context.coordinator.player = player
        context.coordinator.lastMuted = isMuted
        context.coordinator.lastRate = playbackRate
        context.coordinator.lastLoop = isLooping
        player.setPlaybackRate(rate: playbackRate)
        player.setLoop(loop: isLooping)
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
        if context.coordinator.lastMuted != isMuted {
            context.coordinator.lastMuted = isMuted
            context.coordinator.player?.setMuted(muted: isMuted)
        }
        if context.coordinator.lastRate != playbackRate {
            context.coordinator.lastRate = playbackRate
            context.coordinator.player?.setPlaybackRate(rate: playbackRate)
        }
        if context.coordinator.lastLoop != isLooping {
            context.coordinator.lastLoop = isLooping
            context.coordinator.player?.setLoop(loop: isLooping)
        }
    }

    static func dismantleUIView(_ view: UIView, coordinator: Coordinator) {
        coordinator.player?.close()
        coordinator.player = nil
        coordinator.lastMuted = nil
        coordinator.lastRate = nil
        coordinator.lastLoop = nil
    }
}
