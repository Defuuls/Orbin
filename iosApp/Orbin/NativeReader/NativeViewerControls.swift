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
    /// Position and duration of the video on screen, in seconds; duration 0 when unknown.
    @Published var position: Double = 0
    @Published var duration: Double = 0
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
    private var timeObserver: Any?
    private var loop = true
    var onState: ((_ playing: Bool, _ position: Double, _ duration: Double) -> Void)?
    var onFailure: (() -> Void)?
    var onEnded: (() -> Void)?

    /// [playable] is the address `NativeUiMedia.preparePlayback` cleared for the system player.
    init(playable: URL) {
        player = AVPlayer(url: playable)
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
                    self.player.playImmediately(atRate: self.rate)
                }
            } else {
                self.onEnded?()
                self.report()
            }
        }
        statusObservation = player.currentItem?.observe(\.status, options: [.new]) { [weak self] item, _ in
            if item.status == .failed {
                DispatchQueue.main.async { self?.onFailure?() }
            }
        }
        let interval = CMTime(seconds: 0.25, preferredTimescale: 600)
        timeObserver = player.addPeriodicTimeObserver(forInterval: interval, queue: .main) { [weak self] _ in
            self?.report()
        }
    }

    private var wantsPlay = false
    private var rate: Float = 1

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
            player.playImmediately(atRate: rate)
        } else {
            player.pause()
        }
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
        player.pause()
        if let timeObserver { player.removeTimeObserver(timeObserver) }
        timeObserver = nil
        if let endObserver { NotificationCenter.default.removeObserver(endObserver) }
        endObserver = nil
        statusObservation?.invalidate()
        statusObservation = nil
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
        return view
    }

    func updateUIView(_ view: LayerView, context: Context) {
        if view.playerLayer.player !== player { view.playerLayer.player = player }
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
    /// An animated `UIImage` when [data] holds more than one frame, otherwise nil.
    static func animatedImage(from data: Data, maxPixelSize: Int) -> UIImage? {
        guard let source = CGImageSourceCreateWithData(data as CFData, nil) else { return nil }
        let count = CGImageSourceGetCount(source)
        guard count > 1 else { return nil }
        var frames: [UIImage] = []
        var duration: Double = 0
        frames.reserveCapacity(count)
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceThumbnailMaxPixelSize: maxPixelSize,
        ]
        for index in 0..<count {
            guard let cgImage = CGImageSourceCreateThumbnailAtIndex(source, index, options as CFDictionary) else {
                continue
            }
            frames.append(UIImage(cgImage: cgImage))
            duration += frameDuration(source, index)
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

            Text(Self.time(scrubbing ? scrubValue : controls.position))
                .font(.caption.monospacedDigit())
                .foregroundStyle(.white)

            Slider(
                value: Binding(
                    get: { scrubbing ? scrubValue : min(controls.position, max(controls.duration, 0.01)) },
                    set: { scrubValue = $0 }
                ),
                in: 0...max(controls.duration, 0.01),
                onEditingChanged: { editing in
                    if editing {
                        scrubbing = true
                        scrubValue = controls.position
                    } else {
                        scrubbing = false
                        controls.position = scrubValue
                        controls.seek(to: scrubValue)
                    }
                }
            )
            .tint(.white)
            .disabled(controls.duration <= 0)
            .accessibilityLabel("Playback position")

            Text(Self.time(controls.duration))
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
