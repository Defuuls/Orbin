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
    var bodySpans: [NativeTextSpan] = []
    var richBody: AttributedString = AttributedString()
    let depth: Int
    let isUnread: Bool
    let mediaUrl: String?
    var mediaURL: URL? = nil
    let isVideo: Bool
    var thumbnailUrl: String? = nil
    var thumbnailURL: URL? = nil
    /// The file is behind a cover (spoiler, or the violent or NSFW cover): no thumbnail until opened.
    var isCovered: Bool = false
    var hasSpoilers: Bool = false
}

extension NativePostNode {
    init(_ record: NativePostRecord) {
        let hasSpoilers = record.bodySpans.contains { $0.kind == "spoiler" }
        self.init(
            id: record.id,
            author: record.author,
            isOP: record.isOP,
            timeLabel: record.timeLabel,
            body: record.body,
            bodySpans: record.bodySpans,
            richBody: hasSpoilers ? AttributedString() : NativeRichBody.attributed(record.body, spans: record.bodySpans, postId: record.id),
            depth: Int(record.depth),
            isUnread: record.isUnread,
            mediaUrl: record.mediaUrl,
            mediaURL: record.mediaUrl.flatMap(URL.init(string:)),
            isVideo: record.isVideo,
            thumbnailUrl: record.thumbnailUrl,
            thumbnailURL: record.thumbnailUrl.flatMap(URL.init(string:)),
            isCovered: record.isCovered,
            hasSpoilers: hasSpoilers
        )
    }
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
    @State private var revealedSpoilersByPost: [Int64: Set<Int>] = [:]
    @State private var swipeAnywhereToGoBack: Bool = false
    @State private var selectedTextForCopy: String?
    @State private var presentedMedia: NativePresentedMedia?
    @State private var scrollTracker = NativeThreadScrollTracker()
    @State private var hiddenPostIds: Set<Int64> = []
    @State private var inThreadSearch: String = ""
    @State private var previewQuotedPost: NativePostNode?
    @State private var isLoading: Bool = false
    @State private var loadError: Bool = false
    @State private var pendingJumpPostId: Int64?
    @State private var cachedVisiblePosts: [(post: NativePostNode, hiddenChildren: Int)] = []
    @State private var unreadCount: Int = 0
    @State private var firstUnreadId: Int64?
    @State private var firstMedia: (url: URL, isVideo: Bool)?
    @Environment(\.dismiss) private var dismiss
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    private func recomputeVisiblePosts() {
        var result: [(NativePostNode, Int)] = []
        var skipDepth: Int?
        var hiddenCount = 0
        var lastParentIndex: Int?

        let searching = !inThreadSearch.isEmpty
        let sourcePosts = searching ? posts.filter {
            $0.body.localizedCaseInsensitiveContains(inThreadSearch) ||
                $0.author.localizedCaseInsensitiveContains(inThreadSearch)
        } : posts

        for post in sourcePosts where !hiddenPostIds.contains(post.id) {
            if !searching, let threshold = skipDepth {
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
            if !searching && collapsedPostIds.contains(post.id) {
                skipDepth = post.depth
                hiddenCount = 0
                lastParentIndex = result.count - 1
            }
        }
        if skipDepth != nil, let parentIdx = lastParentIndex {
            result[parentIdx].1 = hiddenCount
        }
        cachedVisiblePosts = result
    }

    private func recomputePostStats() {
        var unread = 0
        var firstUnread: Int64?
        var media: (url: URL, isVideo: Bool)?
        for post in posts {
            if post.isUnread && !post.isOP {
                unread += 1
                if firstUnread == nil { firstUnread = post.id }
            }
            if media == nil, let url = post.mediaURL {
                media = (url, post.isVideo)
            }
        }
        unreadCount = unread
        firstUnreadId = firstUnread
        firstMedia = media
    }

    var body: some View {
        if ThreadFlagsKt.redesignThreadEnabled() {
            RedesignThreadHost(
                providerId: providerId,
                boardCode: boardCode,
                threadId: threadId,
                title: threadTitle
            )
        } else {
            legacyBody
        }
    }

    @ViewBuilder
    private var legacyBody: some View {
        ZStack(alignment: .bottomTrailing) {
            ScrollViewReader { proxy in
                List {
                    if isLoading && posts.isEmpty {
                        HStack {
                            Spacer()
                            ProgressView("Loading thread\u{2026}")
                                .padding(.vertical, 32)
                            Spacer()
                        }
                        .listRowSeparator(.hidden)
                    } else if !isLoading && posts.isEmpty {
                        VStack(spacing: 12) {
                            Image(systemName: loadError ? "exclamationmark.triangle" : "bubble.left.and.bubble.right")
                                .font(.largeTitle)
                                .foregroundStyle(.secondary)
                            Text(loadError ? "Couldn\u{2019}t load thread" : "No posts found")
                                .font(.headline)
                            Button("Retry") {
                                loadThread(force: true)
                            }
                            .buttonStyle(.borderedProminent)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 48)
                        .listRowSeparator(.hidden)
                    } else if !inThreadSearch.isEmpty && cachedVisiblePosts.isEmpty {
                        VStack(spacing: 8) {
                            Image(systemName: "magnifyingglass")
                                .font(.title2)
                                .foregroundStyle(.secondary)
                            Text("No posts matching \u{201C}\(inThreadSearch)\u{201D}")
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 32)
                        .listRowSeparator(.hidden)
                    }

                    if unreadCount > 0, let firstUnread = firstUnreadId, inThreadSearch.isEmpty {
                        Section {
                            Button {
                                scrollTracker.jumpCursor = firstUnread
                                withAnimation { proxy.scrollTo(firstUnread, anchor: .top) }
                            } label: {
                                HStack {
                                    Image(systemName: "sparkles")
                                        .foregroundStyle(.orange)
                                    Text("\(unreadCount) new \(unreadCount == 1 ? "reply" : "replies")")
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

                    ForEach(cachedVisiblePosts, id: \.post.id) { entry in
                        let isCollapsed = collapsedPostIds.contains(entry.post.id)
                        NativePostRow(
                            post: entry.post,
                            hiddenChildren: entry.hiddenChildren,
                            isCollapsed: isCollapsed,
                            revealedSpoilerIndices: revealedSpoilersByPost[entry.post.id] ?? [],
                            theme: commentTheme,
                            onToggleCollapse: { toggleCollapse(postId: entry.post.id) },
                            onOpenMedia: { url, isVideo in
                                openMedia(url: url, isVideo: isVideo, postId: entry.post.id)
                            }
                        )
                        .onAppear { scrollTracker.onScreenPostIds.insert(entry.post.id) }
                        .onDisappear { scrollTracker.onScreenPostIds.remove(entry.post.id) }
                        .listRowInsets(EdgeInsets(top: 6, leading: 12, bottom: 6, trailing: 12))
                        .swipeActions(edge: .trailing, allowsFullSwipe: false) {
                            if !entry.post.isOP {
                                Button {
                                    perform("COLLAPSE", on: entry.post)
                                } label: {
                                    Label(isCollapsed ? "Expand" : "Collapse", systemImage: "arrow.up.and.down")
                                }
                                .tint(.indigo)

                                Button(role: .destructive) {
                                    perform("HIDE", on: entry.post)
                                } label: {
                                    Label("Hide", systemImage: "eye.slash")
                                }
                            }
                        }
                        .leadingThreadSwipeActions(
                            enabled: !swipeAnywhereToGoBack,
                            onBookmark: { perform("SAVE", on: entry.post) },
                            onWatch: { perform("WATCH", on: entry.post) }
                        )
                        .contextMenu {
                            NativeContextMenuItems(isReply: !entry.post.isOP, hasMedia: entry.post.mediaURL != nil) {
                                perform($0.name, on: entry.post)
                            }
                            Divider()
                            Button(isCollapsed ? "Expand Branch" : "Collapse Branch", systemImage: "arrow.up.and.down") {
                                toggleCollapse(postId: entry.post.id)
                            }
                            Button("Copy Full Post", systemImage: "doc.on.doc") {
                                nativeCopyLocalOnly(entry.post.body)
                            }
                        } preview: {
                            NativeReplyPreview(post: entry.post)
                        }
                    }
                }
                .listStyle(.plain)
                .refreshable {
                    await reloadThread()
                }
                .nativeStatusBarReturn(enabled: horizontalSizeClass != .regular)
                .onChange(of: pendingJumpPostId) { target in
                    guard let target else { return }
                    if !cachedVisiblePosts.contains(where: { $0.post.id == target }) {
                        collapsedPostIds.removeAll()
                        recomputeVisiblePosts()
                    }
                    DispatchQueue.main.async {
                        withAnimation { proxy.scrollTo(target, anchor: .top) }
                    }
                    pendingJumpPostId = nil
                }
                .modifier(NativeThreadOpenURLModifier(handler: handleOpenURL))

                if !posts.isEmpty {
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
        }
        .nativeSwipeAnywhereBack(dismiss, enabled: horizontalSizeClass != .regular)
        .navigationTitle(threadTitle)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Menu {
                    Button {
                        NativeReaderController.shared.toggleWatch(
                            providerId: providerId,
                            boardCode: boardCode,
                            threadId: threadId,
                            title: threadTitle
                        )
                        NativeReaderBridge.shared.triggerActionCommittedHaptic()
                    } label: {
                        Label("Watch Thread", systemImage: "eye")
                    }
                    Button {
                        NativeReaderController.shared.toggleBookmark(
                            providerId: providerId,
                            boardCode: boardCode,
                            threadId: threadId,
                            title: threadTitle
                        )
                        NativeReaderBridge.shared.triggerActionCommittedHaptic()
                    } label: {
                        Label("Bookmark Thread", systemImage: "bookmark")
                    }
                    if let firstMedia {
                        Button {
                            openMedia(url: firstMedia.url, isVideo: firstMedia.isVideo)
                        } label: {
                            Label("View Media", systemImage: "photo.on.rectangle")
                        }
                    }
                    if let link = webUrl, let url = URL(string: link) {
                        Divider()
                        Button {
                            nativePresentShare([threadTitle, url])
                        } label: {
                            Label("Share Thread", systemImage: "square.and.arrow.up")
                        }
                        Button {
                            NativeUiLinks.shared.open(url: link)
                        } label: {
                            Label("Open in Browser", systemImage: "safari")
                        }
                    }
                } label: {
                    Image(systemName: "ellipsis.circle")
                }
                .accessibilityLabel("Thread options")
            }
        }
        .onAppear {
            swipeAnywhereToGoBack = NativeGestureController.shared.isSwipeAnywhereToGoBack()
            if !posts.isEmpty && cachedVisiblePosts.isEmpty {
                recomputePostStats()
                recomputeVisiblePosts()
            }
            if posts.isEmpty && threadId > 0 && !isLoading {
                loadThread(force: false)
            }
        }
        .onChange(of: collapsedPostIds) { _ in recomputeVisiblePosts() }
        .onChange(of: hiddenPostIds) { _ in recomputeVisiblePosts() }
        .onChange(of: inThreadSearch) { _ in recomputeVisiblePosts() }
        .fullScreenCover(item: $presentedMedia) { media in
            HostedMediaViewer(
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
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        HStack(spacing: 6) {
                            Text(quoted.author)
                                .font(.headline)
                                .lineLimit(1)
                                .foregroundStyle(quoted.isOP ? Color.accentColor : Color.primary)
                            if quoted.isOP {
                                Text("OP")
                                    .font(.caption2.weight(.bold))
                                    .padding(.horizontal, 5)
                                    .padding(.vertical, 1)
                                    .background(Capsule().fill(Color.accentColor.opacity(0.18)))
                                    .foregroundStyle(Color.accentColor)
                            }
                            Spacer()
                            Text(quoted.timeLabel)
                                .font(.caption)
                                .lineLimit(1)
                                .foregroundStyle(.secondary)
                        }
                        Divider()
                        Text(
                            quoted.hasSpoilers
                                ? NativeRichBody.cachedSpoilerAttributed(
                                    quoted.body,
                                    spans: quoted.bodySpans,
                                    postId: quoted.id,
                                    revealedSpoilerIndices: revealedSpoilersByPost[quoted.id] ?? []
                                )
                                : (quoted.richBody.characters.isEmpty ? AttributedString(quoted.body) : quoted.richBody)
                        )
                            .font(.body)
                    }
                    .padding()
                }
                .navigationTitle("No. \(quoted.id)")
                .navigationBarTitleDisplayMode(.inline)
                .escapeDismisses { previewQuotedPost = nil }
                .toolbar {
                    ToolbarItem(placement: .topBarLeading) {
                        Button("Jump to Post") {
                            let targetId = quoted.id
                            previewQuotedPost = nil
                            pendingJumpPostId = targetId
                        }
                    }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Done") {
                            previewQuotedPost = nil
                        }
                    }
                }
            }
            .modifier(NativeThreadOpenURLModifier(handler: handleOpenURL))
            .presentationDetents([.medium, .large])
        }
    }

    /// The previous top-level reply before the current row on screen.
    private func previousTopLevelPostId() -> Int64? {
        let onScreen = scrollTracker.onScreenPostIds
        let topOnScreen = cachedVisiblePosts.firstIndex(where: { onScreen.contains($0.post.id) })
            ?? cachedVisiblePosts.count
        let lastJump = scrollTracker.jumpCursor.flatMap { cursor in
            onScreen.contains(cursor)
                ? cachedVisiblePosts.firstIndex(where: { $0.post.id == cursor })
                : nil
        } ?? topOnScreen
        let current = min(topOnScreen, lastJump)
        var idx = min(current, cachedVisiblePosts.count) - 1
        while idx >= 0 {
            if cachedVisiblePosts[idx].post.depth == 0 {
                return cachedVisiblePosts[idx].post.id
            }
            idx -= 1
        }
        return nil
    }

    /// The first top-level reply after the top row on screen, or after the last jump if that is further down.
    private func nextTopLevelPostId() -> Int64? {
        let onScreen = scrollTracker.onScreenPostIds
        let topOnScreen = cachedVisiblePosts.firstIndex(where: { onScreen.contains($0.post.id) }) ?? -1
        let lastJump = scrollTracker.jumpCursor.flatMap { cursor in
            onScreen.contains(cursor)
                ? cachedVisiblePosts.firstIndex(where: { $0.post.id == cursor })
                : nil
        } ?? -1
        let current = max(topOnScreen, lastJump)
        var idx = max(current + 1, 0)
        while idx < cachedVisiblePosts.count {
            if cachedVisiblePosts[idx].post.depth == 0 {
                return cachedVisiblePosts[idx].post.id
            }
            idx += 1
        }
        return nil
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
            guard let url = post.mediaURL else { return }
            openMedia(url: url, isVideo: post.isVideo)
        case "OPEN_IN_BROWSER":
            guard let link = postLink else { return }
            NativeUiLinks.shared.open(url: link)
        default:
            return
        }
        NativeReaderBridge.shared.triggerActionCommittedHaptic()
    }

    private func openMedia(url: URL, isVideo: Bool, postId: Int64? = nil) {
        // Kotlin lists every file of the thread, all attachments of each post and the spoiler
        // flags, and picks the page to open. The posts on screen are the fallback.
        let files = NativeUiPlayback.shared.threadFiles(
            providerId: providerId, boardCode: boardCode, threadId: threadId
        )
        if !files.isEmpty {
            let items = files.map(NativeMediaItem.init)
            let records = files
            let index = Int(
                NativeViewerPlaybackKt.nativeViewerStartIndex(
                    items: records, postId: postId ?? -1, url: url.absoluteString
                )
            )
            presentedMedia = NativePresentedMedia(items: items, initialIndex: index)
            return
        }
        let items: [NativeMediaItem] = posts.compactMap { post in
            guard let raw = post.mediaUrl, let itemUrl = post.mediaURL else { return nil }
            return NativeMediaItem(
                id: "\(post.id)-\(raw)",
                url: itemUrl,
                isVideo: post.isVideo,
                isSpoiler: post.isCovered,
                postId: post.id,
                thumbnail: post.thumbnailUrl ?? ""
            )
        }
        let targetId = postId.map { "\($0)-\(url.absoluteString)" }
        if let index = items.firstIndex(where: { item in
            if let targetId { return item.id == targetId }
            return item.url == url
        }) ?? items.firstIndex(where: { $0.url == url }) {
            presentedMedia = NativePresentedMedia(items: items, initialIndex: index)
        } else {
            let isCovered = postId.flatMap { id in posts.first(where: { $0.id == id })?.isCovered } ?? false
            let fallback = [
                NativeMediaItem(
                    id: url.absoluteString,
                    url: url,
                    isVideo: isVideo,
                    isSpoiler: isCovered,
                    postId: postId ?? 0
                )
            ]
            presentedMedia = NativePresentedMedia(items: fallback, initialIndex: 0)
        }
    }

    private func fetchThread(onComplete: @escaping ([NativePostNode]) -> Void) {
        NativeReaderController.shared.loadThread(
            providerId: providerId,
            boardCode: boardCode,
            threadId: threadId
        ) { records in
            DispatchQueue.global(qos: .userInitiated).async {
                let mapped = records.map { NativePostNode($0) }
                DispatchQueue.main.async {
                    onComplete(mapped)
                }
            }
        }
    }

    private func loadThread(force: Bool) {
        guard threadId > 0 else { return }
        if !force && isLoading { return }
        isLoading = true
        loadError = false
        fetchThread { mapped in
            if !mapped.isEmpty || posts.isEmpty {
                posts = mapped
                loadError = mapped.isEmpty
                recomputePostStats()
            }
            isLoading = false
            recomputeVisiblePosts()
        }
    }

    @MainActor
    private func reloadThread() async {
        guard threadId > 0 else { return }
        await withCheckedContinuation { continuation in
            fetchThread { mapped in
                if !mapped.isEmpty {
                    posts = mapped
                    loadError = false
                    recomputePostStats()
                    recomputeVisiblePosts()
                }
                continuation.resume()
            }
        }
    }

    private func toggleCollapse(postId: Int64) {
        if collapsedPostIds.contains(postId) {
            collapsedPostIds.remove(postId)
        } else {
            collapsedPostIds.insert(postId)
        }
    }

    private func handleOpenURL(_ url: URL) -> OpenURLAction.Result {
        if url.scheme == NativeRichBody.quoteScheme, let target = Int64(url.host ?? "") {
            if let found = posts.first(where: { $0.id == target }) {
                previewQuotedPost = found
            }
            return .handled
        }
        if url.scheme == NativeRichBody.spoilerScheme,
           let host = url.host,
           let postId = Int64(host),
           let index = Int(url.path.dropFirst()) {
            var indices = revealedSpoilersByPost[postId] ?? []
            if indices.contains(index) {
                indices.remove(index)
            } else {
                indices.insert(index)
            }
            if indices.isEmpty {
                revealedSpoilersByPost.removeValue(forKey: postId)
            } else {
                revealedSpoilersByPost[postId] = indices
            }
            return .handled
        }
        if url.scheme == "http" || url.scheme == "https" {
            // Web links follow the app's link rule in Kotlin; nothing reaches the system here.
            NativeUiLinks.shared.open(url: url.absoluteString)
            return .handled
        }
        return .discarded
    }
}

private struct NativePostRow: View {
    let post: NativePostNode
    let hiddenChildren: Int
    let isCollapsed: Bool
    let revealedSpoilerIndices: Set<Int>
    let theme: NativeCommentTheme
    let onToggleCollapse: () -> Void
    let onOpenMedia: (URL, Bool) -> Void

    private var renderedBody: AttributedString {
        if post.hasSpoilers {
            return NativeRichBody.cachedSpoilerAttributed(
                post.body,
                spans: post.bodySpans,
                postId: post.id,
                revealedSpoilerIndices: revealedSpoilerIndices
            )
        }
        return post.richBody.characters.isEmpty ? AttributedString(post.body) : post.richBody
    }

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
                        .lineLimit(1)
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
                        .lineLimit(1)
                        .foregroundStyle(.tertiary)
                    if hiddenChildren > 0 {
                        Text("+\(hiddenChildren) collapsed")
                            .font(.caption2.weight(.medium))
                            .lineLimit(1)
                            .foregroundStyle(Color.accentColor)
                    } else if isCollapsed {
                        Text("Collapsed")
                            .font(.caption2.weight(.medium))
                            .lineLimit(1)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 1)
                            .background(Capsule().fill(Color.secondary.opacity(0.16)))
                            .foregroundStyle(.secondary)
                    }
                    Spacer(minLength: 4)
                    Text(post.timeLabel)
                        .font(.caption2)
                        .lineLimit(1)
                        .foregroundStyle(.secondary)
                }
                .contentShape(Rectangle())
                .onTapGesture(perform: onToggleCollapse)

                if !isCollapsed {
                    if let url = post.mediaURL {
                        let thumbUrl = post.thumbnailURL ?? (post.isVideo ? nil : url)
                        Button {
                            onOpenMedia(url, post.isVideo)
                        } label: {
                            ZStack(alignment: .bottomTrailing) {
                                if post.isCovered {
                                    // No thumbnail request until the file is opened; the viewer
                                    // keeps the same cover until it is revealed there.
                                    NativeMediaCover(isVideo: post.isVideo)
                                        .frame(maxWidth: .infinity)
                                        .frame(height: post.isOP ? 200 : 140)
                                        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                                } else if let thumbUrl {
                                    OrbinRemoteImage(url: thumbUrl, maxPixelSize: 600) { phase in
                                        switch phase {
                                        case let .success(image):
                                            // Sized box first, image over it: given only maxWidth,
                                            // a fill-scaled image reports its own width and would
                                            // widen the post past the screen.
                                            Color.clear
                                                .frame(maxWidth: .infinity)
                                                .frame(height: post.isOP ? 200 : 140)
                                                .overlay {
                                                    image
                                                        .resizable()
                                                        .scaledToFill()
                                                }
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
                                if post.isVideo && thumbUrl != nil && !post.isCovered {
                                    Image(systemName: "play.circle.fill")
                                        .font(.title2)
                                        .foregroundStyle(.white)
                                        .padding(6)
                                        .background(Circle().fill(Color.black.opacity(0.45)))
                                        .padding(8)
                                }
                            }
                            // The visible thumbnail is the whole tap area: clipping only trims what
                            // is drawn, so a filled image would otherwise answer taps outside it.
                            .contentShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    }
                    Text(renderedBody)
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
                        .keyboardShortcut(.cancelAction)
                }
            }
        }
    }
}

/// Post body styling: greentext, quote links that jump within the thread, spoilers and web links.
enum NativeRichBody {
    static let quoteScheme = "orbin-quote"
    static let spoilerScheme = "orbin-spoiler"

    private final class AttributedStringBox {
        let value: AttributedString
        init(_ value: AttributedString) { self.value = value }
    }

    private static let spoilerBodyCache: NSCache<NSString, AttributedStringBox> = {
        let cache = NSCache<NSString, AttributedStringBox>()
        cache.countLimit = 300
        NotificationCenter.default.addObserver(
            forName: NSNotification.Name("OrbinClearNativeCaches"),
            object: nil,
            queue: .main
        ) { _ in
            cache.removeAllObjects()
        }
        return cache
    }()

    static func cachedSpoilerAttributed(
        _ text: String,
        spans: [NativeTextSpan],
        postId: Int64,
        revealedSpoilerIndices: Set<Int>
    ) -> AttributedString {
        let indicesKey = revealedSpoilerIndices.isEmpty
            ? ""
            : revealedSpoilerIndices.sorted().map(String.init).joined(separator: ",")
        let cacheKey = "\(postId)#\(text.count)#\(text.hashValue)#\(indicesKey)" as NSString
        if let cached = spoilerBodyCache.object(forKey: cacheKey) {
            return cached.value
        }
        let built = attributed(
            text,
            spans: spans,
            postId: postId,
            revealedSpoilerIndices: revealedSpoilerIndices
        )
        spoilerBodyCache.setObject(AttributedStringBox(built), forKey: cacheKey)
        return built
    }

    static func attributed(
        _ text: String,
        spans: [NativeTextSpan],
        postId: Int64 = 0,
        revealedSpoilerIndices: Set<Int> = []
    ) -> AttributedString {
        var result = AttributedString(text)
        for (index, span) in spans.enumerated() {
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
                let spoilerKey = "\(postId)/\(index)"
                let revealed = revealedSpoilerIndices.contains(index)
                result[range].foregroundColor = revealed ? Color.primary : Color.clear
                result[range].backgroundColor = revealed ? Color.secondary.opacity(0.18) : Color.secondary.opacity(0.55)
                if let url = URL(string: "\(spoilerScheme)://\(spoilerKey)") {
                    result[range].link = url
                }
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

private struct NativeThreadOpenURLModifier: ViewModifier {
    let handler: (URL) -> OpenURLAction.Result

    func body(content: Content) -> some View {
        content.environment(\.openURL, OpenURLAction(handler: handler))
    }
}

private extension View {
    @ViewBuilder
    func leadingThreadSwipeActions(
        enabled: Bool,
        onBookmark: @escaping () -> Void,
        onWatch: @escaping () -> Void
    ) -> some View {
        if enabled {
            swipeActions(edge: .leading, allowsFullSwipe: false) {
                Button(action: onBookmark) {
                    Label("Bookmark", systemImage: "bookmark")
                }
                .tint(.orange)

                Button(action: onWatch) {
                    Label("Watch", systemImage: "eye")
                }
                .tint(.blue)
            }
        } else {
            self
        }
    }
}

/// The preview a long-press shows above a post's context menu.
private struct NativeReplyPreview: View {
    let post: NativePostNode

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 6) {
                Text(post.author)
                    .font(.subheadline.weight(.semibold))
                    .lineLimit(1)
                if post.isOP {
                    Text("OP")
                        .font(.caption2.weight(.bold))
                        .padding(.horizontal, 5)
                        .padding(.vertical, 1)
                        .background(Capsule().fill(Color.accentColor.opacity(0.18)))
                        .foregroundStyle(Color.accentColor)
                }
                Spacer()
                Text(post.timeLabel)
                    .font(.caption2)
                    .lineLimit(1)
                    .foregroundStyle(.secondary)
            }
            Text(
                post.hasSpoilers
                    ? NativeRichBody.cachedSpoilerAttributed(
                        post.body,
                        spans: post.bodySpans,
                        postId: post.id,
                        revealedSpoilerIndices: []
                    )
                    : (post.richBody.characters.isEmpty ? AttributedString(post.body) : post.richBody)
            )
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

    private func clamped(_ size: CGSize) -> CGSize {
        CGSize(
            width: min(0, max(-240, size.width)),
            height: min(0, max(-360, size.height))
        )
    }

    var body: some View {
        Image(systemName: "chevron.down")
            .font(.headline.weight(.bold))
            .foregroundStyle(.white)
            .frame(width: 44, height: 44)
            .background(Circle().fill(Color.accentColor.opacity(0.92)))
            .overlay(Circle().stroke(Color.primary.opacity(0.15), lineWidth: 1))
            .contentShape(Circle())
            .onTapGesture { onNext() }
            .onLongPressGesture(minimumDuration: 0.4) { onPrevious() }
            .accessibilityElement(children: .ignore)
            .accessibilityAddTraits(.isButton)
            .accessibilityLabel("Jump to next reply")
            .accessibilityHint("Tap for next reply, hold for previous")
            .accessibilityAction { onNext() }
            .accessibilityAction(named: "Jump to previous reply") {
                onPrevious()
            }
            .gesture(
                DragGesture()
                    .onChanged { value in
                        offset = clamped(CGSize(
                            width: restOffset.width + value.translation.width,
                            height: restOffset.height + value.translation.height
                        ))
                    }
                    .onEnded { _ in restOffset = offset }
            )
            .padding(20)
            .offset(offset)
    }
}
