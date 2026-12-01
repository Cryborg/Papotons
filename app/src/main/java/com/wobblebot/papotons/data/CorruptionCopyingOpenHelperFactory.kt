package com.wobblebot.papotons.data

import android.content.Context
import android.database.SQLException
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatatypeMismatchException
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "CorruptionCopying"

/** Ce que `SQLiteDatabase.deleteDatabase` efface avec la base (hors `-mj*`, transitoires). */
private val COMPANION_SUFFIXES = listOf("", "-wal", "-shm", "-journal")

/**
 * Le comportement par défaut d'`onCorruption` supprime la base abîmée, et avec elle les grilles de
 * l'utilisateur. Cette fabrique en garde d'abord une copie dans `files/corrupted-databases/`
 * (invariant 4), puis laisse la suppression se faire : sans elle, l'appli planterait à chaque
 * ouverture. Ne sert que tant que Room passe par un `SupportSQLiteOpenHelper` : un `SQLiteDriver`
 * l'ignorerait, et les drivers n'ont pas d'`onCorruption`. `allowDataLossOnRecovery` est forcé à
 * faux : vrai, le helper supprimerait la base sans passer par `onCorruption`, donc sans copie.
 *
 * Une corruption vue en cours d'usage (base ouverte) perd l'instance de Room : sa seule connexion
 * est fermée, Room ne la rouvre jamais. [isLost] le dit dès l'entrée, [isReplaced] puis
 * [onReplaced] une fois la copie tentée et les fichiers supprimés : c'est [PapotonsDatabases] qui
 * ouvre alors une instance neuve. Vue par `SQLiteDatabase.open` (base pas encore ouverte), Android
 * rouvre lui-même une base neuve dans la même instance, qui reste bonne. Vue par une requête de
 * Room pendant l'ouverture (`checkIdentity`), la base est ouverte : l'instance est remplacée, alors
 * que son helper rouvre aussi le fichier neuf ; deux instances visent ce même fichier, l'ancienne
 * n'est plus appelée.
 */
class CorruptionCopyingOpenHelperFactory(
    private val context: Context,
    private val onReplaced: () -> Unit = {},
    private val delegate: SupportSQLiteOpenHelper.Factory = FrameworkSQLiteOpenHelperFactory(),
) : SupportSQLiteOpenHelper.Factory {
    private val lost = AtomicBoolean(false)

    val isLost: Boolean get() = lost.get()

    @Volatile
    var isReplaced = false
        private set

    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper =
        delegate.create(
            SupportSQLiteOpenHelper.Configuration(
                context = configuration.context,
                name = configuration.name,
                callback = CorruptionCopyingCallback(configuration.callback),
                useNoBackupDirectory = configuration.useNoBackupDirectory,
                allowDataLossOnRecovery = false,
            )
        )

    /**
     * Délègue TOUT au callback de Room : son `onOpen` vérifie l'identité du schéma et démarre le
     * suivi des invalidations, sans lequel les `Flow` ne réémettraient plus après une écriture.
     * Classe abstraite, pas de délégation `by` : une méthode oubliée compilerait sans un mot.
     */
    private inner class CorruptionCopyingCallback(
        private val roomCallback: SupportSQLiteOpenHelper.Callback,
    ) : SupportSQLiteOpenHelper.Callback(roomCallback.version) {
        override fun onConfigure(db: SupportSQLiteDatabase) = roomCallback.onConfigure(db)

        override fun onCreate(db: SupportSQLiteDatabase) = roomCallback.onCreate(db)

        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
            try {
                roomCallback.onUpgrade(db, oldVersion, newVersion)
            } catch (exception: SQLException) {
                if (!isBrokenByData(exception)) throw exception
                startOver(db, oldVersion, newVersion, exception)
            }
        }

        /**
         * A damaged row breaking a constraint or a type while Room copies a table, or Room's foreign key
         * check (a bare SQLException): it would fail every opening. A full disk, a lock or an I/O error
         * may pass, the database stays. A corrupted page already went through onCorruption.
         */
        private fun isBrokenByData(exception: SQLException) = exception !is SQLiteException ||
            exception is SQLiteConstraintException || exception is SQLiteDatatypeMismatchException

        /**
         * Keeps a copy, offered for recovery like a corrupted database, then rebuilds an empty schema
         * in the upgrade's own transaction. Never empties a database it could not copy in full.
         */
        private fun startOver(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int, failure: SQLException) {
            val path = db.path
            if (!db.inTransaction() || path == null || !keepCopy(path)) throw failure
            Log.e(TAG, "Migration $oldVersion -> $newVersion failed, database copied and started over", failure)
            // Foreign keys checked at commit, when no table is left: the tables drop in any order.
            db.execSQL("PRAGMA defer_foreign_keys = ON")
            val tables = db.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite\\_%' ESCAPE '\\' AND name != 'android_metadata'").use { cursor ->
                buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            tables.forEach { table -> db.execSQL("DROP TABLE `$table`") }
            roomCallback.onCreate(db)
        }

        override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
            roomCallback.onDowngrade(db, oldVersion, newVersion)

        override fun onOpen(db: SupportSQLiteDatabase) = roomCallback.onOpen(db)

        override fun onCorruption(db: SupportSQLiteDatabase) {
            // Plusieurs connexions lisent en parallèle (WAL) : deux requêtes peuvent buter sur la
            // même page, et une requête en vol arriver après la fermeture. Seule la première copie
            // et supprime : une suivante, une fois l'instance neuve ouverte au même chemin,
            // supprimerait SON fichier.
            // `isOpen` AVANT `lost` : le premier pose `lost` avant que la base ne se ferme, donc qui la
            // voit fermée voit aussi `lost`. Lu dans l'autre ordre, un appel suspendu entre les deux
            // passerait pour une corruption à l'ouverture et supprimerait le fichier.
            val isInUse = db.isOpen
            // Avant tout : les flux de cette instance qui échouent pendant la copie sont ceux d'une base perdue.
            if (lost.get() || (isInUse && !lost.compareAndSet(false, true))) {
                Log.w(TAG, "Corruption seen again on a database already lost, ignored")
                return
            }
            val path = db.path
            // Supprimée quoi qu'il arrive à la copie : gardée, la base ferait planter chaque ouverture.
            try {
                if (path == null) Log.e(TAG, "Corrupted database without path, nothing copied") else keepCopy(path)
            } catch (exception: RuntimeException) {
                Log.e(TAG, "Corrupted database copy failed unexpectedly", exception)
            } finally {
                try {
                    roomCallback.onCorruption(db)
                } finally {
                    if (isInUse) markReplaced(path)
                }
            }
        }

        /**
         * Seulement les fichiers partis, journal compris : une instance neuve rouvrirait sinon la
         * base abîmée (ou rejouerait son `-wal`). Le drapeau AVANT le compteur : un flux qui suit le
         * compteur doit trouver l'instance neuve, jamais l'ancienne.
         */
        private fun markReplaced(path: String?) {
            val remaining = path?.let { COMPANION_SUFFIXES.map { suffix -> File(path + suffix) }.filter(File::exists) }.orEmpty()
            if (remaining.isNotEmpty()) {
                Log.e(TAG, "Corrupted database files still there after deletion, instance left lost: $remaining")
                return
            }
            Log.e(TAG, "Database lost in use, replaced by a new empty one")
            // Côte à côte : entre les deux, une instance neuve peut s'ouvrir sans que le compteur l'ait dit.
            isReplaced = true
            onReplaced()
        }
    }

    /**
     * Copie au mieux, fichier par fichier : un échec est journalisé et la suppression a lieu quand
     * même. Sans son `-wal`, une base principale garde ce qui y avait déjà été reporté, pas les
     * dernières écritures : c'est toujours mieux que rien. Une corruption détectée en cours d'usage
     * copie des fichiers ouverts, donc peut-être incohérents. Vrai quand chaque fichier est copié.
     */
    private fun keepCopy(databasePath: String): Boolean {
        val copies = CorruptedDatabaseCopies(context.filesDir)
        // Le numéro, pas l'heure : une horloge qui recule (batterie vidée) ne doit pas faire passer
        // une copie neuve pour la première. Le suffixe départage deux corruptions simultanées.
        val suffix = UUID.randomUUID()
        val target = File(copies.directory, copies.nextName(suffix.toString()))
        // Copiée sous un nom provisoire puis renommée : une copie interrompue (processus tué) ne
        // prend jamais la place de la première.
        val pending = File(copies.directory, "$PENDING_COPY_PREFIX$suffix")
        val sources = COMPANION_SUFFIXES.map { File(databasePath + it) }.filter { it.isFile }
        if (sources.isEmpty()) {
            Log.e(TAG, "Corrupted database $databasePath: no file found to copy")
            return false
        }
        val copied = sources.filter { source -> copyOrDropPartial(source, File(pending, source.name)) }
        // Sans la base, un journal seul ne se relit pas : gardé, il évincerait une vraie copie à l'élagage.
        if (File(databasePath) !in copied || !pending.renameTo(target)) {
            Log.e(TAG, "Corrupted database $databasePath: no copy kept (${copied.size} of ${sources.size} files copied)")
            if (pending.exists() && !pending.deleteRecursively()) Log.w(TAG, "Pending copy $pending could not be deleted")
            return false
        }
        Log.e(TAG, "Corrupted database $databasePath: ${copied.size} of ${sources.size} files kept in $target")
        copies.prune()
        return copied.size == sources.size
    }

    /** Vrai quand [destination] est une copie complète ; un fichier tronqué est supprimé. */
    private fun copyOrDropPartial(source: File, destination: File): Boolean = try {
        source.copyTo(destination)
        true
    } catch (exception: IOException) {
        Log.e(TAG, "Could not copy $source to $destination", exception)
        if (destination.exists() && !destination.delete()) Log.w(TAG, "Partial file $destination could not be deleted")
        false
    } catch (exception: SecurityException) {
        Log.e(TAG, "Could not copy $source to $destination", exception)
        false
    }

}
