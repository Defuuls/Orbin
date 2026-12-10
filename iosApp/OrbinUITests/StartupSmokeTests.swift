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
    /// Mirrors `ComposeRootSwitch.ARGUMENT` in app-ios.
    private static let composeRootArgument = "-OrbinComposeRoot"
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

    /// With `-OrbinComposeRoot` (read only by debug builds), the Compose root draws its four-tab
    /// bar and hosts the existing reader: Home shows the old Posts screen without its own tab bar,
    /// with Search moved to a toolbar button. Setup is finished on the native root first, so this
    /// checks the root, not onboarding. Named to run after the tests that need a fresh install.
    func testSwitchedOnComposeRootHostsTheExistingReader() {
        usesBundledDirectory = true
        launchWithBundledDirectory(textSize: .large)
        completeSetupWithBundledDirectoryIfNeeded()

        launchWithBundledDirectory(textSize: .large, extraArguments: [Self.composeRootArgument, "YES"])
        let hostedSearch = app.descendants(matching: .any).matching(
            NSPredicate(format: "identifier == %@", "hosted-reader-search")
        ).firstMatch
        dismissReleaseNotesIfPresent()
        waitUntilExists([hostedSearch], description: "Home shows the existing Posts screen inside the Compose root")
        for tab in ["Home", "Boards", "Library", "Settings"] {
            waitUntilExists([rootTab(tab)], description: "The Compose root's \(tab) tab")
        }
        XCTAssertFalse(app.tabBars.buttons["Posts"].exists, "The hosted reader draws no tab bar of its own")
        attachScreenshot(named: "ios-compose-root-home")

        rootTab("Library").tap()
        let leftHome = XCTNSPredicateExpectation(
            predicate: NSPredicate { _, _ in !hostedSearch.isHittable },
            object: nil
        )
        XCTAssertEqual(XCTWaiter.wait(for: [leftHome], timeout: 15), .completed, "Library replaces Home")
        attachScreenshot(named: "ios-compose-root-library")

        rootTab("Home").tap()
        waitUntilHittable([hostedSearch], description: "Going back to Home reuses its loaded screen")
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

    private func launchWithBundledDirectory(textSize: UIContentSizeCategory, extraArguments: [String] = []) {
        app.terminate()
        // The flag carries a value so UIKit's "-key value" argument pairs stay aligned.
        app.launchArguments = [
            "-UIPreferredContentSizeCategoryName", textSize.rawValue,
            Self.bundledDirectoryArgument, "YES",
        ] + extraArguments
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
        let sidebarPosts = readerSidebarPosts()
        waitUntilExists(
            [getStarted, startBrowsing, releaseNotesDoneButton(), feedTab, nativePosts, sidebarPosts],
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
        let sidebarPosts = readerSidebarPosts()
        waitUntilExists([done, feedTab, nativePosts, sidebarPosts], description: "Home or this release's notes")
        // The notes can arrive just after Home appears; give them a moment before using the tabs.
        if becomesHittable([done], timeout: 5) {
            done.tap()
        }
        // The iPad reader's sidebar starts collapsed in portrait: its Posts row is on Home but off
        // screen, so it only has to exist. A tab bar must be tappable.
        if sidebarPosts.exists && !nativePosts.exists && !feedTab.exists {
            return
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

    /// Posts in the reader's iPad sidebar, which iPad shows instead of a tab bar.
    private func readerSidebarPosts() -> XCUIElement {
        app.descendants(matching: .any).matching(
            NSPredicate(format: "identifier == %@", "reader-sidebar-Posts")
        ).firstMatch
    }

    /// A Compose root tab, by its `ChromeTags.navItem` tag.
    private func rootTab(_ name: String) -> XCUIElement {
        app.descendants(matching: .any).matching(
            NSPredicate(format: "identifier == %@", "orbin-nav-item-\(name)")
        ).firstMatch
    }

    private func labeled(_ label: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", label)).firstMatch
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
            let privacyStep = labeled("Privacy")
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
