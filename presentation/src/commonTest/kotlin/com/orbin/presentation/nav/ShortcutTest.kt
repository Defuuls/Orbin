package com.orbin.presentation.nav

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ShortcutTest {
    @Test
    fun nextAndPreviousMoveAndOpenOnlyWhenSplit() {
        val single = dispatchShortcut(Shortcut.Next, detailOpen = false, split = false)
        val split = dispatchShortcut(Shortcut.Previous, detailOpen = false, split = true)
        val forward = assertIs<ShortcutStep.Move>(single)
        assertTrue(forward.forward)
        assertEquals(false, forward.openBeside)
        val back = assertIs<ShortcutStep.Move>(split)
        assertEquals(false, back.forward)
        assertTrue(back.openBeside)
    }

    @Test
    fun refreshAndSearchAreTheirOwnSteps() {
        assertEquals(ShortcutStep.Refresh, dispatchShortcut(Shortcut.Refresh, detailOpen = true, split = true))
        assertEquals(
            ShortcutStep.FocusSearch,
            dispatchShortcut(Shortcut.FocusSearch, detailOpen = false, split = false),
        )
    }

    @Test
    fun escapeClosesTheDetailPaneBeforeItGoesBack() {
        assertEquals(ShortcutStep.CloseDetail, dispatchShortcut(Shortcut.Escape, detailOpen = true, split = true))
        assertEquals(ShortcutStep.Back, dispatchShortcut(Shortcut.Escape, detailOpen = false, split = true))
        assertEquals(ShortcutStep.Side(forward = false), dispatchShortcut(Shortcut.Up, detailOpen = true, split = true))
        assertEquals(
            ShortcutStep.Side(forward = true),
            dispatchShortcut(Shortcut.Down, detailOpen = false, split = false),
        )
    }

    @Test
    fun sinkRunsCloseThenBack() {
        val log = mutableListOf<String>()
        var open = true
        val sink =
            ShortcutSink(
                detailOpen = open,
                onCloseDetail = {
                    log += "close"
                    open = false
                },
                onBack = { log += "back" },
            )
        sink.perform(Shortcut.Escape)
        ShortcutSink(
            detailOpen = open,
            onCloseDetail = { log += "close" },
            onBack = { log += "back" },
        ).perform(Shortcut.Escape)
        assertEquals(listOf("close", "back"), log)
    }

    @Test
    fun slotDropsADuplicateDelivery() {
        val seen = mutableListOf<Shortcut>()
        val slot = ShortcutSlot().apply { handler = ShortcutHandler { seen += it } }
        slot.dispatch(Shortcut.Refresh, now = 1_000L)
        slot.dispatch(Shortcut.Refresh, now = 1_020L)
        slot.dispatch(Shortcut.Refresh, now = 1_050L)
        slot.dispatch(Shortcut.Next, now = 1_060L)
        assertEquals(listOf(Shortcut.Refresh, Shortcut.Refresh, Shortcut.Next), seen)
    }

    @Test
    fun slotIgnoresMovementAndEscapeWhileTyping() {
        val seen = mutableListOf<Shortcut>()
        val slot = ShortcutSlot().apply { handler = ShortcutHandler { seen += it } }
        slot.textEntry = true
        assertEquals(false, slot.accepts(Shortcut.Next))
        assertEquals(false, slot.accepts(Shortcut.Previous))
        assertEquals(false, slot.accepts(Shortcut.Escape))
        assertEquals(false, slot.accepts(Shortcut.Up))
        assertEquals(false, slot.accepts(Shortcut.Down))
        slot.dispatch(Shortcut.Next, now = 1_000L)
        slot.dispatch(Shortcut.Previous, now = 1_010L)
        slot.dispatch(Shortcut.Escape, now = 1_020L)
        slot.dispatch(Shortcut.Refresh, now = 1_030L)
        slot.dispatch(Shortcut.FocusSearch, now = 1_040L)
        assertEquals(listOf(Shortcut.Refresh, Shortcut.FocusSearch), seen)
    }

    @Test
    fun escapeKeyUpDoesNotRepeatTheKeyDown() {
        val seen = mutableListOf<Shortcut>()
        val slot = ShortcutSlot().apply { handler = ShortcutHandler { seen += it } }
        slot.dispatch(Shortcut.Escape, now = 1_000L, release = false)
        slot.dispatch(Shortcut.Escape, now = 1_400L, release = true)
        slot.dispatch(Shortcut.Escape, now = 1_500L, release = false)
        slot.dispatch(Shortcut.Escape, now = 1_700L, release = true)
        assertEquals(listOf(Shortcut.Escape, Shortcut.Escape), seen)
    }

    @Test
    fun aLongEscapeHoldIsOneAction() {
        val seen = mutableListOf<Shortcut>()
        val slot = ShortcutSlot().apply { handler = ShortcutHandler { seen += it } }
        slot.dispatch(Shortcut.Escape, now = 1_000L, release = false)
        slot.dispatch(Shortcut.Escape, now = 3_500L, release = true)
        assertEquals(listOf(Shortcut.Escape), seen)
    }

    @Test
    fun aMissedEscapeKeyUpDoesNotSwallowTheNextPress() {
        val seen = mutableListOf<Shortcut>()
        val slot = ShortcutSlot().apply { handler = ShortcutHandler { seen += it } }
        slot.dispatch(Shortcut.Escape, now = 1_000L, release = false)
        slot.dispatch(Shortcut.Escape, now = 1_800L, release = false)
        slot.dispatch(Shortcut.Escape, now = 4_000L, release = true)
        assertEquals(listOf(Shortcut.Escape, Shortcut.Escape), seen)
    }
}
