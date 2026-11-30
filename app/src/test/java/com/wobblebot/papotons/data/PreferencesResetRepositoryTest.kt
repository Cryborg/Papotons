package com.wobblebot.papotons.data

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

private val OTHER_SETTING = booleanPreferencesKey("other")
private const val READ_RETRY_DELAY_MS = 10_000L

class PreferencesResetRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun marked() = FakePreferences(mutablePreferencesOf(PREFERENCES_RESET to true, OTHER_SETTING to true))

    @Test
    fun `nothing to say while no file was reset`() = runTest {
        assertEquals(PreferencesReset.None, PreferencesResetRepository(FakePreferences(), FakePreferences()).observe().first())
    }

    @Test
    fun `each reset file is said with its own notice, lost caregivers first`() = runTest {
        assertEquals(PreferencesReset.Settings, PreferencesResetRepository(marked(), FakePreferences()).observe().first())
        assertEquals(PreferencesReset.Caregivers, PreferencesResetRepository(FakePreferences(), marked()).observe().first())
        assertEquals(PreferencesReset.Caregivers, PreferencesResetRepository(marked(), marked()).observe().first())
    }

    @Test
    fun `acknowledging clears only the mark shown, then the other notice follows`() = runTest {
        val settings = marked()
        val caregivers = marked()
        val repository = PreferencesResetRepository(settings, caregivers)
        val seen = mutableListOf<PreferencesReset>()
        backgroundScope.launch { repository.observe().collect { seen += it } }
        runCurrent()

        repository.acknowledge(PreferencesReset.Caregivers)
        runCurrent()
        repository.acknowledge(PreferencesReset.Settings)
        runCurrent()

        assertEquals(listOf(PreferencesReset.Caregivers, PreferencesReset.Settings, PreferencesReset.None), seen)
        for (store in listOf(settings, caregivers)) {
            assertNull(store.current[PREFERENCES_RESET])
            assertEquals(true, store.current[OTHER_SETTING])
        }
    }

    @Test
    fun `a failed read is retried, the notice shows once the file is read`() = runTest {
        val caregivers = marked().apply { readFailure = IOException("busy") }
        val seen = mutableListOf<PreferencesReset>()
        backgroundScope.launch { PreferencesResetRepository(FakePreferences(), caregivers).observe().collect { seen += it } }
        runCurrent()
        caregivers.readFailure = null

        advanceTimeBy(READ_RETRY_DELAY_MS + 1)

        assertEquals(listOf(PreferencesReset.None, PreferencesReset.Caregivers), seen)
    }

    @Test
    fun `an unreadable file hides only its own notice`() = runTest {
        val unreadable = FakePreferences().apply { readFailure = IOException("busy") }

        assertEquals(PreferencesReset.Settings, PreferencesResetRepository(marked(), unreadable).observe().first())
        assertEquals(PreferencesReset.Caregivers, PreferencesResetRepository(unreadable, marked()).observe().first())
    }

    @Test
    fun `a corrupted file that cannot be copied still starts over, marked`() = runTest {
        val file = File(folder.root, "caregivers.preferences_pb").apply { writeBytes(ByteArray(64) { 0xFF.toByte() }) }
        // A non-empty directory in the copy's place: the copy fails.
        File(folder.root, "caregivers.preferences_pb.corrupted/kept").mkdirs()

        assertEquals(true, createPreferences { file }.data.first()[PREFERENCES_RESET])
        assertFalse(File(folder.root, "caregivers.preferences_pb.partial").exists())
    }
}
