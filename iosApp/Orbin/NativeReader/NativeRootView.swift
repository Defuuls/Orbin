import OrbinKit
import SwiftUI
import UIKit

enum NativeTab: String, CaseIterable, Identifiable {
    case home = "Home"
    case saved = "Saved"
    case settings = "Settings"

    var id: String { rawValue }
    var title: String { rawValue }

    var icon: String {
        switch self {
        case .home: return "house"
        case .saved: return "bookmark"
        case .settings: return "gearshape"
        }
    }
}

enum NativeLibrarySection: String, CaseIterable, Identifiable {
    case watched = "Watched"
    case saved = "Saved threads"
    case downloads = "Downloads"
    case history = "History"
    var id: String { rawValue }

    var kind: NativeLibraryKind {
        switch self {
        case .watched: return .watched
        case .saved: return .saved
        case .downloads: return .downloads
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
    var webUrl: String?
    var isHidden: Bool = false
}

private enum NativeHiddenThreadsStore {
    private static let legacyKey = "orbin.native.hiddenThreads"

    private static var fileURL: URL? {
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
    }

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
        guard let url = fileURL, let data = value.data(using: .utf8) else { return }
        try? data.write(to: url, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        var mutableUrl = url
        try? mutableUrl.setResourceValues(values)
    }
}

/// Native SwiftUI 3-tab flat reader shell for Orbin on iOS (`Home`, `Saved`, `Settings`).
struct NativeRootView: View {
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.colorScheme) private var systemColorScheme
    @Environment(\.accessibilityReduceMotion) private var systemReduceMotion

    @State private var selectedThreadId: String?
    @State private var selectedTab: NativeTab = .home
    @State private var scrollToTopTrigger: Int = 0
    @State private var showJumpBar: Bool = false
    @State private var showSearchSheet: Bool = false
    @State private var showBoardOverrideSheet: Bool = false
    @State private var showOnboarding: Bool = false
    @State private var onboardingDismissedInSession: Bool = false
    @State private var mediaOnly: Bool = false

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
    @State private var watchedUnreadCount: Int = 0
    @State private var searchQuery: String = ""
    @State private var showAll: Bool = false
    @State private var gestureRevision: Int = 0

    @AppStorage("orbin.native.commentTheme") private var commentThemeId: String = NativeCommentTheme.rainbow.id
    @AppStorage("orbin.native.compactMode") private var compactMode: Bool = false
    @AppStorage("orbin.native.largeCards") private var largeCards: Bool = false
    @State private var hiddenThreadIds: String = NativeHiddenThreadsStore.load()
    @State private var sortOrder: NativeSortOrder = .recent
    @State private var librarySection: NativeLibrarySection = .watched
    @AppStorage("orbin.native.textSize") private var textSize: String = "Normal"
    @State private var themeModeName: String = "SYSTEM"
    @State private var amoledEnabled: Bool = false
    @State private var didStartInitialLoad: Bool = false
    @State private var cachedVisiblePosts: [NativeFeedPost] = []
    @State private var flatSettings: NativeFlatSettings = NativeFlatSettings(
        themeMode: "SYSTEM",
        amoled: false,
        accentTheme: "ORBIN",
        snapToCards: true,
        flingSkipsCards: true,
        snapAnimationSpeed: 1.0,
        nsfwMode: "BLUR",
        dimOverlayLevel: 0.0,
        roundedCorners: true,
        reduceMotionMode: -1,
        cardImageSharePercent: 55,
        stickyThreadsMode: "SHOW",
        autoCollapseDepth: 0,
        watchedArchiveDays: 7,
        historyRetentionDays: 30,
        sunsetSunriseTheme: false,
        accentStrength: "STANDARD",
        developerOverlay: false,
        onboardingCompleted: true,
        startMuted: true,
        loopVideos: true,
        autoplay: true,
        coverViolentMedia: true,
        strictDohEnabled: false,
        openLinksInApp: true
    )

    private var nativeColorScheme: ColorScheme? {
        switch themeModeName {
        case "LIGHT": return .light
        case "DARK": return .dark
        default: return nil
        }
    }

    private var resolvedDark: Bool {
        switch themeModeName {
        case "LIGHT": return false
        case "DARK": return true
        default: return systemColorScheme == .dark
        }
    }

    private var palette: OrbinFlatPalette {
        OrbinFlatPalette.resolve(dark: resolvedDark, amoled: amoledEnabled)
    }

    private var effectiveReduceMotion: Bool {
        switch flatSettings.reduceMotionMode {
        case 0: return false
        case 1: return true
        default: return systemReduceMotion
        }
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

    private var hiddenThreadSet: Set<String> {
        Set(hiddenThreadIds.split(separator: "\n").map(String.init))
    }

    private func recomputeVisiblePosts() {
        var base = feedPosts.filter { !$0.isHidden }
        if mediaOnly {
            base = base.filter { $0.fileCount > 0 || $0.thumbnailUrl != nil }
        }
        switch sortOrder {
        case .recent:
            cachedVisiblePosts = base
        case .mostReplies:
            cachedVisiblePosts = base.sorted { $0.replyCount > $1.replyCount }
        case .mostMedia:
            cachedVisiblePosts = base.sorted { $0.fileCount > $1.fileCount }
        }
    }

    private func persistDisplayPreferences() {
        NativeSettingsController.shared.setIosDisplayPreferences(
            compactPosts: compactMode,
            largeCards: largeCards,
            commentTheme: commentThemeId,
            textSize: textSize
        )
    }

    var body: some View {
        ZStack {
            Group {
                if horizontalSizeClass == .regular {
                    ipadLayout
                } else {
                    phoneLayout
                }
            }
            if flatSettings.dimOverlayLevel > 0.01 {
                Color.black
                    .opacity(Double(flatSettings.dimOverlayLevel))
                    .ignoresSafeArea()
                    .allowsHitTesting(false)
            }
        }
        .environment(\.orbinPalette, palette)
        .environment(\.orbinRoundedCorners, flatSettings.roundedCorners)
        .preferredColorScheme(nativeColorScheme)
        .tint(palette.accentFill)
        .modifier(OptionalDynamicTypeSize(size: nativeDynamicTypeSize))
        .background { keyboardShortcuts }
        .onAppear {
            guard !didStartInitialLoad else { return }
            didStartInitialLoad = true
            NativeSettingsController.shared.observeAppearance { theme, amoled, _ in
                DispatchQueue.main.async {
                    themeModeName = theme
                    amoledEnabled = amoled.boolValue
                }
            }
            NativeSettingsController.shared.observeFlatSettings { updated in
                DispatchQueue.main.async {
                    flatSettings = updated
                    themeModeName = updated.themeMode
                    amoledEnabled = updated.amoled
                    if !updated.onboardingCompleted && !onboardingDismissedInSession {
                        showOnboarding = true
                    }
                }
            }
            NativeSettingsController.shared.observeDisplay { compact, large, commentTheme, size in
                DispatchQueue.main.async {
                    let compactBool = compact.boolValue
                    let largeBool = large.boolValue
                    if compactMode != compactBool { compactMode = compactBool }
                    if largeCards != largeBool { largeCards = largeBool }
                    if commentThemeId != commentTheme { commentThemeId = commentTheme }
                    if textSize != size { textSize = size }
                }
            }
            _ = NativeReaderController.shared.observeWatchedUnreadCount { count in
                watchedUnreadCount = Int(count)
            }
            loadInitialData()
        }
        .onChange(of: sortOrder) { _ in recomputeVisiblePosts() }
        .onChange(of: mediaOnly) { _ in recomputeVisiblePosts() }
        .onChange(of: feedPosts) { _ in recomputeVisiblePosts() }
        .onChange(of: hiddenThreadIds) { _ in recomputeVisiblePosts() }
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
            .environment(\.orbinPalette, palette)
        }
        .sheet(isPresented: $showSearchSheet) {
            NavigationStack {
                searchView(selectedThreadId: horizontalSizeClass == .regular ? $selectedThreadId : nil)
                    .toolbar {
                        ToolbarItem(placement: .confirmationAction) {
                            Button("Done") { showSearchSheet = false }
                        }
                    }
            }
            .environment(\.orbinPalette, palette)
        }
        .sheet(isPresented: $showBoardOverrideSheet) {
            if let provider = activeProviderId, let code = activeBoardCode {
                NativeBoardOverrideSheet(providerId: provider, boardCode: code)
                    .environment(\.orbinPalette, palette)
            }
        }
        .fullScreenCover(isPresented: $showOnboarding) {
            NativeOnboardingView(
                boards: boards,
                onToggleFavorite: { board in
                    setBoardFavorite(board, favorite: !board.isFavorite)
                },
                onComplete: {
                    onboardingDismissedInSession = true
                    showOnboarding = false
                    refreshFeed()
                }
            )
            .environment(\.orbinPalette, palette)
        }
    }

    private var phoneTabSelection: Binding<NativeTab> {
        Binding(
            get: { selectedTab },
            set: { next in
                if next == selectedTab {
                    scrollToTopTrigger += 1
                } else {
                    selectedTab = next
                }
            }
        )
    }

    private var phoneLayout: some View {
        TabView(selection: phoneTabSelection) {
            NavigationStack {
                postsFeedView(selectedThreadId: nil)
            }
            .tabItem {
                Label(NativeTab.home.title, systemImage: NativeTab.home.icon)
            }
            .tag(NativeTab.home)

            NavigationStack {
                savedHubView(selectedThreadId: nil)
            }
            .tabItem {
                Label(NativeTab.saved.title, systemImage: NativeTab.saved.icon)
            }
            .badge(watchedUnreadCount > 0 ? watchedUnreadCount : 0)
            .tag(NativeTab.saved)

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
                    set: {
                        if let tab = $0 {
                            if tab == selectedTab { scrollToTopTrigger += 1 }
                            selectedTab = tab
                        }
                    }
                )
            ) { tab in
                HStack {
                    Label(tab.title, systemImage: tab.icon)
                    Spacer()
                    if tab == .saved && watchedUnreadCount > 0 {
                        Text("\(watchedUnreadCount)")
                            .font(.caption2.weight(.bold).monospacedDigit())
                            .foregroundStyle(palette.onAccent)
                            .padding(.horizontal, 7)
                            .padding(.vertical, 2)
                            .background(Capsule().fill(palette.accentFill))
                    }
                }
                .tag(tab)
            }
            .navigationTitle("Orbin")
            .listStyle(.sidebar)
        } content: {
            switch selectedTab {
            case .home:
                postsFeedView(selectedThreadId: $selectedThreadId)
            case .saved:
                savedHubView(selectedThreadId: $selectedThreadId)
            case .settings:
                NavigationStack {
                    settingsView
                }
            }
        } detail: {
            if let selectedPost = feedPosts.first(where: { $0.id == selectedThreadId })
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
                        .foregroundStyle(palette.textSecondary)
                    Text("Select a thread to view discussion")
                        .font(.title3.weight(.medium))
                        .foregroundStyle(palette.textSecondary)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(palette.background)
            }
        }
    }

    private func postsFeedView(selectedThreadId: Binding<String?>?) -> some View {
        NativeFeedListView(
            boardTitle: activeBoardTitle,
            hasActiveBoard: activeProviderId != nil && activeBoardCode != nil,
            posts: cachedVisiblePosts,
            isFavoriteBoard: activeBoardIsFavorite,
            commentTheme: commentTheme,
            compactMode: $compactMode,
            sortOrder: $sortOrder,
            mediaOnly: $mediaOnly,
            scrollToTopTrigger: scrollToTopTrigger,
            snapToCards: flatSettings.snapToCards,
            flingSkipsCards: flatSettings.flingSkipsCards,
            reduceMotion: effectiveReduceMotion,
            cardImageSharePercent: Int(flatSettings.cardImageSharePercent),
            selectedPostId: selectedThreadId,
            onTapTitle: { showJumpBar = true },
            onOpenSearch: { showSearchSheet = true },
            onOpenBoardOverride: { showBoardOverrideSheet = true },
            onRefresh: { refreshFeed() },
            loading: feedLoading,
            failure: feedFailure,
            onToggleFavorite: { toggleActiveFavorite() },
            onExecuteAction: { postId, action in
                executePostAction(postId: postId, action: action.name)
            }
        )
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

    private func savedHubView(selectedThreadId: Binding<String?>?) -> some View {
        VStack(spacing: 0) {
            Picker("Section", selection: $librarySection) {
                ForEach(NativeLibrarySection.allCases) { section in
                    if section == .watched && watchedUnreadCount > 0 {
                        Text("Watched (\(watchedUnreadCount))").tag(section)
                    } else {
                        Text(section.rawValue).tag(section)
                    }
                }
            }
            .pickerStyle(.segmented)
            .padding(.horizontal)
            .padding(.vertical, 8)
            .background(palette.raised)

            List(libraryPosts) { post in
                Group {
                    if let selected = selectedThreadId, librarySection != .downloads {
                        Button {
                            selected.wrappedValue = post.id
                        } label: {
                            libraryRowContent(post: post)
                        }
                        .buttonStyle(.plain)
                        .listRowBackground(
                            selected.wrappedValue == post.id ?
                                palette.accentFill.opacity(0.15) : palette.card
                        )
                    } else if librarySection == .downloads {
                        libraryRowContent(post: post)
                            .listRowBackground(palette.card)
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
                        .listRowBackground(palette.card)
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
                            )
                            loadLibrary()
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
                            )
                            loadLibrary()
                        } label: {
                            Label("Remove", systemImage: "bookmark.slash")
                        }
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(palette.background)
        }
        .overlay {
            if libraryPosts.isEmpty {
                NativeLoadStatus(loading: false, failure: nil, empty: "Nothing here yet.", retry: loadLibrary)
            }
        }
        .onAppear { loadLibrary() }
        .onChange(of: librarySection) { _ in loadLibrary() }
        .navigationTitle("Saved")
    }

    private func loadLibrary() {
        NativeReaderController.shared.loadLibrary(section: librarySection.kind) { records in
            DispatchQueue.main.async {
                libraryPosts = records.map { feedPost(from: $0, hidden: []) }
            }
        }
    }

    private func libraryRowContent(post: NativeFeedPost) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack {
                Text("/\(post.boardCode)/ · \(post.siteLabel)")
                    .font(.caption)
                    .foregroundStyle(palette.textSecondary)
                Spacer()
                if post.isUnread {
                    Text("NEW")
                        .font(.caption2.weight(.bold))
                        .foregroundStyle(palette.onAccent)
                        .padding(.horizontal, 6)
                        .padding(.vertical, 2)
                        .background(Capsule().fill(palette.accentFill))
                }
                if post.isWatched {
                    Image(systemName: "eye.fill")
                        .font(.caption2)
                        .foregroundStyle(palette.accent)
                }
                if post.isSaved {
                    Image(systemName: "bookmark.fill")
                        .font(.caption2)
                        .foregroundStyle(palette.accent)
                }
            }
            Text(post.title)
                .font(.body.weight(.medium))
                .foregroundStyle(palette.text)
                .lineLimit(2)
        }
    }

    private func searchView(selectedThreadId: Binding<String?>?) -> some View {
        let matches = cachedVisiblePosts.filter {
            searchQuery.isEmpty ||
                $0.title.localizedCaseInsensitiveContains(searchQuery) ||
                $0.boardCode.localizedCaseInsensitiveContains(searchQuery) ||
                $0.excerpt.localizedCaseInsensitiveContains(searchQuery)
        }
        return List(matches) { post in
            if let selected = selectedThreadId {
                Button {
                    selected.wrappedValue = post.id
                    showSearchSheet = false
                } label: {
                    libraryRowContent(post: post)
                }
                .buttonStyle(.plain)
                .listRowBackground(palette.card)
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
                .listRowBackground(palette.card)
            }
        }
        .scrollContentBackground(.hidden)
        .background(palette.background)
        .overlay {
            if matches.isEmpty {
                NativeLoadStatus(
                    loading: false,
                    failure: nil,
                    empty: searchQuery.isEmpty ? "No threads loaded yet." : "No matching threads.",
                    retry: {}
                )
            }
        }
        .searchable(text: $searchQuery, prompt: "Search loaded threads\u{2026}")
        .navigationTitle("Search")
    }

    private var settingsView: some View {
        NativeFlatSettingsView(
            revision: gestureRevision,
            commentTheme: commentThemeBinding,
            compactMode: $compactMode,
            flatSettings: $flatSettings,
            onOpenOnboarding: { showOnboarding = true }
        )
    }

    @ViewBuilder private var keyboardShortcuts: some View {
        Group {
            Button("Next Thread") { selectNextThread() }
                .keyboardShortcut("j", modifiers: [])
            Button("Previous Thread") { selectPreviousThread() }
                .keyboardShortcut("k", modifiers: [])
            Button("Refresh Feed") { refreshFeed() }
                .keyboardShortcut("r", modifiers: .command)
            Button("Find in Thread") {
                NotificationCenter.default.post(name: NSNotification.Name("OrbinFindInThread"), object: nil)
            }
            .keyboardShortcut("f", modifiers: .command)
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

    private func loadInitialData() {
        NativeGestureController.shared.observeGestureSettings {
            DispatchQueue.main.async { gestureRevision += 1 }
        }
        loadBoardList()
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

    private func loadBoardList() {
        boardsLoading = true
        NativeReaderController.shared.loadBoards { records, loading, failure in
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
                boardsLoading = loading.boolValue
                boardsFailure = failure
            }
        }
    }

    private func feedPost(from record: NativeFeedRecord, hidden: Set<String>) -> NativeFeedPost {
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
            webUrl: record.webUrl,
            isHidden: hidden.contains(record.id)
        )
    }

    private func refreshFeed() {
        feedLoading = true
        feedFailure = nil
        let apply: ([NativeFeedRecord], KotlinBoolean, String?) -> Void = { records, loading, failure in
            DispatchQueue.main.async {
                let hidden = hiddenThreadSet
                feedPosts = records.map { feedPost(from: $0, hidden: hidden) }
                feedLoading = loading.boolValue
                feedFailure = failure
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
            hiddenThreadIds = (Array(hiddenThreadIds.split(separator: "\n").map(String.init)) + [post.id])
                .suffix(500)
                .joined(separator: "\n")
            NativeHiddenThreadsStore.save(hiddenThreadIds)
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
    let hasActiveBoard: Bool
    let posts: [NativeFeedPost]
    let isFavoriteBoard: Bool?
    let commentTheme: NativeCommentTheme
    @Binding var compactMode: Bool
    @Binding var sortOrder: NativeSortOrder
    @Binding var mediaOnly: Bool
    let scrollToTopTrigger: Int
    let snapToCards: Bool
    let flingSkipsCards: Bool
    let reduceMotion: Bool
    let cardImageSharePercent: Int
    var selectedPostId: Binding<String?>? = nil
    let onTapTitle: () -> Void
    let onOpenSearch: () -> Void
    let onOpenBoardOverride: () -> Void
    let onRefresh: () -> Void
    var loading: Bool = false
    var failure: String? = nil
    let onToggleFavorite: () -> Void
    let onExecuteAction: (String, NativeGestureAction) -> Void

    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.orbinPalette) private var palette
    @Environment(\.orbinRoundedCorners) private var roundedCorners
    @AppStorage("orbin.native.largeCards") private var largeCards: Bool = false
    @AppStorage("orbin.native.feedDisplayMode") private var displayModeRaw: String = ""
    @State private var activeCardIndex: Int = 0
    @State private var viewportHeight: CGFloat = 520

    private var displayMode: NativeFeedDisplayMode {
        if let mode = NativeFeedDisplayMode(rawValue: displayModeRaw) { return mode }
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
        ScrollViewReader { proxy in
            GeometryReader { geo in
                ZStack(alignment: .bottomTrailing) {
                    feedBody(viewportHeight: geo.size.height)
                        .onAppear { viewportHeight = geo.size.height }
                        .onChange(of: geo.size.height) { viewportHeight = $0 }

                    if snapToCards && (displayMode == .card || displayMode == .fullCard) && posts.count > 1 {
                        OrbinIndexRail(currentIndex: activeCardIndex, totalCount: posts.count)
                            .padding(.trailing, 16)
                            .padding(.bottom, 16)
                    }
                }
            }
            .onChange(of: scrollToTopTrigger) { _ in
                withAnimation(reduceMotion ? nil : .easeOut(duration: 0.2)) {
                    proxy.scrollTo("feed-top", anchor: .top)
                }
            }
        }
        .background(palette.background)
        .overlay {
            if posts.isEmpty {
                VStack(spacing: 12) {
                    NativeLoadStatus(loading: loading, failure: failure, empty: "No threads here yet.", retry: onRefresh)
                    if !loading && failure == nil && boardTitle == "Home" {
                        Button("Choose Boards", action: onTapTitle)
                            .buttonStyle(.borderedProminent)
                            .tint(palette.accentFill)
                    }
                }
            }
        }
        .nativeStatusBarReturn()
        .refreshable { onRefresh() }
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .principal) {
                HStack(spacing: 8) {
                    Button(action: onTapTitle) {
                        HStack(spacing: 4) {
                            Text(boardTitle)
                                .font(.headline)
                            Image(systemName: "chevron.down")
                                .font(.caption.weight(.semibold))
                        }
                        .foregroundStyle(palette.text)
                    }
                    .keyboardShortcut("l", modifiers: .command)
                    .accessibilityHint("Opens Boards")

                    if hasActiveBoard {
                        Button(action: onOpenBoardOverride) {
                            Text("Board")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(palette.onAccent)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(Capsule().fill(palette.accentFill))
                        }
                        .accessibilityLabel("Board settings")
                    }
                }
            }

            ToolbarItemGroup(placement: .topBarTrailing) {
                Button {
                    mediaOnly.toggle()
                } label: {
                    Image(systemName: mediaOnly ? "photo.fill.on.rectangle.fill" : "photo.on.rectangle")
                        .foregroundStyle(mediaOnly ? palette.accent : palette.text)
                }
                .accessibilityLabel(mediaOnly ? "Show all threads" : "Media only")

                Button(action: onTapTitle) {
                    Image(systemName: "plus.rectangle.on.folder")
                        .foregroundStyle(palette.text)
                }
                .accessibilityLabel("Boards")

                Button(action: onOpenSearch) {
                    Image(systemName: "magnifyingglass")
                        .foregroundStyle(palette.text)
                }
                .accessibilityLabel("Search")

                if let favorite = isFavoriteBoard {
                    Button(action: onToggleFavorite) {
                        Image(systemName: favorite ? "star.fill" : "star")
                            .foregroundStyle(favorite ? palette.accent : palette.text)
                    }
                    .accessibilityLabel(favorite ? "Remove from favorites" : "Add to favorites")
                }

                Menu {
                    Section("Sort") {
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
                    }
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
                        .foregroundStyle(palette.text)
                }
                .accessibilityLabel("More options")
            }
        }
    }

    @ViewBuilder
    private func feedBody(viewportHeight: CGFloat) -> some View {
        if displayMode == .grid {
            ScrollView {
                Color.clear.frame(height: 1).id("feed-top")
                LazyVGrid(
                    columns: [GridItem(.adaptive(minimum: horizontalSizeClass == .regular ? 240 : 160), spacing: 12)],
                    spacing: 12
                ) {
                    ForEach(posts) { post in
                        gridTile(post)
                    }
                }
                .padding(12)
            }
        } else if displayMode == .detail {
            List {
                Color.clear.frame(height: 1).id("feed-top").listRowBackground(Color.clear).listRowSeparator(.hidden)
                ForEach(posts) { post in
                    rowNavigation(for: post) {
                        feedCard(post, cardHeight: 0)
                    }
                    .listRowBackground(palette.card)
                    .modifier(NativeRowSwipe(isReply: false) { onExecuteAction(post.id, $0) })
                    .contextMenu {
                        NativeContextMenuItems(isReply: false, hasMedia: false) { onExecuteAction(post.id, $0) }
                    } preview: {
                        NativeFeedPreview(post: post)
                    }
                }
            }
            .listStyle(.plain)
            .scrollContentBackground(.hidden)
        } else {
            let cardHeight = max(320, viewportHeight - 24)
            ScrollView {
                LazyVStack(spacing: 12) {
                    Color.clear.frame(height: 1).id("feed-top")
                    ForEach(Array(posts.enumerated()), id: \.element.id) { index, post in
                        rowNavigation(for: post) {
                            feedCard(post, cardHeight: displayMode == .fullCard ? cardHeight : 0)
                                .padding(12)
                                .orbinFlatCard(isSelected: selectedPostId?.wrappedValue == post.id)
                        }
                        .onAppear {
                            if !snapToCards { activeCardIndex = index }
                        }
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
                .modifier(ScrollTargetLayoutIfAvailable())
            }
            .modifier(
                OrbinFeedSnapModifier(
                    enabled: snapToCards,
                    flingSkipsCards: flingSkipsCards,
                    cardHeight: displayMode == .fullCard ? cardHeight + 12 : 340,
                    reduceMotion: reduceMotion,
                    activeIndex: $activeCardIndex
                )
            )
        }
    }

    @ViewBuilder
    private func rowNavigation<Label: View>(for post: NativeFeedPost, @ViewBuilder label: () -> Label) -> some View {
        if let selectedPostId {
            Button {
                selectedPostId.wrappedValue = post.id
            } label: {
                label()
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
                label()
            }
            .buttonStyle(.plain)
        }
    }

    @ViewBuilder
    private func gridTile(_ post: NativeFeedPost) -> some View {
        let corner = roundedCorners ? CGFloat(NativeDesignTokens.shared.controlCorner) : 0
        let tile = VStack(alignment: .leading, spacing: 6) {
            ZStack(alignment: .topLeading) {
                RoundedRectangle(cornerRadius: corner, style: .continuous)
                    .fill(palette.raised)
                    .frame(maxWidth: .infinity)
                    .frame(height: 124)
                    .overlay {
                        if post.thumbnailUrl != nil {
                            NativeFeedThumbnail(url: post.thumbnailUrl)
                        } else {
                            Text("/\(post.boardCode)/")
                                .font(.caption.weight(.bold))
                                .foregroundStyle(palette.accent)
                        }
                    }
                    .clipShape(RoundedRectangle(cornerRadius: corner, style: .continuous))
                Text("/\(post.boardCode)/")
                    .font(.caption2.weight(.bold))
                    .foregroundStyle(palette.onAccent)
                    .padding(.horizontal, 6)
                    .padding(.vertical, 2)
                    .background(Capsule().fill(palette.accentFill))
                    .padding(6)
            }
            Text(post.title)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(palette.text)
                .lineLimit(2)
                .multilineTextAlignment(.leading)
            HStack(spacing: 8) {
                Label("\(post.replyCount)", systemImage: "bubble.right")
                Label("\(post.fileCount)", systemImage: "photo")
                Spacer()
                if post.isUnread { NativeUnreadDot() }
            }
            .font(.caption2)
            .foregroundStyle(palette.textSecondary)
        }
        .padding(10)
        .orbinFlatCard(isSelected: selectedPostId?.wrappedValue == post.id)

        rowNavigation(for: post) { tile }
            .contextMenu {
                NativeContextMenuItems(isReply: false, hasMedia: false) {
                    onExecuteAction(post.id, $0)
                }
            } preview: {
                NativeFeedPreview(post: post)
            }
    }

    @ViewBuilder
    private func feedCard(_ post: NativeFeedPost, cardHeight: CGFloat) -> some View {
        let corner = roundedCorners ? CGFloat(NativeDesignTokens.shared.cardCorner) : 0
        switch displayMode {
        case .detail:
            HStack(alignment: .top, spacing: 10) {
                RoundedRectangle(cornerRadius: roundedCorners ? 8 : 0, style: .continuous)
                    .fill(palette.raised)
                    .frame(width: 56, height: 56)
                    .overlay {
                        Text("/\(post.boardCode)/")
                            .font(.caption2.weight(.bold))
                            .foregroundStyle(palette.accent)
                    }
                    .overlay { NativeFeedThumbnail(url: post.thumbnailUrl) }
                    .clipShape(RoundedRectangle(cornerRadius: roundedCorners ? 8 : 0, style: .continuous))
                VStack(alignment: .leading, spacing: 4) {
                    Text(post.title)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(palette.text)
                        .lineLimit(2)
                    if !post.excerpt.isEmpty {
                        Text(post.excerpt)
                            .font(.caption)
                            .foregroundStyle(palette.textSecondary)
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
                    .foregroundStyle(palette.textSecondary)
                }
            }
            .padding(.vertical, 2)
        case .card, .fullCard, .grid:
            let isFullCard = (displayMode == .fullCard && cardHeight > 0)
            let mediaHeight = isFullCard
                ? max(140, cardHeight * CGFloat(cardImageSharePercent) / 100.0)
                : 180
            VStack(alignment: .leading, spacing: 8) {
                HStack(spacing: 6) {
                    Text("/\(post.boardCode)/")
                        .font(.caption.weight(.bold))
                        .padding(.horizontal, 7)
                        .padding(.vertical, 2)
                        .background(Capsule().fill(palette.accentFill))
                        .foregroundStyle(palette.onAccent)
                    Text("· \(post.siteLabel)")
                        .font(.caption)
                        .lineLimit(1)
                        .foregroundStyle(palette.textSecondary)
                    Spacer()
                    if post.isUnread { NativeUnreadDot() }
                    Text(post.timeLabel)
                        .font(.caption2)
                        .lineLimit(1)
                        .foregroundStyle(palette.textSecondary)
                }
                Text(post.title)
                    .font(.body.weight(.semibold))
                    .foregroundStyle(palette.text)
                    .lineLimit(isFullCard ? 4 : 3)
                if post.thumbnailUrl != nil {
                    NativeFeedThumbnail(url: post.thumbnailUrl)
                        .frame(maxWidth: .infinity)
                        .frame(height: mediaHeight)
                        .clipShape(RoundedRectangle(cornerRadius: corner, style: .continuous))
                }
                if !post.excerpt.isEmpty {
                    if isFullCard {
                        ScrollView(.vertical, showsIndicators: true) {
                            Text(post.excerpt)
                                .font(.subheadline)
                                .foregroundStyle(palette.textSecondary)
                                .frame(maxWidth: .infinity, alignment: .leading)
                        }
                        .frame(maxHeight: 110)
                    } else {
                        Text(post.excerpt)
                            .font(.subheadline)
                            .foregroundStyle(palette.textSecondary)
                            .lineLimit(2)
                    }
                }
                HStack(spacing: 16) {
                    Label("\(post.replyCount)", systemImage: "bubble.right")
                    Label("\(post.fileCount)", systemImage: "photo")
                    Spacer()
                    Image(systemName: post.isSaved ? "bookmark.fill" : "bookmark")
                        .foregroundStyle(post.isSaved ? palette.accent : palette.textSecondary)
                        .accessibilityLabel(post.isSaved ? "Saved" : "")
                        .accessibilityHidden(!post.isSaved)
                    Image(systemName: post.isWatched ? "eye.fill" : "eye")
                        .foregroundStyle(post.isWatched ? palette.accent : palette.textSecondary)
                        .accessibilityLabel(post.isWatched ? "Watched" : "")
                        .accessibilityHidden(!post.isWatched)
                }
                .font(.caption)
                .foregroundStyle(palette.textSecondary)
            }
            .frame(minHeight: isFullCard ? cardHeight - 24 : nil, alignment: .top)
        }
    }
}

private struct ScrollTargetLayoutIfAvailable: ViewModifier {
    @ViewBuilder
    func body(content: Content) -> some View {
        if #available(iOS 17.0, *) {
            content.scrollTargetLayout()
        } else {
            content
        }
    }
}

struct NativeJumpBarSheet: View {
    let onSelect: (NativeJumpEntry) -> Void
    let onFavoritesChanged: () -> Void
    @State private var query: String = ""
    @State private var revision: Int = 0
    @Environment(\.dismiss) private var dismiss
    @Environment(\.orbinPalette) private var palette

    var body: some View {
        let _ = revision
        let entries = NativeJumpController.shared.jumpBarEntries(query: query)
        NavigationStack {
            List(entries, id: \.id) { entry in
                Button {
                    onSelect(entry)
                } label: {
                    HStack {
                        Image(systemName: symbol(for: entry))
                            .foregroundStyle(palette.accent)
                            .frame(width: 24)
                        VStack(alignment: .leading) {
                            Text(entry.title)
                                .font(.body.weight(.medium))
                                .foregroundStyle(palette.text)
                            if !entry.subtitle.isEmpty {
                                Text(entry.subtitle)
                                    .font(.caption)
                                    .foregroundStyle(palette.textSecondary)
                            }
                        }
                        Spacer()
                    }
                }
                .listRowBackground(palette.card)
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
            .scrollContentBackground(.hidden)
            .background(palette.background)
            .searchable(text: $query, prompt: "Board code or name")
            .onSubmit(of: .search) {
                if let first = NativeJumpController.shared.jumpBarEntries(query: query).first {
                    onSelect(first)
                }
            }
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()
            .navigationTitle("Boards")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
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

private struct NativeFeedThumbnail: View {
    let url: String?

    var body: some View {
        if let url, let address = URL(string: url) {
            OrbinRemoteImage(url: address, maxPixelSize: 480) { phase in
                if case let .success(image) = phase {
                    image.resizable().scaledToFill()
                } else {
                    Color.clear
                }
            }
        }
    }
}

private struct NativeUnreadDot: View {
    @Environment(\.orbinPalette) private var palette

    var body: some View {
        Circle()
            .fill(palette.accentFill)
            .frame(width: 7, height: 7)
            .accessibilityLabel("New replies")
    }
}

struct NativeLoadStatus: View {
    let loading: Bool
    let failure: String?
    let empty: String
    let retry: () -> Void
    @Environment(\.orbinPalette) private var palette

    var body: some View {
        VStack(spacing: 14) {
            if loading {
                ProgressView()
                Text("Loading\u{2026}").foregroundStyle(palette.textSecondary)
            } else if let failure {
                Image(systemName: "wifi.exclamationmark")
                    .font(.largeTitle)
                    .foregroundStyle(palette.error)
                Text(failure)
                    .multilineTextAlignment(.center)
                    .foregroundStyle(palette.textSecondary)
                Button("Try again", action: retry)
                    .buttonStyle(.borderedProminent)
                    .tint(palette.accentFill)
            } else {
                Text(empty).foregroundStyle(palette.textSecondary)
            }
        }
        .padding(32)
        .frame(maxWidth: 480)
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
