package com.ropa.cleanfotos.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.database.Cursor
import android.net.Uri
import android.os.CancellationSignal
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns as Columns
import com.ropa.cleanfotos.Photo
import com.ropa.cleanfotos.REVIEW_PATH
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

class MediaLibrary(context: Context) {
    private val resolver = context.contentResolver

    suspend fun read(): List<Photo> = withContext(Dispatchers.IO) {
        // Orden estable: a igual fecha de captura se conserva el ID descendente del cursor.
        query().apply { sortByDescending { it.taken } }
    }

    suspend fun prepareTrash(photos: List<Photo>): IntentSender? = withContext(Dispatchers.IO) {
        val uris = validate(photos) ?: return@withContext null
        ensureActive()
        MediaStore.createTrashRequest(resolver, uris, true).intentSender
    }

    suspend fun prepareMove(photos: List<Photo>): IntentSender? = withContext(Dispatchers.IO) {
        val uris = validateMove(photos) ?: return@withContext null
        ensureActive()
        MediaStore.createWriteRequest(resolver, uris).intentSender
    }

    /** The grant covers specific URIs. Repeat the preflight after the system dialog. */
    suspend fun moveApproved(photos: List<Photo>): Set<String> = withContext(Dispatchers.IO) {
        val uris = validateMove(photos) ?: return@withContext emptySet()
        val moved = mutableSetOf<String>()
        photos.forEachIndexed { index, photo ->
            ensureActive()
            try {
                if (moveAndVerify(uris[index], photo)) moved.add(photo.key)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // An individual grant or provider update may fail. Keep that decision pending.
            }
        }
        moved
    }

    private suspend fun validate(photos: List<Photo>): List<Uri>? {
        if (photos.size !in 1..MAX_TRASH_BATCH || photos.any { it.favorite }) return null
        val expected = photos.associateBy { it.uri }
        if (expected.size != photos.size) return null
        val uris = photos.map { Uri.parse(it.uri) }
        val ids = uris.map { it.lastPathSegment?.toLongOrNull() ?: return null }
        val current = query(ids).associateBy { it.uri }
        // Comparamos toda la ficha por si cambió el archivo o se reutilizó su ID.
        return uris.takeIf { current == expected }
    }

    private suspend fun validateMove(photos: List<Photo>): List<Uri>? {
        val uris = validate(photos) ?: return null
        val volume = MediaStore.getVolumeName(uris.first())
        if (uris.any { MediaStore.getVolumeName(it) != volume }) return null
        val names = sortedSetOf(String.CASE_INSENSITIVE_ORDER)
        for (photo in photos) {
            if (photo.relativePath.isBlank() || photo.inReviewFolder || !names.add(photo.name)) return null
        }
        // Check the real destination volume, including names outside the visible images query.
        val cursor = resolver.query(
            MediaStore.Files.getContentUri(volume),
            arrayOf(Columns.DISPLAY_NAME),
            "${Columns.RELATIVE_PATH} = ?",
            arrayOf(REVIEW_PATH),
            null,
        ) ?: return null
        cursor.use {
            while (it.moveToNext()) {
                if (!it.isNull(0) && it.getString(0) in names) return null
            }
        }
        return uris
    }

    private suspend fun moveAndVerify(uri: Uri, photo: Photo): Boolean {
        // The last item may have changed while the earlier ones were moving.
        val where = "${Columns.GENERATION_MODIFIED} = ? AND ${Columns.RELATIVE_PATH} = ? " +
            "AND ${Columns.DISPLAY_NAME} = ? AND ${Columns.IS_FAVORITE} = 0 AND $VALID_IMAGE"
        val changed = resolver.update(
            uri,
            ContentValues(1).apply { put(Columns.RELATIVE_PATH, REVIEW_PATH) },
            where,
            arrayOf(photo.generation.toString(), photo.relativePath, photo.name),
        )
        if (changed != 1) return false
        val moved = query(listOf(ContentUris.parseId(uri))).singleOrNull { it.uri == photo.uri }
            ?: return false
        return moved.inReviewFolder && moved.size == photo.size && moved.name == photo.name
    }

    private suspend fun query(ids: List<Long>? = null): MutableList<Photo> =
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            val selection = if (ids == null) VALID_IMAGE else {
                val placeholders = ids.joinToString(",") { "?" }
                "$VALID_IMAGE AND ${Columns._ID} IN ($placeholders)"
            }
            continuation.resumeWith(runCatching {
                val cursor = resolver.query(
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
                    PROJECTION,
                    selection,
                    ids?.map { it.toString() }?.toTypedArray(),
                    "${Columns._ID} DESC",
                    signal,
                ) ?: throw IOException("MediaStore no respondió a la consulta de fotos.")
                cursor.use { it.readPhotos(continuation.context) }
            })
        }

    private fun Cursor.readPhotos(context: CoroutineContext): MutableList<Photo> {
        val idIndex = getColumnIndexOrThrow(Columns._ID)
        val volumeIndex = getColumnIndexOrThrow(Columns.VOLUME_NAME)
        val addedIndex = getColumnIndexOrThrow(Columns.DATE_ADDED)
        val modifiedIndex = getColumnIndexOrThrow(Columns.DATE_MODIFIED)
        val takenIndex = getColumnIndexOrThrow(Columns.DATE_TAKEN)
        val sizeIndex = getColumnIndexOrThrow(Columns.SIZE)
        val albumIndex = getColumnIndexOrThrow(Columns.BUCKET_DISPLAY_NAME)
        val nameIndex = getColumnIndexOrThrow(Columns.DISPLAY_NAME)
        val favoriteIndex = getColumnIndexOrThrow(Columns.IS_FAVORITE)
        val generationIndex = getColumnIndexOrThrow(Columns.GENERATION_MODIFIED)
        val pathIndex = getColumnIndexOrThrow(Columns.RELATIVE_PATH)
        val photos = ArrayList<Photo>(count)
        val collections = mutableMapOf<String, Uri>()
        while (moveToNext()) {
            context.ensureActive()
            val id = getLong(idIndex)
            val volume = getString(volumeIndex)
            val name = getString(nameIndex)
            if (id <= 0 || volume.isNullOrBlank() || name.isNullOrBlank()) continue
            // La lectura unifica almacenamiento interno y SD. Para la papelera usamos el volumen real.
            val collection = collections.getOrPut(volume) { MediaStore.Images.Media.getContentUri(volume) }
            val added = getLong(addedIndex)
            photos += Photo(
                uri = ContentUris.withAppendedId(collection, id).toString(),
                added = added,
                modified = getLong(modifiedIndex),
                taken = getLong(takenIndex).takeIf { it > 0 } ?: added * 1_000L,
                size = getLong(sizeIndex),
                album = getString(albumIndex)?.takeIf { it.isNotBlank() } ?: "Sin álbum",
                name = name,
                favorite = getInt(favoriteIndex) != 0,
                generation = getLong(generationIndex),
                relativePath = getString(pathIndex).orEmpty(),
            )
        }
        return photos
    }

    companion object {
        const val MAX_TRASH_BATCH = 200
        private const val VALID_IMAGE =
            "${Columns.IS_PENDING} = 0 AND ${Columns.IS_TRASHED} = 0 AND ${Columns.SIZE} > 0"
        private val PROJECTION = arrayOf(
            Columns._ID, Columns.VOLUME_NAME, Columns.DATE_ADDED, Columns.DATE_MODIFIED,
            Columns.DATE_TAKEN, Columns.SIZE, Columns.BUCKET_DISPLAY_NAME, Columns.DISPLAY_NAME,
            Columns.IS_FAVORITE, Columns.GENERATION_MODIFIED, Columns.RELATIVE_PATH,
        )
    }
}
