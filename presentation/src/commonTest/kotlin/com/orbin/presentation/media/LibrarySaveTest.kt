package com.orbin.presentation.media

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class LibrarySaveTest {
    @Test
    fun privateSavesAreTheDefaultAndDoNotAsk() {
        val choice =
            librarySaveChoice(
                fileName = "evening.jpg",
                sourceAccepted = true,
                photoOrVideo = true,
                privateSavedFiles = true,
                askBeforePhotos = true,
                permitted = true,
                consented = false,
            )

        assertEquals(LibrarySaveChoice.Private, choice)
    }

    @Test
    fun aPhotoAsksEvenWhenThePromptSettingIsOff() {
        val off =
            choose(
                photoOrVideo = true,
                privateSavedFiles = false,
                askBeforePhotos = false,
                consented = false,
            )
        val on =
            choose(
                photoOrVideo = true,
                privateSavedFiles = false,
                askBeforePhotos = true,
                consented = false,
            )

        assertEquals(false, assertIs<LibrarySaveChoice.Ask>(off).promptedBySetting)
        assertEquals(true, assertIs<LibrarySaveChoice.Ask>(on).promptedBySetting)
    }

    @Test
    fun consentIsWhatAllowsPhotos() {
        val choice =
            choose(
                photoOrVideo = true,
                privateSavedFiles = false,
                askBeforePhotos = true,
                consented = true,
            )

        assertEquals(LibrarySaveChoice.Photos, choice)
    }

    @Test
    fun filesPhotosCannotHoldStayPrivate() {
        val choice =
            choose(
                photoOrVideo = false,
                privateSavedFiles = false,
                askBeforePhotos = false,
                consented = true,
            )

        assertEquals(LibrarySaveChoice.Private, choice)
    }

    @Test
    fun aFilteredNameOrABadAddressIsRefused() {
        assertEquals(
            LibrarySaveChoice.Refused,
            choose(fileName = "cp.webm", photoOrVideo = false, privateSavedFiles = true),
        )
        assertEquals(
            LibrarySaveChoice.Refused,
            choose(sourceAccepted = false, privateSavedFiles = true),
        )
        assertEquals(
            LibrarySaveChoice.Refused,
            choose(fileName = "   ", privateSavedFiles = true),
        )
        assertEquals(
            LibrarySaveChoice.Refused,
            choose(permitted = false, privateSavedFiles = true),
        )
    }

    @Test
    fun aPrivateSaveStillWinsAfterConsent() {
        val choice =
            choose(
                photoOrVideo = true,
                privateSavedFiles = true,
                askBeforePhotos = true,
                consented = true,
            )

        assertEquals(LibrarySaveChoice.Private, choice)
    }
}

private fun choose(
    fileName: String = "evening.jpg",
    sourceAccepted: Boolean = true,
    photoOrVideo: Boolean = true,
    privateSavedFiles: Boolean = false,
    askBeforePhotos: Boolean = true,
    permitted: Boolean = true,
    consented: Boolean = false,
) = librarySaveChoice(
    fileName = fileName,
    sourceAccepted = sourceAccepted,
    photoOrVideo = photoOrVideo,
    privateSavedFiles = privateSavedFiles,
    askBeforePhotos = askBeforePhotos,
    permitted = permitted,
    consented = consented,
)
