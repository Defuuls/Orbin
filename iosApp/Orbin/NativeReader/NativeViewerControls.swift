import ImageIO
import AVFoundation
import Combine
import OrbinKit
import SwiftUI
import UIKit

/// Commands and state the viewer's chrome and the page on screen share. SwiftUI draws; the
/// rules (autoplay, mute, loop, retry, drag routing) come from Kotlin's `NativeViewerPlayback`.
final class NativeViewerControls: ObservableObject {
    let options: NativeViewerOptions

    @Published var isMuted: Bool
    @Published var loop: Bool
    @Published var rate: Float = 1.0
    /// Hold-for-2x is active.
    @Published var holdSpeed = false
    /// The reader asked for playback (play button) — separate from autoplay.
    @Published var playRequested: Bool
    /// Position and duration of the video on screen, isolated so 250ms ticks only re-render the transport bar.
    let progress = NativePlaybackProgress()
    @Published var isPlaying = false
    /// The app lock or privacy screen covers the viewer, or the app is not active.
    @Published var suspended = false

    /// A seek the page on screen should apply, with a generation so repeats are seen.
    @Published var seekRequest: NativeSeekRequest?
    /// Bumped by the reader's own play and mute taps, so the page re-applies playback even when
    /// no other state changed: a pause the system made (switching the audio session, a stale
    /// interruption) is undone by the next tap instead of leaving the video stuck.
    @Published var resumeRequest = 0

    init(providerId: String, boardCode: String) {
        let options = NativeUiPlayback.shared.options(providerId: providerId, boardCode: boardCode)
        self.options = options
        isMuted = options.startMuted
        loop = NativeViewerPlaybackKt.nativeViewerLoops(loopSetting: options.loop, autoAdvance: options.autoAdvance)
        playRequested = options.autoplay
    }

    var effectiveRate: Float { holdSpeed ? NativeViewerPlaybackKt.NATIVE_VIEWER_HOLD_SPEED : rate }

    func seek(to seconds: Double) {
        seekRequest = NativeSeekRequest(seconds: seconds, generation: (seekRequest?.generation ?? 0) + 1)
    }

    func toggleMute() {
        isMuted.toggle()
        NativeUiPlayback.shared.rememberMute(muted: isMuted)
        NativeUiPlayback.shared.applyAudioSession(muted: isMuted)
        // Activate the session again under its new category: switching category under a playing
        // video otherwise leaves the system free to pause it, which stopped a video on unmute.
        try? AVAudioSession.sharedInstance().setActive(true)
        resumeRequest += 1
    }

    func togglePlay() {
        playRequested = !isPlaying
        resumeRequest += 1
    }
}

/// Position and duration of the video on screen, in seconds; duration 0 when unknown.
final class NativePlaybackProgress: ObservableObject {
    @Published var position: Double = 0
    @Published var duration: Double = 0
    var isScrubbing: Bool = false
    var holdPositionUntil: Date = .distantPast
}

struct NativeSeekRequest: Equatable {
    let seconds: Double
    let generation: Int
}

/// Drives one AVPlayer for the page on screen: play/pause, mute, rate, loop, seek, end and
/// failure, and reports position back to the chrome. Observers are event-driven, so nothing
/// polls on the main thread while a video plays.
final class NativeAVPlayback {
    let player: AVPlayer
    private var endObserver: NSObjectProtocol?
    private var statusObservation: NSKeyValueObservation?
    private var timeControlObservation: NSKeyValueObservation?
    private var timeObserver: Any?
    private var loop = true
    var onState: ((_ playing: Bool, _ position: Double, _ duration: Double) -> Void)?
    var onBuffering: ((Bool) -> Void)?
    var onFailure: (() -> Void)?
    var onEnded: (() -> Void)?

    /// [playable] is the address `NativeUiMedia.preparePlayback` cleared for the system player.
    init(playable: URL) {
        DevicePerfPlayers.live += 1
        player = AVPlayer(url: playable)
        player.automaticallyWaitsToMinimizeStalling = !playable.isFileURL
        player.actionAtItemEnd = .pause
        endObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemDidPlayToEndTime,
            object: player.currentItem,
            queue: .main
        ) { [weak self] _ in
            guard let self else { return }
            if self.loop {
                self.player.seek(to: .zero, toleranceBefore: .zero, toleranceAfter: .zero) { [weak self] _ in
                    guard let self, self.wantsPlay else { return }
                    self.startPlaybackAtConfiguredRate()
                }
            } else {
                self.onEnded?()
                self.report()
            }
        }
        statusObservation = player.currentItem?.observe(\.status, options: [.initial, .new]) { [weak self] item, _ in
            DispatchQueue.main.async {
                guard let self else { return }
                switch item.status {
                case .failed:
                    self.onBuffering?(false)
                    self.onFailure?()
                case .readyToPlay:
                    self.report()
                    if self.wantsPlay {
                        self.startPlaybackAtConfiguredRate()
                    }
                    self.reportBuffering()
                default:
                    break
                }
            }
        }
        timeControlObservation = player.observe(\.timeControlStatus, options: [.initial, .new]) { [weak self] _, _ in
            DispatchQueue.main.async {
                guard let self else { return }
                self.report()
                self.reportBuffering()
            }
        }
        let interval = CMTime(seconds: 0.25, preferredTimescale: 600)
        timeObserver = player.addPeriodicTimeObserver(forInterval: interval, queue: .main) { [weak self] _ in
            self?.report()
        }
    }

    private var wantsPlay = false
    private var rate: Float = 1
    /// Set by the device-perf fixture. Production playback leaves this false, so it opens no interval.
    var measureFirstFrame = false
    private var awaitingFirstFrame = false
    private var preparedFirstFrame = false
    private var releasedPlayer = false

    func apply(play: Bool, muted: Bool, loop: Bool, rate: Float) {
        wantsPlay = play
        self.loop = loop
        self.rate = rate
        player.isMuted = muted
        if play {
            if let item = player.currentItem, item.duration.isNumeric,
               CMTimeCompare(player.currentTime(), item.duration) >= 0 {
                player.seek(to: .zero, toleranceBefore: .zero, toleranceAfter: .zero)
            }
            startPlaybackAtConfiguredRate()
        } else {
            player.pause()
            report()
        }
        reportBuffering()
    }

    private func startPlaybackAtConfiguredRate() {
        if measureFirstFrame && !awaitingFirstFrame {
            awaitingFirstFrame = true
            preparedFirstFrame = player.currentItem?.status == .readyToPlay
            VideoFirstFrameSignpost.begin(prepared: preparedFirstFrame)
        }
        player.play()
        if rate != 1.0 {
            player.rate = rate
        }
    }

    private func reportBuffering() {
        let waiting = player.timeControlStatus == .waitingToPlayAtSpecifiedRate
            || (wantsPlay && player.currentItem?.status == .unknown)
        onBuffering?(waiting)
    }

    func seek(to seconds: Double) {
        let target = CMTime(seconds: max(0, seconds), preferredTimescale: 600)
        player.seek(to: target, toleranceBefore: .zero, toleranceAfter: .zero) { [weak self] _ in
            self?.report()
        }
    }

    private func report() {
        let position = player.currentTime().seconds
        let duration = player.currentItem?.duration.seconds ?? 0
        onState?(
            player.timeControlStatus == .playing,
            position.isFinite ? position : 0,
            duration.isFinite ? duration : 0
        )
    }

    func stop() {
        if !releasedPlayer {
            releasedPlayer = true
            DevicePerfPlayers.live = max(0, DevicePerfPlayers.live - 1)
        }
        awaitingFirstFrame = false
        VideoFirstFrameSignpost.cancel()
        player.pause()
        if let timeObserver { player.removeTimeObserver(timeObserver) }
        timeObserver = nil
        if let endObserver { NotificationCenter.default.removeObserver(endObserver) }
        endObserver = nil
        statusObservation?.invalidate()
        statusObservation = nil
        timeControlObservation?.invalidate()
        timeControlObservation = nil
        player.currentItem?.asset.cancelLoading()
        player.replaceCurrentItem(with: nil)
    }
}

/// The video surface: an `AVPlayerLayer` with no controls of its own, so the viewer's gestures and
/// chrome own play, pause and scrubbing.
struct NativeVideoSurface: UIViewRepresentable {
    let player: AVPlayer

    final class LayerView: UIView {
        override static var layerClass: AnyClass { AVPlayerLayer.self }
        var playerLayer: AVPlayerLayer { layer as! AVPlayerLayer }
    }

    func makeUIView(context: Context) -> LayerView {
        let view = LayerView()
        view.backgroundColor = .black
        view.playerLayer.videoGravity = .resizeAspect
        view.playerLayer.player = player
        view.isAccessibilityElement = true
        view.accessibilityLabel = "Video"
        return view
    }

    func updateUIView(_ view: LayerView, context: Context) {
        if view.playerLayer.player !== player { view.playerLayer.player = player }
        if context.coordinator.readyObservation == nil {
            context.coordinator.readyObservation = view.playerLayer.observe(\.isReadyForDisplay, options: [.new]) { layer, _ in
                guard layer.isReadyForDisplay else { return }
                DispatchQueue.main.async {
                    VideoFirstFrameSignpost.end()
                }
            }
        }
        if view.playerLayer.isReadyForDisplay {
            VideoFirstFrameSignpost.end()
        }
    }

    func makeCoordinator() -> Coordinator { Coordinator() }

    final class Coordinator {
        var readyObservation: NSKeyValueObservation?
    }
}

/// Plays an animated GIF, APNG or animated WebP from bytes the app fetched. Frames are decoded
/// lazily by ImageIO through `UIImage.animatedImage`, off the main thread.
struct NativeAnimatedImageView: UIViewRepresentable {
    let image: UIImage
    let animate: Bool

    func makeUIView(context: Context) -> UIImageView {
        let view = UIImageView()
        view.contentMode = .scaleAspectFit
        view.clipsToBounds = true
        view.image = image
        return view
    }

    func updateUIView(_ view: UIImageView, context: Context) {
        if view.image !== image { view.image = image }
        if animate, image.images != nil {
            if !view.isAnimating { view.startAnimating() }
        } else if view.isAnimating {
            view.stopAnimating()
        }
    }
}

enum NativeAnimatedImageDecoder {
    private static let maxPixelCap = 800
    private static let maxFrameCount = 120
    private static let maxByteBudget = 64 * 1024 * 1024

    /// An animated `UIImage` when [data] holds more than one frame, otherwise nil.
    static func animatedImage(from data: Data, maxPixelSize: Int) -> UIImage? {
        guard let source = CGImageSourceCreateWithData(data as CFData, nil) else { return nil }
        let count = CGImageSourceGetCount(source)
        guard count > 1 else { return nil }
        let cappedPixelSize = min(maxPixelSize, maxPixelCap)
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceThumbnailMaxPixelSize: cappedPixelSize,
        ]
        guard let firstCG = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary) else {
            return nil
        }
        let firstBytes = max(1, firstCG.bytesPerRow * firstCG.height)
        let budgetFrames = max(2, maxByteBudget / firstBytes)
        let targetCount = min(count, min(maxFrameCount, budgetFrames))
        let strideStep = max(1, count / targetCount)

        var frames: [UIImage] = [UIImage(cgImage: firstCG)]
        var totalBytes = firstBytes
        var duration = frameDuration(source, 0)
        frames.reserveCapacity(targetCount)

        for index in 1..<count {
            duration += frameDuration(source, index)
            guard index % strideStep == 0, frames.count < targetCount else { continue }
            guard let cgImage = CGImageSourceCreateThumbnailAtIndex(source, index, options as CFDictionary) else {
                continue
            }
            let frameBytes = max(1, cgImage.bytesPerRow * cgImage.height)
            guard totalBytes + frameBytes <= maxByteBudget else { break }
            totalBytes += frameBytes
            frames.append(UIImage(cgImage: cgImage))
        }
        guard frames.count > 1 else { return nil }
        return UIImage.animatedImage(with: frames, duration: max(duration, 0.02 * Double(frames.count)))
    }

    private static func frameDuration(_ source: CGImageSource, _ index: Int) -> Double {
        guard let props = CGImageSourceCopyPropertiesAtIndex(source, index, nil) as? [CFString: Any] else {
            return 0.1
        }
        let dictionaries: [(CFString, CFString, CFString)] = [
            (kCGImagePropertyGIFDictionary, kCGImagePropertyGIFUnclampedDelayTime, kCGImagePropertyGIFDelayTime),
            (kCGImagePropertyPNGDictionary, kCGImagePropertyAPNGUnclampedDelayTime, kCGImagePropertyAPNGDelayTime),
            (kCGImagePropertyWebPDictionary, kCGImagePropertyWebPUnclampedDelayTime, kCGImagePropertyWebPDelayTime),
        ]
        for (dictionary, unclamped, clamped) in dictionaries {
            guard let container = props[dictionary] as? [CFString: Any] else { continue }
            let value = (container[unclamped] as? Double) ?? (container[clamped] as? Double) ?? 0
            if value > 0 { return value < 0.011 ? 0.1 : value }
        }
        return 0.1
    }
}

/// Bottom transport for the video on screen: play/pause, a seek bar with times, and loop.
struct NativeViewerTransportBar: View {
    @ObservedObject var controls: NativeViewerControls
    @ObservedObject var progress: NativePlaybackProgress
    @State private var scrubbing = false
    @State private var scrubValue: Double = 0

    var body: some View {
        HStack(spacing: 12) {
            Button {
                controls.togglePlay()
            } label: {
                Image(systemName: controls.isPlaying ? "pause.fill" : "play.fill")
                    .font(.title3)
                    .foregroundStyle(.white)
                    .frame(minWidth: 44, minHeight: 44)
                    .contentShape(Rectangle())
            }
            .accessibilityLabel(controls.isPlaying ? "Pause" : "Play")
            .hoverEffect(.highlight)

            Text(Self.time(scrubbing ? scrubValue : progress.position))
                .font(.caption.monospacedDigit())
                .foregroundStyle(.white)

            Slider(
                value: Binding(
                    get: { scrubbing ? scrubValue : min(progress.position, max(progress.duration, 0.01)) },
                    set: { newValue in
                        scrubValue = newValue
                        if !scrubbing {
                            progress.holdPositionUntil = Date().addingTimeInterval(0.4)
                            progress.position = newValue
                            controls.seek(to: newValue)
                        }
                    }
                ),
                in: 0...max(progress.duration, 0.01),
                onEditingChanged: { editing in
                    if editing {
                        if !scrubbing {
                            scrubbing = true
                            scrubValue = progress.position
                        }
                        progress.isScrubbing = true
                    } else {
                        scrubbing = false
                        progress.isScrubbing = false
                        progress.holdPositionUntil = Date().addingTimeInterval(0.4)
                        progress.position = scrubValue
                        controls.seek(to: scrubValue)
                    }
                }
            )
            .tint(.white)
            .disabled(progress.duration <= 0)
            .accessibilityLabel("Playback position")
            .accessibilityAdjustableAction { direction in
                guard progress.duration > 0 else { return }
                let step = max(1.0, progress.duration * 0.1)
                let current = scrubbing ? scrubValue : progress.position
                let target: Double
                switch direction {
                case .increment:
                    target = min(progress.duration, current + step)
                case .decrement:
                    target = max(0, current - step)
                @unknown default:
                    return
                }
                scrubbing = false
                progress.isScrubbing = false
                progress.holdPositionUntil = Date().addingTimeInterval(0.4)
                progress.position = target
                scrubValue = target
                controls.seek(to: target)
            }

            Text(Self.time(progress.duration))
                .font(.caption.monospacedDigit())
                .foregroundStyle(.white)

            Button {
                controls.loop.toggle()
            } label: {
                Image(systemName: "repeat")
                    .font(.headline)
                    .foregroundStyle(controls.loop ? Color.orange : Color.white.opacity(0.7))
                    .frame(minWidth: 44, minHeight: 44)
                    .contentShape(Rectangle())
            }
            .accessibilityLabel(controls.loop ? "Loop on" : "Loop off")
            .hoverEffect(.highlight)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 6)
        .background(Color.black.opacity(0.55))
    }

    static func time(_ seconds: Double) -> String {
        guard seconds.isFinite, seconds >= 0 else { return "0:00" }
        let total = Int(seconds.rounded(.down))
        return String(format: "%d:%02d", total / 60, total % 60)
    }
}
