package com.orbin.data.repository

import com.orbin.core.model.Clip
import com.orbin.data.database.dao.ClipDao
import com.orbin.data.database.entity.ClipEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RoomClipRepositoryTest {
    private val dispatcher = StandardTestDispatcher()

    /** Mirrors the real DAO: newest first, and a link already stored is left alone. */
    private class FakeClipDao : ClipDao {
        private val rows = MutableStateFlow<Map<String, ClipEntity>>(emptyMap())

        override fun observeAll(): Flow<List<ClipEntity>> =
            rows.map { all ->
                all.values.sortedWith(compareByDescending<ClipEntity> { it.createdAtMillis }.thenBy { it.url })
            }

        override suspend fun insertIfAbsent(entity: ClipEntity): Long {
            if (entity.url in rows.value) return -1L
            rows.value = rows.value + (entity.url to entity)
            return rows.value.size.toLong()
        }

        override suspend fun delete(url: String) {
            rows.value = rows.value - url
        }

        override suspend fun trimTo(limit: Int) {
            val kept =
                rows.value.values
                    .sortedWith(compareByDescending<ClipEntity> { it.createdAtMillis }.thenBy { it.url })
                    .take(limit)
                    .associateBy { it.url }
            rows.value = kept
        }

        override suspend fun clear() {
            rows.value = emptyMap()
        }
    }

    private fun clip(
        url: String,
        at: Long = 1L,
        title: String = "t",
    ) = Clip(url = url, title = title, source = "/g/ 1", createdAtMillis = at)

    @Test
    fun anAddedClipIsListedWithEveryField() =
        runTest(dispatcher) {
            val repository = RoomClipRepository(FakeClipDao(), dispatcher)

            assertTrue(repository.add(clip("https://a.com", at = 5L, title = "A")))

            assertEquals(
                listOf(Clip("https://a.com", "A", "/g/ 1", 5L)),
                repository.observeClips().first(),
            )
        }

    @Test
    fun clippingALinkAgainKeepsTheFirstAndReportsItWasAlreadyThere() =
        runTest(dispatcher) {
            val repository = RoomClipRepository(FakeClipDao(), dispatcher)
            repository.add(clip("https://a.com", title = "first"))

            assertFalse(repository.add(clip("https://a.com", title = "second")))

            assertEquals(listOf("first"), repository.observeClips().first().map { it.title })
        }

    @Test
    fun clipsAreNewestFirst() =
        runTest(dispatcher) {
            val repository = RoomClipRepository(FakeClipDao(), dispatcher)
            repository.add(clip("https://old.com", at = 1L))
            repository.add(clip("https://new.com", at = 9L))

            assertEquals(listOf("https://new.com", "https://old.com"), repository.observeClips().first().map { it.url })
        }

    @Test
    fun removingOneClipLeavesTheOthersAndClearingRemovesAll() =
        runTest(dispatcher) {
            val repository = RoomClipRepository(FakeClipDao(), dispatcher)
            repository.add(clip("https://a.com"))
            repository.add(clip("https://b.com"))

            repository.remove("https://a.com")
            assertEquals(listOf("https://b.com"), repository.observeClips().first().map { it.url })

            repository.clear()
            assertTrue(repository.observeClips().first().isEmpty())
        }

    @Test
    fun removingALinkThatIsNotClippedDoesNothing() =
        runTest(dispatcher) {
            val repository = RoomClipRepository(FakeClipDao(), dispatcher)
            repository.add(clip("https://a.com"))

            repository.remove("https://missing.com")

            assertEquals(1, repository.observeClips().first().size)
        }

    @Test
    fun clipsAreCappedAt500Newest() =
        runTest(dispatcher) {
            val repository = RoomClipRepository(FakeClipDao(), dispatcher)
            for (i in 1..505) {
                repository.add(clip("https://example.com/$i", at = i.toLong()))
            }

            val stored = repository.observeClips().first()
            assertEquals(500, stored.size)
            assertEquals("https://example.com/505", stored.first().url)
            assertEquals("https://example.com/6", stored.last().url)
        }
}
