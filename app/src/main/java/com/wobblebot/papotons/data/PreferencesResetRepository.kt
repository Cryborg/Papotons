package com.wobblebot.papotons.data

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.wobblebot.papotons.data.caregiver.CaregiversStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "PreferencesResetRepository"
private const val READ_RETRY_DELAY_MS = 10_000L

/** Which preferences file restarted empty; caregivers win, since losing them changes the adult gate. */
enum class PreferencesReset { None, Settings, Caregivers }

/** The [PREFERENCES_RESET] mark of both preferences files, until an adult has acknowledged it. */
@Singleton
class PreferencesResetRepository @Inject constructor(
    private val settings: DataStore<Preferences>,
    @CaregiversStore private val caregivers: DataStore<Preferences>,
) {
    fun observe(): Flow<PreferencesReset> = combine(settings.isReset(), caregivers.isReset()) { areSettingsReset, areCaregiversReset ->
        when {
            areCaregiversReset -> PreferencesReset.Caregivers
            areSettingsReset -> PreferencesReset.Settings
            else -> PreferencesReset.None
        }
    }

    /** Clears only the mark of the notice shown: the other file's notice comes next. */
    suspend fun acknowledge(shown: PreferencesReset) {
        val store = when (shown) {
            PreferencesReset.None -> return
            PreferencesReset.Settings -> settings
            PreferencesReset.Caregivers -> caregivers
        }
        store.edit { it.remove(PREFERENCES_RESET) }
    }

    // A failed read must not end the flow: ended, it would hide this file's notice for good.
    private fun DataStore<Preferences>.isReset(): Flow<Boolean> = data
        .map { it[PREFERENCES_RESET] == true }
        .retryWhen { cause, attempt ->
            if (cause !is IOException) return@retryWhen false
            if (attempt == 0L) Log.e(TAG, "Preferences could not be read to look for a reset, retrying", cause)
            emit(false)
            delay(READ_RETRY_DELAY_MS)
            true
        }
}
