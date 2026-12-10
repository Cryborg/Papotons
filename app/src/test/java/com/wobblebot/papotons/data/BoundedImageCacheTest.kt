package com.wobblebot.papotons.data

import com.wobblebot.papotons.domain.BoardSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BoundedImageCacheTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `an image that failed to decode is marked once`() {
        val file = folder.newFile("42.png")
        val unreadable = mutableSetOf<Long>()

        assertTrue(unreadable.markUnreadableUnlessReplaced(42L, file, file.lastModified()))
        assertFalse(unreadable.markUnreadableUnlessReplaced(42L, file, file.lastModified()))
        assertEquals(setOf(42L), unreadable)
    }

    @Test
    fun `an image replaced or removed during its decode is not marked`() {
        val replaced = folder.newFile("42.png")
        val decodedAt = replaced.lastModified()
        replaced.setLastModified(decodedAt + 60_000)
        val removed = folder.newFile("43.png")
        val removedAt = removed.lastModified()
        removed.delete()
        val unreadable = mutableSetOf<Long>()

        assertFalse(unreadable.markUnreadableUnlessReplaced(42L, replaced, decodedAt))
        assertFalse(unreadable.markUnreadableUnlessReplaced(43L, removed, removedAt))
        assertTrue(unreadable.isEmpty())
    }

    @Test
    fun `below the bound nothing is evicted`() {
        val cache = mapOf(1L to "a").plusEvictingOldest(2L, "b", maxSize = 2)

        assertEquals(mapOf(1L to "a", 2L to "b"), cache)
    }

    @Test
    fun `beyond the bound the oldest entry leaves first`() {
        val cache = (1L..3L).fold(emptyMap<Long, String>()) { images, id -> images.plusEvictingOldest(id, "image $id", maxSize = 2) }

        assertEquals(listOf(2L, 3L), cache.keys.toList())
    }

    @Test
    fun `the default bound holds every cell of the largest screen`() {
        val largestScreen = BoardSize.entries.maxOf { maxOf(it.homeRowCount * it.homeColumnCount, it.folderRowCount * it.folderColumnCount) }

        assertTrue(MAX_DECODED_IMAGES > largestScreen)
    }

    @Test
    fun `the default bound keeps exactly MAX_DECODED_IMAGES images`() {
        val cache = (1L..MAX_DECODED_IMAGES + 10L).fold(emptyMap<Long, Long>()) { images, id -> images.plusEvictingOldest(id, id) }

        assertEquals(MAX_DECODED_IMAGES, cache.size)
        assertEquals(11L, cache.keys.first())
    }
}
