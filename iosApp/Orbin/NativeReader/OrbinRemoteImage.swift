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
    @ViewBuilder let content: (OrbinImagePhase) -> Content

    @StateObject private var loader = OrbinImageLoader()

    var body: some View {
        content(loader.phase)
            .onAppear { loader.load(url) }
            .onChange(of: url) { newValue in loader.load(newValue) }
            .onDisappear { loader.cancel() }
    }
}

/// Loads one image at a time, coalesces duplicate in-flight requests, downsamples off the main
/// thread, and keeps recent images in a bounded memory cache.
final class OrbinImageLoader: ObservableObject {
    @Published private(set) var phase: OrbinImagePhase = .empty

    private static let cache: NSCache<NSURL, UIImage> = {
        let cache = NSCache<NSURL, UIImage>()
        cache.countLimit = 120
        cache.totalCostLimit = 64 * 1024 * 1024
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

    private final class InFlight {
        var task: NativeUiTask?
        var waiters: [UUID: (UIImage?) -> Void] = [:]
    }

    private static var inFlight: [URL: InFlight] = [:]
    private static let maxDecodedPixels = 1600

    private var waiterId: UUID?
    private var current: URL?

    func load(_ url: URL) {
        guard url != current else { return }
        cancel()
        current = url
        if let cached = Self.cache.object(forKey: url as NSURL) {
            phase = .success(Image(uiImage: cached))
            return
        }
        phase = .empty
        let id = UUID()
        waiterId = id
        let entry: InFlight
        let shouldStart: Bool
        if let existing = Self.inFlight[url] {
            entry = existing
            shouldStart = false
        } else {
            entry = InFlight()
            Self.inFlight[url] = entry
            shouldStart = true
        }
        entry.waiters[id] = { [weak self] image in
            guard let self, self.current == url else { return }
            if let image {
                self.phase = .success(Image(uiImage: image))
            } else {
                self.phase = .failure
            }
        }
        guard shouldStart else { return }
        entry.task = NativeUiMedia.shared.loadImage(url: url.absoluteString) { data in
            guard let data else {
                let waiters = Self.inFlight.removeValue(forKey: url)?.waiters.values
                waiters?.forEach { $0(nil) }
                return
            }
            Self.decodeQueue.async {
                let ready = Self.decodeAndDownsample(data: data)
                let cost = ready.map { Int($0.size.width * $0.size.height * $0.scale * $0.scale * 4) } ?? 0
                DispatchQueue.main.async {
                    if let ready {
                        Self.cache.setObject(ready, forKey: url as NSURL, cost: max(cost, 1))
                    }
                    let waiters = Self.inFlight.removeValue(forKey: url)?.waiters.values
                    waiters?.forEach { $0(ready) }
                }
            }
        }
    }

    private static func decodeAndDownsample(data: Data) -> UIImage? {
        let options: [CFString: Any] = [kCGImageSourceShouldCache: false]
        if let source = CGImageSourceCreateWithData(data as CFData, options as CFDictionary),
           let props = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any],
           let width = props[kCGImagePropertyPixelWidth] as? Int,
           let height = props[kCGImagePropertyPixelHeight] as? Int,
           max(width, height) > maxDecodedPixels {
            let thumbOptions: [CFString: Any] = [
                kCGImageSourceCreateThumbnailFromImageAlways: true,
                kCGImageSourceShouldCacheImmediately: true,
                kCGImageSourceCreateThumbnailWithTransform: true,
                kCGImageSourceThumbnailMaxPixelSize: maxDecodedPixels,
            ]
            if let cgImage = CGImageSourceCreateThumbnailAtIndex(source, 0, thumbOptions as CFDictionary) {
                return UIImage(cgImage: cgImage)
            }
        }
        guard let decoded = UIImage(data: data) else { return nil }
        return decoded.preparingForDisplay() ?? decoded
    }

    func cancel() {
        if let url = current, let id = waiterId, let entry = Self.inFlight[url] {
            entry.waiters.removeValue(forKey: id)
            if entry.waiters.isEmpty {
                entry.task?.cancel()
                Self.inFlight.removeValue(forKey: url)
            }
        }
        waiterId = nil
        current = nil
    }

    deinit {
        cancel()
    }
}
