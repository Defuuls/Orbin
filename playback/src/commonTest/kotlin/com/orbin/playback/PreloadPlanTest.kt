package com.orbin.playback

import kotlin.test.Test
import kotlin.test.assertEquals

class PreloadPlanTest {
    private val allowed = PreloadPolicy(preloadNext = true, constrainedNetwork = false)

    private fun video(
        key: String,
        spoiler: Boolean = false,
    ) = PreloadItem(key, isVideo = true, isSpoiler = spoiler)

    private fun image(key: String) = PreloadItem(key, isVideo = false, isSpoiler = false)

    @Test
    fun threeClipsPrepareOnlyTheCurrentAndTheNext() {
        val clips = listOf(video("a"), video("b"), video("c"))
        assertEquals(setOf<Any?>("a", "b"), PreloadPlan.prepared(clips, 0, settled = true, allowed))
        assertEquals(setOf<Any?>("b", "c"), PreloadPlan.prepared(clips, 1, settled = true, allowed))
    }

    @Test
    fun theNextVideoSkipsImagesButNothingFurther() {
        val items = listOf(video("a"), image("i"), video("b"), video("c"))
        assertEquals(setOf<Any?>("a", "b"), PreloadPlan.prepared(items, 0, settled = true, allowed))
        assertEquals(setOf<Any?>("b"), PreloadPlan.prepared(items, 1, settled = true, allowed))
    }

    @Test
    fun theNextClipWaitsUntilThePageSettles() {
        val clips = listOf(video("a"), video("b"))
        assertEquals(setOf<Any?>("a"), PreloadPlan.prepared(clips, 0, settled = false, allowed))
    }

    @Test
    fun aSpoilerIsNeverPreparedAndTheClipAfterItIsAfterNext() {
        val clips = listOf(video("a"), video("s", spoiler = true), video("c"))
        assertEquals(setOf<Any?>("a"), PreloadPlan.prepared(clips, 0, settled = true, allowed))
        assertEquals(
            setOf<Any?>("c"),
            PreloadPlan.prepared(clips, 1, settled = true, allowed),
            "a covered spoiler on screen is not prepared",
        )
    }

    @Test
    fun preloadOffOrAConstrainedNetworkPreparesOnlyTheCurrent() {
        val clips = listOf(video("a"), video("b"))
        assertEquals(
            setOf<Any?>("a"),
            PreloadPlan.prepared(clips, 0, settled = true, allowed.copy(preloadNext = false)),
        )
        assertEquals(
            setOf<Any?>("a"),
            PreloadPlan.prepared(clips, 0, settled = true, allowed.copy(constrainedNetwork = true)),
        )
    }

    @Test
    fun anImageOrAnIndexOutOfRangePreparesNoCurrentClip() {
        assertEquals(setOf<Any?>("b"), PreloadPlan.prepared(listOf(image("i"), video("b")), 0, settled = true, allowed))
        assertEquals(emptySet(), PreloadPlan.prepared(listOf(video("a")), 5, settled = true, allowed))
        assertEquals(emptySet(), PreloadPlan.prepared(emptyList(), 0, settled = true, allowed))
    }
}
