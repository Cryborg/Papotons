package com.wobblebot.papotons.data.speech

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.wobblebot.papotons.data.PREFERENCES_READ_RETRY_DELAY_MS
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "OnlineQuestionsStore"
private val ONLINE_QUESTIONS = booleanPreferencesKey("online_questions")

/**
 * Whether questions may be said by the engine's online voice, which sends them to its publisher.
 * Off until an adult turns it on. A setting of the device, for every user: not in the `.obz` export.
 */
@Singleton
class OnlineQuestionsStore @Inject constructor(private val preferences: DataStore<Preferences>) {
    // While the file cannot be read, nothing leaves the device.
    val isEnabled: Flow<Boolean> = preferences.data
        .map { it[ONLINE_QUESTIONS] == true }
        .retryWhen { cause, attempt ->
            if (cause !is IOException) return@retryWhen false
            if (attempt == 0L) Log.e(TAG, "Online questions setting could not be read, retrying", cause)
            emit(false)
            delay(PREFERENCES_READ_RETRY_DELAY_MS)
            true
        }
        .distinctUntilChanged()

    /** False when the setting could not be saved: the switch then shows what is still in force. */
    suspend fun setEnabled(isEnabled: Boolean): Boolean = try {
        preferences.edit { it[ONLINE_QUESTIONS] = isEnabled }
        true
    } catch (exception: IOException) {
        Log.e(TAG, "Online questions setting could not be saved", exception)
        false
    }
}
