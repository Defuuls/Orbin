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
        assertTrue(record.copy(fileName = "gore.jpg").isVisibleInLibrary(safeBoard))
        assertFalse(record.copy(fileName = "cp.jpg").isVisibleInLibrary(safeBoard))
        assertFalse(record.isVisibleInLibrary(safeBoard.copy(title = "jailbait")))
    }

    @Test
    fun onlyThePostersOwnSpoilerCoversASavedFile() {
        assertFalse(record.isCoveredInLibrary())
        assertFalse(record.copy(fileName = "fight.mp4").isCoveredInLibrary())
        assertTrue(record.copy(isSpoiler = true).isCoveredInLibrary())
    }
}
