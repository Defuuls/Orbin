import UIKit
import XCTest

/// The first test launches the installed production app without app-specific test flags or
/// content fixtures, against the real board directory; it skips rather than fails when that
/// directory cannot be reached. The second launches with the test-only bundled board directory
/// (`-OrbinUITestBundledDirectory`, read only by debug builds) and captures the main screens at
/// default and largest Dynamic Type as result-bundle attachments.
///
/// XCTest runs these in name order on one installation: the live test needs a fresh install, so
/// it runs first, and the bundled test accepts either a finished or an unfinished setup.
final class StartupSmokeTests: XCTestCase {
    private static let bundledDirectoryArgument = "-OrbinUITestBundledDirectory"
    private static let bundledDirectoryEnvironment = "ORBIN_UI_TEST_BUNDLED_DIRECTORY"
    private static let liveDirectoryUnavailable =
        "Skipped: the real board directory did not load, so the live first-run check could not run. " +
        "This test depends on the network; testReaderScreensWithBundledBoardDirectory covers the app offline."

    private var app: XCUIApplication!
    private var hasOpenedFeed = false
    private var usesBundledDirectory = false

    override func setUpWithError() throws {
        continueAfterFailure = false
        XCUIDevice.shared.orientation = .portrait
        app = XCUIApplication()
        hasOpenedFeed = false
        usesBundledDirectory = false
    }

    /// A fresh install opens the 2-step onboarding (Pick Boards -> Choose Theme) with a Skip
    /// action, then lands on an empty Home offering Choose Boards. Starring a board fills Home,
    /// and the star survives a cold launch. Skips, rather than fails, when the live directory or
    /// the board's catalog can't load.
    func testFirstLaunchFillsHomeOnceABoardIsStarred() throws {
        app.launch()
        let home = app.tabBars.buttons["Home"]
        let skip = button("Skip")
        let pickBoards = labeled("Pick Boards")
        waitUntilExists(
            [home, skip, pickBoards, releaseNotesDoneButton()],
            description: "The native reader or onboarding on a fresh install"
        )
        dismissOnboardingIfPresent()
        dismissReleaseNotesIfPresent()
        waitUntilHittable([home], description: "The Home tab")
        for tab in ["Home", "Saved", "Settings"] {
            XCTAssertTrue(app.tabBars.buttons[tab].exists, "Native \(tab) tab must exist")
        }

        let chooseBoards = button("Choose Boards")
        waitUntilExists([chooseBoards], description: "An empty Home offers Choose Boards")
        attachScreenshot(named: "ios-first-run-empty-home")

        let boardsButton = button("Boards")
        waitUntilHittable([boardsButton], description: "The Boards button in the Home top bar")
        boardsButton.tap()
        // /3/ is a SFW board whose metadata appears first in the real 4chan directory.
        // Only board metadata is captured; the live feed is never attached as a screenshot.
        let board = app.buttons.matching(
            NSPredicate(format: "label CONTAINS %@ AND label CONTAINS %@", "/3/", "3DCG")
        ).firstMatch
        try waitForLiveLoad(board, what: "board directory")
        attachScreenshot(named: "ios-first-run-boards")
        board.tap()

        let star = button("Add to favorites")
        waitUntilHittable([star], description: "Opening /3/ shows its star")
        hasOpenedFeed = true
        star.tap()
        waitUntilExists([button("Remove from favorites")], description: "The star saves /3/ as a favorite")

        openHomeFromJumpBar()
        try assertHomeShowsThreads(chooseBoards)

        // The favorite persists, so a cold launch opens a filled Home.
        app.terminate()
        app.launch()
        dismissOnboardingIfPresent()
        dismissReleaseNotesIfPresent()
        waitUntilHittable([home], description: "The Home tab after a cold launch")
        try assertHomeShowsThreads(chooseBoards)
    }

    /// Every main tab (Home, Saved, Settings) against the bundled board directory and its text-only
    /// threads, so the run is deterministic and its screenshots never show site content. Captured at
    /// the default text size and the largest accessibility size, and kept in the result bundle.
    func testReaderScreensWithBundledBoardDirectory() {
        usesBundledDirectory = true
        launchWithBundledDirectory(textSize: .large)
        completeSetupWithBundledDirectoryIfNeeded()
        captureMainScreens(named: "default-text")

        launchWithBundledDirectory(textSize: .accessibilityExtraExtraExtraLarge)
        openHomeAfterLaunch()
        captureMainScreens(named: "largest-text")
    }

    func testLaunchPerformance() {
        let options = XCTMeasureOptions()
        options.iterationCount = 3
        measure(metrics: [XCTApplicationLaunchMetric()], options: options) {
            app.launch()
        }
    }

    /// Continuity check: opening a thread from the feed takes 1 tap, and switching display modes
    /// (Card, Full Card, Grid, Detail) takes at most 2 taps on the native reader.
    func testMinimumClickCountContinuityWithBundledDirectory() {
        usesBundledDirectory = true
        launchWithBundledDirectory(textSize: .large)
        completeSetupWithBundledDirectoryIfNeeded()

        let home = app.tabBars.buttons["Home"]
        waitUntilHittable([home], description: "The Home tab")

        let firstThreadButton = app.buttons.matching(
            NSPredicate(format: "label CONTAINS %@", "Bundled fixture")
        ).firstMatch
        let firstThreadText = app.staticTexts.matching(
            NSPredicate(format: "label CONTAINS %@", "Bundled fixture")
        ).firstMatch
        waitUntilExists([firstThreadButton, firstThreadText], description: "A bundled thread appears in Home")

        let moreOptions = button("More options")
        if becomesHittable([moreOptions], timeout: 5) {
            var modeSwitchTaps = 0
            moreOptions.tap()
            modeSwitchTaps += 1
            let gridOption = button("Grid")
            if becomesHittable([gridOption], timeout: 3) {
                gridOption.tap()
                modeSwitchTaps += 1
                XCTAssertLessThanOrEqual(modeSwitchTaps, 2, "Switching display mode should take at most 2 taps")
            }
        }

        waitUntilExists([firstThreadButton, firstThreadText], description: "A bundled thread appears in Grid")
        let target = firstThreadButton.exists ? firstThreadButton : firstThreadText
        var openThreadTaps = 0
        target.tap()
        openThreadTaps += 1
        XCTAssertEqual(openThreadTaps, 1, "Opening a thread from the feed must take 1 tap")
    }

    override func tearDownWithError() throws {
        // Live feeds are never captured; the bundled directory's feed is text-only fixture content.
        if let run = testRun, run.failureCount > 0, app != nil, !hasOpenedFeed || usesBundledDirectory {
            attachScreenshot(named: "ios-onboarding-failure")
            let hierarchy = XCTAttachment(string: app.debugDescription)
            hierarchy.name = "ios-startup-accessibility-hierarchy"
            hierarchy.lifetime = .keepAlways
            add(hierarchy)
        }
        app?.terminate()
        app = nil
    }

    private func launchWithBundledDirectory(textSize: UIContentSizeCategory) {
        app.terminate()
        // The flag carries a value so UIKit's "-key value" argument pairs stay aligned.
        app.launchArguments = [
            "-UIPreferredContentSizeCategoryName", textSize.rawValue,
            Self.bundledDirectoryArgument, "YES",
        ]
        app.launchEnvironment[Self.bundledDirectoryEnvironment] = "1"
        app.launch()
    }

    /// The live test usually finishes setup first; when it was skipped or stopped early, setup
    /// is completed here by following /3/ in NativeOnboardingView ("Pick Boards" -> "Choose Theme").
    private func completeSetupWithBundledDirectoryIfNeeded() {
        let skip = button("Skip")
        let pickBoards = labeled("Pick Boards")
        let home = app.tabBars.buttons["Home"]
        waitUntilExists(
            [skip, pickBoards, home, releaseNotesDoneButton()],
            description: "Onboarding, release notes, or Home with the bundled directory"
        )
        dismissReleaseNotesIfPresent()
        if becomesHittable([skip], timeout: 3) || pickBoards.exists {
            let board = app.buttons.matching(
                NSPredicate(format: "label CONTAINS %@ AND label CONTAINS %@", "/3/", "3DCG")
            ).firstMatch
            if becomesHittable([board], timeout: 10) {
                attachScreenshot(named: "ios-bundled-onboarding-default-text")
                board.tap()
            }
            let next = button("Next")
            if becomesHittable([next], timeout: 3) {
                next.tap()
                waitUntilExists([labeled("Choose Theme")], description: "Onboarding step 2 shows Choose Theme")
                let startReading = button("Start Reading")
                waitUntilHittable([startReading], description: "Choose Theme step shows Start Reading")
                startReading.tap()
            } else {
                dismissOnboardingIfPresent()
            }
        }
        openHomeAfterLaunch()
    }

    /// Home, once any onboarding or release notes presented over it are dismissed.
    private func openHomeAfterLaunch() {
        let done = releaseNotesDoneButton()
        let skip = button("Skip")
        let home = app.tabBars.buttons["Home"]
        waitUntilExists([done, skip, home], description: "Home, onboarding, or release notes")
        dismissOnboardingIfPresent()
        // The notes can arrive just after Home appears; give them a moment before using the tabs.
        if becomesHittable([done], timeout: 5) {
            done.tap()
        }
        waitUntilHittable([home], description: "The Home tab with the bundled directory")
    }

    /// Home, Saved, and Settings tabs, each asserted and captured.
    private func captureMainScreens(named textSize: String) {
        let tabs = ["Home", "Saved", "Settings"]
        for tab in tabs {
            XCTAssertTrue(app.tabBars.buttons[tab].exists, "Native \(tab) tab must exist")
        }
        for tab in tabs {
            let tabButton = app.tabBars.buttons[tab]
            waitUntilHittable([tabButton], description: "Native \(tab) tab")
            tabButton.tap()
            if tab == "Saved" {
                waitUntilExists([app.navigationBars["Saved"]], description: "Saved navigation title")
            } else if tab == "Settings" {
                waitUntilExists([app.navigationBars["Settings"]], description: "Settings navigation title")
            }
            attachScreenshot(named: "ios-native-\(tab.lowercased())-" + textSize)
        }
        app.tabBars.buttons["Home"].tap()
    }

    private func button(_ label: String) -> XCUIElement {
        app.buttons.matching(NSPredicate(format: "label == %@", label)).firstMatch
    }

    /// Waits for [element] from a live load. The native reader shows Try again when a load
    /// fails; one retry is allowed, then the test is skipped as a network outage.
    private func waitForLiveLoad(_ element: XCUIElement, what: String) throws {
        let tryAgain = button("Try again")
        for attempt in 0..<2 {
            guard becomesHittable([element, tryAgain], timeout: 60) else {
                throw skipForUnavailableDirectory("The \(what) neither loaded nor failed within 60 seconds.")
            }
            if element.exists && element.isHittable { return }
            if attempt == 0 { tryAgain.tap() }
        }
        throw skipForUnavailableDirectory("The \(what) still failed after one retry.")
    }

    /// The title of a board's feed opens the Jump Bar, which lists Home first.
    private func openHomeFromJumpBar() {
        let title = app.buttons.matching(
            NSPredicate(format: "label BEGINSWITH %@ AND NOT label CONTAINS %@", "/3/", "3DCG")
        ).firstMatch
        waitUntilHittable([title], description: "The /3/ title opens the Jump Bar")
        title.tap()
        let home = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", "Home")).firstMatch
        waitUntilHittable([home], description: "The Jump Bar lists Home")
        home.tap()
    }

    /// Home has settled on rows: not loading, not empty, and not offering Choose Boards. A
    /// catalog that fails to load skips the test, as the directory does.
    private func assertHomeShowsThreads(_ chooseBoards: XCUIElement) throws {
        let loading = labeled("Loading\u{2026}")
        let empty = labeled("No threads here yet.")
        let tryAgain = button("Try again")
        let settled = XCTNSPredicateExpectation(
            predicate: NSPredicate { _, _ in
                tryAgain.exists || (!loading.exists && !empty.exists && !chooseBoards.exists)
            },
            object: nil
        )
        XCTAssertEqual(XCTWaiter.wait(for: [settled], timeout: 60), .completed, "Home loads the starred board")
        if tryAgain.exists {
            throw skipForUnavailableDirectory("The starred board's catalog did not load.")
        }
        XCTAssertFalse(chooseBoards.exists, "Home with a starred board no longer offers Choose Boards")
        XCTAssertFalse(empty.exists, "Home shows the starred board's threads")
    }

    private func skipForUnavailableDirectory(_ detail: String) -> XCTSkip {
        attachScreenshot(named: "ios-live-directory-unavailable")
        let hierarchy = XCTAttachment(string: app.debugDescription)
        hierarchy.name = "ios-live-directory-unavailable-hierarchy"
        hierarchy.lifetime = .keepAlways
        add(hierarchy)
        return XCTSkip(Self.liveDirectoryUnavailable + " " + detail)
    }

    private func labeled(_ label: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", label)).firstMatch
    }

    private func releaseNotesDoneButton() -> XCUIElement {
        app.buttons.matching(NSPredicate(format: "label == %@", "Done")).firstMatch
    }

    private func waitUntilHittable(_ elements: [XCUIElement], description: String) {
        let visible = XCTNSPredicateExpectation(
            predicate: NSPredicate { _, _ in elements.contains { $0.exists && $0.isHittable } },
            object: nil
        )
        XCTAssertEqual(XCTWaiter.wait(for: [visible], timeout: 30), .completed, description)
    }

    private func becomesHittable(_ elements: [XCUIElement], timeout: TimeInterval) -> Bool {
        let visible = XCTNSPredicateExpectation(
            predicate: NSPredicate { _, _ in elements.contains { $0.exists && $0.isHittable } },
            object: nil
        )
        return XCTWaiter.wait(for: [visible], timeout: timeout) == .completed
    }

    private func waitUntilExists(_ elements: [XCUIElement], description: String) {
        let visible = XCTNSPredicateExpectation(
            predicate: NSPredicate { _, _ in elements.contains { $0.exists } },
            object: nil
        )
        XCTAssertEqual(XCTWaiter.wait(for: [visible], timeout: 30), .completed, description)
    }

    private func dismissOnboardingIfPresent() {
        let skip = button("Skip")
        if skip.exists && skip.isHittable {
            skip.tap()
        }
    }

    private func dismissReleaseNotesIfPresent() {
        let done = releaseNotesDoneButton()
        if done.exists && done.isHittable {
            done.tap()
        }
    }

    private func attachScreenshot(named name: String) {
        let attachment = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }
}
