import OrbinKit
import SwiftUI
import UIKit

enum NativeTab: Hashable {
    case posts
    case boards
    case library
    case search
    case settings
}

struct NativeBoardItem: Identifiable, Hashable {
    let id: String
    let providerId: String
    let code: String
    let title: String
    let siteLabel: String
    let isFavorite: Bool
}

struct NativeFeedPost: Identifiable, Hashable {
    let id: String
    let providerId: String
    let boardCode: String
    let threadId: Int64
    let siteLabel: String
    let title: String
    let excerpt: String
    let timeLabel: String
    let replyCount: Int
    let fileCount: Int
    var isWatched: Bool = false
    var isSaved: Bool = false
    var isUnread: Bool = false
    var thumbnailUrl: String?
    var webUrl: String?
    var isHidden: Bool = false
}

/// Native SwiftUI 5-tab reader shell for Orbin on iOS, backed by `NativeReaderController`.
struct NativeRootView: View {
    @State private var selectedTab: NativeTab = .posts
    @State private var showJumpBar: Bool = false
    @State private var activeBoardTitle: String = "Home"
    @State private var activeProviderId: String?
    @State private var activeBoardCode: String?
    @State private var boards: [NativeBoardItem] = []
    @State private var feedPosts: [NativeFeedPost] = []
    @State private var searchQuery: String = ""
    @State private var swipeConfig: NativeSwipeConfig = NativeReaderBridge.shared.defaultSwipeConfig()
    // Kept across launches in the app's own defaults; the shared settings store has no rows for these yet.
    @AppStorage("orbin.native.commentTheme") private var commentThemeId: String = NativeCommentTheme.rainbow.id
    @AppStorage("orbin.native.compactMode") private var compactMode: Bool = false
    @AppStorage("orbin.native.hiddenThreads") private var hiddenThreadIds: String = ""
    @State private var sortOrder: NativeSortOrder = .recent

    private var commentTheme: NativeCommentTheme {
        [NativeCommentTheme.rainbow, .ocean, .forest, .monochrome].first { $0.id == commentThemeId } ?? .rainbow
    }

    private var commentThemeBinding: Binding<NativeCommentTheme> {
        Binding(get: { commentTheme }, set: { commentThemeId = $0.id })
    }

    private var hiddenThreadSet: Set<String> {
        Set(hiddenThreadIds.split(separator: "\n").map(String.init))
    }

    private var visiblePosts: [NativeFeedPost] {
        let base = feedPosts.filter { !$0.isHidden }
        switch sortOrder {
        case .recent:
            return base
        case .mostReplies:
            return base.sorted { $0.replyCount > $1.replyCount }
        case .mostMedia:
            return base.sorted { $0.fileCount > $1.fileCount }
        }
    }

    private var savedPosts: [NativeFeedPost] {
        feedPosts.filter { $0.isSaved || $0.isWatched }
    }

    var body: some View {
        TabView(selection: $selectedTab) {
            NavigationStack {
                NativeFeedListView(
                    boardTitle: activeBoardTitle,
                    posts: visiblePosts,
                    swipeConfig: swipeConfig,
                    commentTheme: commentTheme,
                    compactMode: $compactMode,
                    sortOrder: $sortOrder,
                    onTapTitle: { showJumpBar = true },
                    onRefresh: { refreshFeed() },
                    onExecuteAction: { postId, action in
                        executePostAction(postId: postId, action: action)
                    }
                )
            }
            .tabItem {
                Label("Posts", systemImage: "doc.plaintext")
            }
            .tag(NativeTab.posts)

            NavigationStack {
                List {
                    let favoriteBoards = boards.filter { $0.isFavorite }
                    if !favoriteBoards.isEmpty {
                        Section("Favorites") {
                            ForEach(favoriteBoards) { board in
                                nativeBoardRow(board)
                            }
                        }
                    }
                    Section("All Boards") {
                        ForEach(boards) { board in
                            nativeBoardRow(board)
                        }
                    }
                }
                .listStyle(.insetGrouped)
                .navigationTitle("Boards")
            }
            .tabItem {
                Label("Boards", systemImage: "list.bullet.rectangle")
            }
            .tag(NativeTab.boards)

            NavigationStack {
                List(savedPosts) { post in
                    NavigationLink {
                        NativeThreadView(
                            providerId: post.providerId,
                            boardCode: post.boardCode,
                            threadId: post.threadId,
                            threadTitle: post.title,
                            commentTheme: commentTheme
                        )
                    } label: {
                        VStack(alignment: .leading, spacing: 4) {
                            Text("/\(post.boardCode)/ · \(post.siteLabel)")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                            Text(post.title)
                                .font(.body.weight(.medium))
                        }
                    }
                }
                .navigationTitle("Library")
            }
            .tabItem {
                Label("Library", systemImage: "bookmark")
            }
            .tag(NativeTab.library)

            NavigationStack {
                List(visiblePosts.filter {
                    searchQuery.isEmpty || $0.title.localizedCaseInsensitiveContains(searchQuery)
                }) { post in
                    NavigationLink {
                        NativeThreadView(
                            providerId: post.providerId,
                            boardCode: post.boardCode,
                            threadId: post.threadId,
                            threadTitle: post.title,
                            commentTheme: commentTheme
                        )
                    } label: {
                        Text(post.title)
                    }
                }
                .searchable(text: $searchQuery, prompt: "Search followed boards…")
                .navigationTitle("Search")
            }
            .tabItem {
                Label("Search", systemImage: "magnifyingglass")
            }
            .tag(NativeTab.search)

            NavigationStack {
                NativeSettingsView(
                    swipeConfig: $swipeConfig,
                    commentTheme: commentThemeBinding,
                    compactMode: $compactMode
                )
            }
            .tabItem {
                Label("Settings", systemImage: "gearshape")
            }
            .tag(NativeTab.settings)
        }
        .onAppear {
            loadInitialData()
        }
        .sheet(isPresented: $showJumpBar) {
            NativeJumpBarSheet(
                boards: boards,
                onSelect: { board in
                    selectBoard(board)
                    showJumpBar = false
                }
            )
            .presentationDetents([.medium, .large])
        }
    }

    private func loadInitialData() {
        NativeReaderController.shared.loadBoards { records in
            DispatchQueue.main.async {
                boards = records.map {
                    NativeBoardItem(
                        id: $0.id,
                        providerId: $0.providerId,
                        code: $0.code,
                        title: $0.title,
                        siteLabel: $0.siteLabel,
                        isFavorite: $0.isFavorite
                    )
                }
            }
        }
        refreshFeed()
    }

    private func selectBoard(_ board: NativeBoardItem) {
        activeBoardTitle = "/\(board.code)/"
        activeProviderId = board.providerId
        activeBoardCode = board.code
        refreshFeed()
    }

    private func refreshFeed() {
        NativeReaderController.shared.loadFeed(
            providerId: activeProviderId,
            boardCode: activeBoardCode
        ) { records in
            DispatchQueue.main.async {
                let hidden = hiddenThreadSet
                feedPosts = records.map {
                    NativeFeedPost(
                        id: $0.id,
                        providerId: $0.providerId,
                        boardCode: $0.boardCode,
                        threadId: $0.threadId,
                        siteLabel: $0.siteLabel,
                        title: $0.title,
                        excerpt: $0.excerpt,
                        timeLabel: $0.timeLabel,
                        replyCount: Int($0.replyCount),
                        fileCount: Int($0.fileCount),
                        isWatched: $0.isWatched,
                        isSaved: $0.isSaved,
                        isUnread: $0.isUnread,
                        thumbnailUrl: $0.thumbnailUrl,
                        webUrl: $0.webUrl,
                        isHidden: hidden.contains($0.id)
                    )
                }
            }
        }
    }

    private func executePostAction(postId: String, action: NativeSwipeAction) {
        guard let idx = feedPosts.firstIndex(where: { $0.id == postId }) else { return }
        let post = feedPosts[idx]
        switch action {
        case .watch:
            feedPosts[idx].isWatched.toggle()
            NativeReaderController.shared.toggleWatch(
                providerId: post.providerId,
                boardCode: post.boardCode,
                threadId: post.threadId,
                title: post.title
            )
        case .save:
            feedPosts[idx].isSaved.toggle()
            NativeReaderController.shared.toggleBookmark(
                providerId: post.providerId,
                boardCode: post.boardCode,
                threadId: post.threadId,
                title: post.title
            )
        case .hide, .collapse:
            feedPosts[idx].isHidden = true
            // Newest last; the oldest fall off so the stored list stays small.
            hiddenThreadIds = (Array(hiddenThreadIds.split(separator: "\n").map(String.init)) + [post.id])
                .suffix(500)
                .joined(separator: "\n")
        case .share:
            presentShareSheet(for: post)
        case .openBoard:
            activeBoardTitle = "/\(post.boardCode)/"
            activeProviderId = post.providerId
            activeBoardCode = post.boardCode
            refreshFeed()
        case .none:
            return
        default:
            return
        }
        NativeReaderBridge.shared.triggerActionCommittedHaptic()
    }

    /// The system share sheet with the thread's title and its address on the site.
    private func presentShareSheet(for post: NativeFeedPost) {
        var items: [Any] = [post.title]
        if let link = post.webUrl, let url = URL(string: link) {
            items.append(url)
        }
        guard let scene = UIApplication.shared.connectedScenes.first as? UIWindowScene,
              let root = scene.windows.first(where: { $0.isKeyWindow })?.rootViewController
        else { return }
        var presenter = root
        while let presented = presenter.presentedViewController {
            presenter = presented
        }
        presenter.present(UIActivityViewController(activityItems: items, applicationActivities: nil), animated: true)
    }

    @ViewBuilder
    private func nativeBoardRow(_ board: NativeBoardItem) -> some View {
        Button {
            selectBoard(board)
            selectedTab = .posts
        } label: {
            HStack(spacing: 12) {
                Image(systemName: "number.circle.fill")
                    .font(.title2)
                    .foregroundStyle(Color.accentColor)
                VStack(alignment: .leading, spacing: 2) {
                    Text("/\(board.code)/ — \(board.title)")
                        .font(.body.weight(.medium))
                    Text(board.siteLabel)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                Spacer()
                if board.isFavorite {
                    Image(systemName: "star.fill")
                        .foregroundStyle(.yellow)
                }
            }
        }
        .foregroundStyle(.primary)
    }
}

enum NativeSortOrder: String, CaseIterable {
    case recent = "Recent"
    case mostReplies = "Most Replies"
    case mostMedia = "Most Media"
}

private struct NativeFeedListView: View {
    let boardTitle: String
    let posts: [NativeFeedPost]
    let swipeConfig: NativeSwipeConfig
    let commentTheme: NativeCommentTheme
    @Binding var compactMode: Bool
    @Binding var sortOrder: NativeSortOrder
    let onTapTitle: () -> Void
    let onRefresh: () -> Void
    let onExecuteAction: (String, NativeSwipeAction) -> Void

    var body: some View {
        List(posts) { post in
            NavigationLink {
                NativeThreadView(
                    providerId: post.providerId,
                    boardCode: post.boardCode,
                    threadId: post.threadId,
                    threadTitle: post.title,
                    commentTheme: commentTheme
                )
            } label: {
                if compactMode {
                    HStack(alignment: .top, spacing: 10) {
                        RoundedRectangle(cornerRadius: 8, style: .continuous)
                            .fill(Color.accentColor.opacity(0.14))
                            .frame(width: 52, height: 52)
                            .overlay {
                                Text("/\(post.boardCode)/")
                                    .font(.caption2.weight(.bold))
                                    .foregroundStyle(Color.accentColor)
                            }
                            .overlay { NativeFeedThumbnail(url: post.thumbnailUrl) }
                            .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                        VStack(alignment: .leading, spacing: 4) {
                            Text(post.title)
                                .font(.subheadline.weight(.semibold))
                                .lineLimit(2)
                            HStack(spacing: 8) {
                                Text(post.siteLabel)
                                Label("\(post.replyCount)", systemImage: "bubble.right")
                                Label("\(post.fileCount)", systemImage: "photo")
                                Spacer()
                                if post.isUnread { NativeUnreadDot() }
                                Text(post.timeLabel)
                            }
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                        }
                    }
                    .padding(.vertical, 2)
                } else {
                    VStack(alignment: .leading, spacing: 8) {
                        HStack(spacing: 6) {
                            Text("/\(post.boardCode)/")
                                .font(.caption.weight(.bold))
                                .padding(.horizontal, 7)
                                .padding(.vertical, 2)
                                .background(Capsule().fill(Color.accentColor.opacity(0.14)))
                                .foregroundStyle(Color.accentColor)
                            Text("· \(post.siteLabel)")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                            Spacer()
                            if post.isUnread { NativeUnreadDot() }
                            if post.isWatched {
                                Image(systemName: "eye.fill").font(.caption).foregroundStyle(Color.accentColor)
                            }
                            if post.isSaved {
                                Image(systemName: "bookmark.fill").font(.caption).foregroundStyle(.orange)
                            }
                            Text(post.timeLabel)
                                .font(.caption2)
                                .foregroundStyle(.tertiary)
                        }
                        HStack(alignment: .top, spacing: 10) {
                            VStack(alignment: .leading, spacing: 8) {
                                Text(post.title)
                                    .font(.body.weight(.semibold))
                                    .lineLimit(3)
                                if !post.excerpt.isEmpty {
                                    Text(post.excerpt)
                                        .font(.subheadline)
                                        .foregroundStyle(.secondary)
                                        .lineLimit(2)
                                }
                            }
                            Spacer(minLength: 0)
                            if post.thumbnailUrl != nil {
                                NativeFeedThumbnail(url: post.thumbnailUrl)
                                    .frame(width: 72, height: 72)
                                    .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                            }
                        }
                        HStack(spacing: 16) {
                            Label("\(post.replyCount)", systemImage: "bubble.right")
                            Label("\(post.fileCount)", systemImage: "photo")
                            Spacer()
                            Image(systemName: post.isSaved ? "bookmark.fill" : "bookmark")
                                .foregroundStyle(post.isSaved ? .orange : .secondary)
                            Image(systemName: post.isWatched ? "eye.fill" : "eye")
                                .foregroundStyle(post.isWatched ? Color.accentColor : .secondary)
                        }
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    }
                    .padding(.vertical, 6)
                }
            }
            .modifier(
                NativeSwipeActionsModifier(
                    shortRight: { onExecuteAction(post.id, swipeConfig.shortRight) },
                    longRight: { onExecuteAction(post.id, swipeConfig.longRight) },
                    shortLeft: { onExecuteAction(post.id, swipeConfig.shortLeft) },
                    longLeft: { onExecuteAction(post.id, swipeConfig.longLeft) }
                )
            )
        }
        .listStyle(.plain)
        .refreshable { onRefresh() }
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .principal) {
                Button(action: onTapTitle) {
                    HStack(spacing: 4) {
                        Text(boardTitle)
                            .font(.headline)
                        Image(systemName: "chevron.down")
                            .font(.caption.weight(.semibold))
                    }
                    .foregroundStyle(.primary)
                }
            }
            ToolbarItemGroup(placement: .topBarTrailing) {
                Menu {
                    ForEach(NativeSortOrder.allCases, id: \.self) { order in
                        Button {
                            sortOrder = order
                        } label: {
                            if sortOrder == order {
                                Label(order.rawValue, systemImage: "checkmark")
                            } else {
                                Text(order.rawValue)
                            }
                        }
                    }
                } label: {
                    Image(systemName: "arrow.up.arrow.down")
                }

                Menu {
                    Button {
                        compactMode.toggle()
                    } label: {
                        Label(
                            compactMode ? "Large Cards" : "Compact Posts",
                            systemImage: compactMode ? "rectangle.grid.1x2" : "list.bullet"
                        )
                    }
                    Button(action: onRefresh) {
                        Label("Refresh", systemImage: "arrow.clockwise")
                    }
                } label: {
                    Image(systemName: "ellipsis.circle")
                }
            }
        }
    }
}

private struct NativeSettingsView: View {
    @Binding var swipeConfig: NativeSwipeConfig
    @Binding var commentTheme: NativeCommentTheme
    @Binding var compactMode: Bool

    private let actions = NativeReaderBridge.shared.allSwipeActions()

    var body: some View {
        Form {
            Section("Gestures (4-Slot Swipes)") {
                swipePicker(title: "Short Right", color: .blue, icon: "arrow.right", selection: Binding(
                    get: { swipeConfig.shortRight },
                    set: {
                        swipeConfig = NativeReaderController.shared.saveSwipeConfig(
                            shortRight: $0,
                            longRight: swipeConfig.longRight,
                            shortLeft: swipeConfig.shortLeft,
                            longLeft: swipeConfig.longLeft
                        )
                    }
                ))
                swipePicker(title: "Long Right", color: .orange, icon: "arrow.right.to.line", selection: Binding(
                    get: { swipeConfig.longRight },
                    set: {
                        swipeConfig = NativeReaderController.shared.saveSwipeConfig(
                            shortRight: swipeConfig.shortRight,
                            longRight: $0,
                            shortLeft: swipeConfig.shortLeft,
                            longLeft: swipeConfig.longLeft
                        )
                    }
                ))
                swipePicker(title: "Short Left", color: .purple, icon: "arrow.left", selection: Binding(
                    get: { swipeConfig.shortLeft },
                    set: {
                        swipeConfig = NativeReaderController.shared.saveSwipeConfig(
                            shortRight: swipeConfig.shortRight,
                            longRight: swipeConfig.longRight,
                            shortLeft: $0,
                            longLeft: swipeConfig.longLeft
                        )
                    }
                ))
                swipePicker(title: "Long Left", color: .green, icon: "arrow.left.to.line", selection: Binding(
                    get: { swipeConfig.longLeft },
                    set: {
                        swipeConfig = NativeReaderController.shared.saveSwipeConfig(
                            shortRight: swipeConfig.shortRight,
                            longRight: swipeConfig.longRight,
                            shortLeft: swipeConfig.shortLeft,
                            longLeft: $0
                        )
                    }
                ))
            }

            Section("Appearance") {
                Toggle(isOn: Binding(
                    get: { NativeReaderController.shared.isNativeReaderEnabled() },
                    set: { NativeReaderController.shared.setNativeReaderEnabled(enabled: $0) }
                )) {
                    nativeSettingLabel("Native iOS reader", icon: "sparkles", color: .blue)
                }
                Toggle(isOn: $compactMode) {
                    nativeSettingLabel("Compact Posts", icon: "textformat.size", color: .indigo)
                }
                Picker(selection: $commentTheme) {
                    Text("Rainbow").tag(NativeCommentTheme.rainbow)
                    Text("Ocean").tag(NativeCommentTheme.ocean)
                    Text("Forest").tag(NativeCommentTheme.forest)
                    Text("Monochrome").tag(NativeCommentTheme.monochrome)
                } label: {
                    nativeSettingLabel("Comment Theme", icon: "paintbrush.fill", color: .pink)
                }
            }

            NativeSharedSettingsSections()
        }
        .navigationTitle("Settings")
    }

    private func nativeSettingLabel(_ title: String, icon: String, color: Color) -> some View {
        Label {
            Text(title)
        } icon: {
            Image(systemName: icon)
                .font(.caption.weight(.semibold))
                .foregroundStyle(.white)
                .frame(width: 28, height: 28)
                .background(RoundedRectangle(cornerRadius: 7, style: .continuous).fill(color))
        }
    }

    private func swipePicker(
        title: String,
        color: Color,
        icon: String,
        selection: Binding<NativeSwipeAction>
    ) -> some View {
        Picker(selection: selection) {
            ForEach(actions, id: \.self) { action in
                Text(NativeReaderBridge.shared.swipeActionLabel(action: action)).tag(action)
            }
        } label: {
            nativeSettingLabel(title, icon: icon, color: color)
        }
    }
}

/// The title-tap fuzzy-search board switcher.
struct NativeJumpBarSheet: View {
    let boards: [NativeBoardItem]
    let onSelect: (NativeBoardItem) -> Void
    @State private var query: String = ""

    private var filtered: [NativeBoardItem] {
        guard !query.isEmpty else { return boards }
        return boards.filter {
            $0.code.localizedCaseInsensitiveContains(query) ||
                $0.title.localizedCaseInsensitiveContains(query)
        }
    }

    var body: some View {
        NavigationStack {
            List(filtered) { board in
                Button {
                    onSelect(board)
                } label: {
                    HStack {
                        VStack(alignment: .leading) {
                            Text("/\(board.code)/ — \(board.title)")
                                .font(.body.weight(.medium))
                            Text(board.siteLabel)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        if board.isFavorite {
                            Image(systemName: "star.fill")
                                .foregroundStyle(.yellow)
                        }
                    }
                }
                .foregroundStyle(.primary)
            }
            .searchable(text: $query, prompt: "Jump to board…")
            .navigationTitle("Jump to Board")
            .navigationBarTitleDisplayMode(.inline)
        }
    }
}

/// A 4-slot customizable short/long swipe gesture modifier with haptic threshold snaps.
struct NativeSwipeActionsModifier: ViewModifier {
    let shortRight: () -> Void
    let longRight: () -> Void
    let shortLeft: () -> Void
    let longLeft: () -> Void

    @State private var offsetX: CGFloat = 0
    @State private var crossedShort: Bool = false
    @State private var crossedLong: Bool = false

    private let shortThreshold: CGFloat = 64
    private let longThreshold: CGFloat = 140

    func body(content: Content) -> some View {
        content
            .offset(x: offsetX)
            .gesture(
                DragGesture(minimumDistance: 16)
                    .onChanged { value in
                        let dx = value.translation.width
                        offsetX = dx * 0.65
                        let absDx = abs(dx)
                        if absDx >= longThreshold && !crossedLong {
                            crossedLong = true
                            NativeReaderBridge.shared.triggerLongSwipeHaptic()
                        } else if absDx >= shortThreshold && !crossedShort {
                            crossedShort = true
                            NativeReaderBridge.shared.triggerShortSwipeHaptic()
                        } else if absDx < shortThreshold {
                            crossedShort = false
                            crossedLong = false
                        }
                    }
                    .onEnded { value in
                        let dx = value.translation.width
                        if dx >= longThreshold {
                            longRight()
                        } else if dx >= shortThreshold {
                            shortRight()
                        } else if dx <= -longThreshold {
                            longLeft()
                        } else if dx <= -shortThreshold {
                            shortLeft()
                        }
                        withAnimation(.spring(response: 0.28, dampingFraction: 0.82)) {
                            offsetX = 0
                        }
                        crossedShort = false
                        crossedLong = false
                    }
            )
    }
}

/// The opening post's thumbnail; draws nothing until it loads, so the row's own tile shows meanwhile.
private struct NativeFeedThumbnail: View {
    let url: String?

    var body: some View {
        if let url, let address = URL(string: url) {
            OrbinRemoteImage(url: address) { phase in
                if case let .success(image) = phase {
                    image.resizable().scaledToFill()
                } else {
                    Color.clear
                }
            }
        }
    }
}

/// Marks a thread with replies posted since it was last read.
private struct NativeUnreadDot: View {
    var body: some View {
        Circle()
            .fill(Color.accentColor)
            .frame(width: 7, height: 7)
            .accessibilityLabel("New replies")
    }
}
