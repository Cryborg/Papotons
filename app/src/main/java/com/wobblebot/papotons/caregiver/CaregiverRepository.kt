package com.wobblebot.papotons.caregiver

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.wobblebot.papotons.data.PREFERENCES_READ_RETRY_DELAY_MS
import com.wobblebot.papotons.data.PREFERENCES_RESET
import com.wobblebot.papotons.data.profile.isValidProfileName
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "CaregiverRepository"
private val CAREGIVERS = stringPreferencesKey("caregivers")

/** The last unreadable list, like the `.corrupted` copy of an unreadable preferences file. */
private val CORRUPTED_CAREGIVERS = stringPreferencesKey("caregivers_corrupted")

/** A caregiver mode stays opened by an id: a deleted caregiver's id must never be given again. */
private val LAST_CAREGIVER_ID = longPreferencesKey("last_caregiver_id")

/** L'accompagnant visé a disparu entre la lecture et l'écriture. */
class CaregiverNotFoundException(caregiverId: Long) : IOException("Caregiver $caregiverId not found")

/**
 * Caregivers and their codes. An unreadable file (failed read, damaged text) means "no caregiver":
 * the adult check falls back to the sum, which still stops a child, and an adult keeps access to the
 * Settings. Damaged text is set aside and marked before an addition rewrites it. Names follow the
 * user name rule; neither names nor codes go to the log.
 */
@Singleton
class CaregiverRepository @Inject constructor(@CaregiversStore private val store: DataStore<Preferences>) {
    /** Où tourne PBKDF2, hors du thread principal ; remplacé dans les tests. */
    internal var hashDispatcher: CoroutineDispatcher = Dispatchers.Default

    fun observeCaregivers(): Flow<List<Caregiver>> = store.data
        .map { preferences ->
            val json = preferences[CAREGIVERS] ?: return@map emptyList()
            val caregivers = parseOrNull(json)
            // Set aside as soon as it is seen, so the Settings say the loss before anyone adds a caregiver.
            if (caregivers == null) store.edit { setAsideIfUnreadable(it) }
            caregivers.orEmpty().map { it.summary() }
        }
        // Une lecture ratée ne termine pas le flux : terminé, il figerait « aucun accompagnant » et un
        // ajout, écrit pourtant, ne s'afficherait jamais (doublons au nouvel essai).
        .retryWhen { cause, attempt ->
            if (cause !is IOException) return@retryWhen false
            if (attempt == 0L) Log.e(TAG, "Caregivers could not be read, falling back to the parental question, retrying", cause)
            emit(emptyList())
            delay(PREFERENCES_READ_RETRY_DELAY_MS)
            true
        }

    suspend fun add(name: String, code: String) {
        require(isValidProfileName(name)) { "Invalid caregiver name" }
        val salt = CaregiverCode.newSalt()
        val hash = hash(code, salt)
        var addedId = 0L
        store.edit { preferences ->
            setAsideIfUnreadable(preferences)
            val caregivers = read(preferences)
            addedId = maxOf(preferences[LAST_CAREGIVER_ID] ?: 0, caregivers.maxOfOrNull { it.id } ?: 0) + 1
            preferences[LAST_CAREGIVER_ID] = addedId
            preferences[CAREGIVERS] = (caregivers + StoredCaregiver(addedId, name, hash, salt, codeResetAtMs = null)).toJson()
        }
        Log.i(TAG, "Caregiver $addedId added")
    }

    /** Nom et, si [code] n'est pas `null`, code : ensemble ou pas du tout. */
    suspend fun edit(caregiverId: Long, name: String, code: String?) {
        require(isValidProfileName(name)) { "Invalid caregiver name" }
        val salt = code?.let { CaregiverCode.newSalt() }
        val hash = code?.let { hash(it, checkNotNull(salt)) }
        update(caregiverId) {
            if (hash == null) {
                StoredCaregiver(it.id, name, it.codeHash, it.codeSalt, it.codeResetAtMs)
            } else {
                StoredCaregiver(it.id, name, hash, checkNotNull(salt), codeResetAtMs = null)
            }
        }
        if (code != null) Log.i(TAG, "Caregiver $caregiverId code changed (recovery: false)")
    }

    /** Par « Code oublié ? » : les Réglages le signalent jusqu'au prochain changement ordinaire ([edit]). */
    suspend fun recoverCode(caregiverId: Long, code: String, nowMs: Long = System.currentTimeMillis()) {
        val salt = CaregiverCode.newSalt()
        val hash = hash(code, salt)
        update(caregiverId) { StoredCaregiver(it.id, it.name, hash, salt, codeResetAtMs = nowMs) }
        Log.i(TAG, "Caregiver $caregiverId code changed (recovery: true)")
    }

    suspend fun delete(caregiverId: Long) {
        store.edit { preferences ->
            val caregivers = read(preferences)
            if (caregivers.none { it.id == caregiverId }) throw CaregiverNotFoundException(caregiverId)
            preferences[CAREGIVERS] = caregivers.filter { it.id != caregiverId }.toJson()
        }
        Log.i(TAG, "Caregiver $caregiverId deleted")
    }

    /** Faux pour un mauvais code, un accompagnant disparu ou un fichier illisible : le contrôle se referme. */
    suspend fun verify(caregiverId: Long, code: String): Boolean {
        val caregiver = try {
            read(store.data.first()).firstOrNull { it.id == caregiverId }
        } catch (exception: IOException) {
            Log.e(TAG, "Caregivers could not be read to check a code", exception)
            null
        } ?: return false
        val isRight = try {
            withContext(hashDispatcher) { CaregiverCode.matches(code, caregiver.codeSalt, caregiver.codeHash) }
        } catch (exception: IllegalArgumentException) {
            // Sel vide d'un fichier abîmé : un code faux, pas un plantage.
            Log.e(TAG, "Code of caregiver $caregiverId could not be checked (${exception.javaClass.simpleName})")
            false
        }
        if (!isRight) Log.i(TAG, "Wrong code for caregiver $caregiverId")
        return isRight
    }

    private suspend fun update(caregiverId: Long, change: (StoredCaregiver) -> StoredCaregiver) {
        store.edit { preferences ->
            val caregivers = read(preferences)
            if (caregivers.none { it.id == caregiverId }) throw CaregiverNotFoundException(caregiverId)
            preferences[CAREGIVERS] = caregivers.map { if (it.id == caregiverId) change(it) else it }.toJson()
        }
    }

    private suspend fun hash(code: String, salt: ByteArray) = withContext(hashDispatcher) { CaregiverCode.hash(code, salt) }

    private fun read(preferences: Preferences): List<StoredCaregiver> = preferences[CAREGIVERS]?.let(::parseOrNull).orEmpty()

    // Same rule as an unreadable preferences file (createPreferences): kept aside, the list starts over
    // empty, and PREFERENCES_RESET makes the Settings say the loss.
    private fun setAsideIfUnreadable(preferences: MutablePreferences) {
        val json = preferences[CAREGIVERS] ?: return
        if (parseOrNull(json) != null) return
        preferences[CORRUPTED_CAREGIVERS] = json
        preferences.remove(CAREGIVERS)
        preferences[PREFERENCES_RESET] = true
        Log.e(TAG, "Unreadable caregivers set aside, starting from none")
    }

    private fun parseOrNull(json: String): List<StoredCaregiver>? {
        // Le nom de l'exception seulement : le message d'org.json recopie le texte lu (noms, hachés, sels).
        return try {
            parseCaregivers(json)
        } catch (exception: JSONException) {
            Log.e(TAG, "Caregivers unreadable (${exception.javaClass.simpleName}), treated as none")
            null
        } catch (exception: IllegalArgumentException) {
            Log.e(TAG, "Caregivers unreadable (${exception.javaClass.simpleName}), treated as none")
            null
        }
    }
}
