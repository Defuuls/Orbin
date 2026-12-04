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
        barColors: [.blue, .teal, .indigo, .mint]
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
    var isSpoiler: Bool = false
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
    @State private var findInThreadPresented: Bool = false
    @State private var previewQuotedPost: NativePostNode?
    @State private var isLoading: Bool = false
    @State private var loadError: Bool = false
    @State private var pendingJumpPostId: Int64?
    @State private var cachedVisiblePosts: [(post: NativePostNode, hiddenChildren: Int)] = []
    @State private var unreadCount: Int = 0
    @State private var firstUnreadId: Int64?
    @State private var firstMedia: (url: URL, isVideo: Bool)?
    @State private var startMuted: Bool = true
    @State private var loopVideos: Bool = true
    @Environment(\.dismiss) private var dismiss
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    private func recomputeDerived() {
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

        var unread = 0
        var firstUnread: Int64?
        var media: (url: URL, isVideo: Bool)?
        for post in posts {
            if post.isUnread && !post.isOP {
                unread += 1
                if firstUnread == nil { firstUnread = post.id }
            }
            if media == nil, let raw = post.mediaUrl, let url = URL(string: raw) {
                media = (url, post.isVideo)
            }
        }
        unreadCount = unread
        firstUnreadId = firstUnread
        firstMedia = media
    }

    var body: some View {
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
                        NativePostRow(
                            post: entry.post,
                            hiddenChildren: entry.hiddenChildren,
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
                                    Label(entry.hiddenChildren > 0 ? "Expand" : "Collapse", systemImage: "arrow.up.and.down")
                                }
                                .tint(.indigo)

                                Button(role: .destructive) {
                                    perform("HIDE", on: entry.post)
                                } label: {
                                    Label("Hide", systemImage: "eye.slash")
                                }
                            }
                        }
                        .swipeActions(edge: .leading, allowsFullSwipe: false) {
                            Button {
                                perform("SAVE", on: entry.post)
                            } label: {
                                Label("Bookmark", systemImage: "bookmark")
                            }
                            .tint(.orange)

                            Button {
                                perform("WATCH", on: entry.post)
                            } label: {
                                Label("Watch", systemImage: "eye")
                            }
                            .tint(.blue)
                        }
                        .contextMenu {
                            NativeContextMenuItems(isReply: !entry.post.isOP, hasMedia: entry.post.mediaUrl != nil) {
                                perform($0.name, on: entry.post)
                            }
                            Divider()
                            Button(entry.hiddenChildren > 0 ? "Expand Branch" : "Collapse Branch", systemImage: "arrow.up.and.down") {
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
                        recomputeDerived()
                    }
                    DispatchQueue.main.async {
                        withAnimation { proxy.scrollTo(target, anchor: .top) }
                    }
                    pendingJumpPostId = nil
                }
                .environment(\.openURL, OpenURLAction { url in
                    if url.scheme == NativeRichBody.quoteScheme, let target = Int64(url.host ?? "") {
                        if let found = posts.first(where: { $0.id == target }) {
                            previewQuotedPost = found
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
            if !posts.isEmpty && cachedVisiblePosts.isEmpty {
                recomputeDerived()
            }
            if posts.isEmpty && threadId > 0 && !isLoading {
                loadThread(force: false)
            }
            NativeSettingsController.shared.observeFlatSettings { flat in
                DispatchQueue.main.async {
                    startMuted = flat.startMuted
                    loopVideos = flat.loopVideos
                }
            }
        }
        .onChange(of: collapsedPostIds) { _ in recomputeDerived() }
        .onChange(of: hiddenPostIds) { _ in recomputeDerived() }
        .onChange(of: inThreadSearch) { _ in recomputeDerived() }
        .fullScreenCover(item: $presentedMedia) { media in
            NativeMediaViewer(
                items: media.items,
                initialIndex: media.initialIndex,
                providerId: providerId,
                boardCode: boardCode,
                threadId: threadId,
                startMuted: startMuted,
                loopVideos: loopVideos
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
        .onReceive(NotificationCenter.default.publisher(for: NSNotification.Name("OrbinFindInThread"))) { _ in
            findInThreadPresented = true
        }
        .sheet(isPresented: $findInThreadPresented) {
            NavigationStack {
                List(posts.filter {
                    inThreadSearch.isEmpty ||
                        $0.body.localizedCaseInsensitiveContains(inThreadSearch) ||
                        $0.author.localizedCaseInsensitiveContains(inThreadSearch)
                }) { post in
                    VStack(alignment: .leading, spacing: 4) {
                        Text(post.author).font(.caption.weight(.semibold))
                        Text(post.body).font(.subheadline).lineLimit(4)
                    }
                }
                .searchable(text: $inThreadSearch, prompt: "Find in thread...")
                .navigationTitle("Find in Thread")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Done") { findInThreadPresented = false }
                    }
                }
            }
        }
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
                        Text(quoted.richBody.characters.isEmpty ? AttributedString(quoted.body) : quoted.richBody)
                            .font(.body)
                    }
                    .padding()
                }
                .navigationTitle("No. \(quoted.id)")
                .navigationBarTitleDisplayMode(.inline)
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
            .presentationDetents([.medium, .large])
        }
    }

    /// The previous top-level reply before the current row on screen.
    private func previousTopLevelPostId() -> Int64? {
        let ids = cachedVisiblePosts.map(\.post.id)
        let topOnScreen = ids.firstIndex(where: { scrollTracker.onScreenPostIds.contains($0) }) ?? ids.count
        let lastJump = scrollTracker.jumpCursor.flatMap { cursor in
            scrollTracker.onScreenPostIds.contains(cursor) ? ids.firstIndex(of: cursor) : nil
        } ?? topOnScreen
        let current = min(topOnScreen, lastJump)
        return cachedVisiblePosts.enumerated().reversed().first(where: {
            $0.offset < current && $0.element.post.depth == 0
        })?.element.post.id
    }

    /// The first top-level reply after the top row on screen, or after the last jump if that is further down.
    private func nextTopLevelPostId() -> Int64? {
        let ids = cachedVisiblePosts.map(\.post.id)
        let topOnScreen = ids.firstIndex(where: { scrollTracker.onScreenPostIds.contains($0) }) ?? -1
        let lastJump = scrollTracker.jumpCursor.flatMap { cursor in
            scrollTracker.onScreenPostIds.contains(cursor) ? ids.firstIndex(of: cursor) : nil
        } ?? -1
        let current = max(topOnScreen, lastJump)
        return cachedVisiblePosts.enumerated().first(where: {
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

    private func openMedia(url: URL, isVideo: Bool, postId: Int64? = nil) {
        let items: [NativeMediaItem] = posts.compactMap { post in
            guard let raw = post.mediaUrl, let itemUrl = URL(string: raw) else { return nil }
            return NativeMediaItem(
                id: "\(post.id)-\(raw)",
                url: itemUrl,
                isVideo: post.isVideo,
                isSpoiler: post.isSpoiler
            )
        }
        let targetId = postId.map { "\($0)-\(url.absoluteString)" }
        if let index = items.firstIndex(where: { item in
            if let targetId { return item.id == targetId }
            return item.url == url
        }) ?? items.firstIndex(where: { $0.url == url }) {
            presentedMedia = NativePresentedMedia(items: items, initialIndex: index)
        } else {
            let fallback = [NativeMediaItem(id: url.absoluteString, url: url, isVideo: isVideo, isSpoiler: false)]
            presentedMedia = NativePresentedMedia(items: fallback, initialIndex: 0)
        }
    }

    private func loadThread(force: Bool) {
        guard threadId > 0 else { return }
        if !force && isLoading { return }
        isLoading = true
        loadError = false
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
                        thumbnailUrl: record.thumbnailUrl,
                        isSpoiler: record.isSpoiler
                    )
                }
                DispatchQueue.main.async {
                    if !mapped.isEmpty || posts.isEmpty {
                        posts = mapped
                        loadError = mapped.isEmpty
                    }
                    isLoading = false
                    recomputeDerived()
                }
            }
        }
    }

    @MainActor
    private func reloadThread() async {
        guard threadId > 0 else { return }
        await withCheckedContinuation { continuation in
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
                            thumbnailUrl: record.thumbnailUrl,
                            isSpoiler: record.isSpoiler
                        )
                    }
                    DispatchQueue.main.async {
                        if !mapped.isEmpty {
                            posts = mapped
                            loadError = false
                            recomputeDerived()
                        }
                        continuation.resume()
                    }
                }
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
}

private struct NativePostRow: View {
    let post: NativePostNode
    let hiddenChildren: Int
    let theme: NativeCommentTheme
    let onToggleCollapse: () -> Void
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
                    }
                    Spacer(minLength: 4)
                    Text(post.timeLabel)
                        .font(.caption2)
                        .lineLimit(1)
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
                                    OrbinRemoteImage(url: thumbUrl, maxPixelSize: 600) { phase in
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
                                        .padding(6)
                                        .background(Circle().fill(Color.black.opacity(0.45)))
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
                result[range].foregroundColor = Color.secondary.opacity(0.65)
                result[range].backgroundColor = Color.secondary.opacity(0.22)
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
            Text(post.richBody.characters.isEmpty ? AttributedString(post.body) : post.richBody)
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
        Button(action: onNext) {
            Image(systemName: "chevron.down")
                .font(.headline.weight(.bold))
                .foregroundStyle(Color.white)
                .frame(width: 44, height: 44)
                .background(Circle().fill(Color.accentColor))
                .overlay(Circle().stroke(Color.white.opacity(0.25), lineWidth: 1))
        }
        .simultaneousGesture(
            LongPressGesture(minimumDuration: 0.4)
                .onEnded { _ in onPrevious() }
        )
        .accessibilityLabel("Jump to next reply")
        .accessibilityHint("Tap for next reply, hold for previous")
        .accessibilityAction(named: "Jump to previous reply") {
            onPrevious()
        }
        .padding(20)
        .offset(offset)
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
    }
}
