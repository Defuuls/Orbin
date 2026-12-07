package com.orbin.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaLibraryPrivacyTest {
    private val record = MediaLibraryRecord("one", "fourchan", "g", fileName = "cat.jpg", storageKey = "one")
    private val safeBoard = Board(BoardId("g"), "Technology", isNsfw = false)
    private val adultBoard = safeBoard.copy(isNsfw = true)

    @Test
    fun onlyThePermanentFilterHidesSavedFiles() {
        assertTrue(record.isVisibleInLibrary(safeBoard))
        assertTrue(record.isVisibleInLibrary(adultBoard))
        assertTrue(record.isVisibleInLibrary(null))
        assertTrue(record.isVisibleInLibrary(safeBoard.copy(id = BoardId("x"))))
        assertFalse(record.copy(fileName = "gore.jpg").isVisibleInLibrary(safeBoard))
        assertFalse(record.isVisibleInLibrary(safeBoard.copy(title = "gore")))
    }

    @Test
    fun coversTrackCurrentPolicyWithoutConvertingThemIntoPermanentHiding() {
        val covering =
            AppSettings.Default.copy(
                coverNsfwMedia = true,
                coverViolentMedia = false,
            )
        assertTrue(record.isVisibleInLibrary(adultBoard))
        assertTrue(record.isCoveredInLibrary(covering, adultBoard))
        assertTrue(record.isCoveredInLibrary(covering, null))
        assertFalse(record.isCoveredInLibrary(covering, safeBoard))
        assertFalse(record.isCoveredInLibrary(covering.copy(coverNsfwMedia = false), adultBoard))
        assertTrue(
            record
                .copy(
                    fileName = "fight.mp4",
                ).isCoveredInLibrary(covering.copy(coverNsfwMedia = false, coverViolentMedia = true), safeBoard),
        )
        assertTrue(
            record
                .copy(
                    fileName = "1700000000.mp4",
                    isSpoiler = true,
                ).isCoveredInLibrary(covering.copy(coverNsfwMedia = false, coverViolentMedia = true), safeBoard),
        )
        assertFalse(
            record
                .copy(
                    fileName = "1700000000.mp4",
                    isSpoiler = true,
                ).isCoveredInLibrary(covering.copy(coverNsfwMedia = false, coverViolentMedia = false), safeBoard),
        )
    }
}
