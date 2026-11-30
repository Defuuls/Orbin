import AVKit
import OrbinKit
import SwiftUI
import UIKit

/// Native full-screen media viewer with:
/// - Horizontal drag-to-scrub on MP4/MOV videos
/// - Inline WebKit streaming for WebM videos
/// - One-handed double-tap + vertical drag zoom on images
/// - Vertical flick-to-dismiss
/// - Mute toggle, Save/Download, and Share actions
///
/// Every fetch goes through Kotlin (`NativeUiMedia`): video reaches the system players only when
/// Orbin's media policy allows it and is otherwise played from a copy the app fetched itself,
/// images come through the app's client, and saves go through the app's downloads.
struct NativeMediaViewer: View {
    let url: URL
    let isVideo: Bool
    /// The thread the file belongs to, so a save is recorded with it like any other.
    let providerId: String
    let boardCode: String
    let threadId: Int64
    let onDismiss: () -> Void

    @State private var scale: CGFloat = 1.0
    @State private var lastDoubleTapTime: Date = .distantPast
    @State private var oneHandedZoomBase: CGFloat?
    @State private var dismissOffsetY: CGFloat = 0
    @State private var scrubProgress: Double = 0
    @State private var isScrubbing: Bool = false
    @State private var isMuted: Bool = true
    @State private var isDownloading: Bool = false
    @State private var saveBannerText: String?
    @State private var player: AVPlayer?
    @State private var playback: NativePlaybackState?
    @State private var playbackTask: NativeUiTask?
    @State private var confirmingSave = false
    @State private var playbackRate: Float = 1.0
    @State private var isHoldingFor2x: Bool = false
    @State private var preHoldPlaybackRate: Float = 1.0
    @State private var isRotationLocked: Bool = false
    @State private var imageRetryToken = UUID()

    private var isWebM: Bool {
        url.pathExtension.lowercased() == "webm"
    }

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()

            Group {
                if isVideo && playback?.readyUrl == nil {
                    stagedStatus
                } else if isVideo && isWebM, let ready = playback?.readyUrl {
                    NativeWebMPlayerView(url: ready, isMuted: isMuted)
                        .ignoresSafeArea()
                        .contextMenu {
                            Button { downloadMedia() } label: {
                                Label("Save", systemImage: "square.and.arrow.down")
                            }
                            Button { shareMedia() } label: {
                                Label("Share", systemImage: "square.and.arrow.up")
                            }
                        }
                } else if isVideo {
                    VideoPlayer(player: player)
                        .contextMenu {
                            Button { downloadMedia() } label: {
                                Label("Save", systemImage: "square.and.arrow.down")
                            }
                            Button { shareMedia() } label: {
                                Label("Share", systemImage: "square.and.arrow.up")
                            }
                        }
                        .gesture(
                            DragGesture(minimumDistance: 12)
                                .onChanged { value in
                                    if abs(value.translation.width) > abs(value.translation.height) {
                                        isScrubbing = true
                                        let delta = Double(value.translation.width / 320.0)
                                        scrubProgress = max(0, min(1, scrubProgress + delta * 0.05))
                                        seekPlayer(toProgress: scrubProgress)
                                    } else if !isScrubbing {
                                        dismissOffsetY = value.translation.height
                                    }
                                }
                                .onEnded { value in
                                    if isScrubbing {
                                        isScrubbing = false
                                    } else if abs(value.translation.height) > 120 {
                                        onDismiss()
                                    } else {
                                        withAnimation(.spring()) { dismissOffsetY = 0 }
                                    }
                                }
                        )
                } else {
                    OrbinRemoteImage(url: url) { phase in
                        switch phase {
                        case let .success(image):
                            image
                                .resizable()
                                .scaledToFit()
                                .scaleEffect(scale)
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
                        Button { downloadMedia() } label: {
                            Label("Save", systemImage: "square.and.arrow.down")
                        }
                        Button { shareMedia() } label: {
                            Label("Share", systemImage: "square.and.arrow.up")
                        }
                    }
                    .gesture(
                        TapGesture(count: 2)
                            .onEnded {
                                lastDoubleTapTime = Date()
                                withAnimation(.spring()) {
                                    scale = scale > 1.0 ? 1.0 : 2.2
                                }
                            }
                    )
                    .simultaneousGesture(
                        MagnificationGesture()
                            .onChanged { value in
                                scale = max(1.0, min(5.0, value))
                            }
                    )
                    .simultaneousGesture(
                        DragGesture(minimumDistance: 6)
                            .onChanged { value in
                                let withinOneHandedWindow = Date().timeIntervalSince(lastDoubleTapTime) < 0.8
                                if withinOneHandedWindow || oneHandedZoomBase != nil {
                                    let base = oneHandedZoomBase ?? scale
                                    if oneHandedZoomBase == nil { oneHandedZoomBase = base }
                                    let delta = value.translation.height / 140.0
                                    scale = max(1.0, min(5.0, base + delta))
                                } else if scale == 1.0 {
                                    dismissOffsetY = value.translation.height
                                }
                            }
                            .onEnded { value in
                                if oneHandedZoomBase != nil {
                                    oneHandedZoomBase = nil
                                } else if scale == 1.0 && abs(value.translation.height) > 120 {
                                    onDismiss()
                                } else {
                                    withAnimation(.spring()) { dismissOffsetY = 0 }
                                }
                            }
                    )
                }
            }
            .offset(y: dismissOffsetY)

            VStack {
                HStack(spacing: 10) {
                    Button(action: onDismiss) {
                        Image(systemName: "xmark")
                            .font(.headline)
                            .foregroundStyle(.white)
                            .padding(10)
                            .background(Circle().fill(.ultraThinMaterial))
                    }
                    Spacer()
                    if isVideo {
                        Menu {
                            Button("0.5×") { updatePlaybackRate(0.5) }
                            Button("1.0×") { updatePlaybackRate(1.0) }
                            Button("1.25×") { updatePlaybackRate(1.25) }
                            Button("1.5×") { updatePlaybackRate(1.5) }
                            Button("2.0×") { updatePlaybackRate(2.0) }
                        } label: {
                            Text(String(format: "%.1f×", playbackRate))
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 8)
                                .background(Capsule().fill(.ultraThinMaterial))
                        }

                        Button(action: {}) {
                            Text("2×")
                                .font(.subheadline.weight(.bold))
                                .foregroundStyle(isHoldingFor2x ? .yellow : .white)
                                .padding(10)
                                .background(Circle().fill(.ultraThinMaterial))
                        }
                        .simultaneousGesture(
                            DragGesture(minimumDistance: 0)
                                .onChanged { _ in
                                    if !isHoldingFor2x {
                                        isHoldingFor2x = true
                                        preHoldPlaybackRate = playbackRate
                                        player?.rate = 2.0
                                    }
                                }
                                .onEnded { _ in
                                    if isHoldingFor2x {
                                        isHoldingFor2x = false
                                        player?.rate = preHoldPlaybackRate
                                    }
                                }
                        )

                        Button {
                            isMuted.toggle()
                            player?.isMuted = isMuted
                        } label: {
                            Image(systemName: isMuted ? "speaker.slash.fill" : "speaker.wave.2.fill")
                                .font(.headline)
                                .foregroundStyle(.white)
                                .padding(10)
                                .background(Circle().fill(.ultraThinMaterial))
                        }
                    }

                    Button {
                        isRotationLocked.toggle()
                    } label: {
                        Image(systemName: isRotationLocked ? "lock.rotation" : "arrow.triangle.2.circlepath")
                            .font(.headline)
                            .foregroundStyle(isRotationLocked ? .yellow : .white)
                            .padding(10)
                            .background(Circle().fill(.ultraThinMaterial))
                    }

                    Button {
                        downloadMedia()
                    } label: {
                        Group {
                            if isDownloading {
                                ProgressView().tint(.white)
                            } else {
                                Image(systemName: "square.and.arrow.down")
                                    .font(.headline)
                                    .foregroundStyle(.white)
                            }
                        }
                        .padding(10)
                        .background(Circle().fill(.ultraThinMaterial))
                    }
                    .disabled(isDownloading)
                    Button {
                        shareMedia()
                    } label: {
                        Image(systemName: "square.and.arrow.up")
                            .font(.headline)
                            .foregroundStyle(.white)
                            .padding(10)
                            .background(Circle().fill(.ultraThinMaterial))
                    }
                }
                .padding()
                if let banner = saveBannerText {
                    Text(banner)
                        .font(.footnote.weight(.semibold))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 14)
                        .padding(.vertical, 8)
                        .background(Capsule().fill(.ultraThinMaterial))
                        .transition(.opacity)
                }
                Spacer()
                if isScrubbing {
                    ProgressView(value: scrubProgress)
                        .tint(.white)
                        .padding(.horizontal, 24)
                        .padding(.bottom, 28)
                }
            }
        }
        .onAppear {
            startPlayback()
        }
        .onDisappear {
            player?.pause()
            player = nil
            playbackTask?.cancel()
            playbackTask = nil
        }
        .alert("Save to Photos?", isPresented: $confirmingSave) {
            Button("Save") { requestSave(confirmed: true) }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("This file will be added to your Photos library.")
        }
    }

    /// While a copy is fetched for strict encrypted DNS, or when it could not be.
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

    private func startPlayback() {
        guard isVideo else { return }
        playbackTask?.cancel()
        playbackTask = nil
        playback = nil
        player?.pause()
        player = nil
        playbackTask = NativeUiMedia.shared.preparePlayback(url: url.absoluteString) { state in
            playback = state
            guard !isWebM, player == nil, let ready = state.readyUrl, let playable = URL(string: ready) else { return }
            let avPlayer = AVPlayer(url: playable)
            avPlayer.isMuted = isMuted
            avPlayer.rate = playbackRate
            avPlayer.play()
            player = avPlayer
        }
    }

    private func updatePlaybackRate(_ newRate: Float) {
        playbackRate = newRate
        player?.rate = newRate
    }

    private func seekPlayer(toProgress progress: Double) {
        guard let item = player?.currentItem else { return }
        let duration = item.duration.seconds
        guard duration.isFinite && duration > 0 else { return }
        let target = CMTime(seconds: duration * progress, preferredTimescale: 600)
        player?.seek(to: target, toleranceBefore: .zero, toleranceAfter: .zero)
    }

    private func downloadMedia() {
        requestSave(confirmed: false)
    }

    /// Saves through the app's downloads, which keep private saves out of Photos and list the
    /// file in Downloads; "Ask before saving to Photos" comes back as a confirmation to show.
    private func requestSave(confirmed: Bool) {
        isDownloading = true
        NativeUiMedia.shared.save(
            providerId: providerId,
            boardCode: boardCode,
            threadId: threadId,
            sourceUrl: url.absoluteString,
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
        guard let scene = UIApplication.shared.connectedScenes.first as? UIWindowScene,
              let root = scene.windows.first(where: { $0.isKeyWindow })?.rootViewController
        else { return }
        var presenter = root
        while let presented = presenter.presentedViewController {
            presenter = presented
        }
        let sheet = UIActivityViewController(activityItems: [url], applicationActivities: nil)
        presenter.present(sheet, animated: true)
    }

    private func showSaveBanner(_ text: String) {
        withAnimation { saveBannerText = text }
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.2) {
            withAnimation { saveBannerText = nil }
        }
    }
}

/// The WebM page Kotlin builds (`NativeWebMPlayer`), in Orbin's in-memory media store and under its
/// navigation rule, for an address `preparePlayback` has cleared.
private struct NativeWebMPlayerView: UIViewRepresentable {
    let url: String
    let isMuted: Bool

    final class Coordinator {
        var player: NativeWebMPlayer?
    }

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> UIView {
        guard let player = NativeUiMedia.shared.makeWebMPlayer(playableUrl: url, muted: isMuted) else {
            return UIView()
        }
        context.coordinator.player = player
        return player.view
    }

    func updateUIView(_ view: UIView, context: Context) {
        context.coordinator.player?.setMuted(muted: isMuted)
    }

    static func dismantleUIView(_ view: UIView, coordinator: Coordinator) {
        coordinator.player?.close()
        coordinator.player = nil
    }
}
