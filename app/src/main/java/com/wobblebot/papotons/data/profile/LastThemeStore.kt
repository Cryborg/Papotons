package com.wobblebot.papotons.data.profile

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.wobblebot.papotons.domain.ThemeChoice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "LastThemeStore"
private val LAST_THEME = stringPreferencesKey("last_theme")

/** Long enough for a preferences file, short enough to keep the launch splash from lingering. */
internal const val LAST_THEME_READ_TIMEOUT_MS = 500L

/**
 * The theme of the last user opened, shown at launch until the open user is read from the base. A
 * preference of the device, not a user's data: not in the `.obz` export.
 */
@Singleton
class LastThemeStore @Inject constructor(private val preferences: DataStore<Preferences>) {
    /** Never throws nor waits past [LAST_THEME_READ_TIMEOUT_MS]. `null`: none retained, or not readable in time. */
    suspend fun read(): ThemeChoice? {
        val read = try {
            withTimeoutOrNull(LAST_THEME_READ_TIMEOUT_MS) { preferences.data.first() }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            // Any failure, not only I/O: the launch splash waits on this read.
            Log.w(TAG, "Last theme could not be read", exception)
            return null
        }
        if (read == null) Log.w(TAG, "Last theme not read within $LAST_THEME_READ_TIMEOUT_MS ms")
        return read?.get(LAST_THEME)?.let(ThemeChoice::fromStored)
    }

    /** A failed write is logged and changes nothing: at worst, the previous theme flashes at the next launch. */
    suspend fun write(theme: ThemeChoice) {
        try {
            preferences.edit { it[LAST_THEME] = theme.storedValue }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.e(TAG, "Last theme could not be saved", exception)
        }
    }
}
