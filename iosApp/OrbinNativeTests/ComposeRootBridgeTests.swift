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
