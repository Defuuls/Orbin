import OrbinKit
import UIKit

/// Lists the shared shortcuts while Command is held, and runs the same handler as Compose.
final class ShortcutKeyHost: UIViewController {
    private let content: UIViewController
    private let commands: IosShortcutCommands

    init(content: UIViewController, commands: IosShortcutCommands) {
        self.content = content
        self.commands = commands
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
        guard let titles = commands.titles() else { return [] }
        return [
            command(titles.next, input: "j", flags: [], action: #selector(goNext)),
            command(titles.previous, input: "k", flags: [], action: #selector(goPrevious)),
            command(titles.refresh, input: "r", flags: .command, action: #selector(refresh)),
            command(titles.search, input: "l", flags: .command, action: #selector(focusSearch)),
            command(titles.back, input: UIKeyCommand.inputEscape, flags: [], action: #selector(goBack)),
            command(titles.up, input: UIKeyCommand.inputUpArrow, flags: [], action: #selector(goUp)),
            command(titles.down, input: UIKeyCommand.inputDownArrow, flags: [], action: #selector(goDown)),
        ]
    }

    @objc private func goNext() { fire(.next) }
    @objc private func goPrevious() { fire(.previous) }
    @objc private func refresh() { fire(.refresh) }
    @objc private func focusSearch() { fire(.search) }
    @objc private func goBack() { fire(.escape) }
    @objc private func goUp() { fire(.up) }
    @objc private func goDown() { fire(.down) }

    private func fire(_ kind: IosShortcut) {
        // j, k, and Escape wait while a text field is focused. The check is before dispatch.
        guard commands.accepts(kind: kind) else { return }
        commands.perform(kind: kind)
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
final class ShortcutCommandInstaller: NSObject, IosShortcutCommandHost {
    func wrap(content: UIViewController, commands: IosShortcutCommands) -> UIViewController {
        ShortcutKeyHost(content: content, commands: commands)
    }
}
