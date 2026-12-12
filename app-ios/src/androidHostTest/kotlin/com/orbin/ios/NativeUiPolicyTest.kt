package com.orbin.ios

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NativeUiPolicyTest {
    @Test
    fun stagedPlaybackMapsToWhatTheNativePlayerShows() {
        assertEquals(NativePlaybackState(null, 0.25f, false), StagedPlayback.Loading(0.25f).toNativePlayback())
        assertEquals(
            NativePlaybackState(null, NativePlaybackState.UNKNOWN_PROGRESS, false),
            StagedPlayback.Loading(null).toNativePlayback(),
        )
        assertEquals(
            NativePlaybackState("file:///tmp/a.mp4", 1f, false),
            StagedPlayback.Ready("file:///tmp/a.mp4").toNativePlayback(),
        )
        assertEquals(
            NativePlaybackState(null, NativePlaybackState.UNKNOWN_PROGRESS, true),
            StagedPlayback.Failed.toNativePlayback(),
        )
    }

    @Test
    fun onlyAPublicPhotosSaveWithAskingOnNeedsConfirmation() {
        assertTrue(
            nativeSaveNeedsConfirmation(askBeforePhotos = true, privateSavedFiles = false, "a.jpg", confirmed = false),
        )
        assertTrue(
            nativeSaveNeedsConfirmation(askBeforePhotos = true, privateSavedFiles = false, "a.webm", confirmed = false),
        )
        // Confirmed once, the save goes ahead.
        assertFalse(
            nativeSaveNeedsConfirmation(askBeforePhotos = true, privateSavedFiles = false, "a.jpg", confirmed = true),
        )
        // Private saves never reach Photos, so there is nothing to ask.
        assertFalse(
            nativeSaveNeedsConfirmation(askBeforePhotos = true, privateSavedFiles = true, "a.jpg", confirmed = false),
        )
        // Files Photos cannot hold go to Files without asking.
        assertFalse(
            nativeSaveNeedsConfirmation(askBeforePhotos = true, privateSavedFiles = false, "a.pdf", confirmed = false),
        )
        assertFalse(
            nativeSaveNeedsConfirmation(askBeforePhotos = false, privateSavedFiles = false, "a.jpg", confirmed = false),
        )
    }

    @Test
    fun onlyAConfirmationResultAsksTheReaderAgain() {
        assertTrue(saveResultAsksAgain(NativeSaveResult.NEEDS_CONFIRMATION))
        assertFalse(saveResultAsksAgain(NativeSaveResult.SAVED))
        assertFalse(saveResultAsksAgain(NativeSaveResult.REFUSED))
    }
}
