import UIKit
import XCTest

/// Mirrors `SettingsRedesignLaunch.ARGUMENT` in app-ios. Debug and test builds honour it; a
/// release build ignores it. A value keeps UIKit's "-key value" pairs aligned.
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

extension StartupSmokeTests {
    /// Opens the redesigned Settings before `ScreenFlags.SETTINGS` flips, on whichever simulator
    /// CI launched (iPhone in the startup step, iPad in the existing iPad step). The screen must
    /// draw, the iCloud rows must be there, and Updates, the cache rows and History must not.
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
        for _ in 0..<50 {
            let rows = snapshotRows()
            for row in rows {
                if icloudRowIds.contains(row.id) {
                    missing.remove(row.id)
                }
                if absentRowIds.contains(row.id) || row.label == "History" {
                    forbidden.append(row.id.isEmpty ? row.label : row.id)
                }
                if row.id == endOfListId {
                    reachedEnd = true
                }
            }
            if updatesHeading().exists {
                forbidden.append("UPDATES")
            }
            if missing.isEmpty && reachedEnd {
                break
            }
            scrollSettingsList()
        }

        XCTAssertTrue(missing.isEmpty, "iCloud rows were not on the redesigned Settings screen: \(missing.sorted())")
        XCTAssertTrue(reachedEnd, "Settings did not scroll to the version row, so the absent-row check is incomplete")
        XCTAssertTrue(forbidden.isEmpty, "Android-only Settings rows were shown: \(Array(Set(forbidden)).sorted())")
    }

    private func identified(_ identifier: String) -> XCUIElement {
        app.descendants(matching: .any).matching(
            NSPredicate(format: "identifier == %@", identifier)
        ).firstMatch
    }

    /// Rows carrying the settings screen's `settings-row-` tag, id and label together.
    private func snapshotRows() -> [(id: String, label: String)] {
        let rows = app.descendants(matching: .any).matching(
            NSPredicate(format: "identifier BEGINSWITH %@", "settings-row-")
        )
        return (0..<rows.count).map { index in
            let row = rows.element(boundBy: index)
            return (row.identifier, row.label)
        }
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
