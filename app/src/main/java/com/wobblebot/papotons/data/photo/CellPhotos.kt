package com.wobblebot.papotons.data.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.wobblebot.papotons.data.markUnreadableUnlessReplaced
import com.wobblebot.papotons.data.plusEvictingOldest
import com.wobblebot.papotons.data.syncDirectory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "CellPhotos"
/** Dossier de `files/` des photos validées, `<uuid>.jpg`. */
const val CELL_PHOTOS_DIRECTORY = "photos"

/** Le seul nom qu'une photo validée peut porter (`<uuid>.jpg`, comme [CellPhotos.prepare] l'écrit). */
val CELL_PHOTO_NAME = Regex("""[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}""" + Regex.escape(EXTENSION))
private const val PENDING_DIRECTORY = "photos-pending"

/**
 * A restore's temporary file, never under a name [CellPhotos.ensureLoaded] reads: a cell asking
 * meanwhile would show a photo that the restore then drops without decoding it again.
 */
private const val RESTORING_PREFIX = ".restoring-"
private const val CAMERA_DIRECTORY = "camera"
private const val CAMERA_FILE = "capture.jpg"
private const val EXTENSION = ".jpg"

/** Côté de la photo gardée : carrée, environ 40 Ko en JPEG (la sauvegarde Android plafonne à 25 Mo). */
private const val STORED_SIDE_PX = 480
private const val JPEG_QUALITY = 80

/** Divise le côté gardé à l'affichage (240 px) : une case ou un mot de la phrase n'en demandent pas plus. */
private const val DISPLAY_SAMPLE_SIZE = 2

/**
 * Ce que l'édition demande aux photos. Couture de test : le ViewModel se teste sur la JVM.
 * Les noms sont uniques (`<uuid>.jpg`) : une photo n'appartient qu'à une case.
 */
interface PhotoStore {
    /** Une photo prête mais pas encore validée (aperçu possible), ou `null` si l'image est inutilisable. */
    suspend fun prepare(source: Uri): String?

    /** Valide une photo préparée. Idempotent : déjà validée, c'est un succès. */
    suspend fun commit(name: String): Boolean

    /** Efface la photo, préparée ou validée. Une photo retirée est vraiment retirée (vie privée). */
    suspend fun delete(name: String)

    /** Le fichier où l'appli photo du système écrit, exposé par le `FileProvider`, vidé d'avance. */
    fun freshCameraCapture(): Uri

    fun discardCameraCapture()
}

/**
 * Les photos des cases : copiées dans l'appli (jamais visées par leur adresse d'origine, qui
 * disparaîtrait avec la galerie), recadrées en carré, réduites, orientées. L'appli ne les envoie
 * nulle part (invariant 1) : seules les emportent la sauvegarde Android, un fichier `.obz`
 * rangé par l'adulte et une grille qu'il partage ou imprime. Les journaux ne disent ni leur nom ni leur adresse d'origine.
 */
@Singleton
class CellPhotos @Inject constructor(@ApplicationContext private val context: Context) : PhotoStore {
    private val photosDirectory = File(context.filesDir, CELL_PHOTOS_DIRECTORY)
    // Hors sauvegarde, sur la partition des photos : le déplacement à la validation est un simple renommage.
    private val pendingDirectory = File(context.noBackupFilesDir, PENDING_DIRECTORY)
    private val cameraFile = File(File(context.cacheDir, CAMERA_DIRECTORY), CAMERA_FILE)
    private var images by mutableStateOf<Map<String, ImageBitmap>>(emptyMap())
    private val mutex = Mutex()
    private val missingReported: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Illisibles pour de bon : on ne les redécode pas à chaque affichage. */
    private val unreadable: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /**
     * Asked for by a cell and not shown yet. The cell's effect never asks again, so a restore that
     * writes it decodes it. Added before the file is read: a restore landing meanwhile still sees it.
     */
    private val awaited: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** `null` tant que la photo n'est pas décodée, ou si elle est absente. */
    fun image(name: String): ImageBitmap? = images[name]

    /** Décode à la demande la photo qu'une case affiche (validée, ou préparée pour l'aperçu). */
    suspend fun ensureLoaded(name: String) {
        if (name in unreadable) return
        if (images.containsKey(name)) return
        awaited.add(name)
        val image = withContext(Dispatchers.IO) {
            // La préparée d'abord : `commit` la renomme vers les validées, et lue dans l'autre ordre, un
            // renommage entre les deux tests la ferait passer pour absente, sans nouvel essai.
            val file = listOf(File(pendingDirectory, name), File(photosDirectory, name)).firstOrNull { it.isFile }
            if (file == null) {
                if (missingReported.add(name)) Log.w(TAG, "A cell photo is missing")
                null
            } else {
                // Unreadable: reported once, not decoded again on every display. A missing file may only
                // be passing (rename in progress): it is tried again.
                // A file renamed away (committed) or replaced (a restore writes the good photo over it)
                // during the decode is not unreadable.
                // Without memory, the cell goes without its photo this time, not marked unreadable.
                val modifiedAt = file.lastModified()
                val decoded = try {
                    decodeForDisplay(file)
                } catch (error: OutOfMemoryError) {
                    Log.w(TAG, "No memory to decode a cell photo")
                    return@withContext null
                }
                if (decoded == null && unreadable.markUnreadableUnlessReplaced(name, file, modifiedAt)) Log.w(TAG, "A cell photo is unreadable")
                decoded
            }
        } ?: return
        // Environ 115 Ko par photo décodée : le cache est borné.
        mutex.withLock { images = images.plusEvictingOldest(name, image) }
        awaited.remove(name)
    }

    /** Au démarrage : les photos préparées et jamais validées, et la prise de vue, ne servent plus. */
    suspend fun cleanUp() = withContext(Dispatchers.IO) {
        pendingDirectory.listFiles().orEmpty().forEach { it.delete() }
        cameraFile.delete()
    }

    // IO : le ContentResolver peut lire une image hébergée en ligne et bloquer longtemps.
    override suspend fun prepare(source: Uri): String? = withContext(Dispatchers.IO) {
        val name = "${UUID.randomUUID()}$EXTENSION"
        val target = File(pendingDirectory, name)
        try {
            val square = readSquare { context.contentResolver.openInputStream(source) } ?: return@withContext null
            if (writeJpeg(square, target)) name else reportImportFailure(IOException("compression failed"), target)
        } catch (exception: IOException) {
            reportImportFailure(exception, target)
        } catch (exception: RuntimeException) {
            // SecurityException (accès retiré), IllegalArgumentException, ou un EXIF malformé.
            reportImportFailure(exception, target)
        } catch (error: OutOfMemoryError) {
            reportImportFailure(error, target)
        }
    }

    /** Le seul format d'une photo gardée : JPEG à [JPEG_QUALITY], synchronisé sur le disque. */
    private fun writeJpeg(square: Bitmap, target: File): Boolean {
        pendingDirectory.mkdirs()
        return FileOutputStream(target).use { output ->
            square.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output).also { output.fd.sync() }
        }
    }

    /**
     * A photo from a backup, re-encoded like a chosen photo (480 px, JPEG: no giant metadata, no
     * hostile image) and committed under its [name] (already checked). [open] returns a fresh stream
     * on each call. False if the image is unreadable; a failed write (disk full) throws an
     * [IOException]: the photo is not at fault. Not decoded, unless a cell already shown waits for it.
     */
    suspend fun restore(name: String, open: () -> InputStream?): Boolean = writeRestored(name, open).also { isRestored ->
        // After the write is settled: a display decode never changes the restore's outcome.
        if (isRestored && awaited.remove(name)) ensureLoaded(name)
    }

    private suspend fun writeRestored(name: String, open: () -> InputStream?): Boolean = withContext(Dispatchers.IO) {
        val pending = File(pendingDirectory, "$RESTORING_PREFIX$name")
        try {
            val square = try {
                readSquare(open)
            } catch (exception: IOException) {
                // A read error is the archive's photo, not the device: the cell comes back without it.
                reportImportFailure(exception, pending)
                null
            }
            if (square == null) return@withContext false
            photosDirectory.mkdirs()
            if (!writeJpeg(square, pending)) throw IOException("Restored photo not written")
            // An earlier version must not hide this one. The decoded one goes before the new file takes
            // the name (a cell decoding it from then on keeps what it shows); the unreadable mark after
            // (a cell still decoding the old file would mark it again).
            mutex.withLock { images = images - name }
            if (!pending.renameTo(File(photosDirectory, name))) throw IOException("Restored photo not renamed into place")
            syncDirectory(photosDirectory, TAG)
            unreadable.remove(name)
            missingReported.remove(name)
            true
        } catch (exception: IOException) {
            reportImportFailure(exception, pending)
            throw exception
        } catch (exception: RuntimeException) {
            reportImportFailure(exception, pending)
            false
        } catch (error: OutOfMemoryError) {
            reportImportFailure(error, pending)
            false
        }
    }

    override suspend fun commit(name: String): Boolean = withContext(Dispatchers.IO) {
        val target = File(photosDirectory, name)
        if (target.isFile) return@withContext true
        photosDirectory.mkdirs()
        val isMoved = File(pendingDirectory, name).renameTo(target)
        if (isMoved) syncDirectory(photosDirectory, TAG) else Log.e(TAG, "A prepared photo could not be committed")
        isMoved
    }

    override suspend fun delete(name: String) {
        withContext(Dispatchers.IO) {
            for (file in listOf(File(pendingDirectory, name), File(photosDirectory, name))) {
                if (file.exists() && !file.delete()) Log.w(TAG, "A photo could not be deleted")
            }
        }
        mutex.withLock { images = images - name }
    }

    override fun freshCameraCapture(): Uri {
        cameraFile.parentFile?.mkdirs()
        // Certaines applis photo rendent « OK » sans écrire : jamais la photo d'avant.
        cameraFile.delete()
        return FileProvider.getUriForFile(context, fileProviderAuthority(context), cameraFile)
    }

    override fun discardCameraCapture() {
        cameraFile.delete()
    }

    /**
     * Dimensions d'abord (une photo de 12 Mpx ne se décode pas en entier), sous-échantillonnage,
     * orientation EXIF (que `BitmapFactory` n'applique jamais), recadrage carré au centre, fond
     * blanc sous une image transparente, réduction à [STORED_SIDE_PX].
     */
    private fun readSquare(open: () -> InputStream?): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // inJustDecodeBounds : decodeStream rend toujours null, seules les dimensions comptent.
        val boundsStream = open() ?: return unreadable("no stream")
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
        val smallestSide = minOf(bounds.outWidth, bounds.outHeight)
        if (smallestSide <= 0) return unreadable("not an image")
        var sampleSize = 1
        while (smallestSide / (sampleSize * 2) >= STORED_SIDE_PX) sampleSize *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = open()?.use { BitmapFactory.decodeStream(it, null, options) } ?: return unreadable("not decodable")
        val orientation = open()?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL
        val oriented = oriented(decoded, orientation)
        val side = minOf(oriented.width, oriented.height)
        val cropped = Bitmap.createBitmap(oriented, (oriented.width - side) / 2, (oriented.height - side) / 2, side, side)
        val scaled = Bitmap.createScaledBitmap(cropped, STORED_SIDE_PX, STORED_SIDE_PX, true)
        val square = Bitmap.createBitmap(STORED_SIDE_PX, STORED_SIDE_PX, Bitmap.Config.ARGB_8888)
        Canvas(square).apply {
            drawColor(Color.WHITE)
            drawBitmap(scaled, 0f, 0f, null)
        }
        return square
    }

    private fun unreadable(reason: String): Bitmap? {
        Log.w(TAG, "Photo import refused: $reason")
        return null
    }

    /**
     * What a cell would show, by the same full decode: a body the decoder refuses behind readable
     * dimensions is not displayable (a truncated file still is, its missing rows filled in).
     * Without the memory to check, it is not: a restore then rewrites it from the archive, and a
     * failed rewrite leaves the device copy untouched.
     */
    internal fun isDisplayable(name: String): Boolean = try {
        decodeForDisplay(File(photosDirectory, name)) != null
    } catch (error: OutOfMemoryError) {
        false
    }

    private fun decodeForDisplay(file: File): ImageBitmap? = try {
        val options = BitmapFactory.Options().apply {
            inSampleSize = DISPLAY_SAMPLE_SIZE
            // JPEG sans transparence : deux fois moins de mémoire qu'en ARGB.
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
    } catch (exception: RuntimeException) {
        Log.w(TAG, "A cell photo could not be decoded: ${exception.javaClass.simpleName}")
        null
    }

    /**
     * La classe de l'erreur seulement : son message contient souvent le nom de la photo (« IMG_Mamie »).
     * Un fichier à moitié écrit est effacé tout de suite : une photo d'enfant ne reste pas en clair.
     */
    private fun reportImportFailure(throwable: Throwable, partial: File): String? {
        Log.e(TAG, "Photo import failed: ${throwable.javaClass.simpleName}")
        partial.delete()
        return null
    }
}

/** Le `FileProvider` de l'appli (manifeste : `${applicationId}.photos`) : prise de vue et grille partagée. */
fun fileProviderAuthority(context: Context): String = "${context.packageName}.photos"

/** Orientation EXIF appliquée, miroirs compris. */
internal fun oriented(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.setRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.setRotate(-90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
        else -> return bitmap
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}
