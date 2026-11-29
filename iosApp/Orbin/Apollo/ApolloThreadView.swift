import OrbinKit
import SwiftUI

struct ApolloCommentTheme: Identifiable, Hashable {
    let id: String
    let name: String
    let barColors: [Color]

    static let rainbow = ApolloCommentTheme(
        id: "rainbow",
        name: "Rainbow",
        barColors: [.red, .orange, .yellow, .green, .blue, .purple]
    )

    static let ocean = ApolloCommentTheme(
        id: "ocean",
        name: "Ocean",
        barColors: [.cyan, .teal, .blue, .indigo]
    )
}

struct ApolloPostNode: Identifiable {
    let id: Int64
    let author: String
    let isOP: Bool
    let timeLabel: String
    let body: String
    let depth: Int
    let isUnread: Bool
    var collapsedChildCount: Int = 0
}

/// Native SwiftUI Apollo for Reddit thread view with themed vertical indent bars,
/// swipe-to-collapse, draggable floating Jump button, and Select Mode sheet.
struct ApolloThreadView: View {
    let threadTitle: String
    @State var posts: [ApolloPostNode]
    @State var commentTheme: ApolloCommentTheme = .rainbow
    @State private var selectedTextForCopy: String?
    @State private var jumpButtonOffset: CGSize = .zero

    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            ScrollViewReader { proxy in
                List {
                    ForEach(posts) { post in
                        ApolloPostRow(
                            post: post,
                            theme: commentTheme,
                            onSelectText: { selectedTextForCopy = post.body }
                        )
                        .id(post.id)
                        .listRowInsets(EdgeInsets(top: 6, leading: 12, bottom: 6, trailing: 12))
                        .modifier(
                            ApolloSwipeActionsModifier(
                                shortRight: { ApolloBridge.shared.triggerActionCommittedHaptic() },
                                longRight: { ApolloBridge.shared.triggerActionCommittedHaptic() },
                                shortLeft: { ApolloBridge.shared.triggerActionCommittedHaptic() },
                                longLeft: { selectedTextForCopy = post.body }
                            )
                        )
                    }
                }
                .listStyle(.plain)

                // Draggable Apollo Jump Button (next top-level post)
                Button {
                    if let nextTopLevel = posts.first(where: { $0.depth == 0 }) {
                        ApolloBridge.shared.triggerShortSwipeHaptic()
                        withAnimation {
                            proxy.scrollTo(nextTopLevel.id, anchor: .top)
                        }
                    }
                } label: {
                    Image(systemName: "chevron.down")
                        .font(.headline.weight(.bold))
                        .foregroundStyle(.white)
                        .frame(width: 44, height: 44)
                        .background(Circle().fill(Color.accentColor.opacity(0.92)))
                        .shadow(color: .black.opacity(0.25), radius: 6, y: 3)
                }
                .padding(20)
                .offset(jumpButtonOffset)
                .gesture(
                    DragGesture()
                        .onChanged { value in
                            jumpButtonOffset = value.translation
                        }
                )
            }
        }
        .navigationTitle(threadTitle)
        .navigationBarTitleDisplayMode(.inline)
        .sheet(isPresented: Binding(
            get: { selectedTextForCopy != nil },
            set: { if !$0 { selectedTextForCopy = nil } }
        )) {
            if let text = selectedTextForCopy {
                ApolloSelectModeSheet(text: text)
            }
        }
    }
}

private struct ApolloPostRow: View {
    let post: ApolloPostNode
    let theme: ApolloCommentTheme
    let onSelectText: () -> Void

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
                    Spacer()
                    Text(post.timeLabel)
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }

                Text(post.body)
                    .font(.body)
                    .foregroundStyle(.primary)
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
                    UIPasteboard.general.string = post.body
                }
            }
        }
    }
}

/// Apollo's "Select Mode" overlay allowing partial text selection from any post.
struct ApolloSelectModeSheet: View {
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
