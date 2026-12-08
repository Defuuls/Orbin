import Foundation
import QuartzCore
import os.signpost

/// Live `NativeAVPlayback` instances. The device-perf fixture reads this at the memory checkpoints.
enum DevicePerfPlayers {
    static var live = 0
}

/// `VideoFirstFrame` runs from the play request to the first rendered frame.
///
/// Prepared and unprepared intervals use different signpost names so a run can report them apart.
/// `cancel` drops an interval that never rendered, without recording a sample.
enum VideoFirstFrameSignpost {
    static let log = OSLog(subsystem: "io.github.defuuls.orbin.perf", category: "Video")
    private static var open = false
    private static var prepared = false
    private static var started = CFAbsoluteTime(0)
    static var samples: [(ms: Double, prepared: Bool)] = []

    static func begin(prepared: Bool) {
        guard !open else { return }
        open = true
        self.prepared = prepared
        started = CFAbsoluteTimeGetCurrent()
        if prepared {
            os_signpost(.begin, log: log, name: "VideoFirstFrame")
        } else {
            os_signpost(.begin, log: log, name: "VideoFirstFrameUnprepared")
        }
    }

    static func end() {
        guard open else { return }
        let wasPrepared = prepared
        open = false
        samples.append(((CFAbsoluteTimeGetCurrent() - started) * 1000, wasPrepared))
        if wasPrepared {
            os_signpost(.end, log: log, name: "VideoFirstFrame")
        } else {
            os_signpost(.end, log: log, name: "VideoFirstFrameUnprepared")
        }
    }

    static func cancel() {
        guard open else { return }
        let wasPrepared = prepared
        open = false
        if wasPrepared {
            os_signpost(.end, log: log, name: "VideoFirstFrame")
        } else {
            os_signpost(.end, log: log, name: "VideoFirstFrameUnprepared")
        }
    }

    static func reset() {
        open = false
        samples.removeAll()
    }
}

/// Counts presented frames against the budget `CADisplayLink` gave the previous frame.
///
/// A frame is on time when `timestamp - previousTimestamp` is within
/// `previousTargetTimestamp - previousTimestamp` (the duration the display asked for).
final class FramePace: NSObject {
    private var link: CADisplayLink?
    private var lastTimestamp: CFTimeInterval = 0
    private var lastTarget: CFTimeInterval = 0
    private(set) var onTime = 0
    private(set) var late = 0
    private(set) var refreshHz = 0.0

    func start() {
        stop()
        let link = CADisplayLink(target: self, selector: #selector(tick(_:)))
        link.add(to: .main, forMode: .common)
        self.link = link
    }

    func stop() {
        link?.invalidate()
        link = nil
    }

    @objc private func tick(_ link: CADisplayLink) {
        if lastTimestamp > 0 {
            let delta = link.timestamp - lastTimestamp
            let budget = lastTarget - lastTimestamp
            if budget > 0 {
                if delta <= budget + 0.0005 {
                    onTime += 1
                } else {
                    late += 1
                }
            }
        }
        lastTimestamp = link.timestamp
        lastTarget = link.targetTimestamp
        if link.duration > 0 {
            refreshHz = 1.0 / Double(link.duration)
        }
    }
}
