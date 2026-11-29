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

/// Native SwiftUI 5-tab Apollo for Reddit shell for Orbin on iOS.
struct ApolloRootView: View {
    @State private var selectedTab: ApolloTab = .posts
    @State private var showJumpBar: Bool = false
    @State private var activeBoardTitle: String = "Home"
    @State private var boards: [ApolloBoardItem] = []

    var body: some View {
        TabView(selection: $selectedTab) {
            NavigationStack {
                ApolloFeedPlaceholderView(
                    boardTitle: activeBoardTitle,
                    onTapTitle: { showJumpBar = true }
                )
            }
            .tabItem {
                Label("Posts", systemImage: "doc.plaintext")
            }
            .tag(ApolloTab.posts)

            NavigationStack {
                Text("Boards")
                    .navigationTitle("Boards")
            }
            .tabItem {
                Label("Boards", systemImage: "square.grid.2x2")
            }
            .tag(ApolloTab.boards)

            NavigationStack {
                Text("Saved & Watched")
                    .navigationTitle("Library")
            }
            .tabItem {
                Label("Library", systemImage: "bookmark")
            }
            .tag(ApolloTab.library)

            NavigationStack {
                Text("Search")
                    .navigationTitle("Search")
            }
            .tabItem {
                Label("Search", systemImage: "magnifyingglass")
            }
            .tag(ApolloTab.search)

            NavigationStack {
                Text("Settings")
                    .navigationTitle("Settings")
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
}

private struct ApolloFeedPlaceholderView: View {
    let boardTitle: String
    let onTapTitle: () -> Void

    var body: some View {
        List {
            Text("Apollo feed adapter ready for OrbinKit bindings.")
                .foregroundStyle(.secondary)
        }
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
