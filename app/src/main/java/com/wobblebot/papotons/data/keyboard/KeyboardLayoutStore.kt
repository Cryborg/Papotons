package com.wobblebot.papotons.data.keyboard

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.wobblebot.papotons.data.PREFERENCES_READ_RETRY_DELAY_MS
import com.wobblebot.papotons.domain.KeyboardLayout
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "KeyboardLayoutStore"

private fun layoutKey(profileId: Long) = stringPreferencesKey("keyboard_layout_$profileId")

/**
 * The keyboard layout each user last switched to. A preference, not a board: kept by Android's
 * backup with the other settings, not in the `.obz` export.
 */
@Singleton
class KeyboardLayoutStore @Inject constructor(private val preferences: DataStore<Preferences>) {
    // A failed read must not end the flow, nor keep the child from typing: the default layout meanwhile.
    fun layout(profileId: Long): Flow<KeyboardLayout> = preferences.data
        .map { KeyboardLayout.fromStoredName(it[layoutKey(profileId)]) }
        .retryWhen { cause, attempt ->
            if (cause !is IOException) return@retryWhen false
            if (attempt == 0L) Log.e(TAG, "Keyboard layout could not be read, retrying", cause)
            emit(KeyboardLayout.DEFAULT)
            delay(PREFERENCES_READ_RETRY_DELAY_MS)
            true
        }
        .distinctUntilChanged()

    /** A failed write is logged and changes nothing: the keyboard shows the layout it had. */
    suspend fun setLayout(profileId: Long, layout: KeyboardLayout) {
        try {
            preferences.edit { it[layoutKey(profileId)] = layout.name }
        } catch (exception: IOException) {
            Log.e(TAG, "Keyboard layout could not be saved", exception)
        }
    }
}
