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

/// `SettingsFirstDraw` brackets the first time the redesigned Settings controller is created and
/// then appears. It is one interval per process, for a TestFlight trace. Nothing is pre-warmed:
/// the interval starts when Settings is first built, not at launch.
enum SettingsFirstDrawSignpost {
    static let log = OSLog(subsystem: "io.github.defuuls.orbin.perf", category: "Settings")
    private static var began = false
    private static var ended = false

    static func begin() {
        guard !began else { return }
        began = true
        os_signpost(.begin, log: log, name: "SettingsFirstDraw")
    }

    static func end() {
        guard began, !ended else { return }
        ended = true
        os_signpost(.end, log: log, name: "SettingsFirstDraw")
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
///
/// When the Compose child never draws, `fallBackToExistingReader` swaps that child for the
/// existing reader. This controller stays the window root and the presentation context.
///
/// The host is not the first responder, and its view cannot become one. Reader shortcuts live
/// on the hosted controller, down a different branch of the responder chain. While nothing is
/// presented the host adds no commands (`mergedKeyCommands` with a nil sheet and nil content).
/// While a sheet is up, Escape dismisses it when that sheet did not already claim Escape
/// (`inputEscape`, or `escapeDismisses`, which is a hidden cancellation shortcut — not a
/// `.keyboardShortcut(.cancelAction)` on a `.confirmationAction` item). Other reader shortcuts
/// stay on the chain.
final class ComposePresentationHost: UIViewController {
    private var content: UIViewController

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

    /// The Compose child never drew, so the existing reader takes its place.
    ///
    /// This controller stays the window root and the presentation context. A sheet already
    /// presented here stays presented on this host; it is not left attached to the child that
    /// is removed, and the window root is not replaced by the reader.
    func fallBackToExistingReader(_ reader: UIViewController) {
        let previous = content
        guard previous !== reader else { return }
        let covered = previous.view.accessibilityElementsHidden
        reader.definesPresentationContext = false
        reader.view.frame = view.bounds
        reader.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        addChild(reader)
        view.addSubview(reader.view)
        previous.willMove(toParent: nil)
        previous.view.removeFromSuperview()
        previous.removeFromParent()
        reader.didMove(toParent: self)
        content = reader
        // The reader is in the host now, so the cover reaches both this view and the host.
        ComposeRootCover.apply(covered: covered, to: reader.view)
        UIAccessibility.post(notification: .screenChanged, argument: reader.view)
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        if content.view.frame != view.bounds {
            content.view.frame = view.bounds
        }
    }

    override var childForStatusBarStyle: UIViewController? { content }

    override var childForStatusBarHidden: UIViewController? { content }

    /// The container must not take the keyboard. Focus stays on the reader, or on the sheet.
    override var canBecomeFirstResponder: Bool { false }

    override var preferredFocusEnvironments: [UIFocusEnvironment] {
        if let presented = presentedViewController { return [presented] }
        return [content]
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        if presentedViewController == nil {
            giveKeyboardFocus(to: content)
        }
    }

    override var keyCommands: [UIKeyCommand]? {
        // Idle passes nil for both lists: the host adds nothing, and the reader's commands stay
        // on the reader. A sheet that already has Escape also gets nothing from the host.
        let escape = UIKeyCommand(
            input: UIKeyCommand.inputEscape,
            modifierFlags: [],
            action: #selector(dismissPresentedSheet)
        )
        let merged = Self.mergedKeyCommands(
            presented: presentedViewController.map { $0.keyCommands ?? [] },
            content: nil,
            dismissEscape: escape
        )
        return merged.isEmpty ? nil : merged
    }

    override func present(
        _ viewControllerToPresent: UIViewController,
        animated flag: Bool,
        completion: (() -> Void)? = nil
    ) {
        ComposePresentationHost.exposeToAccessibility(viewControllerToPresent)
        super.present(viewControllerToPresent, animated: flag) { [weak self] in
            ComposePresentationHost.exposeToAccessibility(viewControllerToPresent)
            self?.giveKeyboardFocus(to: viewControllerToPresent)
            completion?()
        }
        ComposePresentationHost.exposeToAccessibility(viewControllerToPresent)
    }

    override func dismiss(animated flag: Bool, completion: (() -> Void)? = nil) {
        super.dismiss(animated: flag) { [weak self] in
            if let self, self.presentedViewController == nil {
                self.giveKeyboardFocus(to: self.content)
            }
            completion?()
        }
    }

    /// Escape while a sheet is up, when that sheet did not register one of its own.
    @objc func dismissPresentedSheet() {
        guard presentedViewController != nil else { return }
        dismiss(animated: true)
    }

    /// Commands this host itself contributes. Reader and sheet commands are not copied: copying
    /// them would retarget their selectors at this controller.
    ///
    /// `presented == nil` is idle. `content == nil` (what the host passes) adds nothing, so the
    /// reader's commands stay on the reader. A test may pass the reader's commands as `content`
    /// to show they come back unchanged. A sheet that already has a bare Escape gets nothing
    /// from the host. Otherwise the host's only command is Escape, which dismisses the sheet
    /// before the reader's Close Thread shortcut, further down the chain, can see it.
    static func mergedKeyCommands(
        presented: [UIKeyCommand]?,
        content: [UIKeyCommand]?,
        dismissEscape: UIKeyCommand
    ) -> [UIKeyCommand] {
        guard let presented else { return content ?? [] }
        if presented.contains(where: isBareEscape) { return [] }
        return [dismissEscape]
    }

    static func isBareEscape(_ command: UIKeyCommand) -> Bool {
        command.input == UIKeyCommand.inputEscape && command.modifierFlags.isEmpty
    }

    private func giveKeyboardFocus(to controller: UIViewController) {
        let target = focusTarget(controller)
        if target.canBecomeFirstResponder {
            target.becomeFirstResponder()
        } else if target.viewIfLoaded?.canBecomeFirstResponder == true {
            target.view.becomeFirstResponder()
        }
    }

    /// The presented controller when there is one, otherwise the deepest child that can take focus.
    private func focusTarget(_ controller: UIViewController) -> UIViewController {
        if let presented = controller.presentedViewController {
            return focusTarget(presented)
        }
        for child in controller.children.reversed() {
            let deep = focusTarget(child)
            if deep.canBecomeFirstResponder || deep.viewIfLoaded?.canBecomeFirstResponder == true {
                return deep
            }
        }
        return controller
    }

    /// The container is the sibling of the Compose view. A modal flag on the sheet's own view
    /// only hides siblings inside that container, so VoiceOver would still reach the root.
    static func exposeToAccessibility(_ controller: UIViewController) {
        controller.view.accessibilityViewIsModal = true
        controller.presentationController?.containerView?.accessibilityViewIsModal = true
    }
}

/// Marks the view the lock cover looks for. A plain view, so it is not an accessibility element
/// and it does not take the keyboard from the reader or a sheet.
final class ComposePresentationHostView: UIView {
    override var canBecomeFirstResponder: Bool { false }
}

extension View {
    /// Escape dismisses [dismiss] without attaching `.cancelAction` to a `.confirmationAction` item.
    ///
    /// That placement is the Return shortcut, and iOS does not install Escape on it, so the
    /// presentation host would not see the sheet as already owning Escape. This hidden control is
    /// the cancellation shortcut the host looks for.
    func escapeDismisses(_ dismiss: @escaping () -> Void) -> some View {
        background {
            Button(action: dismiss) {
                Color.clear.frame(width: 0, height: 0)
            }
            .keyboardShortcut(.cancelAction)
            .accessibilityHidden(true)
            .allowsHitTesting(false)
        }
    }
}

/// Window levels the scene uses. The lock cover must sit above the reader's window, whichever root
/// it holds, and above any alert the reader shows.
enum OrbinWindowLevels {
    static let lockCover: UIWindow.Level = .alert + 1
}
