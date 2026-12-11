import UIKit
import XCTest

/// Mirrors `SettingsRedesignLaunch.ARGUMENT` in app-ios. Debug and test builds honour it when
/// the flag is off; a release build ignores it. A value keeps UIKit's "-key value" pairs aligned.
private let settingsRedesignArgument = "-OrbinSettingsRedesign"

/// `settings-screen` and `settings-row-` plus the catalog id, from the settings screen.
private let settingsScreenId = "settings-screen"
private let icloudRowIds = [
    "settings-row-cloudSyncEnable",
    "settings-row-cloudSyncNow",
    "settings-row-cloudSyncDelete",
]
private let absentRowIds = [
    "settings-row-checkUpdates",
    "settings-row-updateOnLaunch",
    "settings-row-clearMediaCache",
    "settings-row-clearImageCache",
    "settings-row-clearVideoCache",
    // The Android History link (decision 5A). The History section's own toggles stay.
    "settings-row-history",
]
private let endOfListId = "settings-row-version"
private let helpRowId = "settings-link-help"
private let helpBrowserId = "settings-help-browser"

extension StartupSmokeTests {
    /// Opens the redesigned Settings on whichever simulator CI launched (iPhone in the startup
    /// step, iPad in the existing iPad step). The screen must draw, the iCloud rows must be
    /// there, Updates, the cache rows and History must not, and Help must open in the app.
    /// The launch argument still opens that screen on a test build if the flag is turned off.
    @objc func testSettingsRedesignOpensBeforeTheFlagFlips() {
        launchWithBundledDirectory(
            textSize: .large,
            extraArguments: [settingsRedesignArgument, "YES"]
        )
        completeSetupWithBundledDirectoryIfNeeded()

        let settings = rootTab("Settings")
        waitUntilHittable([settings], description: "The Settings tab")
        settings.tap()
        dismissReleaseNotesIfPresent()

        let screen = identified(settingsScreenId)
        let firstRow = identified("settings-row-themeMode")
        waitUntilExists([screen, firstRow], description: "The redesigned Settings screen draws")

        var missing = Set(icloudRowIds)
        var forbidden: [String] = []
        var reachedEnd = false
        // Ask for each id on its own. Walking the list by index fails when a scroll recycles a
        // row between the count and the later lookup.
        for _ in 0..<50 {
            for id in icloudRowIds where identified(id).exists {
                missing.remove(id)
            }
            for id in absentRowIds where identified(id).exists {
                forbidden.append(id)
            }
            if historyLinkRow().exists {
                forbidden.append("settings-row labeled History")
            }
            if updatesHeading().exists {
                forbidden.append("UPDATES")
            }
            if identified(endOfListId).exists {
                reachedEnd = true
            }
            if missing.isEmpty && reachedEnd {
                break
            }
            scrollSettingsList()
        }

        XCTAssertTrue(missing.isEmpty, "iCloud rows were not on the redesigned Settings screen: \(missing.sorted())")
        XCTAssertTrue(reachedEnd, "Settings did not scroll to the version row, so the absent-row check is incomplete")
        XCTAssertTrue(forbidden.isEmpty, "Android-only Settings rows were shown: \(Array(Set(forbidden)).sorted())")
        openHelpInTheApp()
    }

    /// Help is in About, after the version row, so the list may need another short drag. The
    /// browser's identifier is set when the page is presented, before the wiki loads.
    private func openHelpInTheApp() {
        var help = identified(helpRowId)
        for _ in 0..<8 {
            if help.exists && help.isHittable { break }
            scrollSettingsList()
            help = identified(helpRowId)
        }
        XCTAssertTrue(help.isHittable, "Help was not on the redesigned Settings screen")
        let close = app.buttons["Close"]
        XCTAssertFalse(close.exists, "Close belongs to the in-app browser, not the settings list")
        help.tap()
        // The page identifier is set on the browser view. The Close control is the button VoiceOver
        // and XCUITest reach; either one means Help opened inside the app.
        let browser = identified(helpBrowserId)
        let closeId = identified("settings-help-browser-close")
        waitUntilExists([browser, closeId, close], description: "Help opens in the app")
    }

    private func identified(_ identifier: String) -> XCUIElement {
        app.descendants(matching: .any).matching(
            NSPredicate(format: "identifier == %@", identifier)
        ).firstMatch
    }

    /// A History link row, distinct from the "HISTORY" section heading.
    private func historyLinkRow() -> XCUIElement {
        app.descendants(matching: .any).matching(
            NSPredicate(format: "identifier BEGINSWITH %@ AND label == %@", "settings-row-", "History")
        ).firstMatch
    }

    private func updatesHeading() -> XCUIElement {
        app.descendants(matching: .any).matching(
            NSPredicate(format: "label == %@ OR label == %@", "UPDATES", "Updates")
        ).firstMatch
    }

    /// A short drag inside the settings list. On iPad that list is the leading column, so the
    /// gesture uses the list's own coordinates when it is on screen. The drag is shorter than the
    /// viewport, so a row cannot jump past a check.
    private func scrollSettingsList() {
        let list = identified("settings-list")
        let start: XCUICoordinate
        let end: XCUICoordinate
        if list.exists && list.isHittable {
            start = list.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.72))
            end = list.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.42))
        } else {
            start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.15, dy: 0.62))
            end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.15, dy: 0.38))
        }
        start.press(forDuration: 0.01, thenDragTo: end)
    }
}
