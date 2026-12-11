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
///
/// A sheet from that reader is not a subview of the Compose view (see `ComposePresentationHost`),
/// so the same cover is repeated on the presentation host that contains both.
enum ComposeRootCover {
    static func apply(covered: Bool, to view: UIView?) {
        view?.accessibilityElementsHidden = covered
        view?.isUserInteractionEnabled = !covered
        var ancestor = view?.superview
        while let current = ancestor {
            if current is ComposePresentationHostView {
                current.accessibilityElementsHidden = covered
                current.isUserInteractionEnabled = !covered
                break
            }
            ancestor = current.superview
        }
    }
}

/// The window root around the Compose controller.
///
/// Compose sets `accessibilityElements` on its own view to the semantics tree (Compose
/// Multiplatform `AccessibilityMediator`). UIKit then does not walk that view's other subviews.
/// The hosted reader presents a sheet with `present`, and `definesPresentationContext` is false
/// on the reader and on the Compose controller, so the present used to land on the Compose
/// controller: the sheet was drawn as another subview of the Compose view and never entered the
/// accessibility tree. VoiceOver and XCUITest kept the covered root, including the Home tab.
///
/// This controller is the presentation context, and it does not set `accessibilityElements`.
/// UIKit inserts the sheet beside the Compose view, where the default subview walk reaches it.
/// The old native root was that walk: a `UIHostingController` as the window root, with no closed
/// `accessibilityElements` list. The presented view and its container are also marked
/// `accessibilityViewIsModal`, so VoiceOver ignores the covered root once the sheet is a sibling.
///
/// The lock cover is applied to the Compose view before this host exists. `viewDidLoad` copies
/// that state, and later covers find this host by its view class.
final class ComposePresentationHost: UIViewController {
    private let content: UIViewController

    init(content: UIViewController) {
        self.content = content
        super.init(nibName: nil, bundle: nil)
        definesPresentationContext = true
        // A descendant that defined a context would take the sheet back inside the Compose view.
        content.definesPresentationContext = false
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        fatalError("ComposePresentationHost is built in code")
    }

    override func loadView() {
        view = ComposePresentationHostView()
    }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .systemBackground
        addChild(content)
        content.view.frame = view.bounds
        content.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(content.view)
        content.didMove(toParent: self)
        // The launch cover already ran, before this view existed.
        view.accessibilityElementsHidden = content.view.accessibilityElementsHidden
        view.isUserInteractionEnabled = content.view.isUserInteractionEnabled
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        if content.view.frame != view.bounds {
            content.view.frame = view.bounds
        }
    }

    override var childForStatusBarStyle: UIViewController? { content }

    override var childForStatusBarHidden: UIViewController? { content }

    override func present(
        _ viewControllerToPresent: UIViewController,
        animated flag: Bool,
        completion: (() -> Void)? = nil
    ) {
        exposeToAccessibility(viewControllerToPresent)
        super.present(viewControllerToPresent, animated: flag) {
            Self.exposeToAccessibility(viewControllerToPresent)
            completion?()
        }
        exposeToAccessibility(viewControllerToPresent)
    }

    /// The container is the sibling of the Compose view. A modal flag on the sheet's own view
    /// only hides siblings inside that container, so VoiceOver would still reach the root.
    static func exposeToAccessibility(_ controller: UIViewController) {
        controller.view.accessibilityViewIsModal = true
        controller.presentationController?.containerView?.accessibilityViewIsModal = true
    }
}

/// Marks the view the lock cover looks for. A plain view, so it is not an accessibility element.
final class ComposePresentationHostView: UIView {}

/// Window levels the scene uses. The lock cover must sit above the reader's window, whichever root
/// it holds, and above any alert the reader shows.
enum OrbinWindowLevels {
    static let lockCover: UIWindow.Level = .alert + 1
}
