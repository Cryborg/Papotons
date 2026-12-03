package com.wobblebot.papotons.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.wobblebot.papotons.data.board.BoardDao
import com.wobblebot.papotons.data.board.BoardEntity
import com.wobblebot.papotons.data.board.CellEntity
import com.wobblebot.papotons.data.board.Migration4To5
import com.wobblebot.papotons.data.board.Migration9To10
import com.wobblebot.papotons.R
import com.wobblebot.papotons.data.history.SentenceHistoryEntity
import com.wobblebot.papotons.data.history.SentenceHistoryWordEntity
import com.wobblebot.papotons.data.profile.Migration3To4
import com.wobblebot.papotons.data.profile.ProfileAppEntity
import com.wobblebot.papotons.data.profile.ProfileEntity

/**
 * Toute montée de [version] passe par une migration qui garde les grilles (invariant 4) :
 * jamais de `fallbackToDestructiveMigration`. Le schéma de chaque version est exporté
 * dans `app/schemas/` et versionné.
 */
@Database(
    entities = [
        ProfileEntity::class,
        BoardEntity::class,
        CellEntity::class,
        ProfileAppEntity::class,
        SentenceHistoryEntity::class,
        SentenceHistoryWordEntity::class,
    ],
    version = 12,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10, spec = Migration9To10::class),
        AutoMigration(from = 10, to = 11),
        AutoMigration(from = 11, to = 12),
    ],
)
abstract class PapotonsDatabase : RoomDatabase() {
    abstract fun boardDao(): BoardDao

    companion object {
        const val NAME = "papotons.db"
    }
}

/**
 * La seule façon d'ouvrir la base, partagée par l'appli ([PapotonsDatabases]) et ses tests
 * instrumentés : la copie de secours d'une base corrompue ([CorruptionCopyingOpenHelperFactory])
 * ne peut pas être oubliée.
 */
fun buildDatabase(
    context: Context,
    name: String,
    factory: CorruptionCopyingOpenHelperFactory = CorruptionCopyingOpenHelperFactory(context),
    journalMode: RoomDatabase.JournalMode = RoomDatabase.JournalMode.AUTOMATIC,
): PapotonsDatabase =
    Room.databaseBuilder(context, PapotonsDatabase::class.java, name)
        .openHelperFactory(factory)
        .setJournalMode(journalMode)
        .addMigrations(migration3To4(context), Migration4To5)
        .build()

/** Partagée avec MigrationTest : le nom du premier utilisateur vient des ressources. */
fun migration3To4(context: Context) = Migration3To4(context.getString(R.string.profile_default_name))
