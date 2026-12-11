import XCTest

/// Release device journeys. The app self-drives a fixed gesture and exports CADisplayLink counts,
/// video-start samples and physical-footprint checkpoints. Pass/fail is scripts/bench_ios.sh.
final class DevicePerfTests: XCTestCase {
    private var resultDirectory: URL {
        let path = ProcessInfo.processInfo.environment["ORBIN_PERF_RESULT_DIR"] ?? "/tmp/orbin-device-perf-results"
        return URL(fileURLWithPath: path, isDirectory: true)
    }

    func testColdStart() {
        let app = XCUIApplication()
        let options = XCTMeasureOptions()
        options.iterationCount = 10
        measure(metrics: [XCTApplicationLaunchMetric()], options: options) {
            app.launch()
        }
    }

    /// The same launch with the existing root (`-OrbinExistingRoot`, honoured by device-perf
    /// builds), until Phase 4 deletes it. `testColdStart`, the shipped Compose root, must not
    /// launch slower than this (M1r).
    func testColdStartExistingRoot() {
        let app = XCUIApplication()
        app.launchArguments = ["-OrbinExistingRoot", "YES"]
        let options = XCTMeasureOptions()
        options.iterationCount = 10
        measure(metrics: [XCTApplicationLaunchMetric()], options: options) {
            app.launch()
        }
    }

    func testFeedFrames() throws {
        try collect(journey: "feed", measured: 5, name: "m2b")
    }

    func testImmersiveFrames() throws {
        // Each swipe emits os_signpost "VideoFirstFrame" (subsystem io.github.defuuls.orbin.perf,
        // category Video). The judged P90 is the per-swipe sample list, not a hitch ratio.
        try collect(journey: "immersive", measured: 5, name: "m2a")
    }

    func testImmersiveMemory() throws {
        try collect(journey: "memory", measured: 3, name: "m4")
    }

    func testLongThread() throws {
        try collect(journey: "thread", measured: 3, name: "m5")
        let data = try Data(contentsOf: resultDirectory.appendingPathComponent("m5.json"))
        let object = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        let runs = object?["runs"] as? [[String: Any]] ?? []
        XCTAssertEqual(runs.count, 3)
        for run in runs {
            XCTAssertNil(run["error"])
            XCTAssertEqual(run["reachedEnd"] as? Bool, true)
        }
    }

    /// One unmeasured warm-up, then the measured runs. Each run is a fresh process.
    private func collect(journey: String, measured: Int, name: String) throws {
        _ = try run(journey)
        var runs: [[String: Any]] = []
        for _ in 0..<measured {
            let text = try run(journey)
            let object = try JSONSerialization.jsonObject(with: Data(text.utf8)) as? [String: Any] ?? [:]
            runs.append(object)
        }
        try write(["journey": journey, "runs": runs], name: name)
    }

    private func run(_ journey: String) throws -> String {
        let app = XCUIApplication()
        app.launchArguments = ["-OrbinDevicePerfFixture", "YES", "-OrbinDevicePerfJourney", journey]
        app.launch()
        let node = app.descendants(matching: .any).matching(identifier: "device-perf-results").firstMatch
        let ready = XCTNSPredicateExpectation(
            predicate: NSPredicate { _, _ in
                guard node.exists, let value = node.value as? String else { return false }
                return value.contains("\"journey\"")
            },
            object: nil
        )
        XCTAssertEqual(XCTWaiter.wait(for: [ready], timeout: 1200), .completed, "\(journey) did not report")
        let text = node.value as? String ?? "{}"
        let attachment = XCTAttachment(string: text)
        attachment.name = "device-perf-\(journey)"
        attachment.lifetime = .keepAlways
        add(attachment)
        print("ORBIN_PERF_RESULT \(text)")
        app.terminate()
        return text
    }

    private func write(_ object: [String: Any], name: String) throws {
        try FileManager.default.createDirectory(at: resultDirectory, withIntermediateDirectories: true)
        let data = try JSONSerialization.data(withJSONObject: object, options: [.prettyPrinted])
        try data.write(to: resultDirectory.appendingPathComponent("\(name).json"))
    }
}
