package com.wobblebot.papotons.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.io.IOException
import javax.inject.Singleton

private const val TAG = "PreferencesModule"
private const val FILE_NAME = "settings"
private const val CORRUPTED_COPY_SUFFIX = ".corrupted"
private const val PARTIAL_COPY_SUFFIX = ".partial"

/** Between two reads of a preferences file that could not be read (disk busy or full). */
const val PREFERENCES_READ_RETRY_DELAY_MS = 10_000L

/** Set on preferences restarted from an unreadable file or caregiver list, until an adult has acknowledged it. */
val PREFERENCES_RESET = booleanPreferencesKey("preferences_reset")

/**
 * Préférences de l'appli, sauvegardées avec la base par la sauvegarde Android (voir
 * `res/xml/data_extraction_rules.xml`). Un seul DataStore par fichier dans tout le processus.
 */
@Module
@InstallIn(SingletonComponent::class)
object PreferencesModule {
    @Provides
    @Singleton
    fun preferences(@ApplicationContext context: Context): DataStore<Preferences> =
        createPreferences { context.preferencesDataStoreFile(FILE_NAME) }
}

/** Partagée avec les tests, qui vérifient le sort d'un fichier corrompu. */
fun createPreferences(produceFile: () -> File): DataStore<Preferences> =
    PreferenceDataStoreFactory.create(
        // An unreadable file costs the settings, never the app: it starts over empty, marked so the
        // Settings say so, and its last unreadable version is kept next to it.
        corruptionHandler = ReplaceFileCorruptionHandler { exception ->
            Log.e(TAG, "Preferences file corrupted, starting from empty preferences", exception)
            keepCorruptedCopy(produceFile())
            mutablePreferencesOf(PREFERENCES_RESET to true)
        },
        produceFile = produceFile,
    )

// Copied then renamed: a copy cut short by a full disk never replaces the previous one.
private fun keepCorruptedCopy(file: File) {
    val partial = File(file.path + PARTIAL_COPY_SUFFIX)
    try {
        file.copyTo(partial, overwrite = true)
        if (!partial.renameTo(File(file.path + CORRUPTED_COPY_SUFFIX))) throw IOException("Copy of the corrupted preferences file could not be renamed")
    } catch (exception: IOException) {
        Log.e(TAG, "Corrupted preferences file could not be copied", exception)
        partial.delete()
    }
}
