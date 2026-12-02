import OrbinKit
import SwiftUI
import UIKit

struct NativeCommentTheme: Identifiable, Hashable {
    let id: String
    let name: String
    let barColors: [Color]

    static let rainbow = NativeCommentTheme(
        id: "rainbow",
        name: "Rainbow",
        barColors: [.red, .orange, .yellow, .green, .blue, .purple]
    )

    static let ocean = NativeCommentTheme(
        id: "ocean",
        name: "Ocean",
        barColors: [.cyan, .teal, .blue, .indigo]
    )

    static let forest = NativeCommentTheme(
        id: "forest",
        name: "Forest",
        barColors: [.green, .mint, .teal, .brown]
    )

    static let monochrome = NativeCommentTheme(
        id: "monochrome",
        name: "Monochrome",
        barColors: [.secondary, .gray.opacity(0.6), .primary.opacity(0.4)]
    )
}

struct NativePostNode: Identifiable {
    let id: Int64
    let author: String
    let isOP: Bool
    let timeLabel: String
    let body: String
    var richBody: AttributedString = AttributedString()
    let depth: Int
    let isUnread: Bool
    let mediaUrl: String?
    let isVideo: Bool
    var thumbnailUrl: String? = nil
    var collapsedChildCount: Int = 0
}

private struct NativePresentedMedia: Identifiable {
    let id = UUID()
    let items: [NativeMediaItem]
    let initialIndex: Int
}

private final class NativeThreadScrollTracker {
    var onScreenPostIds: Set<Int64> = []
    var jumpCursor: Int64?
}

/// Native SwiftUI thread view with live `OrbinKit` loading,
/// themed vertical indent bars, tap/swipe-to-collapse, Jump button, Select Mode, and media viewer.
struct NativeThreadView: View {
    let providerId: String
    let boardCode: String
    let threadId: Int64
    let threadTitle: String
    /// The thread's page on its site, for sharing and copying post links.
    var webUrl: String? = nil
    @State var posts: [NativePostNode] = []
    @State var commentTheme: NativeCommentTheme = .rainbow
    @State private var collapsedPostIds: Set<Int64> = []
    @State private var selectedTextForCopy: String?
    @State private var presentedMedia: NativePresentedMedia?
    @State private var scrollTracker = NativeThreadScrollTracker()
    @State private var hiddenPostIds: Set<Int64> = []
    @State private var inThreadSearch: String = ""
    @State private var previewQuotedPost: NativePostNode?
    @Environment(\.dismiss) private var dismiss

    private var visiblePosts: [(post: NativePostNode, hiddenChildren: Int)] {
        var result: [(NativePostNode, Int)] = []
        var skipDepth: Int?
        var hiddenCount = 0
        var lastParentIndex: Int?

        let sourcePosts = inThreadSearch.isEmpty ? posts : posts.filter {
            $0.body.localizedCaseInsensitiveContains(inThreadSearch) ||
                $0.author.localizedCaseInsensitiveContains(inThreadSearch)
        }

        for post in sourcePosts where !hiddenPostIds.contains(post.id) {
            if let threshold = skipDepth {
                if post.depth > threshold {
                    hiddenCount += 1
                    continue
                } else {
                    if let parentIdx = lastParentIndex {
                        result[parentIdx].1 = hiddenCount
                    }
                    skipDepth = nil
                    hiddenCount = 0
                }
            }

            result.append((post, 0))
            if collapsedPostIds.contains(post.id) {
                skipDepth = post.depth
                hiddenCount = 0
                lastParentIndex = result.count - 1
            }
        }
        if skipDepth != nil, let parentIdx = lastParentIndex {
            result[parentIdx].1 = hiddenCount
        }
        return result
    }

    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            ScrollViewReader { proxy in
                List {
                    let unreadReplies = posts.filter { $0.isUnread && !$0.isOP }
                    if !unreadReplies.isEmpty && inThreadSearch.isEmpty {
                        Section {
                            Button {
                                if let firstUnread = unreadReplies.first {
                                    scrollTracker.jumpCursor = firstUnread.id
                                    withAnimation { proxy.scrollTo(firstUnread.id, anchor: .top) }
                                }
                            } label: {
                                HStack {
                                    Image(systemName: "sparkles")
                                        .foregroundStyle(.orange)
                                    Text("\(unreadReplies.count) new \(unreadReplies.count == 1 ? "reply" : "replies")")
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(.primary)
                                    Spacer()
                                    Text("Jump to first")
                                        .font(.caption.weight(.medium))
                                        .foregroundStyle(Color.accentColor)
                                }
                                .padding(.vertical, 4)
                            }
                        }
                    }

                    ForEach(visiblePosts, id: \.post.id) { entry in
                        NativePostRow(
                            post: entry.post,
                            hiddenChildren: entry.hiddenChildren,
                            theme: commentTheme,
                            onToggleCollapse: { toggleCollapse(postId: entry.post.id) },
                            onSelectText: { selectedTextForCopy = entry.post.body },
                            onOpenMedia: { url, isVideo in
                                openMedia(url: url, isVideo: isVideo)
                            }
                        )
                        .id(entry.post.id)
                        .onAppear { scrollTracker.onScreenPostIds.insert(entry.post.id) }
                        .onDisappear { scrollTracker.onScreenPostIds.remove(entry.post.id) }
                        .listRowInsets(EdgeInsets(top: 6, leading: 12, bottom: 6, trailing: 12))
                        .modifier(NativeRowSwipe(isReply: !entry.post.isOP, inThread: true) {
                            perform($0.name, on: entry.post)
                        })
                        .contextMenu {
                            NativeContextMenuItems(isReply: !entry.post.isOP, hasMedia: entry.post.mediaUrl != nil) {
                                perform($0.name, on: entry.post)
                            }
                        } preview: {
                            NativeReplyPreview(post: entry.post)
                        }
                    }
                }
                .listStyle(.plain)
                .nativeStatusBarReturn()
                .environment(\.openURL, OpenURLAction { url in
                    if url.scheme == NativeRichBody.quoteScheme, let target = Int64(url.host ?? "") {
                        if let found = posts.first(where: { $0.id == target }) {
                            previewQuotedPost = found
                        } else if posts.contains(where: { $0.id == target }) {
                            withAnimation { proxy.scrollTo(target, anchor: .top) }
                        }
                        return .handled
                    }
                    if url.scheme == "http" || url.scheme == "https" {
                        // Web links follow the app's link rule in Kotlin; nothing reaches the system here.
                        NativeUiLinks.shared.open(url: url.absoluteString)
                        return .handled
                    }
                    return .discarded
                })

                NativeJumpButton(
                    onNext: {
                        if let next = nextTopLevelPostId() {
                            scrollTracker.jumpCursor = next
                            NativeReaderBridge.shared.triggerShortSwipeHaptic()
                            withAnimation {
                                proxy.scrollTo(next, anchor: .top)
                            }
                        }
                    },
                    onPrevious: {
                        if let prev = previousTopLevelPostId() {
                            scrollTracker.jumpCursor = prev
                            NativeReaderBridge.shared.triggerLongSwipeHaptic()
                            withAnimation {
                                proxy.scrollTo(prev, anchor: .top)
                            }
                        }
                    }
                )
            }
        }
        .nativeSwipeAnywhereBack(dismiss)
        .navigationTitle(threadTitle)
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            if posts.isEmpty && threadId > 0 {
                NativeReaderController.shared.loadThread(
                    providerId: providerId,
                    boardCode: boardCode,
                    threadId: threadId
                ) { records in
                    DispatchQueue.global(qos: .userInitiated).async {
                        let mapped = records.map { record in
                            NativePostNode(
                                id: record.id,
                                author: record.author,
                                isOP: record.isOP,
                                timeLabel: record.timeLabel,
                                body: record.body,
                                richBody: NativeRichBody.attributed(record.body, spans: record.bodySpans),
                                depth: Int(record.depth),
                                isUnread: record.isUnread,
                                mediaUrl: record.mediaUrl,
                                isVideo: record.isVideo,
                                thumbnailUrl: record.thumbnailUrl
                            )
                        }
                        DispatchQueue.main.async {
                            posts = mapped
                        }
                    }
                }
            }
        }
        .fullScreenCover(item: $presentedMedia) { media in
            NativeMediaViewer(
                items: media.items,
                initialIndex: media.initialIndex,
                providerId: providerId,
                boardCode: boardCode,
                threadId: threadId
            ) {
                presentedMedia = nil
            }
        }
        .sheet(isPresented: Binding(
            get: { selectedTextForCopy != nil },
            set: { if !$0 { selectedTextForCopy = nil } }
        )) {
            if let text = selectedTextForCopy {
                NativeSelectModeSheet(text: text)
            }
        }
        .searchable(text: $inThreadSearch, prompt: "Find in thread...")
        .sheet(item: $previewQuotedPost) { quoted in
            NavigationStack {
                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        Text(quoted.author)
                            .font(.headline)
                            .foregroundStyle(quoted.isOP ? Color.accentColor : Color.primary)
                        if quoted.isOP {
                            Text("OP")
                                .font(.caption2.weight(.bold))
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .background(Capsule().fill(Color.accentColor.opacity(0.15)))
                                .foregroundStyle(Color.accentColor)
                        }
                        Spacer()
                        Text(quoted.timeLabel)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    Divider()
                    Text(quoted.richBody)
                        .font(.body)
                    Spacer()
                }
                .padding()
                .navigationTitle("No. \(quoted.id)")
                .navigationBarTitleDisplayMode(.inline)
            }
            .presentationDetents([.medium, .large])
        }
    }

    /// The previous top-level reply before the current row on screen.
    private func previousTopLevelPostId() -> Int64? {
        let ids = visiblePosts.map(\.post.id)
        let topOnScreen = ids.firstIndex(where: { scrollTracker.onScreenPostIds.contains($0) }) ?? ids.count
        let lastJump = scrollTracker.jumpCursor.flatMap { cursor in
            scrollTracker.onScreenPostIds.contains(cursor) ? ids.firstIndex(of: cursor) : nil
        } ?? topOnScreen
        let current = min(topOnScreen, lastJump)
        return visiblePosts.enumerated().reversed().first(where: {
            $0.offset < current && $0.element.post.depth == 0
        })?.element.post.id
    }

    /// The first top-level reply after the top row on screen, or after the last jump if that is further down.
    private func nextTopLevelPostId() -> Int64? {
        let ids = visiblePosts.map(\.post.id)
        let topOnScreen = ids.firstIndex(where: { scrollTracker.onScreenPostIds.contains($0) }) ?? -1
        let lastJump = scrollTracker.jumpCursor.flatMap { cursor in
            scrollTracker.onScreenPostIds.contains(cursor) ? ids.firstIndex(of: cursor) : nil
        } ?? -1
        let current = max(topOnScreen, lastJump)
        return visiblePosts.enumerated().first(where: {
            $0.offset > current && $0.element.post.depth == 0
        })?.element.post.id
    }

    /// Runs a swipe or context-menu action on a post in this thread. Every action is read-only.
    private func perform(_ action: String, on post: NativePostNode) {
        let postLink = webUrl.map { NativeGesturesKt.nativePostWebUrl(threadUrl: $0, postId: post.id) }
        switch action {
        case "WATCH":
            NativeReaderController.shared.toggleWatch(
                providerId: providerId,
                boardCode: boardCode,
                threadId: threadId,
                title: threadTitle
            )
        case "SAVE":
            NativeReaderController.shared.toggleBookmark(
                providerId: providerId,
                boardCode: boardCode,
                threadId: threadId,
                title: threadTitle
            )
        case "HIDE":
            withAnimation { _ = hiddenPostIds.insert(post.id) }
        case "COLLAPSE":
            toggleCollapse(postId: post.id)
        case "SHARE":
            var items: [Any] = [threadTitle]
            if let link = postLink, let url = URL(string: link) { items.append(url) }
            nativePresentShare(items)
        case "COPY_LINK":
            nativeCopyLocalOnly(postLink)
        case "COPY_TEXT":
            selectedTextForCopy = post.body
        case "OPEN_MEDIA":
            guard let urlString = post.mediaUrl, let url = URL(string: urlString) else { return }
            openMedia(url: url, isVideo: post.isVideo)
        case "OPEN_IN_BROWSER":
            guard let link = postLink else { return }
            NativeUiLinks.shared.open(url: link)
        default:
            return
        }
        NativeReaderBridge.shared.triggerActionCommittedHaptic()
    }

    private func openMedia(url: URL, isVideo: Bool) {
        let items: [NativeMediaItem] = posts.compactMap { post in
            guard let raw = post.mediaUrl, let itemUrl = URL(string: raw) else { return nil }
            return NativeMediaItem(id: "\(post.id)-\(raw)", url: itemUrl, isVideo: post.isVideo)
        }
        if let index = items.firstIndex(where: { $0.url == url }) {
            presentedMedia = NativePresentedMedia(items: items, initialIndex: index)
        } else {
            let fallback = [NativeMediaItem(id: url.absoluteString, url: url, isVideo: isVideo)]
            presentedMedia = NativePresentedMedia(items: fallback, initialIndex: 0)
        }
    }

    private func toggleCollapse(postId: Int64) {
        if collapsedPostIds.contains(postId) {
            collapsedPostIds.remove(postId)
        } else {
            collapsedPostIds.insert(postId)
        }
    }
}

private struct NativePostRow: View {
    let post: NativePostNode
    let hiddenChildren: Int
    let theme: NativeCommentTheme
    let onToggleCollapse: () -> Void
    let onSelectText: () -> Void
    let onOpenMedia: (URL, Bool) -> Void

    var body: some View {
        HStack(alignment: .top, spacing: 8) {
            if post.depth > 0 {
                HStack(spacing: 5) {
                    ForEach(0..<min(post.depth, 6), id: \.self) { level in
                        RoundedRectangle(cornerRadius: 1.5)
                            .fill(theme.barColors[level % theme.barColors.count])
                            .frame(width: 2.5)
                    }
                }
                .padding(.vertical, 2)
            }

            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Text(post.author)
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(post.isOP ? Color.accentColor : .secondary)
                    if post.isOP {
                        Text("OP")
                            .font(.caption2.weight(.bold))
                            .padding(.horizontal, 5)
                            .padding(.vertical, 1)
                            .background(Capsule().fill(Color.accentColor.opacity(0.18)))
                            .foregroundStyle(Color.accentColor)
                    }
                    Text("No.\(post.id)")
                        .font(.caption2)
                        .foregroundStyle(.tertiary)
                    if hiddenChildren > 0 {
                        Text("+\(hiddenChildren) collapsed")
                            .font(.caption2.weight(.medium))
                            .foregroundStyle(Color.accentColor)
                    }
                    Spacer()
                    Text(post.timeLabel)
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
                .contentShape(Rectangle())
                .onTapGesture(perform: onToggleCollapse)

                if hiddenChildren == 0 {
                    if let urlString = post.mediaUrl, let url = URL(string: urlString) {
                        let thumbUrl = post.thumbnailUrl.flatMap(URL.init(string:)) ?? (post.isVideo ? nil : url)
                        Button {
                            onOpenMedia(url, post.isVideo)
                        } label: {
                            ZStack(alignment: .bottomTrailing) {
                                if let thumbUrl {
                                    OrbinRemoteImage(url: thumbUrl) { phase in
                                        switch phase {
                                        case let .success(image):
                                            image
                                                .resizable()
                                                .scaledToFill()
                                                .frame(maxWidth: .infinity)
                                                .frame(height: post.isOP ? 200 : 140)
                                                .clipped()
                                        default:
                                            RoundedRectangle(cornerRadius: 10)
                                                .fill(Color.secondary.opacity(0.15))
                                                .frame(maxWidth: .infinity)
                                                .frame(height: post.isOP ? 200 : 140)
                                                .overlay {
                                                    Label(
                                                        post.isVideo ? "Play video" : "View image",
                                                        systemImage: post.isVideo ? "play.circle.fill" : "photo"
                                                    )
                                                    .font(.caption.weight(.medium))
                                                    .foregroundStyle(.secondary)
                                                }
                                        }
                                    }
                                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                                } else {
                                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                                        .fill(Color.secondary.opacity(0.15))
                                        .frame(maxWidth: .infinity)
                                        .frame(height: post.isOP ? 200 : 140)
                                        .overlay {
                                            Label("Play video", systemImage: "play.circle.fill")
                                                .font(.caption.weight(.medium))
                                                .foregroundStyle(.secondary)
                                        }
                                }
                                if post.isVideo && thumbUrl != nil {
                                    Image(systemName: "play.circle.fill")
                                        .font(.title2)
                                        .foregroundStyle(.white)
                                        .shadow(radius: 4)
                                        .padding(8)
                                }
                            }
                        }
                        .buttonStyle(.plain)
                    }
                    Text(post.richBody.characters.isEmpty ? AttributedString(post.body) : post.richBody)
                        .font(.body)
                        .foregroundStyle(.primary)
                }
            }
            .padding(.vertical, 4)
            .padding(.horizontal, post.isUnread ? 6 : 0)
            .background(
                post.isUnread
                    ? RoundedRectangle(cornerRadius: 8).fill(Color.accentColor.opacity(0.10))
                    : nil
            )
            .contextMenu {
                Button("Select Text", systemImage: "text.cursor") {
                    onSelectText()
                }
                Button("Copy Post", systemImage: "doc.on.doc") {
                    nativeCopyLocalOnly(post.body)
                }
                Button(hiddenChildren > 0 ? "Expand Branch" : "Collapse Branch", systemImage: "arrow.up.and.down") {
                    onToggleCollapse()
                }
            }
        }
    }
}

/// A "Select Mode" overlay allowing partial text selection from any post.
struct NativeSelectModeSheet: View {
    let text: String
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                Text(text)
                    .textSelection(.enabled)
                    .font(.body)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding()
            }
            .navigationTitle("Select Text")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }
}

/// Post body styling: greentext, quote links that jump within the thread, spoilers and web links.
enum NativeRichBody {
    static let quoteScheme = "orbin-quote"

    static func attributed(_ text: String, spans: [NativeTextSpan]) -> AttributedString {
        var result = AttributedString(text)
        for span in spans {
            let nsRange = NSRange(location: Int(span.start), length: Int(span.length))
            guard let range = Range(nsRange, in: result) else { continue }
            switch span.kind {
            case "greentext":
                result[range].foregroundColor = Color.green
            case "quote":
                result[range].foregroundColor = Color.accentColor
                if let target = span.target, let url = URL(string: "\(quoteScheme)://\(target)") {
                    result[range].link = url
                }
            case "link":
                if let target = span.target, let url = URL(string: target) {
                    result[range].link = url
                }
            case "spoiler":
                result[range].foregroundColor = Color.gray
                result[range].backgroundColor = Color.gray
            case "bold":
                result[range].inlinePresentationIntent = .stronglyEmphasized
            case "italic":
                result[range].inlinePresentationIntent = .emphasized
            case "code":
                result[range].inlinePresentationIntent = .code
            default:
                break
            }
        }
        return result
    }
}

/// The preview a long-press shows above a post's context menu.
private struct NativeReplyPreview: View {
    let post: NativePostNode

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                Text(post.author).font(.subheadline.weight(.semibold))
                if post.isOP {
                    Text("OP").font(.caption2.weight(.bold)).foregroundStyle(Color.accentColor)
                }
                Spacer()
                Text(post.timeLabel).font(.caption2).foregroundStyle(.secondary)
            }
            Text(post.richBody)
                .font(.subheadline)
                .lineLimit(12)
        }
        .padding()
        .frame(width: 320, alignment: .leading)
    }
}

private struct NativeJumpButton: View {
    let onNext: () -> Void
    let onPrevious: () -> Void

    @State private var offset: CGSize = .zero
    @State private var restOffset: CGSize = .zero

    var body: some View {
        Button(action: onNext) {
            Image(systemName: "chevron.down")
                .font(.headline.weight(.bold))
                .foregroundStyle(.white)
                .frame(width: 44, height: 44)
                .background(Circle().fill(Color.accentColor.opacity(0.92)))
                .shadow(color: .black.opacity(0.25), radius: 6, y: 3)
        }
        .simultaneousGesture(
            LongPressGesture(minimumDuration: 0.4)
                .onEnded { _ in onPrevious() }
        )
        .padding(20)
        .offset(offset)
        .gesture(
            DragGesture()
                .onChanged { value in
                    offset = CGSize(
                        width: restOffset.width + value.translation.width,
                        height: restOffset.height + value.translation.height
                    )
                }
                .onEnded { _ in restOffset = offset }
        )
    }
}
