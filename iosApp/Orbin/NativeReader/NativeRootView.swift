import OrbinKit
import SwiftUI
import UIKit

enum NativeTab: String, CaseIterable, Identifiable {
    case posts = "Posts"
    case boards = "Boards"
    case library = "Library"
    case search = "Search"
    case settings = "Settings"

    var id: String { rawValue }
    var title: String { rawValue }

    var icon: String {
        switch self {
        case .posts: return "doc.plaintext"
        case .boards: return "list.bullet.rectangle"
        case .library: return "bookmark"
        case .search: return "magnifyingglass"
        case .settings: return "gearshape"
        }
    }
}

/// Set when the Compose root (`IosRoot`) hosts this reader: the root's tab bar picks the tab, and
/// the reader draws only that tab's content. `loaded` are the tabs kept alive while hidden, and a
/// tab's `resets` count grows when it is reselected, taking it back to its top.
final class HostedReaderTabs: ObservableObject {
    @Published var tab: NativeTab = .posts
    @Published var loaded: Set<NativeTab> = [.posts]
    @Published var resets: [NativeTab: Int] = [:]
    /// Tells the root about a tab the reader opens itself, such as Posts after a board is picked.
    var onOpen: (NativeTab) -> Void = { _ in }

    /// The tabs the root has, in its order. Search is a toolbar action there, not a tab.
    static let rootTabs: [NativeTab] = [.posts, .boards, .library, .settings]
}

enum NativeLibrarySection: String, CaseIterable, Identifiable {
    case watched = "Watched"
    case saved = "Saved"
    case history = "History"
    var id: String { rawValue }

    /// The shared Library section this tab shows.
    var kind: NativeLibraryKind {
        switch self {
        case .watched: return .watched
        case .saved: return .saved
        case .history: return .history
        }
    }
}

struct NativeBoardItem: Identifiable, Hashable {
    let id: String
    let providerId: String
    let code: String
    let title: String
    let siteLabel: String
    var isFavorite: Bool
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
    var thumbnailURL: URL? = nil
    var webUrl: String?
    var isHidden: Bool = false
    /// The opening post's video, which plays from a tap anywhere on its thumbnail; nil for an
    /// image or no file, whose thumbnail opens the thread like the rest of the row.
    var video: NativeMediaItem?
    /// The opening post's file is behind a cover: the thumbnail is not shown until it is opened.
    var isCovered: Bool = false
}

private enum NativeHiddenThreadsStore {
    private static let legacyKey = "orbin.native.hiddenThreads"

    private static let ioQueue = DispatchQueue(label: "orbin.native.hiddenThreads.io", qos: .utility)

    private static let fileURL: URL? = {
        guard let support = FileManager.default.urls(
            for: .applicationSupportDirectory,
            in: .userDomainMask
        ).first else { return nil }
        let dir = support.appendingPathComponent("Orbin", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        var mutableDir = dir
        try? mutableDir.setResourceValues(values)
        return dir.appendingPathComponent("hidden_threads.txt", isDirectory: false)
    }()

    static func load() -> String {
        if let legacy = UserDefaults.standard.string(forKey: legacyKey) {
            UserDefaults.standard.removeObject(forKey: legacyKey)
            if !legacy.isEmpty {
                save(legacy)
                return legacy
            }
        }
        guard let url = fileURL,
              let data = FileManager.default.contents(atPath: url.path),
              let text = String(data: data, encoding: .utf8)
        else { return "" }
        return text
    }

    static func save(_ value: String) {
        ioQueue.async {
            guard let url = fileURL, let data = value.data(using: .utf8) else { return }
            try? data.write(to: url, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
            var values = URLResourceValues()
            values.isExcludedFromBackup = true
            var mutableUrl = url
            try? mutableUrl.setResourceValues(values)
        }
    }

    static func clear() {
        UserDefaults.standard.removeObject(forKey: legacyKey)
        ioQueue.async {
            guard let url = fileURL else { return }
            try? FileManager.default.removeItem(at: url)
        }
    }
}

/// Native SwiftUI 5-tab reader shell for Orbin on iOS, backed by `NativeReaderController`.
private struct SharedOpenedThread: Identifiable, Hashable {
    let provider: String
    let board: String
    let thread: Int64
    let title: String
    var id: String { "\(provider)/\(board)/\(thread)" }
}

private struct SharedPlayback: Identifiable, Hashable {
    let provider: String
    let board: String
    let thread: Int64
    let url: String
    var id: String { "\(provider)/\(board)/\(thread)/\(url)" }
}

/// Holds the one feed controller for the posts tab. Recreating the Swift view does not build another ViewModel.
private final class IosFeedHostBox {
    private let host = FeedHostKt.openIosFeedHost()

    func controller(
        onOpen: @escaping (String, String, String, String) -> Void,
        onPlay: @escaping (String, String, String, String) -> Void,
        onChooseBoards: @escaping () -> Void
    ) -> UIViewController {
        host?.controller(onOpen: onOpen, onPlay: onPlay, onChooseBoards: onChooseBoards) ?? UIViewController()
    }

    func bind(
        onOpen: @escaping (String, String, String, String) -> Void,
        onPlay: @escaping (String, String, String, String) -> Void,
        onChooseBoards: @escaping () -> Void
    ) {
        host?.bind(onOpen: onOpen, onPlay: onPlay, onChooseBoards: onChooseBoards)
    }

    deinit {
        host?.dispose()
    }
}

/// The shared feed controller. Shown in the posts tab only while the feed flag is on.
private struct SharedFeedPane: UIViewControllerRepresentable {
    var host: IosFeedHostBox
    var onOpen: (String, String, String, String) -> Void
    var onPlay: (String, String, String, String) -> Void
    var onChooseBoards: () -> Void

    func makeUIViewController(context: Context) -> UIViewController {
        host.controller(onOpen: onOpen, onPlay: onPlay, onChooseBoards: onChooseBoards)
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {
        host.bind(onOpen: onOpen, onPlay: onPlay, onChooseBoards: onChooseBoards)
    }
}

struct NativeRootView: View {
    /// Nil when this reader is the root, as it is today.
    private let hosted: HostedReaderTabs?
    @ObservedObject private var hostedTabs: HostedReaderTabs
    @State private var showHostedSearch: Bool = false
    /// Hosted on iPad there is no sidebar to reveal the list from, so the list stays on screen.
    @State private var hostedColumns: NavigationSplitViewVisibility = .all

    init(hosted: HostedReaderTabs? = nil) {
        self.hosted = hosted
        _hostedTabs = ObservedObject(wrappedValue: hosted ?? HostedReaderTabs())
    }

    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.scenePhase) private var scenePhase
    @State private var selectedThreadId: String?
    @State private var sharedThread: SharedOpenedThread?
    @State private var sharedPlayback: SharedPlayback?
    @State private var feedHost = IosFeedHostBox()
    @State private var selectedTab: NativeTab = .posts
    @State private var catalogBoard: NativeBoardItem? = nil
    @State private var showJumpBar: Bool = false
    @State private var activeBoardTitle: String = "Home"
    @State private var activeProviderId: String?
    @State private var activeBoardCode: String?
    @State private var boards: [NativeBoardItem] = []
    @State private var feedPosts: [NativeFeedPost] = []
    @State private var feedLoading: Bool = false
    @State private var feedFailure: String?
    @State private var boardsLoading: Bool = false
    @State private var boardsFailure: String?
    @State private var libraryPosts: [NativeFeedPost] = []
    @State private var searchQuery: String = ""
    @State private var showAll: Bool = false
    // Bumped when the shared swipe, back or launch settings change, so views read them again.
    @State private var gestureRevision: Int = 0
    // Kept across launches in the app's own defaults; the shared settings store has no rows for these yet.
    @AppStorage("orbin.native.commentTheme") private var commentThemeId: String = NativeCommentTheme.rainbow.id
    @AppStorage("orbin.native.compactMode") private var compactMode: Bool = false
    @AppStorage("orbin.native.largeCards") private var largeCards: Bool = false
    @State private var hiddenThreadOrder: [String] = []
    @State private var hiddenThreadSet: Set<String> = []
    @State private var sortOrder: NativeSortOrder = .recent
    @State private var librarySection: NativeLibrarySection = .watched
    @State private var openedLibraryThread: NativeFeedPost?
    @AppStorage("orbin.native.textSize") private var textSize: String = "Normal"
    @State private var themeModeName: String = "SYSTEM"
    @State private var accentThemeName: String = "ORBIN"
    @State private var didStartInitialLoad: Bool = false
    @State private var cachedVisiblePosts: [NativeFeedPost] = []
    @State private var cachedSearchMatches: [NativeFeedPost] = []
    @State private var lastObservedDisplay: (compact: Bool, large: Bool, commentTheme: String, textSize: String)?

    private var nativeColorScheme: ColorScheme? {
        switch themeModeName {
        case "LIGHT": return .light
        case "DARK": return .dark
        default: return nil
        }
    }

    private var nativeAccentColor: Color {
        // The same launch value as the settings screen and SettingsViewModel, so the accent agrees.
        let redesign = SettingsHostKt.settingsRedesignEnabled()
        if redesign {
            let packed = Int(
                IosAccentKt.iosAccentArgb(redesign: redesign, accentName: accentThemeName, customColorArgb: 0)
            )
            return color(from: packed)
        }
        switch accentThemeName {
        case "CYAN": return .cyan
        case "BLUE": return .blue
        case "INDIGO": return .indigo
        case "VIOLET", "PURPLE": return .purple
        case "FUCHSIA", "PINK", "ROSE": return .pink
        case "RED": return .red
        case "AMBER": return .orange
        case "LIME", "GREEN", "EMERALD": return .green
        case "TEAL": return .teal
        default: return .accentColor
        }
    }

    /// [argb] is the packed violet token from the shared palette, not a colour written in this file.
    private func color(from argb: Int) -> Color {
        let value = UInt32(truncatingIfNeeded: argb)
        let red = Double((value >> 16) & 0xFF) / 255.0
        let green = Double((value >> 8) & 0xFF) / 255.0
        let blue = Double(value & 0xFF) / 255.0
        return Color(red: red, green: green, blue: blue)
    }

    private var nativeDynamicTypeSize: DynamicTypeSize? {
        switch textSize {
        case "Small": return .small
        case "Large": return .large
        case "Extra Large": return .xLarge
        default: return nil
        }
    }

    private var commentTheme: NativeCommentTheme {
        [NativeCommentTheme.rainbow, .ocean, .forest, .monochrome].first { $0.id == commentThemeId } ?? .rainbow
    }

    private var commentThemeBinding: Binding<NativeCommentTheme> {
        Binding(get: { commentTheme }, set: { commentThemeId = $0.id })
    }

    private func recomputeVisiblePosts() {
        let base = feedPosts.filter { !$0.isHidden }
        switch sortOrder {
        case .recent:
            cachedVisiblePosts = base
        case .mostReplies:
            cachedVisiblePosts = base.sorted { $0.replyCount > $1.replyCount }
        case .mostMedia:
            cachedVisiblePosts = base.sorted { $0.fileCount > $1.fileCount }
        }
        if searchShown {
            recomputeSearchMatches()
        }
    }

    /// Search is a tab of its own when this reader is the root, and a sheet when it is hosted.
    private var searchShown: Bool {
        selectedTab == .search || showHostedSearch
    }

    private func recomputeSearchMatches() {
        if searchQuery.isEmpty {
            cachedSearchMatches = cachedVisiblePosts
        } else {
            cachedSearchMatches = cachedVisiblePosts.filter {
                $0.title.localizedCaseInsensitiveContains(searchQuery) ||
                    $0.boardCode.localizedCaseInsensitiveContains(searchQuery) ||
                    $0.excerpt.localizedCaseInsensitiveContains(searchQuery)
            }
        }
    }

    private func persistDisplayPreferences() {
        if let observed = lastObservedDisplay,
           observed.compact == compactMode,
           observed.large == largeCards,
           observed.commentTheme == commentThemeId,
           observed.textSize == textSize {
            return
        }
        lastObservedDisplay = (compactMode, largeCards, commentThemeId, textSize)
        NativeSettingsController.shared.setIosDisplayPreferences(
            compactPosts: compactMode,
            largeCards: largeCards,
            commentTheme: commentThemeId,
            textSize: textSize
        )
    }

    var body: some View {
        Group {
            if hosted != nil {
                hostedLayout
            } else if horizontalSizeClass == .regular {
                ipadLayout
            } else {
                phoneLayout
            }
        }
        .preferredColorScheme(nativeColorScheme)
        .tint(nativeAccentColor)
        .modifier(OptionalDynamicTypeSize(size: nativeDynamicTypeSize))
        .background { keyboardShortcuts }
        .task {
            let (ordered, set) = await Task.detached(priority: .utility) { () -> ([String], Set<String>) in
                let raw = NativeHiddenThreadsStore.load()
                let items = raw.split(separator: "\n").map(String.init)
                return (items, Set(items))
            }.value
            hiddenThreadOrder = ordered
            hiddenThreadSet = set
            if !feedPosts.isEmpty {
                feedPosts = feedPosts.map { post in
                    var updated = post
                    updated.isHidden = set.contains(post.id)
                    return updated
                }
            }
        }
        .onAppear {
            guard !didStartInitialLoad else { return }
            didStartInitialLoad = true
            NativeSettingsController.shared.observeAppearance { theme, _, accent in
                DispatchQueue.main.async {
                    themeModeName = theme
                    accentThemeName = accent
                }
            }
            NativeSettingsController.shared.observeDisplay { compact, large, commentTheme, size in
                DispatchQueue.main.async {
                    let compactBool = compact.boolValue
                    let largeBool = large.boolValue
                    lastObservedDisplay = (compactBool, largeBool, commentTheme, size)
                    if compactMode != compactBool { compactMode = compactBool }
                    if largeCards != largeBool { largeCards = largeBool }
                    if commentThemeId != commentTheme { commentThemeId = commentTheme }
                    if textSize != size { textSize = size }
                }
            }
            loadInitialData()
        }
        .onChange(of: scenePhase) { phase in
            if phase == .active {
                handlePendingQuickAction(QuickActions.shared.consumePending())
            }
        }
        .onReceive(NotificationCenter.default.publisher(for: NSNotification.Name("OrbinClearNativeCaches"))) { _ in
            NativeHiddenThreadsStore.clear()
            hiddenThreadOrder = []
            hiddenThreadSet = []
            if !feedPosts.isEmpty {
                feedPosts = feedPosts.map { post in
                    var updated = post
                    updated.isHidden = false
                    return updated
                }
            }
        }
        .onChange(of: sortOrder) { _ in recomputeVisiblePosts() }
        .onChange(of: feedPosts) { _ in recomputeVisiblePosts() }
        .onChange(of: searchQuery) { _ in
            if searchShown {
                recomputeSearchMatches()
            }
        }
        .onChange(of: showHostedSearch) { shown in
            if shown {
                recomputeSearchMatches()
            }
        }
        .onReceive(hostedTabs.$tab) { tab in
            if hosted != nil, selectedTab != tab {
                selectedTab = tab
            }
        }
        .onChange(of: selectedTab) { tab in
            // A tab this reader opened itself; the root's own choices already match.
            if let hosted, tab != hosted.tab {
                hosted.onOpen(tab)
            }
        }
        .onChange(of: selectedTab) { tab in
            if tab == .search {
                recomputeSearchMatches()
            }
        }
        .onChange(of: compactMode) { _ in persistDisplayPreferences() }
        .onChange(of: largeCards) { _ in persistDisplayPreferences() }
        .onChange(of: commentThemeId) { _ in persistDisplayPreferences() }
        .onChange(of: textSize) { _ in persistDisplayPreferences() }
        .sheet(isPresented: $showJumpBar) {
            NativeJumpBarSheet(
                onSelect: { entry in
                    selectEntry(entry)
                    showJumpBar = false
                },
                onFavoritesChanged: { syncFavorites() }
            )
            .presentationDetents([.medium, .large])
        }
    }

    private var phoneLayout: some View {
        TabView(selection: $selectedTab) {
            NavigationStack {
                postsFeedView(selectedThreadId: nil)
            }
            .tabItem {
                Label(NativeTab.posts.title, systemImage: NativeTab.posts.icon)
            }
            .tag(NativeTab.posts)

            NavigationStack {
                boardsView
            }
            .tabItem {
                Label(NativeTab.boards.title, systemImage: NativeTab.boards.icon)
            }
            .tag(NativeTab.boards)

            NavigationStack {
                libraryView(selectedThreadId: nil)
            }
            .tabItem {
                Label(NativeTab.library.title, systemImage: NativeTab.library.icon)
            }
            .tag(NativeTab.library)

            NavigationStack {
                searchView(selectedThreadId: nil)
            }
            .tabItem {
                Label(NativeTab.search.title, systemImage: NativeTab.search.icon)
            }
            .tag(NativeTab.search)

            NavigationStack {
                settingsView
            }
            .tabItem {
                Label(NativeTab.settings.title, systemImage: NativeTab.settings.icon)
            }
            .tag(NativeTab.settings)
        }
    }

    private var ipadLayout: some View {
        NavigationSplitView {
            List(
                NativeTab.allCases,
                selection: Binding<NativeTab?>(
                    get: { selectedTab },
                    set: { if let tab = $0 { selectedTab = tab } }
                )
            ) { tab in
                Label(tab.title, systemImage: tab.icon)
                    .tag(tab)
                    .accessibilityIdentifier("reader-sidebar-\(tab.rawValue)")
            }
            .navigationTitle("Orbin")
            .listStyle(.sidebar)
        } content: {
            tabContent(selectedTab, selectedThreadId: $selectedThreadId)
        } detail: {
            threadDetail
        }
    }

    /// The opened thread beside the list on iPad, or a prompt to pick one.
    @ViewBuilder
    private var threadDetail: some View {
        if selectedTab == .posts, let opened = sharedThread {
            NativeThreadView(
                providerId: opened.provider,
                boardCode: opened.board,
                threadId: opened.thread,
                threadTitle: opened.title,
                webUrl: "",
                commentTheme: commentTheme
            )
            .id(opened.id)
        } else if let selectedPost = feedPosts.first(where: { $0.id == selectedThreadId })
            ?? libraryPosts.first(where: { $0.id == selectedThreadId }) {
            NativeThreadView(
                providerId: selectedPost.providerId,
                boardCode: selectedPost.boardCode,
                threadId: selectedPost.threadId,
                threadTitle: selectedPost.title,
                webUrl: selectedPost.webUrl,
                commentTheme: commentTheme
            )
            .id(selectedPost.id)
        } else {
            VStack(spacing: 12) {
                Image(systemName: "bubble.left.and.bubble.right")
                    .font(.system(size: 48))
                    .foregroundStyle(.secondary)
                Text("Select a thread to view discussion")
                    .font(.title3.weight(.medium))
                    .foregroundStyle(.secondary)
            }
        }
    }

    @ViewBuilder
    private func tabContent(_ tab: NativeTab, selectedThreadId: Binding<String?>?) -> some View {
        switch tab {
        case .posts:
            postsFeedView(selectedThreadId: selectedThreadId)
        case .boards:
            boardsView
        case .library:
            libraryView(selectedThreadId: selectedThreadId)
        case .search:
            searchView(selectedThreadId: selectedThreadId)
        case .settings:
            settingsView
        }
    }

    /// Inside the Compose root: the root's tab bar replaces this reader's tab bar and iPad sidebar.
    /// iPad keeps the opened thread beside the list.
    @ViewBuilder
    private var hostedLayout: some View {
        if horizontalSizeClass == .regular {
            NavigationSplitView(columnVisibility: $hostedColumns) {
                hostedSelectedTab
            } detail: {
                threadDetail
            }
            .navigationSplitViewStyle(.balanced)
        } else {
            hostedTabStack
        }
    }

    /// iPad: only the selected tab, in the list column, as the existing iPad layout does. Every view
    /// in that column adds its toolbar to the column's one bar, hidden or not, so a hidden tab kept
    /// loaded would leave its toolbar there. Switching tabs rebuilds the tab at its top; keeping
    /// each tab's place on iPad comes with the Phase 3 sidebar.
    private var hostedSelectedTab: some View {
        let tab = hostedTabs.tab
        return withHostedSearchSheet(
            hostedTabContent(tab, selectedThreadId: $selectedThreadId)
                .id("\(tab.rawValue)-\(hostedTabs.resets[tab, default: 0])")
        )
    }

    /// Phone: each loaded tab, kept while hidden so it keeps its place; a reset rebuilds it at its
    /// top. Tabs the root has not opened yet are not built. Each tab has its own navigation stack,
    /// so a hidden tab's toolbar is hidden with it.
    private var hostedTabStack: some View {
        withHostedSearchSheet(ZStack {
            ForEach(HostedReaderTabs.rootTabs.filter { hostedTabs.loaded.contains($0) }) { tab in
                let shown = tab == hostedTabs.tab
                NavigationStack { hostedTabContent(tab, selectedThreadId: nil) }
                .id(hostedTabs.resets[tab, default: 0])
                .opacity(shown ? 1 : 0)
                .allowsHitTesting(shown)
                .accessibilityHidden(!shown)
            }
        })
    }

    /// Search, opened as a sheet from the search button on Posts. The sheet is the shared screen
    /// while the destination flag is on, and the old search of loaded threads while it is off.
    private func withHostedSearchSheet<Content: View>(_ content: Content) -> some View {
        content.sheet(isPresented: $showHostedSearch) {
            NavigationStack {
                searchView(selectedThreadId: nil)
                    .escapeDismisses { showHostedSearch = false }
                    .toolbar {
                        ToolbarItem(placement: .confirmationAction) {
                            Button("Done") { showHostedSearch = false }
                        }
                    }
            }
        }
    }

    /// Posts carries the search action the root's design puts in the top bar.
    @ViewBuilder
    private func hostedTabContent(_ tab: NativeTab, selectedThreadId: Binding<String?>?) -> some View {
        if tab == .posts {
            tabContent(tab, selectedThreadId: selectedThreadId)
                .toolbar {
                    ToolbarItem(placement: .primaryAction) {
                        Button {
                            showHostedSearch = true
                        } label: {
                            Label(NativeTab.search.title, systemImage: NativeTab.search.icon)
                        }
                        .accessibilityIdentifier("hosted-reader-search")
                    }
                }
        } else {
            tabContent(tab, selectedThreadId: selectedThreadId)
        }
    }

    @ViewBuilder
    private func postsFeedView(selectedThreadId: Binding<String?>?) -> some View {
        if FeedHostKt.feedScreenEnabled() {
            sharedFeed()
        } else {
            NativeFeedListView(
                boardTitle: activeBoardTitle,
                posts: cachedVisiblePosts,
                isFavoriteBoard: activeBoardIsFavorite,
                commentTheme: commentTheme,
                compactMode: $compactMode,
                sortOrder: $sortOrder,
                selectedPostId: selectedThreadId,
                onTapTitle: { showJumpBar = true },
                onRefresh: { refreshFeed() },
                loading: feedLoading,
                failure: feedFailure,
                onToggleFavorite: { toggleActiveFavorite() },
                onExecuteAction: { postId, action in
                    executePostAction(postId: postId, action: action.name)
                }
            )
        }
    }

    /// The shared feed, inside the posts tab. Open, play and choose boards use the navigation already on this screen.
    @ViewBuilder
    private func sharedFeed() -> some View {
        let pane =
            SharedFeedPane(
                host: feedHost,
                onOpen: { provider, board, thread, title in
                    guard let threadId = Int64(thread), threadId > 0 else { return }
                    sharedThread = SharedOpenedThread(
                        provider: provider,
                        board: board,
                        thread: threadId,
                        title: title
                    )
                },
                onPlay: { provider, board, thread, url in
                    guard let threadId = Int64(thread), threadId > 0 else { return }
                    sharedPlayback = SharedPlayback(
                        provider: provider,
                        board: board,
                        thread: threadId,
                        url: url
                    )
                },
                onChooseBoards: { selectedTab = .boards }
            )
            .fullScreenCover(item: $sharedPlayback) { play in
                if let url = URL(string: play.url) {
                    NativeMediaViewer(
                        items: [NativeMediaItem(id: play.url, url: url, isVideo: true, kind: "VIDEO")],
                        providerId: play.provider,
                        boardCode: play.board,
                        threadId: play.thread,
                        onDismiss: { sharedPlayback = nil }
                    )
                }
            }
        if horizontalSizeClass == .compact {
            pane.navigationDestination(
                isPresented: Binding(
                    get: { sharedThread != nil },
                    set: { isPresented in
                        if !isPresented { sharedThread = nil }
                    }
                )
            ) {
                if let opened = sharedThread {
                    NativeThreadView(
                        providerId: opened.provider,
                        boardCode: opened.board,
                        threadId: opened.thread,
                        threadTitle: opened.title,
                        webUrl: "",
                        commentTheme: commentTheme
                    )
                }
            }
        } else {
            pane
        }
    }

    private func setBoardFavorite(_ board: NativeBoardItem, favorite: Bool) {
        NativeJumpController.shared.setFavorite(
            providerId: board.providerId,
            boardCode: board.code,
            favorite: favorite
        )
        if let index = boards.firstIndex(where: { $0.id == board.id }) {
            boards[index].isFavorite = favorite
        }
    }

    @ViewBuilder
    private var boardsView: some View {
        Group {
            if RedesignHostKt.redesignBoardsEnabled() {
                RedesignBoardList { providerId, code, title in
                    let board = boards.first { $0.providerId == providerId && $0.code == code }
                        ?? NativeBoardItem(
                            id: "\(providerId)#\(code)",
                            providerId: providerId,
                            code: code,
                            title: title,
                            siteLabel: "",
                            isFavorite: false
                        )
                    if RedesignHostKt.redesignCatalogEnabled() {
                        catalogBoard = board
                    } else {
                        selectBoard(board)
                        selectedTab = .posts
                    }
                }
            } else {
                legacyBoards
            }
        }
        .orbinScreenCover(item: $catalogBoard) { board in
            if RedesignHostKt.redesignCatalogEnabled() {
                CatalogBoardCover(board: board, commentTheme: commentTheme) {
                    catalogBoard = nil
                }
            }
        }
    }

    private var legacyBoards: some View {
        List {
            let favoriteBoards = boards.filter { $0.isFavorite }
            if !favoriteBoards.isEmpty {
                Section("Favorites") {
                    ForEach(favoriteBoards) { board in
                        nativeBoardRow(board)
                            .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                                Button {
                                    setBoardFavorite(board, favorite: false)
                                } label: {
                                    Label("Unfavorite", systemImage: "star.slash")
                                }
                                .tint(.orange)
                            }
                    }
                }
            }
            Section("All Boards") {
                ForEach(boards) { board in
                    nativeBoardRow(board)
                        .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                            Button {
                                setBoardFavorite(board, favorite: !board.isFavorite)
                            } label: {
                                Label(
                                    board.isFavorite ? "Unfavorite" : "Favorite",
                                    systemImage: board.isFavorite ? "star.slash" : "star"
                                )
                            }
                            .tint(board.isFavorite ? .orange : .yellow)
                        }
                }
            }
        }
        .listStyle(.insetGrouped)
        .overlay {
            if boards.isEmpty {
                NativeLoadStatus(
                    loading: boardsLoading,
                    failure: boardsFailure,
                    empty: "No boards to show.",
                    retry: loadBoardList
                )
            }
        }
        .refreshable { loadBoardList() }
        .navigationTitle("Boards")
    }

    private struct LibraryComposeHost: UIViewControllerRepresentable {
        let section: String
        let onOpenThread: (String, String, KotlinLong, String) -> Void

        func makeUIViewController(context: Context) -> UIViewController {
            LibraryHostKt.makeLibraryController(
                section: section,
                onOpenThread: onOpenThread,
                onOpenFile: { _ in }
            )
        }

        func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
    }

    @ViewBuilder
    private func libraryView(selectedThreadId: Binding<String?>?) -> some View {
        if LibraryFlagsKt.libraryScreenEnabled() {
            sharedLibrary(selectedThreadId: selectedThreadId)
        } else {
            legacyLibrary(selectedThreadId: selectedThreadId)
        }
    }

    /// The shared Library screen. Shown only while the per-destination flag is on.
    private func sharedLibrary(selectedThreadId: Binding<String?>?) -> some View {
        LibraryComposeHost(section: librarySection.rawValue) { provider, board, thread, title in
            let threadId = thread.int64Value
            if let selected = selectedThreadId {
                selected.wrappedValue = "\(provider)/\(board)/\(threadId)"
            }
            openedLibraryThread = NativeFeedPost(
                id: "\(provider)/\(board)/\(threadId)",
                providerId: provider,
                boardCode: board,
                threadId: threadId,
                siteLabel: "",
                title: title,
                excerpt: "",
                timeLabel: "",
                replyCount: 0,
                fileCount: 0,
                thumbnailUrl: nil,
                webUrl: nil
            )
        }
        .navigationDestination(
            isPresented: Binding(
                get: { openedLibraryThread != nil && selectedThreadId == nil },
                set: { if !$0 { openedLibraryThread = nil } }
            )
        ) {
            if let post = openedLibraryThread {
                NativeThreadView(
                    providerId: post.providerId,
                    boardCode: post.boardCode,
                    threadId: post.threadId,
                    threadTitle: post.title,
                    webUrl: post.webUrl,
                    commentTheme: commentTheme
                )
            }
        }
        .navigationTitle("Library")
    }

    private func legacyLibrary(selectedThreadId: Binding<String?>?) -> some View {
        VStack(spacing: 0) {
            Picker("Section", selection: $librarySection) {
                ForEach(NativeLibrarySection.allCases) { section in
                    Text(section.rawValue).tag(section)
                }
            }
            .pickerStyle(.segmented)
            .padding(.horizontal)
            .padding(.vertical, 8)

            List(libraryPosts) { post in
                Group {
                    if let selected = selectedThreadId {
                        Button {
                            selected.wrappedValue = post.id
                        } label: {
                            libraryRowContent(post: post)
                        }
                        .buttonStyle(.plain)
                        .listRowBackground(
                            selected.wrappedValue == post.id ?
                                Color.accentColor.opacity(0.12) : Color.clear
                        )
                    } else {
                        NavigationLink {
                            NativeThreadView(
                                providerId: post.providerId,
                                boardCode: post.boardCode,
                                threadId: post.threadId,
                                threadTitle: post.title,
                                webUrl: post.webUrl,
                                commentTheme: commentTheme
                            )
                        } label: {
                            libraryRowContent(post: post)
                        }
                    }
                }
                .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                    if librarySection == .watched {
                        Button(role: .destructive) {
                            NativeReaderController.shared.toggleWatch(
                                providerId: post.providerId,
                                boardCode: post.boardCode,
                                threadId: post.threadId,
                                title: post.title
                            ) {
                                loadLibrary()
                            }
                        } label: {
                            Label("Unwatch", systemImage: "eye.slash")
                        }
                    } else if librarySection == .saved {
                        Button(role: .destructive) {
                            NativeReaderController.shared.toggleBookmark(
                                providerId: post.providerId,
                                boardCode: post.boardCode,
                                threadId: post.threadId,
                                title: post.title
                            ) {
                                loadLibrary()
                            }
                        } label: {
                            Label("Remove", systemImage: "bookmark.slash")
                        }
                    }
                }
            }
        }
        .overlay {
            if libraryPosts.isEmpty {
                NativeLoadStatus(loading: false, failure: nil, empty: "Nothing here yet.", retry: loadLibrary)
            }
        }
        .onAppear { loadLibrary() }
        .onChange(of: librarySection) { _ in loadLibrary() }
        .navigationTitle("Library")
    }

    /// Library comes from bookmarks and history on the device, so it shows even when sites don't load.
    private func loadLibrary() {
        NativeReaderController.shared.loadLibrary(section: librarySection.kind) { records in
            DispatchQueue.global(qos: .userInitiated).async {
                let mapped = records.map { Self.mapFeedPost(from: $0, hidden: []) }
                DispatchQueue.main.async {
                    libraryPosts = mapped
                }
            }
        }
    }

    private func libraryRowContent(post: NativeFeedPost) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack {
                Text("/\(post.boardCode)/ · \(post.siteLabel)")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                Spacer()
                if post.isWatched {
                    Image(systemName: "eye.fill")
                        .font(.caption2)
                        .foregroundStyle(.blue)
                }
                if post.isSaved {
                    Image(systemName: "bookmark.fill")
                        .font(.caption2)
                        .foregroundStyle(.orange)
                }
            }
            Text(post.title)
                .font(.body.weight(.medium))
        }
    }

    @ViewBuilder
    private func searchView(selectedThreadId: Binding<String?>?) -> some View {
        if SearchDestinationKt.searchDestinationEnabled() {
            SharedSearchHost(commentTheme: commentTheme)
        } else {
            legacySearchView(selectedThreadId: selectedThreadId)
        }
    }

    private func legacySearchView(selectedThreadId: Binding<String?>?) -> some View {
        List(cachedSearchMatches) { post in
            if let selected = selectedThreadId {
                Button {
                    selected.wrappedValue = post.id
                } label: {
                    libraryRowContent(post: post)
                }
                .buttonStyle(.plain)
                .listRowBackground(
                    selected.wrappedValue == post.id ?
                        Color.accentColor.opacity(0.12) : Color.clear
                )
            } else {
                NavigationLink {
                    NativeThreadView(
                        providerId: post.providerId,
                        boardCode: post.boardCode,
                        threadId: post.threadId,
                        threadTitle: post.title,
                        webUrl: post.webUrl,
                        commentTheme: commentTheme
                    )
                } label: {
                    libraryRowContent(post: post)
                }
            }
        }
        .overlay {
            if cachedSearchMatches.isEmpty {
                NativeLoadStatus(
                    loading: false,
                    failure: nil,
                    empty: searchQuery.isEmpty ? "No threads loaded yet." : "No matching threads.",
                    retry: {}
                )
            }
        }
        .searchable(text: $searchQuery, prompt: "Search loaded threads…")
        .navigationTitle("Search")
    }

    @ViewBuilder private var settingsView: some View {
        if SettingsHostKt.settingsRedesignEnabled() {
            SettingsComposeView()
                .onAppear { settingsDidAppear() }
                .onChange(of: hostedTabs.tab) { tab in
                    if tab == .settings { settingsDidAppear() }
                }
                .onChange(of: selectedTab) { tab in
                    if tab == .settings { settingsDidAppear() }
                }
        } else {
            NativeSettingsView(
                revision: gestureRevision,
                commentTheme: commentThemeBinding,
                compactMode: $compactMode
            )
        }
    }

    /// Measures caches again, and closes `SettingsFirstDraw` once, on the turn after Settings appears.
    private func settingsDidAppear() {
        SettingsHostKt.notifySettingsAppeared()
        DispatchQueue.main.async {
            SettingsFirstDrawSignpost.end()
        }
    }

    @ViewBuilder private var keyboardShortcuts: some View {
        Group {
            Button("Next Thread") { selectNextThread() }
                .keyboardShortcut("j", modifiers: [])
            Button("Previous Thread") { selectPreviousThread() }
                .keyboardShortcut("k", modifiers: [])
            Button("Refresh Feed") { refreshFeed() }
                .keyboardShortcut("r", modifiers: .command)
            Button("Close Thread") { selectedThreadId = nil }
                .keyboardShortcut(.escape, modifiers: [])
        }
        .frame(width: 0, height: 0)
        .opacity(0)
    }

    private func selectNextThread() {
        guard !cachedVisiblePosts.isEmpty else { return }
        if let current = selectedThreadId,
           let idx = cachedVisiblePosts.firstIndex(where: { $0.id == current }) {
            let nextIdx = min(idx + 1, cachedVisiblePosts.count - 1)
            selectedThreadId = cachedVisiblePosts[nextIdx].id
        } else {
            selectedThreadId = cachedVisiblePosts.first?.id
        }
    }

    private func selectPreviousThread() {
        guard !cachedVisiblePosts.isEmpty else { return }
        if let current = selectedThreadId,
           let idx = cachedVisiblePosts.firstIndex(where: { $0.id == current }) {
            let prevIdx = max(idx - 1, 0)
            selectedThreadId = cachedVisiblePosts[prevIdx].id
        } else {
            selectedThreadId = cachedVisiblePosts.last?.id
        }
    }

    private var activeBoardIsFavorite: Bool? {
        guard let provider = activeProviderId, let code = activeBoardCode else { return nil }
        return boards.first { $0.providerId == provider && $0.code == code }?.isFavorite ?? false
    }

    /// Favorites from inside a board: the star in the board's toolbar.
    private func toggleActiveFavorite() {
        guard let provider = activeProviderId, let code = activeBoardCode else { return }
        let favorite = !(activeBoardIsFavorite ?? false)
        NativeJumpController.shared.setFavorite(providerId: provider, boardCode: code, favorite: favorite)
        syncFavorites()
        NativeReaderBridge.shared.triggerActionCommittedHaptic()
    }

    private func syncFavorites() {
        let favoriteKeys = Set(
            NativeJumpController.shared.jumpBarEntries(query: "")
                .filter(\.isFavorite)
                .compactMap { entry -> String? in
                    guard let provider = entry.providerId, let code = entry.code else { return nil }
                    return "\(provider)#\(code)"
                }
        )
        for index in boards.indices {
            let key = "\(boards[index].providerId)#\(boards[index].code)"
            let fav = favoriteKeys.contains(key)
            if boards[index].isFavorite != fav {
                boards[index].isFavorite = fav
            }
        }
    }

    /// Opens a Jump Bar row: Home, All, a listed board or a typed board code.
    private func selectEntry(_ entry: NativeJumpEntry) {
        switch entry.kind {
        case "home":
            showFeed(title: "Home", providerId: nil, code: nil, all: false)
        case "all":
            showFeed(title: "All", providerId: nil, code: nil, all: true)
        default:
            guard let code = entry.code else { return }
            showFeed(title: "/\(code)/", providerId: entry.providerId, code: code, all: false)
        }
    }

    private func showFeed(title: String, providerId: String?, code: String?, all: Bool) {
        activeBoardTitle = title
        activeProviderId = providerId
        activeBoardCode = code
        showAll = all
        refreshFeed()
    }

    private func handlePendingQuickAction(_ tab: QuickActionTab?) {
        guard let tab else { return }
        switch tab {
        case .feed:
            selectedTab = .posts
        case .downloads:
            librarySection = .saved
            selectedTab = .library
        case .boards:
            selectedTab = .boards
        case .watched:
            librarySection = .watched
            selectedTab = .library
        default:
            break
        }
        QuickActions.shared.opened()
    }

    private func loadInitialData() {
        _ = QuickActions.shared.observePending { tab in
            DispatchQueue.main.async {
                handlePendingQuickAction(tab)
            }
        }
        NativeGestureController.shared.observeGestureSettings {
            DispatchQueue.main.async { gestureRevision += 1 }
        }
        loadBoardList()
        // The default board on launch, from the shared settings.
        NativeJumpController.shared.loadLaunchTarget { target in
            DispatchQueue.main.async {
                switch target.kind {
                case "all":
                    showFeed(title: "All", providerId: nil, code: nil, all: true)
                case "board":
                    showFeed(
                        title: "/\(target.code ?? "")/",
                        providerId: target.providerId,
                        code: target.code,
                        all: false
                    )
                default:
                    refreshFeed()
                }
            }
        }
    }

    /// Loads the boards as each site answers; a failure shows its reason instead of an empty list.
    private func loadBoardList() {
        boardsLoading = true
        NativeReaderController.shared.loadBoards { records, loading, failure in
            let loadingValue = loading.boolValue
            DispatchQueue.global(qos: .userInitiated).async {
                let mapped = records.map {
                    NativeBoardItem(
                        id: $0.id,
                        providerId: $0.providerId,
                        code: $0.code,
                        title: $0.title,
                        siteLabel: $0.siteLabel,
                        isFavorite: $0.isFavorite
                    )
                }
                DispatchQueue.main.async {
                    boards = mapped
                    boardsLoading = loadingValue
                    boardsFailure = failure
                }
            }
        }
    }

    private static func mapFeedPost(from record: NativeFeedRecord, hidden: Set<String>) -> NativeFeedPost {
        NativeFeedPost(
            id: record.id,
            providerId: record.providerId,
            boardCode: record.boardCode,
            threadId: record.threadId,
            siteLabel: record.siteLabel,
            title: record.title,
            excerpt: record.excerpt,
            timeLabel: record.timeLabel,
            replyCount: Int(record.replyCount),
            fileCount: Int(record.fileCount),
            isWatched: record.isWatched,
            isSaved: record.isSaved,
            isUnread: record.isUnread,
            thumbnailUrl: record.thumbnailUrl,
            thumbnailURL: record.thumbnailUrl.flatMap(URL.init(string:)),
            webUrl: record.webUrl,
            isHidden: hidden.contains(record.id),
            video: record.video.map { NativeMediaItem($0) },
            isCovered: record.isCovered
        )
    }

    private func selectBoard(_ board: NativeBoardItem) {
        showFeed(title: "/\(board.code)/", providerId: board.providerId, code: board.code, all: false)
    }

    private func refreshFeed() {
        feedLoading = true
        feedFailure = nil
        let hiddenSnapshot = hiddenThreadSet
        let apply: ([NativeFeedRecord], KotlinBoolean, String?) -> Void = { records, loading, failure in
            let loadingValue = loading.boolValue
            DispatchQueue.global(qos: .userInitiated).async {
                let mapped = records.map { Self.mapFeedPost(from: $0, hidden: hiddenSnapshot) }
                DispatchQueue.main.async {
                    let currentHidden = hiddenThreadSet
                    if currentHidden != hiddenSnapshot {
                        feedPosts = mapped.map { post in
                            var updated = post
                            updated.isHidden = currentHidden.contains(post.id)
                            return updated
                        }
                    } else {
                        feedPosts = mapped
                    }
                    feedLoading = loadingValue
                    feedFailure = failure
                }
            }
        }
        if showAll {
            NativeReaderController.shared.loadAllFeed(onUpdate: apply)
        } else {
            NativeReaderController.shared.loadFeed(
                providerId: activeProviderId,
                boardCode: activeBoardCode,
                onUpdate: apply
            )
        }
    }

    /// Runs a swipe or context-menu action on a feed post. Every action is read-only.
    private func executePostAction(postId: String, action: String) {
        guard let idx = feedPosts.firstIndex(where: { $0.id == postId }) else { return }
        let post = feedPosts[idx]
        switch action {
        case "WATCH":
            feedPosts[idx].isWatched.toggle()
            NativeReaderController.shared.toggleWatch(
                providerId: post.providerId,
                boardCode: post.boardCode,
                threadId: post.threadId,
                title: post.title
            )
        case "SAVE":
            feedPosts[idx].isSaved.toggle()
            NativeReaderController.shared.toggleBookmark(
                providerId: post.providerId,
                boardCode: post.boardCode,
                threadId: post.threadId,
                title: post.title
            )
        case "HIDE", "COLLAPSE":
            feedPosts[idx].isHidden = true
            // Newest last; the oldest fall off so the stored list stays small.
            if hiddenThreadSet.insert(post.id).inserted {
                hiddenThreadOrder.append(post.id)
                if hiddenThreadOrder.count > 500 {
                    let overflow = hiddenThreadOrder.count - 500
                    let removed = hiddenThreadOrder.prefix(overflow)
                    hiddenThreadOrder.removeFirst(overflow)
                    for id in removed {
                        hiddenThreadSet.remove(id)
                    }
                }
            }
            NativeHiddenThreadsStore.save(hiddenThreadOrder.joined(separator: "\n"))
        case "SHARE":
            var items: [Any] = [post.title]
            if let link = post.webUrl, let url = URL(string: link) { items.append(url) }
            nativePresentShare(items)
        case "COPY_LINK":
            nativeCopyLocalOnly(post.webUrl)
        case "COPY_TEXT":
            nativeCopyLocalOnly(post.excerpt.isEmpty ? post.title : "\(post.title)\n\n\(post.excerpt)")
        case "OPEN_IN_BROWSER":
            guard let link = post.webUrl else { return }
            NativeUiLinks.shared.open(url: link)
        case "OPEN_BOARD":
            showFeed(title: "/\(post.boardCode)/", providerId: post.providerId, code: post.boardCode, all: false)
        default:
            return
        }
        NativeReaderBridge.shared.triggerActionCommittedHaptic()
    }

    @ViewBuilder
    private func nativeBoardRow(_ board: NativeBoardItem) -> some View {
        Button {
            if RedesignHostKt.redesignCatalogEnabled() {
                catalogBoard = board
            } else {
                selectBoard(board)
                selectedTab = .posts
            }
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

enum NativeFeedDisplayMode: String, CaseIterable {
    case card = "Card"
    case fullCard = "Full Card"
    case grid = "Grid"
    case detail = "Detail"

    var iconName: String {
        switch self {
        case .card: return "rectangle.grid.1x2"
        case .fullCard: return "rectangle.portrait"
        case .grid: return "square.grid.2x2"
        case .detail: return "list.bullet.rectangle"
        }
    }
}

private struct NativeFeedListView: View {
    let boardTitle: String
    let posts: [NativeFeedPost]
    /// Nil on Home and All; whether the open board is a favorite otherwise.
    let isFavoriteBoard: Bool?
    let commentTheme: NativeCommentTheme
    @Binding var compactMode: Bool
    @Binding var sortOrder: NativeSortOrder
    var selectedPostId: Binding<String?>? = nil
    let onTapTitle: () -> Void
    let onRefresh: () -> Void
    var loading: Bool = false
    var failure: String? = nil
    let onToggleFavorite: () -> Void
    let onExecuteAction: (String, NativeGestureAction) -> Void

    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @AppStorage("orbin.native.largeCards") private var largeCards: Bool = false
    @AppStorage("orbin.native.feedDisplayMode") private var displayModeRaw: String = ""
    /// The post whose video is playing from a tap on its feed thumbnail.
    @State private var playingPost: NativeFeedPost?

    private var displayMode: NativeFeedDisplayMode {
        if let mode = NativeFeedDisplayMode(rawValue: displayModeRaw) {
            return mode
        }
        if compactMode { return .detail }
        if largeCards { return .fullCard }
        return horizontalSizeClass == .regular ? .grid : .card
    }

    private func setDisplayMode(_ mode: NativeFeedDisplayMode) {
        displayModeRaw = mode.rawValue
        compactMode = (mode == .detail)
        largeCards = (mode == .fullCard)
    }

    var body: some View {
        Group {
            if displayMode == .grid {
                ScrollView {
                    LazyVGrid(
                        columns: [GridItem(.adaptive(minimum: horizontalSizeClass == .regular ? 240 : 160), spacing: 12)],
                        spacing: 12
                    ) {
                        ForEach(posts) { post in
                            NativeFeedGridTile(
                                post: post,
                                isSelected: selectedPostId?.wrappedValue == post.id,
                                isSplitView: selectedPostId != nil,
                                commentTheme: commentTheme,
                                onSelect: { selectedPostId?.wrappedValue = post.id },
                                onPlayVideo: { playingPost = $0 },
                                onExecuteAction: { onExecuteAction(post.id, $0) }
                            )
                            .equatable()
                        }
                    }
                    .padding(12)
                }
            } else if horizontalSizeClass == .regular && selectedPostId != nil {
                ScrollView {
                    LazyVStack(spacing: 12) {
                        ForEach(posts) { post in
                            Button {
                                selectedPostId?.wrappedValue = post.id
                            } label: {
                                NativeFeedCardRow(
                                    post: post,
                                    displayMode: displayMode,
                                    onPlayVideo: { playingPost = $0 }
                                )
                                .equatable()
                                    .padding(12)
                                    .background(
                                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                                            .fill(
                                                selectedPostId?.wrappedValue == post.id ?
                                                    Color.accentColor.opacity(0.12) :
                                                    Color(uiColor: .secondarySystemGroupedBackground)
                                            )
                                    )
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                                            .stroke(
                                                selectedPostId?.wrappedValue == post.id ?
                                                    Color.accentColor : Color.clear,
                                                lineWidth: 2
                                            )
                                    )
                            }
                            .buttonStyle(.plain)
                            .contextMenu {
                                NativeContextMenuItems(isReply: false, hasMedia: false) {
                                    onExecuteAction(post.id, $0)
                                }
                            } preview: {
                                NativeFeedPreview(post: post)
                            }
                        }
                    }
                    .padding(12)
                }
            } else {
                List(posts) { post in
                    NavigationLink {
                        NativeThreadView(
                            providerId: post.providerId,
                            boardCode: post.boardCode,
                            threadId: post.threadId,
                            threadTitle: post.title,
                            webUrl: post.webUrl,
                            commentTheme: commentTheme
                        )
                    } label: {
                        NativeFeedCardRow(
                            post: post,
                            displayMode: displayMode,
                            onPlayVideo: { playingPost = $0 }
                        )
                        .equatable()
                    }
                    .modifier(NativeRowSwipe(isReply: false) { onExecuteAction(post.id, $0) })
                    .contextMenu {
                        NativeContextMenuItems(isReply: false, hasMedia: false) { onExecuteAction(post.id, $0) }
                    } preview: {
                        NativeFeedPreview(post: post)
                    }
                }
                .listStyle(.plain)
            }
        }
        .fullScreenCover(item: $playingPost) { post in
            if let video = post.video {
                NativeMediaViewer(
                    items: [video],
                    providerId: post.providerId,
                    boardCode: post.boardCode,
                    threadId: post.threadId
                ) {
                    playingPost = nil
                }
            }
        }
        .overlay {
            if posts.isEmpty {
                VStack(spacing: 12) {
                    NativeLoadStatus(loading: loading, failure: failure, empty: "No threads here yet.", retry: onRefresh)
                    if !loading && failure == nil && boardTitle == "Home" {
                        Button("Choose Boards") {
                            onTapTitle()
                        }
                        .buttonStyle(.borderedProminent)
                    }
                }
            }
        }
        .nativeStatusBarReturn()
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
                .keyboardShortcut("l", modifiers: .command)
                .accessibilityHint("Opens the Jump Bar")
            }
            ToolbarItemGroup(placement: .topBarTrailing) {
                if let favorite = isFavoriteBoard {
                    Button(action: onToggleFavorite) {
                        Image(systemName: favorite ? "star.fill" : "star")
                            .foregroundStyle(favorite ? .yellow : .primary)
                    }
                    .accessibilityLabel(favorite ? "Remove from favorites" : "Add to favorites")
                }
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
                .accessibilityLabel("Sort")

                Menu {
                    Section("View Mode") {
                        ForEach(NativeFeedDisplayMode.allCases, id: \.self) { mode in
                            Button {
                                setDisplayMode(mode)
                            } label: {
                                if displayMode == mode {
                                    Label(mode.rawValue, systemImage: "checkmark")
                                } else {
                                    Label(mode.rawValue, systemImage: mode.iconName)
                                }
                            }
                        }
                    }
                    Button(action: onRefresh) {
                        Label("Refresh", systemImage: "arrow.clockwise")
                    }
                } label: {
                    Image(systemName: "ellipsis.circle")
                }
                .accessibilityLabel("More options")
            }
        }
    }

}

/// A video's thumbnail plays it from a tap anywhere on it; every other thumbnail is left to
/// the row, which opens the thread. Borderless, so inside a row's link or button the
/// thumbnail takes its own taps and the rest of the row keeps its own.
private struct NativeFeedPlayableThumbnail<Thumbnail: View>: View {
    let post: NativeFeedPost
    let onPlayVideo: (NativeFeedPost) -> Void
    @ViewBuilder let thumbnail: () -> Thumbnail

    var body: some View {
        if post.video != nil {
            Button {
                onPlayVideo(post)
            } label: {
                thumbnail()
                    .overlay {
                        Image(systemName: "play.circle.fill")
                            .font(.title)
                            .foregroundStyle(.white)
                            .padding(4)
                            .background(Circle().fill(Color.black.opacity(0.6)))
                    }
                    .contentShape(Rectangle())
            }
            .buttonStyle(.borderless)
            .accessibilityLabel("Play video")
        } else {
            thumbnail()
        }
    }
}

private struct NativeFeedGridTile: View, Equatable {
    let post: NativeFeedPost
    let isSelected: Bool
    let isSplitView: Bool
    let commentTheme: NativeCommentTheme
    let onSelect: () -> Void
    let onPlayVideo: (NativeFeedPost) -> Void
    let onExecuteAction: (NativeGestureAction) -> Void

    static func == (lhs: Self, rhs: Self) -> Bool {
        lhs.post == rhs.post &&
            lhs.isSelected == rhs.isSelected &&
            lhs.isSplitView == rhs.isSplitView &&
            lhs.commentTheme == rhs.commentTheme
    }

    private var tileContent: some View {
        VStack(alignment: .leading, spacing: 6) {
            ZStack(alignment: .topLeading) {
                NativeFeedPlayableThumbnail(post: post, onPlayVideo: onPlayVideo) {
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(Color.accentColor.opacity(0.12))
                        .frame(maxWidth: .infinity)
                        .frame(height: 124)
                        .overlay {
                            if post.thumbnailURL != nil {
                                NativeFeedThumbnail(url: post.thumbnailURL, covered: post.isCovered, isVideo: post.video != nil)
                            } else {
                                Text("/\(post.boardCode)/")
                                    .font(.caption.weight(.bold))
                                    .foregroundStyle(Color.accentColor)
                            }
                        }
                        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                }
                Text("/\(post.boardCode)/")
                    .font(.caption2.weight(.bold))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 6)
                    .padding(.vertical, 2)
                    .background(Color.black.opacity(0.6), in: Capsule())
                    .padding(6)
            }
            Text(post.title)
                .font(.subheadline.weight(.semibold))
                .lineLimit(2)
                .multilineTextAlignment(.leading)
            HStack(spacing: 8) {
                Label("\(post.replyCount)", systemImage: "bubble.right")
                Label("\(post.fileCount)", systemImage: "photo")
                Spacer()
                if post.isUnread { NativeUnreadDot() }
            }
            .font(.caption2)
            .foregroundStyle(.secondary)
        }
        .padding(10)
        .background(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .fill(
                    isSelected ?
                        Color.accentColor.opacity(0.12) :
                        Color(uiColor: .secondarySystemGroupedBackground)
                )
        )
        .overlay(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .stroke(
                    isSelected ? Color.accentColor : Color.clear,
                    lineWidth: 2
                )
        )
    }

    var body: some View {
        Group {
            if isSplitView {
                Button(action: onSelect) {
                    tileContent
                }
                .buttonStyle(.plain)
            } else {
                NavigationLink {
                    NativeThreadView(
                        providerId: post.providerId,
                        boardCode: post.boardCode,
                        threadId: post.threadId,
                        threadTitle: post.title,
                        webUrl: post.webUrl,
                        commentTheme: commentTheme
                    )
                } label: {
                    tileContent
                }
                .buttonStyle(.plain)
            }
        }
        .contextMenu {
            NativeContextMenuItems(isReply: false, hasMedia: false) {
                onExecuteAction($0)
            }
        } preview: {
            NativeFeedPreview(post: post)
        }
    }
}

private struct NativeFeedCardRow: View, Equatable {
    let post: NativeFeedPost
    let displayMode: NativeFeedDisplayMode
    let onPlayVideo: (NativeFeedPost) -> Void

    static func == (lhs: Self, rhs: Self) -> Bool {
        lhs.post == rhs.post && lhs.displayMode == rhs.displayMode
    }

    var body: some View {
        if displayMode == .detail {
            HStack(alignment: .top, spacing: 10) {
                NativeFeedPlayableThumbnail(post: post, onPlayVideo: onPlayVideo) {
                    RoundedRectangle(cornerRadius: 8, style: .continuous)
                        .fill(Color.accentColor.opacity(0.14))
                        .frame(width: 56, height: 56)
                        .overlay {
                            Text("/\(post.boardCode)/")
                                .font(.caption2.weight(.bold))
                                .foregroundStyle(Color.accentColor)
                        }
                        .overlay { NativeFeedThumbnail(url: post.thumbnailURL, covered: post.isCovered, isVideo: post.video != nil) }
                        .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                }
                VStack(alignment: .leading, spacing: 4) {
                    Text(post.title)
                        .font(.subheadline.weight(.semibold))
                        .lineLimit(2)
                    if !post.excerpt.isEmpty {
                        Text(post.excerpt)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(2)
                    }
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
            let isFullCard = (displayMode == .fullCard)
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
                        .lineLimit(1)
                        .foregroundStyle(.secondary)
                    Spacer()
                    if post.isUnread { NativeUnreadDot() }
                    Text(post.timeLabel)
                        .font(.caption2)
                        .lineLimit(1)
                        .foregroundStyle(.tertiary)
                }
                Text(post.title)
                    .font(.body.weight(.semibold))
                    .lineLimit(isFullCard ? 5 : 3)
                if post.thumbnailURL != nil {
                    NativeFeedPlayableThumbnail(post: post, onPlayVideo: onPlayVideo) {
                        // The box is sized first and the image laid over it. A fill-scaled image
                        // given only maxWidth reports its own width, so a wide one would widen the
                        // card past the screen, cutting off its text and stretching the video tile.
                        Color.clear
                            .frame(maxWidth: .infinity)
                            .frame(height: isFullCard ? 280 : 180)
                            .overlay {
                                NativeFeedThumbnail(url: post.thumbnailURL, covered: post.isCovered, isVideo: post.video != nil)
                            }
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    }
                }
                if !post.excerpt.isEmpty {
                    Text(post.excerpt)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .lineLimit(isFullCard ? 5 : 2)
                }
                HStack(spacing: 16) {
                    Label("\(post.replyCount)", systemImage: "bubble.right")
                    Label("\(post.fileCount)", systemImage: "photo")
                    Spacer()
                    Image(systemName: post.isSaved ? "bookmark.fill" : "bookmark")
                        .foregroundStyle(post.isSaved ? .orange : .secondary)
                        .accessibilityLabel(post.isSaved ? "Saved" : "")
                        .accessibilityHidden(!post.isSaved)
                    Image(systemName: post.isWatched ? "eye.fill" : "eye")
                        .foregroundStyle(post.isWatched ? Color.accentColor : .secondary)
                        .accessibilityLabel(post.isWatched ? "Watched" : "")
                        .accessibilityHidden(!post.isWatched)
                }
                .font(.caption)
                .foregroundStyle(.secondary)
            }
            .padding(.vertical, 6)
        }
    }
}

private struct SwipeSlotKey: Hashable {
    let isReply: Bool
    let leading: Bool
    let long: Bool
}

private struct NativeSettingsView: View {
    /// Changes whenever the shared gesture settings do, so the rows below read them again.
    let revision: Int
    @Binding var commentTheme: NativeCommentTheme
    @Binding var compactMode: Bool
    @AppStorage("orbin.native.largeCards") private var largeCards: Bool = false
    @AppStorage("orbin.native.textSize") private var textSize: String = "Normal"
    @AppStorage("orbin.native.appIcon") private var appIcon: String = "Default"
    @State private var sharedSections: [NativeSettingSection] = []
    @State private var launchBoardValue: String = ""
    @State private var launchChoices: [NativeJumpEntry] = []
    @State private var swipeAnywhereBack: Bool = false
    @State private var postSwipeChoices: [NativeGestureAction] = []
    @State private var replySwipeChoices: [NativeGestureAction] = []
    @State private var swipeSlots: [SwipeSlotKey: NativeGestureAction] = [:]

    private let gestures = NativeGestureController.shared

    private func reloadLaunchSettings() {
        let entries = NativeJumpController.shared.jumpBarEntries(query: "")
        let current = NativeJumpController.shared.launchBoardValue()
        let choices = entries.filter {
            $0.kind == "home" || $0.kind == "all" || $0.isFavorite ||
                NativeJumpBarKt.nativeLaunchValue(entry: $0) == current
        }
        launchChoices = choices
        let validTags = Set(choices.map { NativeJumpBarKt.nativeLaunchValue(entry: $0) })
        launchBoardValue = validTags.contains(current) ? current : ""
        swipeAnywhereBack = gestures.isSwipeAnywhereToGoBack()
    }

    private func reloadGestureSettings() {
        swipeAnywhereBack = gestures.isSwipeAnywhereToGoBack()
        postSwipeChoices = gestures.swipeChoices(isReply: false)
        replySwipeChoices = gestures.swipeChoices(isReply: true)
        var slots: [SwipeSlotKey: NativeGestureAction] = [:]
        for isReply in [false, true] {
            for leading in [true, false] {
                for long in [false, true] {
                    let key = SwipeSlotKey(isReply: isReply, leading: leading, long: long)
                    slots[key] = gestures.swipeSlot(isReply: isReply, leading: leading, long: long)
                }
            }
        }
        swipeSlots = slots
    }

    var body: some View {
        List {
            Section {
                NavigationLink {
                    generalSettingsPage
                } label: {
                    nativeSettingLabel("General", icon: "gear", color: .gray)
                }
                NavigationLink {
                    appearanceSettingsPage
                } label: {
                    nativeSettingLabel("Appearance", icon: "paintbrush.fill", color: .indigo)
                }
                NavigationLink {
                    appIconSettingsPage
                } label: {
                    HStack {
                        nativeSettingLabel("App Icon", icon: "app.badge", color: .orange)
                        Spacer()
                        Text(bundledAlternateIcons.isEmpty ? "Default" : appIcon)
                            .foregroundStyle(.secondary)
                    }
                }
            }

            Section {
                NavigationLink {
                    NativeSitesSettingsPage()
                } label: {
                    nativeSettingLabel("Your Sites", icon: "globe", color: .blue)
                }
            }

            Section {
                NavigationLink {
                    gesturesSettingsPage
                } label: {
                    nativeSettingLabel("Gestures", icon: "hand.draw.fill", color: .blue)
                }
            }

            Section {
                NavigationLink {
                    privacySettingsPage
                } label: {
                    nativeSettingLabel("Privacy & Security", icon: "lock.shield.fill", color: .green)
                }
                NavigationLink {
                    dataStorageSettingsPage
                } label: {
                    nativeSettingLabel("Data & Storage", icon: "externaldrive.fill", color: .teal)
                }
            }

            Section {
                NavigationLink {
                    aboutSettingsPage
                } label: {
                    nativeSettingLabel("About", icon: "info.circle.fill", color: .purple)
                }
            }
        }
        .listStyle(.insetGrouped)
        .navigationTitle("Settings")
        .onAppear {
            NativeSettingsController.shared.observe { updated in
                DispatchQueue.main.async { sharedSections = updated }
            }
            reloadLaunchSettings()
            reloadGestureSettings()
        }
        .onChange(of: revision) { _ in
            reloadLaunchSettings()
            reloadGestureSettings()
        }
    }

    private var generalSettingsPage: some View {
        Form {
            Section("Launch & Navigation") {
                Picker(selection: Binding(
                    get: { launchBoardValue },
                    set: { value in
                        launchBoardValue = value
                        if let entry = launchChoices.first(where: {
                            NativeJumpBarKt.nativeLaunchValue(entry: $0) == value
                        }) {
                            NativeJumpController.shared.setLaunchEntry(entry: entry)
                        }
                    }
                )) {
                    ForEach(launchChoices, id: \.id) { entry in
                        Text(entry.title).tag(NativeJumpBarKt.nativeLaunchValue(entry: entry))
                    }
                } label: {
                    nativeSettingLabel("Open on Launch", icon: "house", color: .indigo)
                }
                Toggle(isOn: Binding(
                    get: { swipeAnywhereBack },
                    set: {
                        swipeAnywhereBack = $0
                        gestures.setSwipeAnywhereToGoBack(enabled: $0)
                    }
                )) {
                    nativeSettingLabel("Swipe Anywhere to Go Back", icon: "arrow.uturn.backward", color: .teal)
                }
            }
            NativeSharedSettingsRowsView(
                sections: sharedSections,
                titles: Set(sharedSections.map(\.title).filter {
                    $0 != "Appearance" && $0 != "Privacy and safety" && $0 != "Data and storage" && $0 != "About"
                })
            )
        }
        .navigationTitle("General")
        .onAppear { reloadLaunchSettings() }
    }

    @AppStorage("orbin.native.feedDisplayMode") private var displayModeRaw: String = ""

    private var appearanceSettingsPage: some View {
        Form {
            Section("Feed & Threads") {
                Picker(selection: Binding<NativeFeedDisplayMode>(
                    get: {
                        if let mode = NativeFeedDisplayMode(rawValue: displayModeRaw) {
                            return mode
                        }
                        if compactMode { return .detail }
                        if largeCards { return .fullCard }
                        return .card
                    },
                    set: { mode in
                        displayModeRaw = mode.rawValue
                        compactMode = (mode == .detail)
                        largeCards = (mode == .fullCard)
                    }
                )) {
                    ForEach(NativeFeedDisplayMode.allCases, id: \.self) { mode in
                        Label(mode.rawValue, systemImage: mode.iconName).tag(mode)
                    }
                } label: {
                    nativeSettingLabel("Thread Display", icon: "rectangle.grid.1x2.fill", color: .blue)
                }
                Picker(selection: $commentTheme) {
                    Text("Rainbow").tag(NativeCommentTheme.rainbow)
                    Text("Ocean").tag(NativeCommentTheme.ocean)
                    Text("Forest").tag(NativeCommentTheme.forest)
                    Text("Monochrome").tag(NativeCommentTheme.monochrome)
                } label: {
                    nativeSettingLabel("Comment Theme", icon: "paintbrush.fill", color: .pink)
                }
                Picker(selection: $textSize) {
                    Text("Small").tag("Small")
                    Text("Normal").tag("Normal")
                    Text("Large").tag("Large")
                    Text("Extra Large").tag("Extra Large")
                } label: {
                    nativeSettingLabel("Text Size", icon: "textformat.size", color: .teal)
                }
            }
            NativeSharedSettingsRowsView(sections: sharedSections, titles: ["Appearance"])
        }
        .navigationTitle("Appearance")
    }

    private var bundledAlternateIcons: [String] {
        guard let icons = Bundle.main.object(forInfoDictionaryKey: "CFBundleIcons") as? [String: Any],
              let alternates = icons["CFBundleAlternateIcons"] as? [String: Any]
        else { return [] }
        return alternates.keys.sorted()
    }

    private var appIconSettingsPage: some View {
        let alternates = bundledAlternateIcons
        let choices = ["Default"] + alternates
        let activeIcon = alternates.isEmpty ? "Default" : appIcon
        return List {
            Section {
                ForEach(choices, id: \.self) { icon in
                    Button {
                        guard !alternates.isEmpty else { return }
                        if UIApplication.shared.supportsAlternateIcons {
                            let name = icon == "Default" ? nil : icon
                            UIApplication.shared.setAlternateIconName(name) { error in
                                if error == nil {
                                    DispatchQueue.main.async {
                                        appIcon = icon
                                    }
                                }
                            }
                        }
                    } label: {
                        HStack {
                            nativeSettingLabel(icon, icon: "app.badge", color: icon == "Dark" ? .black : .orange)
                            Spacer()
                            if activeIcon == icon {
                                Image(systemName: "checkmark")
                                    .font(.body.weight(.semibold))
                                    .foregroundStyle(Color.accentColor)
                            }
                        }
                    }
                    .foregroundStyle(.primary)
                }
            } footer: {
                if alternates.isEmpty {
                    Text("Alternate app icons are not bundled in this build.")
                }
            }
        }
        .listStyle(.insetGrouped)
        .navigationTitle("App Icon")
    }

    private var gesturesSettingsPage: some View {
        Form {
            swipeSection("Post Swipes", isReply: false)
            swipeSection("Reply Swipes", isReply: true)
            Section {
                Toggle(isOn: Binding(
                    get: { swipeAnywhereBack },
                    set: {
                        swipeAnywhereBack = $0
                        gestures.setSwipeAnywhereToGoBack(enabled: $0)
                    }
                )) {
                    nativeSettingLabel("Swipe Anywhere to Go Back", icon: "arrow.uturn.backward", color: .teal)
                }
            } header: {
                Text("Back Gesture")
            } footer: {
                Text(
                    "With swipe anywhere on, a rightward swipe in a thread goes " +
                        "back instead of running a reply swipe."
                )
            }
        }
        .navigationTitle("Gestures")
        .onAppear { reloadGestureSettings() }
    }

    private var privacySettingsPage: some View {
        Form {
            NativeSharedSettingsRowsView(sections: sharedSections, titles: ["Privacy and safety"])
        }
        .navigationTitle("Privacy & Security")
    }

    private var dataStorageSettingsPage: some View {
        Form {
            NativeSharedSettingsRowsView(sections: sharedSections, titles: ["Data and storage"])
        }
        .navigationTitle("Data & Storage")
    }

    private var aboutSettingsPage: some View {
        Form {
            NativeSharedSettingsRowsView(sections: sharedSections, titles: ["About"])
        }
        .navigationTitle("About")
    }

    private func swipeSection(_ title: String, isReply: Bool) -> some View {
        Section(title) {
            slotPicker("Short Right", isReply: isReply, leading: true, long: false, icon: "arrow.right")
            slotPicker("Long Right", isReply: isReply, leading: true, long: true, icon: "arrow.right.to.line")
            slotPicker("Short Left", isReply: isReply, leading: false, long: false, icon: "arrow.left")
            slotPicker("Long Left", isReply: isReply, leading: false, long: true, icon: "arrow.left.to.line")
        }
    }

    private func slotPicker(_ title: String, isReply: Bool, leading: Bool, long: Bool, icon: String) -> some View {
        let key = SwipeSlotKey(isReply: isReply, leading: leading, long: long)
        let choices = isReply ? replySwipeChoices : postSwipeChoices
        let current = swipeSlots[key]
        return Picker(selection: Binding(
            get: { current?.name ?? "" },
            set: { newName in
                if let chosen = choices.first(where: { $0.name == newName }) {
                    swipeSlots[key] = chosen
                }
                gestures.setSwipeSlot(isReply: isReply, leading: leading, long: long, actionName: newName)
            }
        )) {
            ForEach(choices, id: \.name) { action in
                Text(action.label).tag(action.name)
            }
        } label: {
            nativeSettingLabel(title, icon: icon, color: nativeSwipeColor(current?.colorToken ?? "gray"))
        }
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
}

/// The Jump Bar: Home, All, favorites and every board; type any board code and go. Long-press a row
/// to add or remove a favorite or to open it on launch. Cmd-L opens it from the feed.
struct NativeJumpBarSheet: View {
    let onSelect: (NativeJumpEntry) -> Void
    let onFavoritesChanged: () -> Void
    @State private var query: String = ""
    @State private var revision: Int = 0
    @State private var entries: [NativeJumpEntry] = []
    @Environment(\.dismiss) private var dismiss

    private func reloadEntries() {
        entries = NativeJumpController.shared.jumpBarEntries(query: query)
    }

    var body: some View {
        NavigationStack {
            List(entries, id: \.id) { entry in
                Button {
                    onSelect(entry)
                } label: {
                    HStack {
                        Image(systemName: symbol(for: entry))
                            .foregroundStyle(entry.isFavorite ? .yellow : Color.accentColor)
                            .frame(width: 24)
                        VStack(alignment: .leading) {
                            Text(entry.title)
                                .font(.body.weight(.medium))
                            if !entry.subtitle.isEmpty {
                                Text(entry.subtitle)
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                        }
                        Spacer()
                    }
                }
                .foregroundStyle(.primary)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(jumpBarRowLabel(entry))
                .accessibilityIdentifier(jumpBarRowIdentifier(entry))
                .accessibilityAddTraits(.isButton)
                .contextMenu {
                    if let provider = entry.providerId, let code = entry.code, entry.kind != "go" {
                        Button {
                            NativeJumpController.shared.setFavorite(
                                providerId: provider,
                                boardCode: code,
                                favorite: !entry.isFavorite
                            )
                            revision += 1
                            onFavoritesChanged()
                        } label: {
                            Label(
                                entry.isFavorite ? "Remove from Favorites" : "Add to Favorites",
                                systemImage: entry.isFavorite ? "star.slash" : "star"
                            )
                        }
                    }
                    Button {
                        NativeJumpController.shared.setLaunchEntry(entry: entry)
                    } label: {
                        Label("Open on Launch", systemImage: "house")
                    }
                }
            }
            .searchable(text: $query, prompt: "Board code or name")
            .onSubmit(of: .search) {
                if let first = NativeJumpController.shared.jumpBarEntries(query: query).first {
                    onSelect(first)
                }
            }
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()
            .navigationTitle("Jump Bar")
            .navigationBarTitleDisplayMode(.inline)
            .escapeDismisses { dismiss() }
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") {
                        dismiss()
                    }
                }
            }
        }
        .onAppear { reloadEntries() }
        .onChange(of: query) { _ in reloadEntries() }
        .onChange(of: revision) { _ in reloadEntries() }
    }

    /// One label for the row. The same words as `nativeJumpBarRowLabel` in NativeJumpBar.kt.
    private func jumpBarRowLabel(_ entry: NativeJumpEntry) -> String {
        entry.subtitle.isEmpty ? entry.title : "\(entry.title), \(entry.subtitle)"
    }

    /// `jump-bar-entry-<id>`. Home is `home`. The same string as `nativeJumpBarRowIdentifier`.
    private func jumpBarRowIdentifier(_ entry: NativeJumpEntry) -> String {
        "jump-bar-entry-\(entry.id)"
    }

    private func symbol(for entry: NativeJumpEntry) -> String {
        switch entry.kind {
        case "home": return "house"
        case "all": return "square.stack.3d.up"
        case "go": return "arrow.right.circle"
        default: return entry.isFavorite ? "star.fill" : "number"
        }
    }
}

/// The preview a long-press shows above a feed post's context menu.
private struct NativeFeedPreview: View {
    let post: NativeFeedPost

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("/\(post.boardCode)/ · \(post.siteLabel)")
                .font(.caption.weight(.semibold))
                .foregroundStyle(.secondary)
            Text(post.title)
                .font(.headline)
            if !post.excerpt.isEmpty {
                Text(post.excerpt)
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
            HStack(spacing: 16) {
                Label("\(post.replyCount)", systemImage: "bubble.right")
                Label("\(post.fileCount)", systemImage: "photo")
            }
            .font(.caption)
            .foregroundStyle(.secondary)
        }
        .padding()
        .frame(width: 320, alignment: .leading)
    }
}

/// The opening post's thumbnail; draws nothing until it loads, so the row's own tile shows meanwhile.
private struct NativeFeedThumbnail: View, Equatable {
    let url: URL?
    var covered: Bool = false
    var isVideo: Bool = false

    var body: some View {
        if covered {
            // Never request a covered thumbnail; opening the file reveals it behind the viewer's cover.
            NativeMediaCover(isVideo: isVideo)
        } else if let url {
            OrbinRemoteImage(url: url, maxPixelSize: 480) { phase in
                if case let .success(image) = phase {
                    image.resizable().scaledToFill()
                } else {
                    Color.clear
                }
            }
        }
    }
}

/// What a covered file shows in place of its thumbnail: spoilered by the poster, or behind the
/// violent-media or NSFW cover. Nothing is fetched for it.
struct NativeMediaCover: View {
    var isVideo: Bool = false

    var body: some View {
        ZStack {
            Color(white: 0.12)
            VStack(spacing: 4) {
                Image(systemName: "eye.slash.fill")
                    .font(.title3)
                Text(isVideo ? "Covered video" : "Covered")
                    .font(.caption.weight(.semibold))
            }
            .foregroundStyle(.white.opacity(0.85))
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(isVideo ? "Covered video" : "Covered media")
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

/// What an empty list shows: a spinner while sites load, the reason and a retry when they failed,
/// or a short note when there is simply nothing.
struct NativeLoadStatus: View {
    let loading: Bool
    let failure: String?
    let empty: String
    let retry: () -> Void

    var body: some View {
        VStack(spacing: 14) {
            if loading {
                ProgressView()
                Text("Loading\u{2026}").foregroundStyle(.secondary)
            } else if let failure {
                Image(systemName: "wifi.exclamationmark")
                    .font(.largeTitle)
                    .foregroundStyle(.secondary)
                Text(failure)
                    .multilineTextAlignment(.center)
                    .foregroundStyle(.secondary)
                Button("Try again", action: retry)
                    .buttonStyle(.borderedProminent)
            } else {
                Text(empty).foregroundStyle(.secondary)
            }
        }
        .padding(32)
        .frame(maxWidth: 480)
    }
}

private struct SettingsComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        SettingsFirstDrawSignpost.begin()
        return SettingsHostKt.makeSettingsController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

/// Shared board list. Shown only when the boards flag is on.
struct RedesignBoardList: UIViewControllerRepresentable {
    var onOpen: (String, String, String) -> Void = { _, _, _ in }

    func makeUIViewController(context: Context) -> UIViewController {
        RedesignHostKt.redesignBoardsController(onOpen: onOpen) ?? UIViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

/// The redesigned catalog inside the Boards cover.
///
/// A narrow window asks the host to open the tapped thread. This stack pushes that thread over
/// the catalog, so Back returns to the catalog. The cover's own back dismisses the catalog.
/// A wide window keeps the thread in the catalog pane and does not call `onOpenThread`.
/// `NativeThreadView` is the legacy thread while `ScreenFlags.THREAD` is off, and the shared
/// thread when that flag is on. The controller does not write SwiftUI state from
/// `updateUIViewController`.
private struct CatalogBoardCover: View {
    let board: NativeBoardItem
    let commentTheme: NativeCommentTheme
    let onBack: () -> Void
    @State private var openedThread: SharedOpenedThread?

    var body: some View {
        NavigationStack {
            RedesignCatalog(
                providerId: board.providerId,
                boardId: board.code,
                title: board.title,
                siteName: board.siteLabel,
                onOpenThread: { threadId, title in
                    let id = threadId.int64Value
                    guard id > 0 else { return }
                    openedThread = SharedOpenedThread(
                        provider: board.providerId,
                        board: board.code,
                        thread: id,
                        title: title
                    )
                },
                onBack: onBack
            )
            .toolbar(.hidden, for: .navigationBar)
            .navigationDestination(
                isPresented: Binding(
                    get: { openedThread != nil },
                    set: { isPresented in
                        if !isPresented { openedThread = nil }
                    }
                )
            ) {
                if let opened = openedThread {
                    NativeThreadView(
                        providerId: opened.provider,
                        boardCode: opened.board,
                        threadId: opened.thread,
                        threadTitle: opened.title,
                        commentTheme: commentTheme
                    )
                    .toolbar(.visible, for: .navigationBar)
                }
            }
        }
    }
}

/// Shared catalog. Shown only when the catalog flag is on.
struct RedesignCatalog: View {
    let providerId: String
    let boardId: String
    let title: String
    let siteName: String
    var onOpenThread: (KotlinLong, String) -> Void = { _, _ in }
    var onBack: () -> Void = {}
    @State private var presented: RedesignPresentedMedia?
    @State private var presentedThread: Int64 = 0

    var body: some View {
        RedesignCatalogController(
            providerId: providerId,
            boardId: boardId,
            title: title,
            siteName: siteName,
            onOpenThread: onOpenThread,
            onBack: onBack,
            onOpenViewer: { threadId, request in
                presentedThread = threadId.int64Value
                presented = redesignPresentedMedia(request)
            }
        )
        .fullScreenCover(item: $presented) { media in
            HostedMediaViewer(
                items: media.items.isEmpty ? media.fallback : media.items,
                initialIndex: media.items.isEmpty ? 0 : min(media.initialIndex, max(media.items.count - 1, 0)),
                providerId: providerId,
                boardCode: boardId,
                threadId: presentedThread
            ) {
                presented = nil
            }
        }
    }
}

private struct RedesignCatalogController: UIViewControllerRepresentable {
    let providerId: String
    let boardId: String
    let title: String
    let siteName: String
    let onOpenThread: (KotlinLong, String) -> Void
    let onBack: () -> Void
    let onOpenViewer: (KotlinLong, ThreadViewerRequest) -> Void

    func makeUIViewController(context: Context) -> UIViewController {
        RedesignHostKt.redesignCatalogController(
            providerId: providerId,
            boardId: boardId,
            title: title,
            siteName: siteName,
            onOpenThread: onOpenThread,
            onBack: onBack,
            onOpenViewer: onOpenViewer
        ) ?? UIViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {
        // The scene delegate owns this window's size. Nothing here writes view state.
    }
}

private struct OptionalDynamicTypeSize: ViewModifier {
    let size: DynamicTypeSize?

    @ViewBuilder
    func body(content: Content) -> some View {
        if let size {
            content.dynamicTypeSize(size)
        } else {
            content
        }
    }
}
