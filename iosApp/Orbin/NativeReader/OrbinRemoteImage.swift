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

/// Loads one image at a time and keeps recent ones in memory, so scrolling back is instant.
final class OrbinImageLoader: ObservableObject {
    @Published private(set) var phase: OrbinImagePhase = .empty

    private static let cache: NSCache<NSURL, UIImage> = {
        let cache = NSCache<NSURL, UIImage>()
        cache.countLimit = 120
        NotificationCenter.default.addObserver(
            forName: NSNotification.Name("OrbinClearNativeCaches"),
            object: nil,
            queue: .main
        ) { _ in
            cache.removeAllObjects()
        }
        return cache
    }()

    private var task: NativeUiTask?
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
        task = NativeUiMedia.shared.loadImage(url: url.absoluteString) { [weak self] data in
            guard let self, self.current == url else { return }
            if let data, let image = UIImage(data: data) {
                Self.cache.setObject(image, forKey: url as NSURL)
                self.phase = .success(Image(uiImage: image))
            } else {
                self.phase = .failure
            }
        }
    }

    func cancel() {
        task?.cancel()
        task = nil
        current = nil
    }

    deinit {
        task?.cancel()
    }
}
