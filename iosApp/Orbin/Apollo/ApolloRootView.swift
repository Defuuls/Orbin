import OrbinKit
import SwiftUI
import UIKit

enum class ApolloTab: Hashable {
    case posts
    case boards
    case library
    case search
    case settings
}

struct ApolloBoardItem: Identifiable, Hashable {
    let id: String
    let code: String
    let title: String
    let siteLabel: String
    let isFavorite: Bool
}

struct ApolloFeedPost: Identifiable, Hashable {
    let id: String
    let boardCode: String
    let siteLabel: String
    let title: String
    let excerpt: String
    let timeLabel: String
    let replyCount: Int
    let fileCount: Int
    var isWatched: Bool = false
    var isSaved: Bool = false
    var isHidden: Bool = false
}

/// Native SwiftUI 5-tab Apollo for Reddit shell for Orbin on iOS.
struct ApolloRootView: View {
    @State private var selectedTab: ApolloTab = .posts
    @State private var showJumpBar: Bool = false
    @State private var activeBoardTitle: String = "Home"
    @State private var boards: [ApolloBoardItem] = []
    @State private var feedPosts: [ApolloFeedPost] = []
    @State private var searchQuery: String = ""
    @State private var swipeConfig: ApolloSwipeConfig = ApolloBridge.shared.defaultSwipeConfig()
    @State private var commentTheme: ApolloCommentTheme = .rainbow

    private var visiblePosts: [ApolloFeedPost] {
        feedPosts.filter { !$0.isHidden }
    }

    private var savedPosts: [ApolloFeedPost] {
        feedPosts.filter { $0.isSaved || $0.isWatched }
    }

    var body: some View {
        TabView(selection: $selectedTab) {
            NavigationStack {
                ApolloFeedListView(
                    boardTitle: activeBoardTitle,
                    posts: visiblePosts,
                    swipeConfig: swipeConfig,
                    commentTheme: commentTheme,
                    onTapTitle: { showJumpBar = true },
                    onExecuteAction: { postId, action in
                        executePostAction(postId: postId, action: action)
                    }
                )
            }
            .tabItem {
                Label("Posts", systemImage: "doc.plaintext")
            }
            .tag(ApolloTab.posts)

            NavigationStack {
                List(boards) { board in
                    Button {
                        activeBoardTitle = "/\(board.code)/"
                        selectedTab = .posts
                    } label: {
                        HStack {
                            Text("/\(board.code)/ — \(board.title)")
                            Spacer()
                            if board.isFavorite {
                                Image(systemName: "star.fill").foregroundStyle(.yellow)
                            }
                        }
                    }
                    .foregroundStyle(.primary)
                }
                .navigationTitle("Boards")
            }
            .tabItem {
                Label("Boards", systemImage: "square.grid.2x2")
            }
            .tag(ApolloTab.boards)

            NavigationStack {
                List(savedPosts) { post in
                    VStack(alignment: .leading, spacing: 4) {
                        Text("/\(post.boardCode)/ · \(post.timeLabel)")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                        Text(post.title)
                            .font(.body.weight(.medium))
                    }
                }
                .navigationTitle("Library")
            }
            .tabItem {
                Label("Library", systemImage: "bookmark")
            }
            .tag(ApolloTab.library)

            NavigationStack {
                List(visiblePosts.filter {
                    searchQuery.isEmpty || $0.title.localizedCaseInsensitiveContains(searchQuery)
                }) { post in
                    Text(post.title)
                }
                .searchable(text: $searchQuery, prompt: "Search followed boards…")
                .navigationTitle("Search")
            }
            .tabItem {
                Label("Search", systemImage: "magnifyingglass")
            }
            .tag(ApolloTab.search)

            NavigationStack {
                ApolloSettingsView(
                    swipeConfig: $swipeConfig,
                    commentTheme: $commentTheme
                )
            }
            .tabItem {
                Label("Settings", systemImage: "gearshape")
            }
            .tag(ApolloTab.settings)
        }
        .sheet(isPresented: $showJumpBar) {
            ApolloJumpBarSheet(
                boards: boards,
                onSelect: { board in
                    activeBoardTitle = "/\(board.code)/"
                    showJumpBar = false
                }
            )
            .presentationDetents([.medium, .large])
        }
    }

    private func executePostAction(postId: String, action: ApolloSwipeAction) {
        guard let idx = feedPosts.firstIndex(where: { $0.id == postId }) else { return }
        switch action {
        case .watch:
            feedPosts[idx].isWatched.toggle()
        case .save:
            feedPosts[idx].isSaved.toggle()
        case .hide, .collapse:
            feedPosts[idx].isHidden = true
        case .share:
            UIPasteboard.general.string = feedPosts[idx].title
        case .openBoard:
            activeBoardTitle = "/\(feedPosts[idx].boardCode)/"
        case .none:
            return
        default:
            return
        }
        ApolloBridge.shared.triggerActionCommittedHaptic()
    }
}

private struct ApolloFeedListView: View {
    let boardTitle: String
    let posts: [ApolloFeedPost]
    let swipeConfig: ApolloSwipeConfig
    let commentTheme: ApolloCommentTheme
    let onTapTitle: () -> Void
    let onExecuteAction: (String, ApolloSwipeAction) -> Void

    var body: some View {
        List(posts) { post in
            NavigationLink {
                ApolloThreadView(
                    threadTitle: post.title,
                    posts: [],
                    commentTheme: commentTheme
                )
            } label: {
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Text("/\(post.boardCode)/ · \(post.siteLabel)")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.secondary)
                        Spacer()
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
                    Text(post.title)
                        .font(.body.weight(.semibold))
                        .lineLimit(3)
                    HStack(spacing: 12) {
                        Label("\(post.replyCount)", systemImage: "bubble.right")
                        Label("\(post.fileCount)", systemImage: "photo")
                    }
                    .font(.caption)
                    .foregroundStyle(.secondary)
                }
                .padding(.vertical, 4)
            }
            .modifier(
                ApolloSwipeActionsModifier(
                    shortRight: { onExecuteAction(post.id, swipeConfig.shortRight) },
                    longRight: { onExecuteAction(post.id, swipeConfig.longRight) },
                    shortLeft: { onExecuteAction(post.id, swipeConfig.shortLeft) },
                    longLeft: { onExecuteAction(post.id, swipeConfig.longLeft) }
                )
            )
        }
        .listStyle(.plain)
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
        }
    }
}

private struct ApolloSettingsView: View {
    @Binding var swipeConfig: ApolloSwipeConfig
    @Binding var commentTheme: ApolloCommentTheme

    private let actions = ApolloBridge.shared.allSwipeActions()

    var body: some View {
        Form {
            Section("Gestures (4-Slot Swipes)") {
                swipePicker(title: "Short Right", selection: Binding(
                    get: { swipeConfig.shortRight },
                    set: {
                        swipeConfig = ApolloBridge.shared.updateSwipeConfig(
                            shortRight: $0,
                            longRight: swipeConfig.longRight,
                            shortLeft: swipeConfig.shortLeft,
                            longLeft: swipeConfig.longLeft
                        )
                    }
                ))
                swipePicker(title: "Long Right", selection: Binding(
                    get: { swipeConfig.longRight },
                    set: {
                        swipeConfig = ApolloBridge.shared.updateSwipeConfig(
                            shortRight: swipeConfig.shortRight,
                            longRight: $0,
                            shortLeft: swipeConfig.shortLeft,
                            longLeft: swipeConfig.longLeft
                        )
                    }
                ))
                swipePicker(title: "Short Left", selection: Binding(
                    get: { swipeConfig.shortLeft },
                    set: {
                        swipeConfig = ApolloBridge.shared.updateSwipeConfig(
                            shortRight: swipeConfig.shortRight,
                            longRight: swipeConfig.longRight,
                            shortLeft: $0,
                            longLeft: swipeConfig.longLeft
                        )
                    }
                ))
                swipePicker(title: "Long Left", selection: Binding(
                    get: { swipeConfig.longLeft },
                    set: {
                        swipeConfig = ApolloBridge.shared.updateSwipeConfig(
                            shortRight: swipeConfig.shortRight,
                            longRight: swipeConfig.longRight,
                            shortLeft: swipeConfig.shortLeft,
                            longLeft: $0
                        )
                    }
                ))
            }

            Section("Appearance") {
                Picker("Comment Theme", selection: $commentTheme) {
                    Text("Rainbow").tag(ApolloCommentTheme.rainbow)
                    Text("Ocean").tag(ApolloCommentTheme.ocean)
                }
            }
        }
        .navigationTitle("Settings")
    }

    private func swipePicker(title: String, selection: Binding<ApolloSwipeAction>) -> some View {
        Picker(title, selection: selection) {
            ForEach(actions, id: \.self) { action in
                Text(ApolloBridge.shared.swipeActionLabel(action: action)).tag(action)
            }
        }
    }
}

/// Apollo's signature title-tap fuzzy-search board switcher.
struct ApolloJumpBarSheet: View {
    let boards: [ApolloBoardItem]
    let onSelect: (ApolloBoardItem) -> Void
    @State private var query: String = ""

    private var filtered: [ApolloBoardItem] {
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

/// Apollo's 4-slot customizable short/long swipe gesture modifier with haptic threshold snaps.
struct ApolloSwipeActionsModifier: ViewModifier {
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
                            ApolloBridge.shared.triggerLongSwipeHaptic()
                        } else if absDx >= shortThreshold && !crossedShort {
                            crossedShort = true
                            ApolloBridge.shared.triggerShortSwipeHaptic()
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
