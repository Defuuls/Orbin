import AVFoundation
import OrbinKit
import SwiftUI
import UIKit

/// Shown only when `-OrbinDevicePerfFixture` is set. Plays bundled clips and never opens a network URL.
struct DevicePerfRoot: View {
    @State private var results = ""

    var body: some View {
        DevicePerfHost(journey: DevicePerfLaunch.journey()) { json in
            results = json
        }
        .ignoresSafeArea()
        .accessibilityElement(children: .ignore)
        .accessibilityIdentifier("device-perf-results")
        .accessibilityValue(results)
    }
}

enum DevicePerfLaunch {
    static func requested() -> Bool {
        DevicePerfLaunchKt.devicePerfFixtureRequested(
            arguments: ProcessInfo.processInfo.arguments,
            environmentValue: ProcessInfo.processInfo.environment[DevicePerfLaunchKt.DEVICE_PERF_ENVIRONMENT]
        )
    }

    static func journey() -> String {
        let arguments = ProcessInfo.processInfo.arguments
        guard let index = arguments.firstIndex(of: "-OrbinDevicePerfJourney"), index + 1 < arguments.count else {
            return "feed"
        }
        return arguments[index + 1]
    }
}

private struct DevicePerfHost: UIViewControllerRepresentable {
    let journey: String
    let onResult: (String) -> Void

    func makeUIViewController(context: Context) -> DevicePerfController {
        let controller = DevicePerfController()
        controller.journey = journey
        controller.onResult = onResult
        return controller
    }

    func updateUIViewController(_ controller: DevicePerfController, context: Context) {}
}

final class DevicePerfController: UIViewController {
    var journey = "feed"
    var onResult: ((String) -> Void)?
    private let pace = FramePace()
    private var started = false
    private var playbacks: [NativeAVPlayback] = []
    private var readyObservation: NSKeyValueObservation?
    private var layer: AVPlayerLayer?
    private var swipe5Bytes: UInt64 = 0
    private var swipe100Bytes: UInt64 = 0

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        guard !started else { return }
        started = true
        switch journey {
        case "immersive":
            runImmersive(sampleMemory: false)
        case "memory":
            runImmersive(sampleMemory: true)
        case "thread":
            runThread()
        default:
            runFeed()
        }
    }

    private func finish(_ json: String) {
        pace.stop()
        releasePlaybacks()
        onResult?(json)
    }

    private func runFeed() {
        guard devicePerfItems() != nil else {
            finish(devicePerfJSON(journey: "feed", error: "missing-clips"))
            return
        }
        let scroll = makeScroll()
        var y: CGFloat = 0
        let rowHeight: CGFloat = 240
        for item in devicePerfItems() ?? [] {
            let label = UILabel(frame: CGRect(x: 16, y: y, width: view.bounds.width - 32, height: rowHeight))
            label.text = item.title
            label.numberOfLines = 0
            scroll.addSubview(label)
            y += rowHeight
        }
        scroll.contentSize = CGSize(width: view.bounds.width, height: y)
        pace.start()
        fling(scroll, remaining: 100, untilEnd: false) {
            self.finish(devicePerfJSON(journey: "feed", pace: self.pace))
        }
    }

    private func runThread() {
        guard let root = devicePerfBundleRoot(), clipURL(named: "clip-000.mp4", root: root) != nil else {
            finish(devicePerfJSON(journey: "thread", error: "missing-clips"))
            return
        }
        let scroll = makeScroll()
        if let video = clipURL(named: "clip-000.mp4", root: root) {
            let playback = NativeAVPlayback(playable: video)
            playback.measureFirstFrame = true
            playbacks = [playback]
            let videoLayer = AVPlayerLayer(player: playback.player)
            videoLayer.frame = CGRect(x: 0, y: 0, width: view.bounds.width, height: 220)
            videoLayer.videoGravity = .resizeAspect
            view.layer.addSublayer(videoLayer)
            playback.apply(play: true, muted: true, loop: true, rate: 1)
        }
        var y: CGFloat = 220
        for index in 1...1000 {
            let label = UILabel(frame: CGRect(x: 16, y: y, width: view.bounds.width - 32, height: 44))
            label.text = "Device perf reply \(index)."
            scroll.addSubview(label)
            y += 44
        }
        scroll.contentSize = CGSize(width: view.bounds.width, height: y)
        var peak = physicalFootprintBytes()
        pace.start()
        fling(scroll, remaining: 40, untilEnd: true, each: {
            peak = max(peak, physicalFootprintBytes())
        }) {
            peak = max(peak, physicalFootprintBytes())
            self.finish(
                devicePerfJSON(
                    journey: "thread",
                    pace: self.pace,
                    peakBytes: peak,
                    players: DevicePerfPlayers.live
                )
            )
        }
    }

    private func runImmersive(sampleMemory: Bool) {
        guard let items = devicePerfItems(), !items.isEmpty else {
            finish(devicePerfJSON(journey: sampleMemory ? "memory" : "immersive", error: "missing-clips"))
            return
        }
        pace.start()
        VideoFirstFrameSignpost.reset()
        step(items: items, index: 0, sampleMemory: sampleMemory)
    }

    private func step(items: [(id: String, title: String, file: String)], index: Int, sampleMemory: Bool) {
        if index >= items.count {
            let journey = sampleMemory ? "memory" : "immersive"
            finish(
                devicePerfJSON(
                    journey: journey,
                    pace: pace,
                    samples: VideoFirstFrameSignpost.samples,
                    swipe5Bytes: swipe5Bytes,
                    swipe100Bytes: swipe100Bytes,
                    players: DevicePerfPlayers.live
                )
            )
            return
        }
        guard let root = devicePerfBundleRoot(), let url = clipURL(named: items[index].file, root: root) else {
            finish(devicePerfJSON(journey: "immersive", error: "missing-clips"))
            return
        }
        releasePlaybacks()
        let playback = NativeAVPlayback(playable: url)
        playback.measureFirstFrame = true
        playbacks = [playback]
        let playerLayer = AVPlayerLayer(player: playback.player)
        playerLayer.frame = view.bounds
        playerLayer.videoGravity = .resizeAspect
        view.layer.addSublayer(playerLayer)
        layer?.removeFromSuperlayer()
        layer = playerLayer
        waitUntilPrepared(playback.player.currentItem) { [weak self] prepared in
            guard let self else { return }
            self.animatePage {
                playback.apply(play: true, muted: true, loop: true, rate: 1)
                self.watchFirstFrame(playerLayer) {
                    let swipe = index + 1
                    if sampleMemory && swipe == 5 { self.swipe5Bytes = physicalFootprintBytes() }
                    if sampleMemory && swipe == items.count { self.swipe100Bytes = physicalFootprintBytes() }
                    self.step(items: items, index: index + 1, sampleMemory: sampleMemory)
                }
            }
        }
    }

    private func waitUntilPrepared(_ item: AVPlayerItem?, then: @escaping (Bool) -> Void) {
        guard let item else {
            then(false)
            return
        }
        if item.status == .readyToPlay {
            then(true)
            return
        }
        if item.status == .failed {
            then(false)
            return
        }
        var finished = false
        let fire: (Bool) -> Void = { prepared in
            guard !finished else { return }
            finished = true
            self.readyObservation?.invalidate()
            then(prepared)
        }
        readyObservation = item.observe(\.status, options: [.new]) { item, _ in
            guard item.status == .readyToPlay || item.status == .failed else { return }
            DispatchQueue.main.async { fire(item.status == .readyToPlay) }
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + 5) { fire(item.status == .readyToPlay) }
    }

    private func watchFirstFrame(_ playerLayer: AVPlayerLayer, then: @escaping () -> Void) {
        var finished = false
        let fire: () -> Void = {
            guard !finished else { return }
            finished = true
            self.readyObservation?.invalidate()
            then()
        }
        if playerLayer.isReadyForDisplay {
            VideoFirstFrameSignpost.end()
            fire()
            return
        }
        readyObservation = playerLayer.observe(\.isReadyForDisplay, options: [.new]) { playerLayer, _ in
            guard playerLayer.isReadyForDisplay else { return }
            DispatchQueue.main.async {
                VideoFirstFrameSignpost.end()
                fire()
            }
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + 3) {
            if !playerLayer.isReadyForDisplay { VideoFirstFrameSignpost.cancel() }
            fire()
        }
    }

    private func animatePage(then: @escaping () -> Void) {
        let snapshot = UIView(frame: view.bounds)
        snapshot.backgroundColor = .black
        view.addSubview(snapshot)
        UIView.animate(withDuration: 0.25, delay: 0, options: [.curveEaseOut]) {
            snapshot.frame = self.view.bounds.offsetBy(dx: 0, dy: -self.view.bounds.height)
        } completion: { _ in
            snapshot.removeFromSuperview()
            then()
        }
    }

    private func makeScroll() -> UIScrollView {
        let scroll = UIScrollView(frame: view.bounds)
        scroll.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(scroll)
        return scroll
    }

    private func releasePlaybacks() {
        for playback in playbacks { playback.stop() }
        playbacks.removeAll()
    }

    private func fling(
        _ scroll: UIScrollView,
        remaining: Int,
        untilEnd: Bool,
        each: (() -> Void)? = nil,
        done: @escaping () -> Void
    ) {
        if remaining == 0 {
            done()
            return
        }
        let maxY = max(0, scroll.contentSize.height - scroll.bounds.height)
        let y = min(scroll.contentOffset.y + scroll.bounds.height * 0.8, maxY)
        let stalled = y <= scroll.contentOffset.y + 1
        UIView.animate(withDuration: 0.25, delay: 0, options: [.curveEaseOut]) {
            scroll.contentOffset = CGPoint(x: 0, y: y)
        } completion: { _ in
            each?()
            if untilEnd && stalled {
                done()
            } else {
                self.fling(scroll, remaining: remaining - 1, untilEnd: untilEnd, each: each, done: done)
            }
        }
    }
}

private func devicePerfBundleRoot() -> URL? {
    Bundle.main.url(forResource: "feed", withExtension: "json", subdirectory: "DevicePerfClips")?
        .deletingLastPathComponent()
}

private func devicePerfItems() -> [(id: String, title: String, file: String)]? {
    guard let root = devicePerfBundleRoot() else { return nil }
    let url = root.appendingPathComponent("feed.json")
    guard let data = try? Data(contentsOf: url),
          let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
          let items = json["items"] as? [[String: Any]] else { return nil }
    return items.compactMap { item in
        guard let id = item["id"] as? String,
              let title = item["title"] as? String,
              let file = item["file"] as? String else { return nil }
        return (id, title, file)
    }
}

private func clipURL(named file: String, root: URL) -> URL? {
    let url = root.appendingPathComponent(file)
    return FileManager.default.fileExists(atPath: url.path) ? url : nil
}

private func physicalFootprintBytes() -> UInt64 {
    var info = task_vm_info_data_t()
    var count = mach_msg_type_number_t(MemoryLayout<task_vm_info_data_t>.size / MemoryLayout<integer_t>.size)
    let result = withUnsafeMutablePointer(to: &info) {
        $0.withMemoryRebound(to: integer_t.self, capacity: Int(count)) {
            task_info(mach_task_self_, task_flavor_t(TASK_VM_INFO), $0, &count)
        }
    }
    return result == KERN_SUCCESS ? info.phys_footprint : 0
}

private func devicePerfJSON(
    journey: String,
    pace: FramePace? = nil,
    samples: [(ms: Double, prepared: Bool)] = [],
    swipe5Bytes: UInt64 = 0,
    swipe100Bytes: UInt64 = 0,
    peakBytes: UInt64 = 0,
    players: Int = 0,
    error: String? = nil
) -> String {
    var object: [String: Any] = [
        "journey": journey,
        "onTime": pace?.onTime ?? 0,
        "late": pace?.late ?? 0,
        "refreshHz": pace?.refreshHz ?? 0,
        "swipe5Bytes": swipe5Bytes,
        "swipe100Bytes": swipe100Bytes,
        "peakBytes": peakBytes,
        "players": players,
        "samples": samples.map { ["ms": $0.ms, "prepared": $0.prepared] },
    ]
    if let error { object["error"] = error }
    guard let data = try? JSONSerialization.data(withJSONObject: object),
          let text = String(data: data, encoding: .utf8) else { return "{}" }
    return text
}
