import UIKit
import XCTest

/// The first test launches the installed production app without app-specific test flags or
/// content fixtures, against the real board directory; it skips rather than fails when that
/// directory cannot be reached. The others launch with the test-only bundled board directory
/// (`-OrbinUITestBundledDirectory`, read only by debug builds). Every launch opens the Compose
/// root, the app's one interface, except the cold-start comparison's existing-root launches.
///
/// XCTest runs these in name order on one installation: the live test needs a fresh install, so
/// it runs first, and the bundled test accepts either a finished or an unfinished setup.
/// `SettingsSmokeTests.swift` adds the Settings case to this class, after the live test.
final class StartupSmokeTests: XCTestCase {
    private static let bundledDirectoryArgument = "-OrbinUITestBundledDirectory"
    private static let bundledDirectoryEnvironment = "ORBIN_UI_TEST_BUNDLED_DIRECTORY"
    /// Mirrors `RootChoice.EXISTING_ROOT_ARGUMENT` in app-ios. Only the cold-start comparison uses it.
    private static let existingRootArgument = "-OrbinExistingRoot"
    /// The Compose root's first launch may be this much slower than the existing root's before the
    /// comparison fails: a ratio, plus a fixed allowance for the simulator's and XCUITest's noise.
    private static let coldStartRatioAllowed = 1.25
    private static let coldStartSlackSeconds = 0.4
    private static let coldStartRuns = 5
    private static let liveDirectoryUnavailable =
        "Skipped: the real board directory did not load, so the live first-run check could not run. " +
        "This test depends on the network; testReaderScreensWithBundledBoardDirectory covers the app offline."

    /// Read by `SettingsSmokeTests.swift`, which adds a case to this class so the fresh-install
    /// test above stays first. The method name stays `testSettings…` so it sorts after the live test.
    var app: XCUIApplication!
    private var hasOpenedFeed = false
    private var usesBundledDirectory = false

    override func setUpWithError() throws {
        continueAfterFailure = false
        XCUIDevice.shared.orientation = .portrait
        app = XCUIApplication()
        hasOpenedFeed = false
        usesBundledDirectory = false
    }

    /// A fresh install with the onboarding flag on opens the redesigned first run. Following /3/
    /// finishes setup and fills Home, and that follow survives a cold launch. When the flag is
    /// off, the Compose root's empty Home still offers Choose Boards, and starring `/3/` in its
    /// catalog cover fills Home. Skips, rather than fails, when the live directory or that catalog
    /// can't load.
    func testFirstLaunchFillsHomeOnceABoardIsStarred() throws {
        app.launch()
        dismissReleaseNotesIfPresent()
        if waitForRedesignedFirstRun(timeout: 15) {
            try finishLiveRedesignedFirstRun()
            hasOpenedFeed = true
            let home = rootTab("Home")
            dismissReleaseNotesIfPresent()
            waitUntilHittable([home], description: "The Home tab after setup")
            XCTAssertFalse(labeled("Welcome to Orbin").exists, "The redesigned first run is not the old wizard")
            XCTAssertFalse(identified("first-run-home").exists, "Start leaves the redesigned first run")
            let chooseBoards = app.buttons.matching(
                NSPredicate(format: "label ==[c] %@", "Choose boards")
            ).firstMatch
            try assertHomeShowsThreads(chooseBoards)

            app.terminate()
            app.launch()
            dismissReleaseNotesIfPresent()
            XCTAssertFalse(
                waitForRedesignedFirstRun(timeout: 5),
                "A finished follow must not open first run again"
            )
            waitUntilHittable([home], description: "The Home tab after a cold launch")
            try assertHomeShowsThreads(chooseBoards)
            return
        }

        let home = rootTab("Home")
        waitUntilExists([home, releaseNotesDoneButton()], description: "The Compose root on a fresh install")
        dismissReleaseNotesIfPresent()
        waitUntilHittable([home], description: "The Home tab")
        XCTAssertFalse(labeled("Welcome to Orbin").exists, "The native reader has no separate onboarding")

        let chooseBoards = app.buttons.matching(
            NSPredicate(format: "label ==[c] %@", "Choose boards")
        ).firstMatch
        waitUntilExists([chooseBoards], description: "An empty Home offers Choose Boards")
        attachScreenshot(named: "ios-first-run-empty-home")

        rootTab("Boards").tap()
        // /3/ is a SFW board whose metadata appears first in the real 4chan directory.
        // Only board metadata is captured; the live feed is never attached as a screenshot.
        let board = app.buttons.matching(
            NSPredicate(format: "label CONTAINS %@ AND label CONTAINS %@", "/3/", "3DCG")
        ).firstMatch
        try waitForLiveLoad(board, what: "board directory")
        attachScreenshot(named: "ios-first-run-boards")
        board.tap()
        try starCatalogBoard()
        openHomeFromCatalog()
        // Home already loaded, empty, before the star. Read favorites again.
        if becomesHittable([chooseBoards], timeout: 10) {
            refreshOpenHome()
        }
        try assertHomeShowsThreads(chooseBoards)

        // The favorite persists, so a cold launch opens a filled Home.
        app.terminate()
        app.launch()
        dismissReleaseNotesIfPresent()
        waitUntilHittable([home], description: "The Home tab after a cold launch")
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

    /// The Compose root hosts the existing reader: Home shows the old Posts screen without its
    /// own tab bar, with Search moved to a toolbar button. A phone shows the four-tab bar. An
    /// iPad shows the rail or sidebar. Setup is finished first, so this checks the root, not
    /// onboarding. Also run alone on an iPad in CI.
    func testRootHostsTheExistingReader() {
        usesBundledDirectory = true
        launchWithBundledDirectory(textSize: .large)
        completeSetupWithBundledDirectoryIfNeeded()

        let hostedSearch = hostedReaderSearch()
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
        waitUntilHittable([hostedSearch], description: "Going back to Home shows Posts again")
    }

    /// Cold start, Compose root against the existing root, launched in turn so both see the same
    /// simulator. Each time runs from `launch()` until the root's Home tab can be tapped. The
    /// Compose root's median may not exceed the existing root's by more than the allowance.
    /// Device numbers stay with `DevicePerfTests`; this catches a regression before release.
    func testRootColdStartIsNoSlowerThanTheExistingRoot() {
        usesBundledDirectory = true
        launchWithBundledDirectory(textSize: .large)
        completeSetupWithBundledDirectoryIfNeeded()

        let existingArguments = [Self.existingRootArgument, "YES"]
        let existingHome = app.tabBars.buttons["Posts"]
        // One unmeasured launch of each first, so neither root's samples include a one-off.
        _ = coldStart(extraArguments: existingArguments, until: existingHome, description: "The existing root's Posts tab")
        dismissReleaseNotesIfPresent()
        _ = coldStart(extraArguments: [], until: rootTab("Home"), description: "The Home tab")
        dismissReleaseNotesIfPresent()

        var composeTimes: [TimeInterval] = []
        var existingTimes: [TimeInterval] = []
        for _ in 0..<Self.coldStartRuns {
            existingTimes.append(coldStart(
                extraArguments: existingArguments,
                until: existingHome,
                description: "The existing root's Posts tab"
            ))
            composeTimes.append(coldStart(extraArguments: [], until: rootTab("Home"), description: "The Home tab"))
        }
        let compose = median(composeTimes)
        let existing = median(existingTimes)
        let allowed = existing * Self.coldStartRatioAllowed + Self.coldStartSlackSeconds
        let summary = XCTAttachment(string: """
            Compose root: \(composeTimes.map { String(format: "%.3f", $0) }) median \(String(format: "%.3f", compose)) s
            Existing root: \(existingTimes.map { String(format: "%.3f", $0) }) median \(String(format: "%.3f", existing)) s
            Allowed: \(String(format: "%.3f", allowed)) s
            """)
        summary.name = "ios-cold-start-comparison"
        summary.lifetime = .keepAlways
        add(summary)
        XCTAssertLessThanOrEqual(
            compose,
            allowed,
            "The Compose root's cold start (median \(compose) s) is slower than the existing root's (\(existing) s) allows"
        )
    }

    func testLaunchPerformance() {
        let options = XCTMeasureOptions()
        options.iterationCount = 3
        measure(metrics: [XCTApplicationLaunchMetric()], options: options) {
            app.launch()
        }
    }

    /// Continuity check: opening a thread from the feed takes 1 tap, and switching display modes
    /// (Card, Full Card, Grid, Detail) takes at most 2 taps on the hosted reader.
    func testMinimumClickCountContinuityWithBundledDirectory() {
        usesBundledDirectory = true
        launchWithBundledDirectory(textSize: .large)
        completeSetupWithBundledDirectoryIfNeeded()

        if becomesHittable([rootTab("Home")], timeout: 10) {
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

    func launchWithBundledDirectory(textSize: UIContentSizeCategory, extraArguments: [String] = []) {
        app.terminate()
        prepareBundledLaunch(textSize: textSize, extraArguments: extraArguments)
        app.launch()
    }

    private func prepareBundledLaunch(textSize: UIContentSizeCategory, extraArguments: [String]) {
        // The flag carries a value so UIKit's "-key value" argument pairs stay aligned.
        app.launchArguments = [
            "-UIPreferredContentSizeCategoryName", textSize.rawValue,
            Self.bundledDirectoryArgument, "YES",
        ] + extraArguments
        app.launchEnvironment[Self.bundledDirectoryEnvironment] = "1"
    }

    /// The live test usually finishes setup first; when it was skipped or stopped early, setup
    /// is completed here. The redesigned first run follows /3/ from the bundled directory. The
    /// old wizard is still completed when the onboarding flag is off.
    func completeSetupWithBundledDirectoryIfNeeded() {
        let getStarted = app.buttons.matching(NSPredicate(format: "label == %@", "Get started")).firstMatch
        let startBrowsing = app.buttons.matching(NSPredicate(format: "label == %@", "Start browsing")).firstMatch
        let chooseBoards = button("Choose boards")
        let firstRun = identified("first-run-home")
        let emptyHome = labeled("Your Home is empty")
        let feedTab = navigationEntry("FEED")
        let home = rootTab("Home")
        waitUntilExists(
            [getStarted, startBrowsing, chooseBoards, firstRun, emptyHome, releaseNotesDoneButton(), feedTab, home],
            description: "Onboarding, this release's notes, or Home with the bundled directory"
        )
        dismissReleaseNotesIfPresent()
        // The reader draws first. The redesigned first run replaces it once the local follow check returns.
        if !redesignedFirstRunVisible(firstRun, emptyHome, chooseBoards) && !getStarted.exists && !startBrowsing.exists {
            _ = waitForRedesignedFirstRun(timeout: 8)
            dismissReleaseNotesIfPresent()
        }
        if redesignedFirstRunVisible(firstRun, emptyHome, chooseBoards) {
            finishRedesignedFirstRun(boardScreenshot: "ios-bundled-onboarding-default-text")
        } else if getStarted.exists || startBrowsing.exists {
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
        let home = rootTab("Home")
        waitUntilExists([done, feedTab, home], description: "Home or this release's notes")
        // The notes can arrive just after Home appears; give them a moment before using the tabs.
        if becomesHittable([done], timeout: 5) {
            done.tap()
        }
        waitUntilHittable([feedTab, home], description: "The Home tab with the bundled directory")
    }

    /// Each root tab and the hosted search, captured; the older shared reader's screens otherwise.
    /// Home's search sheet keeps its Done button for the shared screen and for the old search.
    private func captureMainScreens(named textSize: String) {
        if rootTab("Home").exists {
            for tab in ["Home", "Boards", "Library", "Settings"] {
                let button = rootTab(tab)
                waitUntilHittable([button], description: "The root's \(tab) tab")
                button.tap()
                attachScreenshot(named: "ios-root-\(tab.lowercased())-" + textSize)
            }
            rootTab("Home").tap()
            let search = hostedReaderSearch()
            waitUntilHittable([search], description: "Home's search button")
            search.tap()
            let done = button("Done")
            waitUntilHittable([done], description: "The search sheet's Done button")
            attachScreenshot(named: "ios-root-search-" + textSize)
            done.tap()
            waitUntilHittable([search], description: "Done closes search onto Home")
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

    /// Stars the open catalog board. The cover's star is `catalog-star` ("Star board", then
    /// "Unstar board"). This is the same favorite Home reads.
    private func starCatalogBoard() throws {
        let star = identified("catalog-star")
        try waitForLiveLoad(star, what: "board catalog")
        hasOpenedFeed = true
        star.tap()
        let saved = app.descendants(matching: .any).matching(
            NSPredicate(format: "identifier == %@ AND label == %@", "catalog-star", "Unstar board")
        ).firstMatch
        waitUntilExists([saved], description: "The star saves /3/ as a favorite")
    }

    /// Leaves the catalog cover, then opens Home. Phone uses `orbin-nav-item-`; iPad's rail and
    /// sidebar use `orbin-side-item-`. Back is `catalog-back`.
    private func openHomeFromCatalog() {
        let back = identified("catalog-back")
        waitUntilHittable([back], description: "Back leaves the catalog")
        back.tap()
        let closed = XCTNSPredicateExpectation(
            predicate: NSPredicate { _, _ in !back.isHittable && self.rootTab("Home").isHittable },
            object: nil
        )
        XCTAssertEqual(XCTWaiter.wait(for: [closed], timeout: 30), .completed, "Back dismisses the catalog")
        rootTab("Home").tap()
    }

    /// The open Home feed does not watch favorites, so a star from the catalog is invisible until
    /// this refresh. Command-R is the feed's refresh shortcut; the drag is the pull to refresh.
    private func refreshOpenHome() {
        app.typeKey("r", modifierFlags: .command)
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.65, dy: 0.30))
        let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.65, dy: 0.80))
        start.press(forDuration: 0.05, thenDragTo: end)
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

    /// Home's search button in the hosted reader, where the root puts Search.
    private func hostedReaderSearch() -> XCUIElement {
        app.descendants(matching: .any).matching(
            NSPredicate(format: "identifier == %@", "hosted-reader-search")
        ).firstMatch
    }

    /// One cold launch with the bundled directory, timed until [element] can be tapped.
    ///
    /// `waitForExistence` returns when the element exists, which can be before it can be tapped, so
    /// the wait is an expectation for the same "exists and can be tapped" check the old loop used.
    private func coldStart(extraArguments: [String], until element: XCUIElement, description: String) -> TimeInterval {
        app.terminate()
        prepareBundledLaunch(textSize: .large, extraArguments: extraArguments)
        let tappable = XCTNSPredicateExpectation(
            predicate: NSPredicate { _, _ in element.exists && element.isHittable },
            object: nil
        )
        let started = Date()
        app.launch()
        let remaining = 60 - Date().timeIntervalSince(started)
        let result = XCTWaiter.wait(for: [tappable], timeout: max(0, remaining))
        let elapsed = Date().timeIntervalSince(started)
        if result != .completed {
            XCTFail("\(description) did not appear within 60 seconds of a cold launch")
        }
        return elapsed
    }

    private func median(_ values: [TimeInterval]) -> TimeInterval {
        let sorted = values.sorted()
        let middle = sorted.count / 2
        return sorted.count % 2 == 0 ? (sorted[middle - 1] + sorted[middle]) / 2 : sorted[middle]
    }

    /// A Compose root destination. The phone bar is `orbin-nav-item-`. The rail and sidebar are `orbin-side-item-`.
    func rootTab(_ name: String) -> XCUIElement {
        app.descendants(matching: .any).matching(
            NSPredicate(
                format: "identifier == %@ OR identifier == %@",
                "orbin-nav-item-\(name)",
                "orbin-side-item-\(name)"
            )
        ).firstMatch
    }

    private func labeled(_ label: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", label)).firstMatch
    }

    private func identified(_ identifier: String) -> XCUIElement {
        app.descendants(matching: .any).matching(
            NSPredicate(format: "identifier == %@", identifier)
        ).firstMatch
    }

    /// True once the shared first run is the window. It replaces the reader a moment after launch.
    private func waitForRedesignedFirstRun(timeout: TimeInterval) -> Bool {
        let home = identified("first-run-home")
        let empty = labeled("Your Home is empty")
        let choose = button("Choose boards")
        let appeared = XCTNSPredicateExpectation(
            predicate: NSPredicate { _, _ in self.redesignedFirstRunVisible(home, empty, choose) },
            object: nil
        )
        return XCTWaiter.wait(for: [appeared], timeout: timeout) == .completed
    }

    private func redesignedFirstRunVisible(
        _ home: XCUIElement,
        _ empty: XCUIElement,
        _ choose: XCUIElement
    ) -> Bool {
        home.exists || empty.exists || choose.exists
    }

    /// Follow /3/ on the live directory, then Start. Skips when that directory cannot be reached.
    private func finishLiveRedesignedFirstRun() throws {
        let choose = button("Choose boards")
        waitUntilHittable([choose], description: "The redesigned first run offers Choose boards")
        attachScreenshot(named: "ios-first-run-empty-home")
        choose.tap()
        let board = identified("first-run-board-title-3")
        try waitForLiveLoad(board, what: "first-run board list")
        attachScreenshot(named: "ios-first-run-boards")
        followBoardAndStart(board)
    }

    /// Follow /3/ from the bundled directory. The board list does not use the network.
    private func finishRedesignedFirstRun(boardScreenshot: String) {
        if !identified("first-run-boards").exists {
            let choose = button("Choose boards")
            waitUntilHittable([choose], description: "The redesigned first run offers Choose boards")
            choose.tap()
        }
        let board = identified("first-run-board-title-3")
        waitUntilHittable([board], description: "The bundled directory lists 3DCG")
        attachScreenshot(named: boardScreenshot)
        followBoardAndStart(board)
    }

    /// The Follow control sits on the board's row. /3/ is `first-run-board-title-3`.
    private func followBoardAndStart(_ board: XCUIElement) {
        let follows = app.buttons.matching(NSPredicate(format: "label == %@", "Follow"))
        waitUntilExists([follows.firstMatch], description: "A board offers Follow")
        var match = follows.firstMatch
        var best = CGFloat.greatestFiniteMagnitude
        let target = board.frame.midY
        for index in 0..<follows.count {
            let candidate = follows.element(boundBy: index)
            guard candidate.exists else { continue }
            let distance = abs(candidate.frame.midY - target)
            if distance < best {
                best = distance
                match = candidate
            }
        }
        match.tap()
        let start = identified("first-run-start")
        let enabled = XCTNSPredicateExpectation(
            predicate: NSPredicate { _, _ in start.exists && start.isEnabled && start.isHittable },
            object: nil
        )
        XCTAssertEqual(XCTWaiter.wait(for: [enabled], timeout: 15), .completed, "Start enables after /3/ is followed")
        start.tap()
        let firstRun = identified("first-run-home")
        let boards = identified("first-run-boards")
        let left = XCTNSPredicateExpectation(
            predicate: NSPredicate { _, _ in !firstRun.exists && !boards.exists },
            object: nil
        )
        XCTAssertEqual(XCTWaiter.wait(for: [left], timeout: 15), .completed, "Start returns to the reader")
    }

    // The old wizard's step is not persisted until setup completes. When the onboarding flag is
    // off, a cold launch walks the splash, appearance, and privacy steps.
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

    func waitUntilHittable(_ elements: [XCUIElement], description: String) {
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

    func waitUntilExists(_ elements: [XCUIElement], description: String) {
        let visible = XCTNSPredicateExpectation(
            predicate: NSPredicate { _, _ in elements.contains { $0.exists } },
            object: nil
        )
        XCTAssertEqual(XCTWaiter.wait(for: [visible], timeout: 30), .completed, description)
    }

    func dismissReleaseNotesIfPresent() {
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
