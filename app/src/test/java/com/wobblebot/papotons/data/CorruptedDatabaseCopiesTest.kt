package com.wobblebot.papotons.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class CorruptedDatabaseCopiesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val copies by lazy { CorruptedDatabaseCopies(folder.root) }

    private fun copy(name: String) = File(copies.directory, name).mkdirs()

    private fun kept() = copies.directory.list().orEmpty().sorted()

    @Test
    fun `the edit marker is never taken for a copy`() {
        copies.markEdited()
        assertFalse(copies.hasCopies())

        copy("000001-a")
        copies.markEdited()
        for (name in listOf("000002-b", "000003-c", "000004-d")) copy(name)
        copies.prune()

        assertTrue(copies.hasCopies())
        assertEquals(listOf("000001-a", "000002-b", "000004-d"), kept())
    }

    @Test
    fun `a copy in progress is neither counted nor pruned, and names follow the highest number`() {
        copy("${PENDING_COPY_PREFIX}y")
        assertFalse(copies.hasCopies())
        copy("000009-z")

        assertEquals("000010-a", copies.nextName("a"))
        for (name in listOf("000010-a", "000011-b", "000012-c")) copy(name)
        copies.prune()
        assertTrue("${PENDING_COPY_PREFIX}y" in kept())
    }

    @Test
    fun `an interrupted copy is dropped and the kept copies stay`() {
        copy("${PENDING_COPY_PREFIX}x/base")
        copy("000001-a")

        copies.dropPendingCopies()

        assertEquals(listOf("000001-a"), kept())
    }

    @Test
    fun `the first copy after an edit survives four corruptions`() {
        copy("000001-original")
        // Grilles refaites après la première perte.
        copies.markEdited()
        copy("000002-redone")
        for (name in listOf("000003-c", "000004-d", "000005-e", "000006-f")) {
            copy(name)
            copies.prune()
        }

        assertEquals(listOf("000001-original", "000002-redone", "000006-f"), kept())
    }

    @Test
    fun `without any edit the first and the newest copies are kept`() {
        for (name in listOf("000001-a", "000002-b", "000003-c", "000004-d")) copy(name)

        copies.prune()

        assertEquals(listOf("000001-a", "000003-c", "000004-d"), kept())
    }

    @Test
    fun `an edit with no copy writes no marker`() {
        copies.markEdited()

        assertFalse(File(folder.root, "$CORRUPTED_DATABASES_DIRECTORY.edited").exists())
    }

    @Test
    fun `an unreadable edit marker prunes nothing`() {
        File(folder.root, "$CORRUPTED_DATABASES_DIRECTORY.edited").writeText("illisible")
        val names = listOf("000001-a", "000002-b", "000003-c", "000004-d", "000005-e")
        for (name in names) copy(name)

        copies.prune()

        assertEquals(names, kept())
    }

    @Test
    fun `a stray file never takes the place of a copy`() {
        copies.directory.mkdirs()
        File(copies.directory, "stray").writeText("stray")
        for (name in listOf("000001-a", "000002-b", "000003-c", "000004-d")) copy(name)

        copies.prune()

        assertEquals(listOf("000001-a", "000003-c", "000004-d", "stray"), kept())
    }

    @Test
    fun `a stray file is no copy, yet it may hold one`() {
        copies.directory.mkdirs()
        File(copies.directory, "000001-x").writeText("stray")

        assertFalse(copies.hasCopies())
        assertTrue(copies.mayHoldCopies())
    }

    @Test
    fun `a missing or empty folder may hold no copy`() {
        assertFalse(copies.mayHoldCopies())

        copies.directory.mkdirs()

        assertFalse(copies.mayHoldCopies())
    }

    @Test
    fun `a copy in progress may hold one`() {
        copy("${PENDING_COPY_PREFIX}x")

        assertTrue(copies.mayHoldCopies())
    }

    @Test
    fun `an unreadable folder may hold copies`() {
        copy("000001-a")
        copies.directory.setReadable(false)
        try {
            assumeTrue("Running as root: every folder is readable", copies.directory.list() == null)
            assertTrue(copies.mayHoldCopies())
        } finally {
            copies.directory.setReadable(true)
        }
    }

    @Test
    fun `simultaneous edits from separate instances never fail`() {
        copy("000001-a")
        val marker = File(folder.root, "$CORRUPTED_DATABASES_DIRECTORY.edited")
        val executor = Executors.newFixedThreadPool(RACE_WRITERS)
        try {
            repeat(RACE_ROUNDS) {
                marker.delete()
                val start = CountDownLatch(1)
                val edits = List(RACE_WRITERS) {
                    executor.submit {
                        start.await()
                        CorruptedDatabaseCopies(folder.root).markEdited()
                    }
                }
                start.countDown()
                // Rethrows the IOException of a writer whose pending marker was renamed by another.
                edits.forEach { it.get(RACE_TIMEOUT_SECONDS, TimeUnit.SECONDS) }
                assertEquals("1", marker.readText())
            }
        } finally {
            executor.shutdownNow()
        }
    }

    private companion object {
        const val RACE_WRITERS = 8
        const val RACE_ROUNDS = 200
        const val RACE_TIMEOUT_SECONDS = 10L
    }
}
