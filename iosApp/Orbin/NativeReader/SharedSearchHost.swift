import OrbinKit
import SwiftUI
import UIKit

/// The shared search screen. The destination flag is off, so the host keeps the existing search.
struct SharedSearchRepresentable: UIViewControllerRepresentable {
    var onOpenThread: (String, String, Int64, String) -> Void

    func makeUIViewController(context: Context) -> UIViewController {
        SearchDestinationKt.searchViewController { provider, board, thread, title in
            onOpenThread(provider, board, thread.int64Value, title)
        }
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct SharedSearchHost: View {
    var commentTheme: NativeCommentTheme
    @State private var opened: OpenedSearchThread?

    var body: some View {
        SharedSearchRepresentable { provider, board, thread, title in
            opened = OpenedSearchThread(provider: provider, board: board, thread: thread, title: title)
        }
        .navigationTitle("Search")
        .background(openLink)
    }

    private var openLink: some View {
        NavigationLink(
            destination: Group {
                if let opened {
                    NativeThreadView(
                        providerId: opened.provider,
                        boardCode: opened.board,
                        threadId: opened.thread,
                        threadTitle: opened.title,
                        commentTheme: commentTheme
                    )
                }
            },
            isActive: Binding(get: { opened != nil }, set: { if !$0 { opened = nil } })
        ) {
            EmptyView()
        }
    }
}

private struct OpenedSearchThread: Identifiable, Hashable {
    let provider: String
    let board: String
    let thread: Int64
    let title: String
    var id: String { "\(provider)/\(board)/\(thread)" }
}
