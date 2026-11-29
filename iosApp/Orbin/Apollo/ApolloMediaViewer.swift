import AVKit
import SwiftUI

/// Apollo for Reddit-inspired full-screen media viewer with:
/// - Horizontal drag-to-scrub on videos/GIFs
/// - One-handed double-tap + vertical drag zoom on images
/// - Vertical flick-to-dismiss
struct ApolloMediaViewer: View {
    let url: URL
    let isVideo: Bool
    let onDismiss: () -> Void

    @State private var scale: CGFloat = 1.0
    @State private var lastDoubleTapTime: Date = .distantPast
    @State private var oneHandedZoomBase: CGFloat?
    @State private var dismissOffsetY: CGFloat = 0
    @State private var scrubProgress: Double = 0
    @State private var isScrubbing: Bool = false
    @State private var player: AVPlayer?

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()

            Group {
                if isVideo {
                    VideoPlayer(player: player)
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
                    AsyncImage(url: url) { image in
                        image
                            .resizable()
                            .scaledToFit()
                            .scaleEffect(scale)
                    } placeholder: {
                        ProgressView().tint(.white)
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
                HStack {
                    Button(action: onDismiss) {
                        Image(systemName: "xmark")
                            .font(.headline)
                            .foregroundStyle(.white)
                            .padding(10)
                            .background(Circle().fill(.ultraThinMaterial))
                    }
                    Spacer()
                }
                .padding()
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
            if isVideo {
                let avPlayer = AVPlayer(url: url)
                avPlayer.isMuted = true
                avPlayer.play()
                player = avPlayer
            }
        }
        .onDisappear {
            player?.pause()
            player = nil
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
