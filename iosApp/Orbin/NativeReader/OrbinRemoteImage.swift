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

/// A remote image loaded through Orbin's own client (`NativeUiMedia.loadImage`), never through
/// `URLSession` or `AsyncImage` here: the app's client is what keeps its identification and
/// request rules. `scripts/validate_repo.py` refuses those APIs in the Swift sources.
struct OrbinRemoteImage<Content: View>: View {
    let url: URL
    var maxPixelSize: Int = 1600
    @ViewBuilder let content: (OrbinImagePhase) -> Content

    @StateObject private var loader: OrbinImageLoader

    init(
        url: URL,
        maxPixelSize: Int = 1600,
        @ViewBuilder content: @escaping (OrbinImagePhase) -> Content
    ) {
        self.url = url
        self.maxPixelSize = maxPixelSize
        self.content = content
        _loader = StateObject(wrappedValue: OrbinImageLoader(url: url, maxPixelSize: maxPixelSize))
    }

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
        var isCancelled = false
        var waiters: [UUID: (UIImage?) -> Void] = [:]
    }

    private static let inFlightLock = NSLock()
    private static var inFlight: [RequestKey: InFlight] = [:]

    private var waiterId: UUID?
    private var currentKey: RequestKey?
    private var cachedImageRef: UIImage?

    init(url: URL? = nil, maxPixelSize: Int = 1600) {
        if let url, let cached = Self.cachedImage(for: url, maxPixelSize: maxPixelSize) {
            self.loadedURL = url
            self.currentKey = RequestKey(url: url, maxPixelSize: maxPixelSize)
            self.cachedImageRef = cached
            self.phase = .success(Image(uiImage: cached))
        }
    }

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
            if case .success = phase, loadedURL == url, cachedImageRef === cached {
                return
            }
            loadedURL = url
            cachedImageRef = cached
            phase = .success(Image(uiImage: cached))
            return
        }
        loadedURL = nil
        cachedImageRef = nil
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
                self.cachedImageRef = image
                self.phase = .success(Image(uiImage: image))
            } else {
                self.cachedImageRef = nil
                self.phase = .failure
            }
        }
        Self.inFlightLock.unlock()

        guard shouldStart else { return }
        let task = NativeUiMedia.shared.loadImage(url: url.absoluteString) { data in
            guard let data else {
                DispatchQueue.main.async {
                    Self.inFlightLock.lock()
                    let waiters: Dictionary<UUID, (UIImage?) -> Void>.Values?
                    if Self.inFlight[key] === entry {
                        waiters = Self.inFlight.removeValue(forKey: key)?.waiters.values
                    } else {
                        waiters = nil
                    }
                    Self.inFlightLock.unlock()
                    waiters?.forEach { $0(nil) }
                }
                return
            }
            Self.decodeQueue.async {
                let ready = Self.decodeAndDownsample(data: data, maxPixelSize: maxPixelSize)
                if let ready {
                    let cost = Int(ready.size.width * ready.size.height * ready.scale * ready.scale * 4)
                    Self.cache.setObject(
                        ready,
                        forKey: Self.cacheKey(for: url, maxPixelSize: maxPixelSize),
                        cost: max(cost, 1)
                    )
                }
                DispatchQueue.main.async {
                    Self.inFlightLock.lock()
                    let waiters: Dictionary<UUID, (UIImage?) -> Void>.Values?
                    if Self.inFlight[key] === entry {
                        waiters = Self.inFlight.removeValue(forKey: key)?.waiters.values
                    } else {
                        waiters = nil
                    }
                    Self.inFlightLock.unlock()
                    waiters?.forEach { $0(ready) }
                }
            }
        }
        Self.inFlightLock.lock()
        let shouldCancel = entry.isCancelled
        if !shouldCancel {
            entry.task = task
        }
        Self.inFlightLock.unlock()
        if shouldCancel {
            task.cancel()
        }
    }

    private static func decodeAndDownsample(data: Data, maxPixelSize: Int) -> UIImage? {
        let options: [CFString: Any] = [kCGImageSourceShouldCache: false]
        guard let source = CGImageSourceCreateWithData(data as CFData, options as CFDictionary) else {
            return UIImage(data: data)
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
        let decodeOptions: [CFString: Any] = [
            kCGImageSourceShouldCacheImmediately: true,
        ]
        if let cgImage = CGImageSourceCreateImageAtIndex(source, 0, decodeOptions as CFDictionary) {
            return UIImage(cgImage: cgImage)
        }
        return UIImage(data: data)
    }

    func cancel() {
        Self.inFlightLock.lock()
        if let key = currentKey, let id = waiterId, let entry = Self.inFlight[key] {
            entry.waiters.removeValue(forKey: id)
            if entry.waiters.isEmpty {
                entry.isCancelled = true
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
