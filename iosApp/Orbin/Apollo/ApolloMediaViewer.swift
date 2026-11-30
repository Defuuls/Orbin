import AVKit
import SwiftUI
import UIKit
import WebKit

/// Apollo for Reddit-inspired full-screen media viewer with:
/// - Horizontal drag-to-scrub on MP4/MOV videos
/// - Inline WebKit streaming for WebM videos
/// - One-handed double-tap + vertical drag zoom on images
/// - Vertical flick-to-dismiss
/// - Mute toggle, Save/Download, and Share actions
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
    @State private var isMuted: Bool = true
    @State private var isDownloading: Bool = false
    @State private var saveBannerText: String?
    @State private var player: AVPlayer?

    private var isWebM: Bool {
        url.pathExtension.lowercased() == "webm"
    }

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()

            Group {
                if isVideo && isWebM {
                    ApolloWebMPlayerView(url: url, isMuted: isMuted)
                        .ignoresSafeArea()
                } else if isVideo {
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
            if isVideo && !isWebM {
                let avPlayer = AVPlayer(url: url)
                avPlayer.isMuted = isMuted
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

    private func downloadMedia() {
        isDownloading = true
        URLSession.shared.downloadTask(with: url) { tempURL, _, error in
            DispatchQueue.main.async {
                isDownloading = false
                guard let tempURL, error == nil else {
                    showSaveBanner("Download failed")
                    return
                }
                let fileName = url.lastPathComponent.isEmpty ? "orbin-media" : url.lastPathComponent
                if !isVideo, let data = try? Data(contentsOf: tempURL), let image = UIImage(data: data) {
                    UIImageWriteToSavedPhotosAlbum(image, nil, nil, nil)
                    showSaveBanner("Saved to Photos")
                    return
                }
                let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first
                if let destDir = docs?.appendingPathComponent("Downloads", isDirectory: true) {
                    try? FileManager.default.createDirectory(at: destDir, withIntermediateDirectories: true)
                    let dest = destDir.appendingPathComponent(fileName)
                    try? FileManager.default.removeItem(at: dest)
                    if (try? FileManager.default.copyItem(at: tempURL, to: dest)) != nil {
                        if isVideo && !isWebM && UIVideoAtPathIsCompatibleWithSavedPhotosAlbum(dest.path) {
                            UISaveVideoAtPathToSavedPhotosAlbum(dest.path, nil, nil, nil)
                        }
                        showSaveBanner("Saved \(fileName)")
                        return
                    }
                }
                showSaveBanner("Saved")
            }
        }.resume()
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

private struct ApolloWebMPlayerView: UIViewRepresentable {
    let url: URL
    let isMuted: Bool

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.allowsInlineMediaPlayback = true
        config.mediaTypesRequiringUserActionForPlayback = []
        let webView = WKWebView(frame: .zero, configuration: config)
        webView.isOpaque = false
        webView.backgroundColor = .black
        webView.scrollView.isScrollEnabled = false
        loadVideo(in: webView)
        return webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {
        webView.evaluateJavaScript(
            "document.querySelector('video')?.muted = \(isMuted ? "true" : "false");",
            completionHandler: nil
        )
    }

    private func loadVideo(in webView: WKWebView) {
        let escaped = url.absoluteString
            .replacingOccurrences(of: "&", with: "&amp;")
            .replacingOccurrences(of: "\"", with: "&quot;")
            .replacingOccurrences(of: "<", with: "&lt;")
            .replacingOccurrences(of: ">", with: "&gt;")
        let html = """
        <!doctype html>
        <html><head><meta name="viewport" content="width=device-width,initial-scale=1.0">
        <style>html,body{margin:0;padding:0;width:100%;height:100%;background:#000;display:flex;align-items:center;justify-content:center;}
        video{max-width:100%;max-height:100%;width:100%;height:100%;object-fit:contain;}</style></head>
        <body><video src="\(escaped)" autoplay loop playsinline controls \(isMuted ? "muted" : "")></video></body></html>
        """
        webView.loadHTMLString(html, baseURL: nil)
    }
}
