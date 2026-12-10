import OrbinKit
import SwiftUI
import UIKit
import os.signpost

/// The existing reader as the Compose root's shared host for every tab whose flag is still off.
/// The root tells it which tab to show; a tab the reader opens itself goes back to the root.
final class ExistingReaderTabs: NSObject, ExistingTabsHost {
    private let tabs = HostedReaderTabs()
    /// Set once the root exists; the root holds this host, so the link back is weak.
    weak var root: IosRoot?

    override init() {
        super.init()
        tabs.onOpen = { [weak self] tab in
            guard let name = tab.rootTabName else { return }
            self?.root?.open(tab: name)
        }
    }

    func makeController() -> UIViewController {
        UIHostingController(rootView: NativeRootView(hosted: tabs))
    }

    func show(tab: String, loaded: [String], resets: Int32) {
        guard let shown = NativeTab(rootTabName: tab) else { return }
        tabs.loaded = Set(loaded.compactMap(NativeTab.init(rootTabName:))).union([shown])
        var counts = tabs.resets
        counts[shown] = Int(resets)
        tabs.resets = counts
        tabs.tab = shown
    }
}

extension NativeTab {
    /// The reader tab for a root tab ([RootTab.name] in Kotlin). Search has no root tab.
    init?(rootTabName: String) {
        switch rootTabName {
        case "Home": self = .posts
        case "Boards": self = .boards
        case "Library": self = .library
        case "Settings": self = .settings
        default: return nil
        }
    }

    /// The root tab this reader tab sits under, or nil for Search, which is a toolbar action there.
    var rootTabName: String? {
        switch self {
        case .posts: return "Home"
        case .boards: return "Boards"
        case .library: return "Library"
        case .settings: return "Settings"
        case .search: return nil
        }
    }
}

/// Settings → Labs: the reader can try the Compose root before its switch is on. It takes effect at
/// the next launch. A trial launch that never drew turns it off, and this section says so.
struct ComposeRootTrialSection: View {
    @State private var wanted = IosRootKt.composeRootTrialWanted()
    @State private var fellBack = IosRootKt.composeRootTrialFellBack()

    var body: some View {
        Section {
            Toggle(isOn: Binding(
                get: { wanted },
                set: { on in
                    IosRootKt.setComposeRootTrialWanted(on: on)
                    wanted = IosRootKt.composeRootTrialWanted()
                    fellBack = IosRootKt.composeRootTrialFellBack()
                }
            )) {
                Label("Try the New Navigation", systemImage: "flask")
            }
            .accessibilityIdentifier("compose-root-trial")
        } header: {
            Text("Labs")
        } footer: {
            VStack(alignment: .leading, spacing: 6) {
                Text("An early version of the new tab bar. Takes effect the next time Orbin opens.")
                if fellBack {
                    Text("The new navigation didn't open last time, so Orbin went back to the current one.")
                        .accessibilityIdentifier("compose-root-trial-fell-back")
                }
            }
        }
    }
}

/// `ShellDrawn` marks when the app's shell first draws, for either root, so a cold-start trace can
/// compare the two. It is emitted once per process.
enum ShellSignpost {
    static let log = OSLog(subsystem: "io.github.defuuls.orbin.perf", category: "Launch")
    private static var emitted = false

    static func drawn(root: String) {
        guard !emitted else { return }
        emitted = true
        os_signpost(.event, log: log, name: "ShellDrawn", "%{public}s", root)
    }
}

/// What the lock cover does to the Compose root's view while it is up: no taps, and nothing for
/// VoiceOver, including the existing reader hosted inside it.
enum ComposeRootCover {
    static func apply(covered: Bool, to view: UIView?) {
        view?.accessibilityElementsHidden = covered
        view?.isUserInteractionEnabled = !covered
    }
}

/// Window levels the scene uses. The lock cover must sit above the reader's window, whichever root
/// it holds, and above any alert the reader shows.
enum OrbinWindowLevels {
    static let lockCover: UIWindow.Level = .alert + 1
}
