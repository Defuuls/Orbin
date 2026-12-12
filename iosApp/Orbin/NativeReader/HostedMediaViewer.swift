import OrbinKit
import SwiftUI

/// The shared media viewer when its flag is on, and the current viewer otherwise.
/// The flag stays off, so this is the current viewer until that flag changes.
struct HostedMediaViewer: View {
    let items: [NativeMediaItem]
    let initialIndex: Int
    let providerId: String
    let boardCode: String
    let threadId: Int64
    let onDismiss: () -> Void
    @State private var playingURL: URL?
    @State private var confirmSaveURL: String?

    init(
        items: [NativeMediaItem],
        initialIndex: Int = 0,
        providerId: String,
        boardCode: String,
        threadId: Int64,
        onDismiss: @escaping () -> Void
    ) {
        self.items = items
        self.initialIndex = initialIndex
        self.providerId = providerId
        self.boardCode = boardCode
        self.threadId = threadId
        self.onDismiss = onDismiss
    }

    var body: some View {
        if MediaViewerFlagsKt.mediaViewerEnabled() {
            SharedMediaViewerRepresentable(
                providerId: providerId,
                boardCode: boardCode,
                threadId: threadId,
                index: initialIndex,
                items: items,
                onClose: onDismiss,
                onPlay: { playingURL = URL(string: $0) },
                onConfirmSave: { confirmSaveURL = $0 }
            )
            .alert("Ask before saving to Photos", isPresented: Binding(
                get: { confirmSaveURL != nil },
                set: { if !$0 { confirmSaveURL = nil } }
            )) {
                Button("Download") {
                    if let url = confirmSaveURL {
                        NativeUiMedia.shared.save(
                            providerId: providerId,
                            boardCode: boardCode,
                            threadId: threadId,
                            sourceUrl: url,
                            confirmed: true
                        ) { _ in }
                    }
                    confirmSaveURL = nil
                }
                Button("Cancel", role: .cancel) { confirmSaveURL = nil }
            }
            .fullScreenCover(
                isPresented: Binding(
                    get: { playingURL != nil },
                    set: { if !$0 { playingURL = nil } }
                )
            ) {
                if let url = playingURL {
                    NativeMediaViewer(
                        items: [
                            NativeMediaItem(id: url.absoluteString, url: url, isVideo: true)
                        ],
                        providerId: providerId,
                        boardCode: boardCode,
                        threadId: threadId,
                        onDismiss: { playingURL = nil }
                    )
                }
            }
        } else {
            NativeMediaViewer(
                items: items,
                initialIndex: initialIndex,
                providerId: providerId,
                boardCode: boardCode,
                threadId: threadId,
                onDismiss: onDismiss
            )
        }
    }
}

private struct SharedMediaViewerRepresentable: UIViewControllerRepresentable {
    let providerId: String
    let boardCode: String
    let threadId: Int64
    let index: Int
    let items: [NativeMediaItem]
    let onClose: () -> Void
    let onPlay: (String) -> Void
    let onConfirmSave: (String) -> Void

    func makeUIViewController(context: Context) -> UIViewController {
        let pages = items.map { item in
            IosThreadViewerFile(
                postId: item.postId,
                url: item.url.absoluteString,
                video: item.isVideo && item.kind != "AUDIO",
                animated: item.kind == "ANIMATED_IMAGE",
                spoiler: item.isSpoiler,
                audio: item.kind == "AUDIO",
                key: item.fileKey,
                thumbnail: item.thumbnail
            )
        }
        return MediaViewerHostKt.sharedMediaViewerController(
            provider: providerId,
            board: boardCode,
            thread: threadId,
            index: Int32(index),
            files: pages,
            onClose: onClose,
            onPlay: onPlay,
            onConfirmSave: onConfirmSave
        ) ?? UIViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
