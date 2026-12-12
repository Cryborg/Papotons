package com.wobblebot.papotons.caregiver

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.wobblebot.papotons.data.FakePreferences
import com.wobblebot.papotons.data.PREFERENCES_RESET
import com.wobblebot.papotons.data.PreferencesReset
import com.wobblebot.papotons.data.PreferencesResetRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.Base64

/** Copie de la clé privée du dépôt : un renommage ferait oublier tous les accompagnants. */
private val CAREGIVERS = stringPreferencesKey("caregivers")
private val CORRUPTED_CAREGIVERS = stringPreferencesKey("caregivers_corrupted")

private const val UNREADABLE_JSON = "{pas du json"
private const val DAMAGED_BASE64 = "[{\"id\":1,\"name\":\"Marie\",\"codeHash\":\"%%%\",\"codeSalt\":\"AA==\"}]"

class CaregiverRepositoryTest {
    private val store = FakePreferences()
    private val repository = CaregiverRepository(store)

    private suspend fun idOf(name: String) = repository.observeCaregivers().first().single { it.name == name }.id

    @Test
    fun `each caregiver opens with their own code only`() = runTest {
        repository.add("Marie", "4721")
        repository.add("Paul", "1234")

        assertTrue(repository.verify(idOf("Marie"), "4721"))
        assertFalse(repository.verify(idOf("Marie"), "1234"))
        assertTrue(repository.verify(idOf("Paul"), "1234"))
        assertFalse(repository.verify(42, "4721"))
    }

    @Test
    fun `the id of a deleted caregiver is never given again`() = runTest {
        repository.add("Marie", "4721")
        repository.add("Paul", "1234")
        val paul = idOf("Paul")
        repository.delete(paul)

        repository.add("Jean", "5555")

        assertNotEquals(paul, idOf("Jean"))
    }

    @Test
    fun `ids keep growing once every caregiver is deleted`() = runTest {
        repository.add("Marie", "4721")
        val marie = idOf("Marie")
        repository.delete(marie)

        repository.add("Paul", "1234")

        assertTrue(idOf("Paul") > marie)
    }

    @Test
    fun `a file written before the last id was kept goes on from its highest id`() = runTest {
        val salt = Base64.getEncoder().encodeToString(REFERENCE_SALT)
        val before = CaregiverRepository(FakePreferences(mutablePreferencesOf(CAREGIVERS to
            "[{\"id\":3,\"name\":\"Marie\",\"codeHash\":\"$REFERENCE_HASH_OF_4721\",\"codeSalt\":\"$salt\"}]")))

        before.add("Paul", "1234")

        assertEquals(4L, before.observeCaregivers().first().single { it.name == "Paul" }.id)
    }

    @Test
    fun `the code is never stored as typed`() = runTest {
        repository.add("Marie", "4721")

        val stored = parseCaregivers(checkNotNull(store.current[CAREGIVERS])).single()
        assertFalse(stored.codeHash.contentEquals("4721".toByteArray()))
        assertTrue(stored.codeHash.size > "4721".length)
        assertFalse(checkNotNull(store.current[CAREGIVERS]).contains("\"4721\""))
    }

    /** Invariant 4 : le fichier tel que l'écrivait l'appli des codes à 4 chiffres s'ouvre avec le même code. */
    @Test
    fun `a four digit code saved before codes with letters still opens`() = runTest {
        val salt = Base64.getEncoder().encodeToString(REFERENCE_SALT)
        val before = CaregiverRepository(FakePreferences(mutablePreferencesOf(CAREGIVERS to
            "[{\"id\":1,\"name\":\"Marie\",\"codeHash\":\"$REFERENCE_HASH_OF_4721\",\"codeSalt\":\"$salt\"}]")))

        assertTrue(before.verify(1, "4721"))
        assertFalse(before.verify(1, "4712"))
    }

    @Test
    fun `a code with letters opens once added`() = runTest {
        repository.add("Marie", " Été 2026! ")

        assertTrue(repository.verify(idOf("Marie"), "Été 2026!"))
        assertFalse(repository.verify(idOf("Marie"), "été 2026!"))
    }

    @Test
    fun `a code changed by recovery is flagged until an ordinary change`() = runTest {
        repository.add("Marie", "4721")
        val marie = idOf("Marie")

        repository.recoverCode(marie, "0000", nowMs = 1_700_000_000_000)

        assertTrue(repository.verify(marie, "0000"))
        assertFalse(repository.verify(marie, "4721"))
        assertEquals(1_700_000_000_000, repository.observeCaregivers().first().single().codeResetAtMs)
        // Renommer ne cache pas qu'un code a été remis par la multiplication.
        repository.edit(marie, "Marie-Anne", code = null)
        assertEquals(1_700_000_000_000, repository.observeCaregivers().first().single().codeResetAtMs)
        assertTrue(repository.verify(marie, "0000"))
        repository.edit(marie, "Marie", "5555")
        assertTrue(repository.verify(marie, "5555"))
        assertEquals("Marie", repository.observeCaregivers().first().single().name)
        assertNull(repository.observeCaregivers().first().single().codeResetAtMs)
    }

    @Test
    fun `a renamed caregiver keeps their code`() = runTest {
        repository.add("Marie", "4721")
        val marie = idOf("Marie")

        repository.edit(marie, "Marie-Anne", code = null)

        assertTrue(repository.verify(marie, "4721"))
        assertEquals(listOf("Marie-Anne"), repository.observeCaregivers().first().map { it.name })
    }

    @Test
    fun `deleting a caregiver leaves the others`() = runTest {
        repository.add("Marie", "4721")
        repository.add("Paul", "1234")

        repository.delete(idOf("Marie"))

        assertEquals(listOf("Paul"), repository.observeCaregivers().first().map { it.name })
        assertThrows(CaregiverNotFoundException::class.java) { runBlocking { repository.delete(1) } }
        assertThrows(CaregiverNotFoundException::class.java) { runBlocking { repository.edit(1, "Marie", null) } }
        assertThrows(CaregiverNotFoundException::class.java) { runBlocking { repository.recoverCode(1, "0000") } }
    }

    /** Base64 abîmé : illisible, donc aucun accompagnant. Sel vide : listé, jamais vérifié ; « Code oublié ? » le répare. */
    @Test
    fun `damaged codes never crash`() = runTest {
        val damagedBase64 = CaregiverRepository(FakePreferences(mutablePreferencesOf(CAREGIVERS to DAMAGED_BASE64)))
        val emptySalt = CaregiverRepository(FakePreferences(mutablePreferencesOf(CAREGIVERS to
            "[{\"id\":1,\"name\":\"Marie\",\"codeHash\":\"AA==\",\"codeSalt\":\"\"}]")))

        assertEquals(emptyList<Caregiver>(), damagedBase64.observeCaregivers().first())
        assertEquals(1, emptySalt.observeCaregivers().first().size)
        assertFalse(emptySalt.verify(1, "4721"))
    }

    /** Une lecture ratée ne fige pas la liste : un ajout fait ensuite s'affiche. */
    @Test
    fun `the list recovers after a failed read`() = runTest {
        store.readFailure = IOException("unreadable")
        val names = mutableListOf<List<String>>()
        val collector = backgroundScope.launch { repository.observeCaregivers().collect { list -> names += list.map { it.name } } }
        runCurrent()
        store.readFailure = null
        repository.add("Marie", "4721")

        advanceTimeBy(60_000)
        runCurrent()

        assertEquals(listOf("Marie"), names.last())
        collector.cancel()
    }

    /** Ids jamais réutilisés tant qu'un plus grand existe : un ancien code ne vise pas un nouveau venu. */
    @Test
    fun `ids follow the largest one`() = runTest {
        repository.add("Marie", "4721")
        repository.add("Paul", "1234")
        repository.delete(idOf("Marie"))

        repository.add("Léa", "9999")

        assertEquals(3L, idOf("Léa"))
    }

    @Test
    fun `an unreadable file means no caregiver, so the parental question comes back`() = runTest {
        val damaged = CaregiverRepository(FakePreferences(mutablePreferencesOf(CAREGIVERS to UNREADABLE_JSON)))

        assertEquals(emptyList<Caregiver>(), damaged.observeCaregivers().first())
        assertFalse(damaged.verify(1, "4721"))
    }

    @Test
    fun `a failed read means no caregiver and a refused code, never a crash`() = runTest {
        repository.add("Marie", "4721")
        store.readFailure = IOException("unreadable")

        assertEquals(emptyList<Caregiver>(), repository.observeCaregivers().first())
        assertFalse(repository.verify(1, "4721"))
    }

    @Test
    fun `names the backup would refuse are never written`() = runTest {
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repository.add(" ", "4721") } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repository.add("Marie", "47") } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repository.add("Marie", "ab\uD83D\uDE00cd") } }
        assertTrue(repository.observeCaregivers().first().isEmpty())
    }

    @Test
    fun `an unreadable list is kept and marked before an added caregiver rewrites it`() = runTest {
        val damagedStore = FakePreferences(mutablePreferencesOf(CAREGIVERS to UNREADABLE_JSON))
        val damaged = CaregiverRepository(damagedStore)

        damaged.add("Marie", "4721")

        assertEquals(UNREADABLE_JSON, damagedStore.current[CORRUPTED_CAREGIVERS])
        assertEquals(true, damagedStore.current[PREFERENCES_RESET])
        assertEquals(listOf("Marie"), damaged.observeCaregivers().first().map { it.name })
    }

    @Test
    fun `an unreadable list shows the lost caregivers notice as soon as it is read`() = runTest {
        for (json in listOf(UNREADABLE_JSON, DAMAGED_BASE64)) {
            val damagedStore = FakePreferences(mutablePreferencesOf(CAREGIVERS to json))

            assertEquals(emptyList<Caregiver>(), CaregiverRepository(damagedStore).observeCaregivers().first())

            assertEquals(PreferencesReset.Caregivers, PreferencesResetRepository(FakePreferences(), damagedStore).observe().first())
            assertEquals(json, damagedStore.current[CORRUPTED_CAREGIVERS])
        }
    }

    /** Readable but doubtful: kept as is, "Forgotten code?" repairs it. */
    @Test
    fun `a readable list with an empty salt is neither set aside nor marked`() = runTest {
        val emptySalt = "[{\"id\":1,\"name\":\"Marie\",\"codeHash\":\"AA==\",\"codeSalt\":\"\"}]"
        val doubtfulStore = FakePreferences(mutablePreferencesOf(CAREGIVERS to emptySalt))

        assertEquals(1, CaregiverRepository(doubtfulStore).observeCaregivers().first().size)

        assertNull(doubtfulStore.current[CORRUPTED_CAREGIVERS])
        assertNull(doubtfulStore.current[PREFERENCES_RESET])
        assertEquals(emptySalt, doubtfulStore.current[CAREGIVERS])
    }

    /** "Got it" only removes the mark: the copy stays, and the notice does not come back while the list is read. */
    @Test
    fun `the kept copy outlives the acknowledged notice`() = runTest {
        val damagedStore = FakePreferences(mutablePreferencesOf(CAREGIVERS to UNREADABLE_JSON))
        backgroundScope.launch { CaregiverRepository(damagedStore).observeCaregivers().collect {} }
        runCurrent()

        PreferencesResetRepository(FakePreferences(), damagedStore).acknowledge(PreferencesReset.Caregivers)
        runCurrent()

        assertNull(damagedStore.current[PREFERENCES_RESET])
        assertEquals(UNREADABLE_JSON, damagedStore.current[CORRUPTED_CAREGIVERS])
        assertNull(damagedStore.current[CAREGIVERS])
    }
}
