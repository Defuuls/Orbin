import OrbinKit
import UIKit

/// Lists the shared shortcuts while Command is held, and runs the same handler as Compose.
final class ShortcutKeyHost: UIViewController {
    private let content: UIViewController
    private let slot: ShortcutSlot

    init(content: UIViewController, slot: ShortcutSlot) {
        self.content = content
        self.slot = slot
        super.init(nibName: nil, bundle: nil)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        fatalError("ShortcutKeyHost is built in code")
    }

    override func viewDidLoad() {
        super.viewDidLoad()
        addChild(content)
        content.view.frame = view.bounds
        content.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(content.view)
        content.didMove(toParent: self)
    }

    override var keyCommands: [UIKeyCommand]? {
        guard let titles = slot.titles else { return [] }
        return [
            command(titles.next, input: "j", flags: [], action: #selector(goNext)),
            command(titles.previous, input: "k", flags: [], action: #selector(goPrevious)),
            command(titles.refresh, input: "r", flags: .command, action: #selector(refresh)),
            command(titles.search, input: "l", flags: .command, action: #selector(focusSearch)),
            command(titles.back, input: UIKeyCommand.inputEscape, flags: [], action: #selector(goBack)),
        ]
    }

    @objc private func goNext() { fire(.next) }
    @objc private func goPrevious() { fire(.previous) }
    @objc private func refresh() { fire(.refresh) }
    @objc private func focusSearch() { fire(.focusSearch) }
    @objc private func goBack() { fire(.escape) }

    private func fire(_ shortcut: Shortcut) {
        // j, k, and Escape wait while a text field is focused. The check is before dispatch.
        guard slot.accepts(shortcut: shortcut) else { return }
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        slot.dispatch(shortcut: shortcut, now: now, release: false)
    }

    private func command(
        _ title: String,
        input: String,
        flags: UIKeyModifierFlags,
        action: Selector
    ) -> UIKeyCommand {
        let key = UIKeyCommand(input: input, modifierFlags: flags, action: action)
        key.discoverabilityTitle = title
        return key
    }
}

/// Installed once, before any shared screen is created.
final class ShortcutCommandInstaller: NSObject, ShortcutCommandHost {
    func wrap(content: UIViewController, slot: ShortcutSlot) -> UIViewController {
        ShortcutKeyHost(content: content, slot: slot)
    }
}
