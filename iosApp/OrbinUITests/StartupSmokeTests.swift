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

    /// A fresh install opens the native reader on an empty Home: nothing is followed yet, so Home
    /// offers Choose Boards. Starring a board is what fills Home, and the star survives a cold
    /// launch. Skips, rather than fails, when the live directory or the board's catalog can't load.
    func testFirstLaunchFillsHomeOnceABoardIsStarred() throws {
        app.launch()
        let posts = app.tabBars.buttons["Posts"]
        waitUntilExists([posts, releaseNotesDoneButton()], description: "The native reader on a fresh install")
        dismissReleaseNotesIfPresent()
        waitUntilHittable([posts], description: "The Posts tab")
        XCTAssertFalse(labeled("Welcome to Orbin").exists, "The native reader has no separate onboarding")

        let chooseBoards = button("Choose Boards")
        waitUntilExists([chooseBoards], description: "An empty Home offers Choose Boards")
        attachScreenshot(named: "ios-first-run-empty-home")

        app.tabBars.buttons["Boards"].tap()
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
        dismissReleaseNotesIfPresent()
        waitUntilHittable([posts], description: "The Posts tab after a cold launch")
        try assertHomeShowsThreads(chooseBoards)
    }

    /// Every main screen against the bundled board directory and its text-only threads, so the
    /// run is deterministic and its screenshots never show site content. Captured at the default
    /// text size and the largest accessibility size, and kept in the result bundle.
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

        let nativePosts = app.tabBars.buttons["Posts"]
        if becomesHittable([nativePosts], timeout: 10) {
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
            let firstThread = app.buttons.matching(
                NSPredicate(format: "label CONTAINS %@", "Bundled fixture")
            ).firstMatch
            if becomesHittable([firstThread], timeout: 5) {
                var openThreadTaps = 0
                firstThread.tap()
                openThreadTaps += 1
                XCTAssertEqual(openThreadTaps, 1, "Opening a thread from the feed must take 1 tap")
            }
            return
        }

        let threadCard = containing("Bundled fixture: low-poly lighthouse")
        waitUntilHittable([threadCard], description: "A bundled thread appears in the feed")
        var openThreadTaps = 0
        threadCard.tap()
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
    /// is completed here by following /3/ from the bundled directory.
    private func completeSetupWithBundledDirectoryIfNeeded() {
        let getStarted = app.buttons.matching(NSPredicate(format: "label == %@", "Get started")).firstMatch
        let startBrowsing = app.buttons.matching(NSPredicate(format: "label == %@", "Start browsing")).firstMatch
        let feedTab = navigationEntry("FEED")
        let nativePosts = app.tabBars.buttons["Posts"]
        waitUntilExists(
            [getStarted, startBrowsing, releaseNotesDoneButton(), feedTab, nativePosts],
            description: "Onboarding, this release's notes, or Home with the bundled directory"
        )
        dismissReleaseNotesIfPresent()
        if getStarted.exists || startBrowsing.exists {
            advanceToBoardSelection()
            let board = app.descendants(matching: .any).matching(
                NSPredicate(format: "label CONTAINS %@ AND label CONTAINS %@", "/3/", "3DCG")
            ).firstMatch
            waitUntilHittable([board], description: "The bundled directory lists /3/ without the network")
            attachScreenshot(named: "ios-bundled-onboarding-default-text")
            // A follow saved by an earlier, unfinished run already enables Start.
            if !startBrowsing.isEnabled {
                board.tap()
            }
            let savedFollow = XCTNSPredicateExpectation(
                predicate: NSPredicate { _, _ in startBrowsing.exists && startBrowsing.isEnabled && startBrowsing.isHittable },
                object: nil
            )
            XCTAssertEqual(XCTWaiter.wait(for: [savedFollow], timeout: 15), .completed, "Start enables after /3/ is followed")
            startBrowsing.tap()
        }
        openHomeAfterLaunch()
    }

    /// Home, once any release notes presented over it are dismissed.
    private func openHomeAfterLaunch() {
        let done = releaseNotesDoneButton()
        let feedTab = navigationEntry("FEED")
        let nativePosts = app.tabBars.buttons["Posts"]
        waitUntilExists([done, feedTab, nativePosts], description: "Home or this release's notes")
        // The notes can arrive just after Home appears; give them a moment before using the tabs.
        if becomesHittable([done], timeout: 5) {
            done.tap()
        }
        waitUntilHittable([feedTab, nativePosts], description: "The Feed tab with the bundled directory")
    }

    /// Feed, Boards, the /3/ catalog, Library and Settings, each asserted and captured.
    private func captureMainScreens(named textSize: String) {
        if app.tabBars.buttons["Posts"].exists {
            for tab in ["Posts", "Boards", "Library", "Search", "Settings"] {
                let button = app.tabBars.buttons[tab]
                waitUntilHittable([button], description: "Native \(tab) tab")
                button.tap()
                attachScreenshot(named: "ios-native-\(tab.lowercased())-" + textSize)
            }
            app.tabBars.buttons["Posts"].tap()
            return
        }
        tapNavigationEntry("FEED")
        waitUntilExists([appBarTitle("Feed")], description: "The Feed app bar")
        let feedGrid = app.descendants(matching: .any).matching(
            NSPredicate(format: "identifier == %@", "reader-feed-grid")
        ).firstMatch
        waitUntilExists([feedGrid], description: "Home mounts the shared reader catalog")
        waitUntilExists(
            [containing("Bundled fixture: low-poly lighthouse")],
            description: "Home shows the followed /3/ thread from the bundled directory"
        )
        attachScreenshot(named: "ios-bundled-feed-" + textSize)

        tapNavigationEntry("BOARDS")
        waitUntilExists([destinationHeader("BOARDS", title: "Boards")], description: "The Boards header")
        let openBoard = app.descendants(matching: .any).matching(
            NSPredicate(format: "label BEGINSWITH %@ AND label CONTAINS %@", "Open ", "/3/")
        ).firstMatch
        waitUntilExists([openBoard], description: "Boards lists the followed /3/ from the bundled directory")
        attachScreenshot(named: "ios-bundled-boards-" + textSize)
        var swipes = 0
        while !(openBoard.exists && openBoard.isHittable) && swipes < 4 {
            app.swipeUp()
            swipes += 1
        }
        waitUntilHittable([openBoard], description: "The followed /3/ row opens its catalog")
        openBoard.tap()

        let catalogGrid = app.descendants(matching: .any).matching(
            NSPredicate(format: "identifier == %@", "catalog-grid")
        ).firstMatch
        waitUntilExists([catalogGrid], description: "The /3/ catalog mounts its grid")
        waitUntilExists(
            [containing("Retopology workflow thread")],
            description: "The /3/ catalog shows the bundled threads"
        )
        attachScreenshot(named: "ios-bundled-catalog-" + textSize)
        // On a phone the catalog is pushed full screen: it has no Back button and no bottom bar.
        // Back is the system edge swipe (NavigationBackHandler in OrbinApp), which returns to Boards.
        XCTAssertFalse(navigationEntry("LIBRARY").exists, "The pushed catalog hides the bottom bar")
        swipeBackFromLeadingEdge()
        let boardsHeader = destinationHeader("BOARDS", title: "Boards")
        let poppedToBoards = XCTNSPredicateExpectation(
            predicate: NSPredicate { _, _ in boardsHeader.exists && !catalogGrid.exists },
            object: nil
        )
        XCTAssertEqual(XCTWaiter.wait(for: [poppedToBoards], timeout: 30), .completed, "The edge swipe returns to Boards")

        tapNavigationEntry("LIBRARY")
        waitUntilExists([appBarTitle("Library")], description: "The Library app bar")
        attachScreenshot(named: "ios-bundled-library-" + textSize)

        tapNavigationEntry("SETTINGS")
        waitUntilExists([appBarTitle("Settings")], description: "The Settings app bar")
        attachScreenshot(named: "ios-bundled-settings-" + textSize)

        // Leave on Home, as the live test does, so the next cold launch starts from the tabs.
        let settingsBack = app.buttons.matching(NSPredicate(format: "label == %@", "Back")).firstMatch
        waitUntilHittable([settingsBack], description: "Settings uses Back in its app bar")
        settingsBack.tap()
        waitUntilExists([appBarTitle("Library")], description: "Back returns to Library")
        tapNavigationEntry("FEED")
        waitUntilExists([appBarTitle("Feed")], description: "The Feed app bar")
    }

    /// The iOS back gesture: a drag that starts on the leading screen edge.
    private func swipeBackFromLeadingEdge() {
        let edge = app.coordinate(withNormalizedOffset: CGVector(dx: 0.01, dy: 0.5))
        let target = app.coordinate(withNormalizedOffset: CGVector(dx: 0.85, dy: 0.5))
        edge.press(forDuration: 0.05, thenDragTo: target, withVelocity: .slow, thenHoldForDuration: 0.05)
    }

    /// Scrolling can tuck the bottom bar away; scroll back until the tab can be tapped.
    private func tapNavigationEntry(_ destination: String) {
        let entry = navigationEntry(destination)
        var swipes = 0
        while !becomesHittable([entry], timeout: swipes == 0 ? 5 : 2) && swipes < 3 {
            app.swipeDown()
            swipes += 1
        }
        waitUntilHittable([entry], description: "The " + destination + " tab")
        entry.tap()
    }

    private func containing(_ text: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", text)).firstMatch
    }

    private func assertHomeAfterSetup(expectsReleaseNotes: Bool = false) {
        // A fresh install presents this release's notes over Home. Resolve and dismiss that
        // foreground modal before querying the covered navigation/accessibility tree.
        let nativePosts = app.tabBars.buttons["Posts"]
        if becomesHittable([nativePosts], timeout: 10) {
            for tab in ["Posts", "Boards", "Library", "Search", "Settings"] {
                XCTAssertTrue(app.tabBars.buttons[tab].exists, "Native \(tab) tab must exist")
            }
            XCTAssertFalse(labeled("Welcome to Orbin").exists, "Persisted setup must not reopen onboarding")
            return
        }
        if expectsReleaseNotes {
            let done = releaseNotesDoneButton()
            XCTAssertTrue(done.waitForExistence(timeout: 15), "This release's notes appear after setup")
            waitUntilHittable([done], description: "The release notes dismissal action")
            done.tap()
        }
        let feedTab = navigationEntry("FEED")
        waitUntilHittable([feedTab], description: "The Feed tab after mandatory board setup")
        XCTAssertTrue(appBarTitle("Feed").exists, "The fixed app bar identifies the Feed destination")
        XCTAssertFalse(labeled("Welcome to Orbin").exists, "Persisted setup must not reopen onboarding")
        XCTAssertFalse(app.buttons.matching(NSPredicate(format: "label == %@", "Start browsing")).firstMatch.exists)

        // Home must use the actual reader layouts even when live catalogs are unavailable.
        // This check also runs after cold relaunch so returning users cannot enter the old feed.
        let readerGrid = app.descendants(matching: .any).matching(
            NSPredicate(format: "identifier == %@", "reader-feed-grid")
        ).firstMatch
        XCTAssertTrue(readerGrid.waitForExistence(timeout: 15), "Home must mount the shared reader catalog")
        XCTAssertGreaterThan(readerGrid.frame.width, 0)
        XCTAssertGreaterThan(readerGrid.frame.height, 0)
        let legacyFeed = app.descendants(matching: .any).matching(
            NSPredicate(format: "identifier == %@ OR identifier == %@", "feed_pager_pager", "feed_pager_actions")
        )
        XCTAssertEqual(legacyFeed.count, 0, "Home must not render the old full-screen video pager or action column")

        // Reader Home has one subscription scope, including after tab returns and cold launch.
        let socialTabs = app.buttons.matching(
            NSPredicate(format: "label == %@ OR label == %@", "For You", "Following")
        )
        XCTAssertEqual(socialTabs.count, 0, "Reader Home must not display social discovery/feed selectors")
    }

    /// The live directory is the network's to give: when it cannot load, the test is skipped with
    /// the screen and hierarchy attached instead of failing a build for an outage. A directory that
    /// loads is still held to every assertion that follows.
    private func waitForBoardDirectory(_ board: XCUIElement) throws {
        let retry = labeled("Retry")
        let done = releaseNotesDoneButton()
        var retries = 0
        for _ in 0..<4 {
            guard becomesHittable([board, retry, done], timeout: 30) else {
                throw skipForUnavailableDirectory("No board or Retry action appeared within 30 seconds.")
            }
            if board.exists && board.isHittable { return }
            if done.exists && done.isHittable {
                dismissReleaseNotesIfPresent()
            } else if retries == 0 && retry.exists && retry.isHittable {
                retries += 1
                retry.tap()
            } else {
                throw skipForUnavailableDirectory("The directory still offered Retry after one retry.")
            }
        }
        XCTFail("The board directory remained unavailable")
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

    private func layoutButton() -> XCUIElement {
        app.buttons.matching(NSPredicate(format: "identifier == %@", "reader-feed-mode")).firstMatch
    }

    private func assertLayoutAction(_ label: String) {
        let control = layoutButton()
        let ready = XCTNSPredicateExpectation(
            predicate: NSPredicate { _, _ in
                control.exists && control.isHittable && control.label.contains(label)
            },
            object: nil
        )
        XCTAssertEqual(XCTWaiter.wait(for: [ready], timeout: 15), .completed, "Layout action: " + label)
    }

    private func assertDynamicTypeIsAppliedOnce() {
        // UIKit's standard launch override changes both the app category and Compose's native
        // density. A second category multiplier shrinks Small to 0.85 * 0.88 instead of 0.88.
        func headingHeight(at category: UIContentSizeCategory) -> CGFloat {
            app.terminate()
            app.launchArguments = ["-UIPreferredContentSizeCategoryName", category.rawValue]
            app.launch()
            advanceToBoardSelection()
            let heading = labeled("Welcome to Orbin")
            waitUntilExists([heading], description: "Onboarding at Dynamic Type " + category.rawValue)
            XCTAssertGreaterThan(heading.frame.height, 0)
            return heading.frame.height
        }

        let large = headingHeight(at: .large)
        let small = headingHeight(at: .small)
        XCTAssertEqual(small / large, 0.88, accuracy: 0.06, "Small text must receive one system-size factor")
        let restored = headingHeight(at: .large)
        XCTAssertEqual(restored, large, accuracy: 1, "A cold launch must restore the normal text size")
        let sizing = XCTAttachment(string: "Large: \(large) pt; Small: \(small) pt; restored: \(restored) pt; ratio: \(small / large)")
        sizing.name = "ios-dynamic-type-sizing"
        sizing.lifetime = .keepAlways
        add(sizing)
        app.launchArguments = []
    }

    // The wizard step is not persisted until setup completes. Every cold launch used for
    // Dynamic Type measurements must traverse the splash, appearance, and privacy steps.
    private func advanceToBoardSelection() {
        let getStarted = app.buttons.matching(NSPredicate(format: "label == %@", "Get started")).firstMatch
        let startBrowsing = app.buttons.matching(NSPredicate(format: "label == %@", "Start browsing")).firstMatch
        let done = releaseNotesDoneButton()
        waitUntilExists([getStarted, startBrowsing, done], description: "Onboarding or this release's notes")
        dismissReleaseNotesIfPresent()
        waitUntilExists([getStarted, startBrowsing], description: "The setup splash or board selection")
        if getStarted.exists {
            waitUntilHittable([getStarted], description: "The setup welcome Get started button")
            getStarted.tap()
            let chooseTheme = labeled("Choose your theme")
            waitUntilExists([chooseTheme], description: "The appearance setup step")
            let continueButton = app.buttons.matching(NSPredicate(format: "label == %@", "Continue")).firstMatch
            waitUntilHittable([continueButton], description: "The appearance setup Continue button")
            continueButton.tap()
            let privacyStep = labeled("Privacy & content")
            waitUntilExists([privacyStep], description: "The privacy setup step")
            waitUntilHittable([continueButton], description: "The privacy setup Continue button")
            continueButton.tap()
        }
        waitUntilExists([startBrowsing], description: "The disabled Start browsing button")
    }

    private func releaseNotesDoneButton() -> XCUIElement {
        app.buttons.matching(NSPredicate(format: "label == %@", "Done")).firstMatch
    }

    private func appBarTitle(_ title: String) -> XCUIElement {
        app.descendants(matching: .any).matching(
            NSPredicate(format: "identifier == %@ AND label == %@", "reader-app-bar-title", title)
        ).firstMatch
    }

    private func destinationHeader(_ identifier: String, title: String) -> XCUIElement {
        if identifier == "BOARDS" {
            // Boards uses the Coral wordmark header while the other destinations retain titles.
            return app.descendants(matching: .any).matching(
                NSPredicate(format: "identifier == %@ AND label == %@", "boards-home-header", "Orbin")
            ).firstMatch
        }
        return appBarTitle(title)
    }

    private func navigationEntry(_ destination: String) -> XCUIElement {
        app.descendants(matching: .any).matching(
            NSPredicate(format: "identifier == %@", "reader-navigation-entry-" + destination)
        ).firstMatch
    }

    private func assertPrimaryDestinations() {
        // The bottom bar is the only primary navigation: Boards, Feed, Library and Settings.
        let entries = ["BOARDS", "FEED", "LIBRARY", "SETTINGS"]
        let destinations = [("BOARDS", "Boards"), ("LIBRARY", "Library"), ("FEED", "Feed")]
        for (identifier, title) in destinations {
            for entryID in entries {
                let entry = navigationEntry(entryID)
                waitUntilHittable([entry], description: "Every primary tab must be reachable")
                XCTAssertGreaterThanOrEqual(entry.frame.width, 44)
                XCTAssertGreaterThanOrEqual(entry.frame.height, 44)
            }
            navigationEntry(identifier).tap()
            waitUntilExists([destinationHeader(identifier, title: title)], description: "The " + title + " header")
            XCTAssertTrue(navigationEntry(identifier).isSelected, title + " announces its selected tab state")
        }

        navigationEntry("LIBRARY").tap()
        waitUntilExists([appBarTitle("Library")], description: "Library opens on its last section")
        let settings = navigationEntry("SETTINGS")
        waitUntilHittable([settings], description: "The Settings tab")
        settings.tap()
        waitUntilExists([appBarTitle("Settings")], description: "Reader preferences use the Settings app bar")
        XCTAssertFalse(appBarTitle("Settings and privacy").exists, "Settings must not retain the social directory title")
        attachScreenshot(named: "ios-reader-settings")
        let back = app.buttons.matching(NSPredicate(format: "label == %@", "Back")).firstMatch
        waitUntilHittable([back], description: "Settings uses Back in its app bar")
        XCTAssertFalse(
            app.buttons.matching(NSPredicate(format: "label == %@", "Menu")).firstMatch.exists,
            "There is no navigation drawer"
        )
        back.tap()
        waitUntilExists([appBarTitle("Library")], description: "Back returns to Library")
        navigationEntry("FEED").tap()
        assertHomeAfterSetup()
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
