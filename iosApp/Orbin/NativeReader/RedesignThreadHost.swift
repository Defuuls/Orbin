import OrbinKit
import SwiftUI

/// The shared Thread screen. Shown only when `redesignThreadEnabled()` is true, which stays false.
struct RedesignThreadHost: View {
    let providerId: String
    let boardCode: String
    let threadId: Int64
    let title: String
    @Environment(\.dismiss) private var dismiss
    @State private var presented: RedesignPresentedMedia?

    var body: some View {
        RedesignThreadController(
            providerId: providerId,
            boardCode: boardCode,
            threadId: threadId,
            title: title,
            onOpen: { index, postId, url, files in
                presented = RedesignPresentedMedia(
                    items: files.compactMap { file in
                        guard let parsed = URL(string: file.url) else { return nil }
                        let kind = NativeViewerPlaybackKt.nativeViewerMediaKind(
                            url: file.url,
                            isVideo: file.video,
                            isAnimated: file.animated
                        )
                        return NativeMediaItem(
                            id: "\(file.postId)-\(file.url)",
                            url: parsed,
                            isVideo: file.video || kind == "WEBM" || kind == "AUDIO",
                            kind: kind,
                            isSpoiler: file.spoiler,
                            postId: file.postId
                        )
                    },
                    initialIndex: Int(index),
                    fallbackPost: postId,
                    fallbackUrl: url
                )
            },
            onClose: { dismiss() }
        )
        .fullScreenCover(item: $presented) { media in
            NativeMediaViewer(
                items: media.items.isEmpty ? media.fallback : media.items,
                initialIndex: media.items.isEmpty ? 0 : min(media.initialIndex, max(media.items.count - 1, 0)),
                providerId: providerId,
                boardCode: boardCode,
                threadId: threadId
            ) {
                presented = nil
            }
        }
    }
}

private struct RedesignThreadController: UIViewControllerRepresentable {
    let providerId: String
    let boardCode: String
    let threadId: Int64
    let title: String
    let onOpen: (Int32, Int64, String, [ThreadViewerFile]) -> Void
    let onClose: () -> Void

    func makeUIViewController(context: Context) -> UIViewController {
        RedesignThreadKt.redesignThreadController(
            provider: providerId,
            board: boardCode,
            thread: threadId,
            title: title,
            onOpenViewer: onOpen,
            onClose: onClose
        )
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

private struct RedesignPresentedMedia: Identifiable {
    let id = UUID()
    let items: [NativeMediaItem]
    let initialIndex: Int
    let fallbackPost: Int64
    let fallbackUrl: String

    var fallback: [NativeMediaItem] {
        guard let parsed = URL(string: fallbackUrl) else { return [] }
        return [
            NativeMediaItem(
                id: fallbackUrl,
                url: parsed,
                isVideo: false,
                postId: fallbackPost
            )
        ]
    }
}
