import XCTest
@testable import Orbin

/// The viewer's play and mute taps must always reach the player, including after the system
/// paused it on its own (an audio session switch, an interruption that never ended).
final class NativeViewerControlsTests: XCTestCase {
    private func controls() -> NativeViewerControls {
        NativeViewerControls(providerId: "test", boardCode: "g")
    }

    func testPlayTapResumesAVideoTheSystemPausedWhilePlayWasStillRequested() {
        let controls = controls()
        // Play was requested, but the player reports it stopped: the state an unmute left behind.
        controls.playRequested = true
        controls.isPlaying = false
        let before = controls.resumeRequest

        controls.togglePlay()

        XCTAssertTrue(controls.playRequested, "Play stays requested")
        XCTAssertEqual(controls.resumeRequest, before + 1, "The page re-applies playback even though playRequested did not change")
    }

    func testPlayTapOnAPlayingVideoPausesIt() {
        let controls = controls()
        controls.playRequested = true
        controls.isPlaying = true

        controls.togglePlay()

        XCTAssertFalse(controls.playRequested)
    }

    func testEveryMuteTapAsksThePageToReapplyPlayback() {
        let controls = controls()
        let startMuted = controls.isMuted
        let before = controls.resumeRequest

        controls.toggleMute()
        XCTAssertEqual(controls.isMuted, !startMuted)
        XCTAssertEqual(controls.resumeRequest, before + 1)

        controls.toggleMute()
        XCTAssertEqual(controls.isMuted, startMuted)
        XCTAssertEqual(controls.resumeRequest, before + 2)
    }
}
