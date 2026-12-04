import ImageIO
import OrbinKit
import SwiftUI
import UIKit

/// The stages of a remote image, in the shape of `AsyncImagePhase` so call sites read the same.
enum OrbinImagePhase {
    case empty
    case success(Image)
    case failure
}

/// Renders a `UIImage` (including animated GIFs with `.images`) inside a `UIImageView`.
struct OrbinAnimatedImageView: UIViewRepresentable {
    let image: UIImage

    func makeUIView(context: Context) -> UIImageView {
        let view = UIImageView()
        view.contentMode = .scaleAspectFit
        view.clipsToBounds = true
        view.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        view.setContentCompressionResistancePriority(.defaultLow, for: .vertical)
        view.image = image
        if image.images != nil { view.startAnimating() }
        return view
    }

    func updateUIView(_ uiView: UIImageView, context: Context) {
        if uiView.image !== image {
            uiView.image = image
            if image.images != nil { uiView.startAnimating() }
        }
    }
}

/// Remote image view that renders animated GIFs via `OrbinAnimatedImageView` and static images via `Image`.
struct OrbinRemoteMediaImage<FailureView: View, LoadingView: View>: View {
    let url: URL
    var maxPixelSize: Int = 1600
    @ViewBuilder let failureView: () -> FailureView
    @ViewBuilder let loadingView: () -> LoadingView

    @StateObject private var loader = OrbinImageLoader()

    var body: some View {
        Group {
            if let uiImage = loader.loadedUIImage ?? OrbinImageLoader.cachedImage(for: url, maxPixelSize: maxPixelSize) {
                if uiImage.images != nil {
                    OrbinAnimatedImageView(image: uiImage)
                } else {
                    Image(uiImage: uiImage)
                        .resizable()
                        .scaledToFit()
                }
            } else if case .failure = loader.phase {
                failureView()
            } else {
                loadingView()
            }
        }
        .onAppear { loader.load(url, maxPixelSize: maxPixelSize) }
        .onChange(of: url) { newValue in loader.load(newValue, maxPixelSize: maxPixelSize) }
        .onDisappear { loader.cancel() }
    }
}

/// A remote image loaded through Orbin's own client (`NativeUiMedia.loadImage`), never through
/// `URLSession` or `AsyncImage` here: the app's client is what keeps its identification and
/// request rules. `scripts/validate_repo.py` refuses those APIs in the Swift sources.
struct OrbinRemoteImage<Content: View>: View {
    let url: URL
    var maxPixelSize: Int = 1600
    @ViewBuilder let content: (OrbinImagePhase) -> Content

    @StateObject private var loader = OrbinImageLoader()

    var body: some View {
        let phase: OrbinImagePhase = {
            if case .success = loader.phase, loader.loadedURL == url {
                return loader.phase
            }
            if let cached = OrbinImageLoader.cachedImage(for: url, maxPixelSize: maxPixelSize) {
                return .success(Image(uiImage: cached))
            }
            return loader.phase
        }()
        content(phase)
            .onAppear { loader.load(url, maxPixelSize: maxPixelSize) }
            .onChange(of: url) { newValue in loader.load(newValue, maxPixelSize: maxPixelSize) }
            .onDisappear { loader.cancel() }
    }
}

/// Loads one image at a time, coalesces duplicate in-flight requests, downsamples off the main
/// thread, and keeps recent images in a bounded memory cache.
final class OrbinImageLoader: ObservableObject {
    @Published private(set) var phase: OrbinImagePhase = .empty
    @Published private(set) var loadedUIImage: UIImage?
    private(set) var loadedURL: URL?

    private static let cache: NSCache<NSString, UIImage> = {
        let cache = NSCache<NSString, UIImage>()
        cache.countLimit = 250
        cache.totalCostLimit = 128 * 1024 * 1024
        NotificationCenter.default.addObserver(
            forName: NSNotification.Name("OrbinClearNativeCaches"),
            object: nil,
            queue: .main
        ) { _ in
            cache.removeAllObjects()
        }
        return cache
    }()

    private static let decodeQueue = DispatchQueue(
        label: "com.orbin.image.decode",
        qos: .userInitiated,
        attributes: .concurrent
    )

    private struct RequestKey: Hashable {
        let url: URL
        let maxPixelSize: Int
    }

    private final class InFlight {
        var task: NativeUiTask?
        var waiters: [UUID: (UIImage?) -> Void] = [:]
    }

    private static let inFlightLock = NSLock()
    private static var inFlight: [RequestKey: InFlight] = [:]

    private var waiterId: UUID?
    private var currentKey: RequestKey?

    static func cachedImage(for url: URL, maxPixelSize: Int) -> UIImage? {
        cache.object(forKey: cacheKey(for: url, maxPixelSize: maxPixelSize))
    }

    private static func cacheKey(for url: URL, maxPixelSize: Int) -> NSString {
        "\(url.absoluteString)#\(maxPixelSize)" as NSString
    }

    func load(_ url: URL, maxPixelSize: Int = 1600) {
        let key = RequestKey(url: url, maxPixelSize: maxPixelSize)
        guard key != currentKey else { return }
        cancel()
        currentKey = key
        if let cached = Self.cachedImage(for: url, maxPixelSize: maxPixelSize) {
            loadedURL = url
            loadedUIImage = cached
            phase = .success(Image(uiImage: cached))
            return
        }
        loadedURL = nil
        loadedUIImage = nil
        phase = .empty
        let id = UUID()
        waiterId = id

        Self.inFlightLock.lock()
        let entry: InFlight
        let shouldStart: Bool
        if let existing = Self.inFlight[key] {
            entry = existing
            shouldStart = false
        } else {
            entry = InFlight()
            Self.inFlight[key] = entry
            shouldStart = true
        }
        entry.waiters[id] = { [weak self] image in
            guard let self, self.currentKey == key else { return }
            if let image {
                self.loadedURL = url
                self.loadedUIImage = image
                self.phase = .success(Image(uiImage: image))
            } else {
                self.loadedUIImage = nil
                self.phase = .failure
            }
        }
        Self.inFlightLock.unlock()

        guard shouldStart else { return }
        let task = NativeUiMedia.shared.loadImage(url: url.absoluteString) { data in
            guard let data else {
                DispatchQueue.main.async {
                    Self.inFlightLock.lock()
                    let waiters = Self.inFlight.removeValue(forKey: key)?.waiters.values
                    Self.inFlightLock.unlock()
                    waiters?.forEach { $0(nil) }
                }
                return
            }
            Self.decodeQueue.async {
                let ready = Self.decodeAndDownsample(data: data, maxPixelSize: maxPixelSize)
                let cost = ready.map { Int($0.size.width * $0.size.height * $0.scale * $0.scale * 4) } ?? 0
                DispatchQueue.main.async {
                    if let ready {
                        Self.cache.setObject(
                            ready,
                            forKey: Self.cacheKey(for: url, maxPixelSize: maxPixelSize),
                            cost: max(cost, 1)
                        )
                    }
                    Self.inFlightLock.lock()
                    let waiters = Self.inFlight.removeValue(forKey: key)?.waiters.values
                    Self.inFlightLock.unlock()
                    waiters?.forEach { $0(ready) }
                }
            }
        }
        Self.inFlightLock.lock()
        entry.task = task
        Self.inFlightLock.unlock()
    }

    private static func decodeAndDownsample(data: Data, maxPixelSize: Int) -> UIImage? {
        let options: [CFString: Any] = [kCGImageSourceShouldCache: false]
        guard let source = CGImageSourceCreateWithData(data as CFData, options as CFDictionary) else {
            guard let decoded = UIImage(data: data) else { return nil }
            return decoded.preparingForDisplay() ?? decoded
        }
        let frameCount = CGImageSourceGetCount(source)
        if frameCount > 1 {
            return decodeAnimatedImage(source: source, frameCount: frameCount, maxPixelSize: maxPixelSize)
        }
        if let props = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any],
           let width = props[kCGImagePropertyPixelWidth] as? Int,
           let height = props[kCGImagePropertyPixelHeight] as? Int,
           max(width, height) > maxPixelSize {
            let thumbOptions: [CFString: Any] = [
                kCGImageSourceCreateThumbnailFromImageAlways: true,
                kCGImageSourceShouldCacheImmediately: true,
                kCGImageSourceCreateThumbnailWithTransform: true,
                kCGImageSourceThumbnailMaxPixelSize: maxPixelSize,
            ]
            if let cgImage = CGImageSourceCreateThumbnailAtIndex(source, 0, thumbOptions as CFDictionary) {
                return UIImage(cgImage: cgImage)
            }
        }
        guard let decoded = UIImage(data: data) else { return nil }
        return decoded.preparingForDisplay() ?? decoded
    }

    private static func decodeAnimatedImage(
        source: CGImageSource,
        frameCount: Int,
        maxPixelSize: Int
    ) -> UIImage? {
        let maxFrames = min(frameCount, 180)
        var frames: [UIImage] = []
        frames.reserveCapacity(maxFrames)
        var totalDuration: TimeInterval = 0
        let thumbOptions: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceShouldCacheImmediately: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceThumbnailMaxPixelSize: maxPixelSize,
        ]
        for index in 0..<maxFrames {
            let cgImage = CGImageSourceCreateThumbnailAtIndex(source, index, thumbOptions as CFDictionary)
                ?? CGImageSourceCreateImageAtIndex(source, index, nil)
            guard let cgImage else { continue }
            frames.append(UIImage(cgImage: cgImage))
            totalDuration += frameDelay(source: source, index: index)
        }
        guard !frames.isEmpty else { return nil }
        if frames.count == 1 { return frames[0] }
        return UIImage.animatedImage(with: frames, duration: max(totalDuration, 0.1))
    }

    private static func frameDelay(source: CGImageSource, index: Int) -> TimeInterval {
        guard let props = CGImageSourceCopyPropertiesAtIndex(source, index, nil) as? [CFString: Any] else {
            return 0.1
        }
        let gifDict = props[kCGImagePropertyGIFDictionary] as? [CFString: Any]
        let webpDict = props[kCGImagePropertyWebPDictionary] as? [CFString: Any]
        let unclamped = (gifDict?[kCGImagePropertyGIFUnclampedDelayTime] as? Double)
            ?? (webpDict?[kCGImagePropertyWebPUnclampedDelayTime] as? Double)
        let clamped = (gifDict?[kCGImagePropertyGIFDelayTime] as? Double)
            ?? (webpDict?[kCGImagePropertyWebPDelayTime] as? Double)
        let delay = unclamped ?? clamped ?? 0.1
        return delay < 0.02 ? 0.1 : delay
    }

    func cancel() {
        Self.inFlightLock.lock()
        if let key = currentKey, let id = waiterId, let entry = Self.inFlight[key] {
            entry.waiters.removeValue(forKey: id)
            if entry.waiters.isEmpty {
                let task = entry.task
                Self.inFlight.removeValue(forKey: key)
                Self.inFlightLock.unlock()
                task?.cancel()
                waiterId = nil
                currentKey = nil
                return
            }
        }
        Self.inFlightLock.unlock()
        waiterId = nil
        currentKey = nil
    }

    deinit {
        cancel()
    }
}
