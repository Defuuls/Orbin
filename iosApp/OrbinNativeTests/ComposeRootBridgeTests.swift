import UIKit
import XCTest
@testable import Orbin

/// The lock cover must stay above the reader's window whichever root it holds, and the root's tab
/// names must map onto the existing reader's tabs both ways.
final class ComposeRootBridgeTests: XCTestCase {
    func testTheLockCoverSitsAboveTheReaderWindowAndItsAlerts() {
        XCTAssertGreaterThan(OrbinWindowLevels.lockCover.rawValue, UIWindow.Level.normal.rawValue)
        XCTAssertGreaterThan(OrbinWindowLevels.lockCover.rawValue, UIWindow.Level.alert.rawValue)
    }

    func testTheCoverBlocksTapsAndVoiceOverOnTheRoot() {
        // UIKit blocks taps and hides VoiceOver for a view's whole subtree through its ancestor,
        // so the reader hosted inside the root is covered with it.
        let root = UIView()

        ComposeRootCover.apply(covered: true, to: root)
        XCTAssertTrue(root.accessibilityElementsHidden)
        XCTAssertFalse(root.isUserInteractionEnabled)

        ComposeRootCover.apply(covered: false, to: root)
        XCTAssertFalse(root.accessibilityElementsHidden)
        XCTAssertTrue(root.isUserInteractionEnabled)
    }

    func testTheCoverIgnoresARootThatIsGone() {
        ComposeRootCover.apply(covered: true, to: nil)
    }

    func testThePresentationHostLeavesAccessibilityToItsSubviews() {
        let compose = UIViewController()
        let host = ComposePresentationHost(content: compose)
        host.loadViewIfNeeded()

        XCTAssertTrue(host.definesPresentationContext)
        XCTAssertFalse(compose.definesPresentationContext)
        XCTAssertNil(host.view.accessibilityElements)
        XCTAssertFalse(host.view.isAccessibilityElement)
        XCTAssertEqual(compose.parent, host)
        XCTAssertTrue(compose.view.isDescendant(of: host.view))
        XCTAssertNotEqual(compose.view, host.view)
        XCTAssertEqual(host.childForStatusBarStyle, compose)
        XCTAssertEqual(host.childForStatusBarHidden, compose)

        let sheet = UIViewController()
        ComposePresentationHost.exposeToAccessibility(sheet)
        XCTAssertTrue(sheet.view.accessibilityViewIsModal)
    }

    func testTheHostDoesNotTakeTheKeyboardAndEscapeDismissesASheet() {
        let readerEscape = UIKeyCommand(
            input: UIKeyCommand.inputEscape,
            modifierFlags: [],
            action: #selector(ComposePresentationHost.dismissPresentedSheet)
        )
        let readerJ = UIKeyCommand(input: "j", modifierFlags: [], action: #selector(ComposePresentationHost.dismissPresentedSheet))
        let dismiss = UIKeyCommand(
            input: UIKeyCommand.inputEscape,
            modifierFlags: [],
            action: #selector(ComposePresentationHost.dismissPresentedSheet)
        )

        let idle = ComposePresentationHost.mergedKeyCommands(
            presented: nil,
            content: [readerJ, readerEscape],
            dismissEscape: dismiss
        )
        XCTAssertEqual(idle.map(\.input), ["j", UIKeyCommand.inputEscape])

        let idleHost = ComposePresentationHost.mergedKeyCommands(
            presented: nil,
            content: nil,
            dismissEscape: dismiss
        )
        XCTAssertTrue(idleHost.isEmpty)

        let sheetOwnsEscape = ComposePresentationHost.mergedKeyCommands(
            presented: [readerEscape],
            content: [readerJ, readerEscape],
            dismissEscape: dismiss
        )
        XCTAssertTrue(sheetOwnsEscape.isEmpty)

        let sheetNeedsEscape = ComposePresentationHost.mergedKeyCommands(
            presented: [readerJ],
            content: [readerJ, readerEscape],
            dismissEscape: dismiss
        )
        XCTAssertEqual(sheetNeedsEscape.count, 1)
        XCTAssertTrue(ComposePresentationHost.isBareEscape(sheetNeedsEscape[0]))
        XCTAssertEqual(sheetNeedsEscape[0].action, #selector(ComposePresentationHost.dismissPresentedSheet))

        let compose = UIViewController()
        let host = ComposePresentationHost(content: compose)
        host.loadViewIfNeeded()
        XCTAssertFalse(host.canBecomeFirstResponder)
        XCTAssertFalse(host.view.canBecomeFirstResponder)
        XCTAssertNil(host.keyCommands)
        XCTAssertEqual(host.preferredFocusEnvironments.first as? UIViewController, compose)
    }

    func testAMissedDrawKeepsTheHostAndAnOpenSheet() {
        let compose = UIViewController()
        let host = ComposePresentationHost(content: compose)
        let scene = UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .first
        let window = scene.map(UIWindow.init(windowScene:))
            ?? UIWindow(frame: CGRect(x: 0, y: 0, width: 320, height: 480))
        window.rootViewController = host
        window.makeKeyAndVisible()
        window.layoutIfNeeded()
        addTeardownBlock {
            window.isHidden = true
            window.rootViewController = nil
        }

        let sheet = UIViewController()
        let opened = expectation(description: "The sheet is presented on the host")
        host.present(sheet, animated: false) {
            opened.fulfill()
        }
        wait(for: [opened], timeout: 10)

        let reader = UIViewController()
        host.fallBackToExistingReader(reader)

        XCTAssertTrue(window.rootViewController === host)
        XCTAssertTrue(host.definesPresentationContext)
        XCTAssertFalse(reader.definesPresentationContext)
        XCTAssertNil(compose.parent)
        XCTAssertFalse(compose.view.isDescendant(of: host.view))
        XCTAssertEqual(reader.parent, host)
        XCTAssertTrue(reader.view.isDescendant(of: host.view))
        XCTAssertNil(host.view.accessibilityElements)
        XCTAssertEqual(host.presentedViewController, sheet)
        XCTAssertEqual(sheet.presentingViewController, host)
        XCTAssertNil(compose.presentedViewController)
    }

    func testACoveredFallbackUnlocksTheReaderAndTheHost() {
        let compose = UIViewController()
        compose.loadViewIfNeeded()
        ComposeRootCover.apply(covered: true, to: compose.view)

        let host = ComposePresentationHost(content: compose)
        host.loadViewIfNeeded()

        let reader = UIViewController()
        host.fallBackToExistingReader(reader)
        XCTAssertTrue(reader.view.accessibilityElementsHidden)
        XCTAssertFalse(reader.view.isUserInteractionEnabled)
        XCTAssertTrue(host.view.accessibilityElementsHidden)
        XCTAssertFalse(host.view.isUserInteractionEnabled)

        ComposeRootCover.apply(covered: false, to: reader.view)
        XCTAssertFalse(reader.view.accessibilityElementsHidden)
        XCTAssertTrue(reader.view.isUserInteractionEnabled)
        XCTAssertFalse(host.view.accessibilityElementsHidden)
        XCTAssertTrue(host.view.isUserInteractionEnabled)
    }

    func testTheLockCoverFollowsTheComposeViewOntoThePresentationHost() {
        let compose = UIViewController()
        compose.loadViewIfNeeded()
        ComposeRootCover.apply(covered: true, to: compose.view)

        let host = ComposePresentationHost(content: compose)
        host.loadViewIfNeeded()
        XCTAssertTrue(host.view.accessibilityElementsHidden)
        XCTAssertFalse(host.view.isUserInteractionEnabled)

        ComposeRootCover.apply(covered: false, to: compose.view)
        XCTAssertFalse(host.view.accessibilityElementsHidden)
        XCTAssertTrue(host.view.isUserInteractionEnabled)
    }

    func testEveryRootTabMapsToAReaderTabAndBack() {
        for name in ["Home", "Boards", "Library", "Settings"] {
            let tab = NativeTab(rootTabName: name)
            XCTAssertNotNil(tab, name)
            XCTAssertEqual(tab?.rootTabName, name)
        }
        XCTAssertEqual(NativeTab(rootTabName: "Home"), .posts)
    }

    func testSearchHasNoRootTabAndUnknownNamesAreIgnored() {
        XCTAssertNil(NativeTab.search.rootTabName)
        XCTAssertNil(NativeTab(rootTabName: "Search"))
        XCTAssertNil(NativeTab(rootTabName: ""))
        XCTAssertNil(NativeTab(rootTabName: "home"))
    }

    func testTheRootTabsAreTheReaderTabsThatHaveARootTab() {
        XCTAssertEqual(
            HostedReaderTabs.rootTabs,
            NativeTab.allCases.filter { $0.rootTabName != nil }
        )
    }
}
