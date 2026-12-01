package com.wobblebot.papotons.apps

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import com.wobblebot.papotons.data.PREFERENCES_READ_RETRY_DELAY_MS
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "AppUsageStore"

private const val USED_KEY_PREFIX = "app_used_ms_"

private val USAGE_DAY = longPreferencesKey("app_usage_day")

private fun usedKeyPrefix(profileId: Long) = "$USED_KEY_PREFIX${profileId}_"

private fun usedKey(profileId: Long, packageName: String) = longPreferencesKey(usedKeyPrefix(profileId) + packageName)

/** One app opened by one user on one day (`LocalDate.toEpochDay`). */
@Immutable
data class AppLaunch(val profileId: Long, val packageName: String, val day: Long)

/** The time each app of one user has used on [day]; an app absent from [usedMsByPackage] has used none. */
@Immutable
data class AppUsage(val day: Long? = null, val usedMsByPackage: ImmutableMap<String, Long> = persistentMapOf()) {
    /** Another day counts nothing: the time comes back at midnight. */
    fun usedMs(packageName: String, today: Long): Long = if (day == today) usedMsByPackage[packageName] ?: 0 else 0
}

/**
 * The time spent today in each child's app. A preference, not a board: it lasts a day, and the
 * `.obz` export does not carry it. Only today's counts are kept: a new day erases the others.
 */
@Singleton
class AppUsageStore @Inject constructor(private val preferences: DataStore<Preferences>) {
    // A failed read must not end the flow, nor keep the child from their apps: no time used meanwhile.
    fun usage(profileId: Long): Flow<AppUsage> = preferences.data
        .map { stored ->
            val prefix = usedKeyPrefix(profileId)
            val usedMs = stored.asMap().entries
                .filter { (key, _) -> key.name.startsWith(prefix) }
                .mapNotNull { (key, value) -> (value as? Long)?.let { key.name.removePrefix(prefix) to it } }
                .toMap()
                .toImmutableMap()
            AppUsage(stored[USAGE_DAY], usedMs)
        }
        .retryWhen { cause, attempt ->
            if (cause !is IOException) return@retryWhen false
            if (attempt == 0L) Log.e(TAG, "App usage could not be read, retrying", cause)
            emit(AppUsage())
            delay(PREFERENCES_READ_RETRY_DELAY_MS)
            true
        }
        .distinctUntilChanged()

    /**
     * Counts [durationMs] as used before the app opens: if Papotons dies meanwhile, the child loses
     * at worst the rest of the day. False when the write failed: nothing was counted, nothing is to
     * give back.
     */
    suspend fun reserve(launch: AppLaunch, durationMs: Long): Boolean =
        try {
            preferences.edit { stored ->
                if (stored[USAGE_DAY] != launch.day) {
                    stored.asMap().keys.filter { it.name.startsWith(USED_KEY_PREFIX) }.forEach { stored.remove(it) }
                    stored[USAGE_DAY] = launch.day
                }
                val key = usedKey(launch.profileId, launch.packageName)
                stored[key] = (stored[key] ?: 0) + durationMs
            }
            true
        } catch (exception: IOException) {
            // Neither the app nor the user in the log: they are the user's choices.
            Log.e(TAG, "App time could not be reserved: this launch is not counted", exception)
            false
        }

    /** Gives back the [unusedMs] of a launch stopped early; nothing once its day is over. */
    suspend fun refund(launch: AppLaunch, unusedMs: Long) {
        try {
            preferences.edit { stored ->
                if (stored[USAGE_DAY] != launch.day) {
                    Log.i(TAG, "App time not given back: the day has changed")
                    return@edit
                }
                val key = usedKey(launch.profileId, launch.packageName)
                stored[key] = ((stored[key] ?: 0) - unusedMs).coerceAtLeast(0)
            }
        } catch (exception: IOException) {
            Log.e(TAG, "Unused app time could not be given back", exception)
        }
    }
}
