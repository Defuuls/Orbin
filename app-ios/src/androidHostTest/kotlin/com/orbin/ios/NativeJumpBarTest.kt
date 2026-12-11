package com.orbin.ios

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The native reader's Jump Bar and launch board. */
class NativeJumpBarTest {
    private val boards =
        listOf(
            board("v", "Video Games", favorite = false),
            board("g", "Technology", favorite = true),
            board("ck", "Food & Cooking", favorite = true),
        )

    @Test
    fun emptyQueryListsHomeAllFavoritesThenBoards() {
        val entries = nativeJumpBarEntries("", boards, "site")

        assertEquals(listOf("home", "all", "favorite", "favorite", "board"), entries.map { it.kind })
        assertEquals(listOf("ck", "g", "v"), entries.mapNotNull { it.code })
    }

    @Test
    fun typedCodeOpensAKnownBoardFirstOrAnyBoardByCode() {
        val known = nativeJumpBarEntries("/G/", boards, "site")
        val unknown = nativeJumpBarEntries("fit", boards, "site")

        assertEquals("g", known.first().code)
        assertEquals("favorite", known.first().kind)
        assertEquals(1, known.count { it.code == "g" })
        assertEquals("go", unknown.first().kind)
        assertEquals("site", unknown.first().providerId)
        assertEquals("Go to /fit/", unknown.first().title)
    }

    @Test
    fun queryFiltersByCodeOrTitle() {
        val entries = nativeJumpBarEntries("cook", boards, null)

        assertEquals(listOf("ck"), entries.mapNotNull { it.code })
        assertEquals(listOf("all"), nativeJumpBarEntries("al", emptyList(), null).map { it.kind })
    }

    @Test
    fun boardCodesAreCheckedBeforeUse() {
        assertEquals("g", nativeBoardCode(" /g/ "))
        assertNull(nativeBoardCode("two words"))
        assertNull(nativeBoardCode("//"))
    }

    @Test
    fun everyJumpEntryYieldsAUniqueAccessibilityIdentifier() {
        val queries = listOf("", "g", "cook", "fit", "/G/", "al", "home")
        for (query in queries) {
            val entries = nativeJumpBarEntries(query, boards, "site")
            val identifiers = entries.map(::nativeJumpBarRowIdentifier)
            assertEquals(identifiers.distinct(), identifiers, query)
            assertEquals(entries.map { "jump-bar-entry-${it.id}" }, identifiers, query)
        }

        val home = nativeJumpBarEntries("", boards, "site").first { it.id == "home" }
        val go = nativeJumpBarEntries("fit", boards, "site").first { it.kind == "go" }
        assertEquals("jump-bar-entry-home", nativeJumpBarRowIdentifier(home))
        assertEquals("Home, Boards you follow or star", nativeJumpBarRowLabel(home))
        assertEquals("jump-bar-entry-go/fit", nativeJumpBarRowIdentifier(go))
        assertEquals("Go to /fit/", nativeJumpBarRowLabel(go))
        assertEquals(
            "jump-bar-entry-site/ck",
            nativeJumpBarRowIdentifier(nativeJumpBarEntries("", boards, "site").first { it.code == "ck" }),
        )
    }

    @Test
    fun launchValuesRoundTrip() {
        val entries = nativeJumpBarEntries("", boards, "site")
        val values = entries.map { nativeLaunchValue(it) }

        assertEquals(listOf(NATIVE_LAUNCH_HOME, NATIVE_LAUNCH_ALL, "site/ck", "site/g", "site/v"), values)
        assertEquals(NativeLaunchTarget("board", "site", "g"), nativeLaunchTarget("site/g"))
        assertEquals(NativeLaunchTarget("all", null, null), nativeLaunchTarget("all"))
        assertEquals(NativeLaunchTarget("home", null, null), nativeLaunchTarget(""))
        assertEquals(NativeLaunchTarget("home", null, null), nativeLaunchTarget("site/bad code"))
    }

    private fun board(
        code: String,
        title: String,
        favorite: Boolean,
    ) = NativeBoardRecord("site/$code", "site", code, title, "Site", favorite)
}
