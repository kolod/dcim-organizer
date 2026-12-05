package io.github.kolod.dcimorganizer

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns as F
import androidx.exifinterface.media.ExifInterface
import java.util.Calendar

/**
 * Moves every photo and video under `DCIM/` into `DCIM/<year>/<MM>/` by updating its
 * `RELATIVE_PATH` through MediaStore.
 *
 * Safety rules, in order of importance:
 *  1. A file is never overwritten: if the target already holds a file with the same name, the
 *     source stays where it is.
 *  2. After every update the new state is read back; if the file is not at the target or is not
 *     readable at its old size, the update is reverted. A file is moved successfully or stays.
 *  3. Nothing is ever deleted or rewritten; only the folder column changes.
 */
class PhotoOrganizer(private val context: Context) : Organizer {

    private class Row(
        val id: Long,
        val volume: String,
        val name: String,
        val path: String,
        val dateTakenMs: Long,
        val dateModifiedMs: Long,
        val mime: String,
        val size: Long,
    ) {
        /**
         * The row as an images or video item. `MediaStore.createWriteRequest` accepts only these
         * (a `Files` URI makes it throw "All requested items must be Media items"), and an update
         * through them is the same move.
         */
        fun uri(): Uri =
            if (mime.startsWith("image/")) MediaStore.Images.Media.getContentUri(volume, id)
            else MediaStore.Video.Media.getContentUri(volume, id)
    }

    override fun organize(): OrganizeResult {
        val resolver = context.contentResolver
        var moved = 0
        var skipped = 0
        var failed = 0
        val pending = mutableListOf<Uri>()
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)

        // Read everything first: updating rows while a cursor is open can skip or repeat rows.
        for (row in listMedia(resolver)) {
            val exif = if (row.mime.startsWith("image/")) readExifDate(resolver, row, currentYear) else null
            val target = resolveTargetRelativePath(exif, row.dateTakenMs, row.dateModifiedMs)
            if (row.path == target) continue

            if (targetHasName(resolver, row, target)) {
                skipped++
                continue
            }
            val uri = row.uri()
            try {
                when (move(resolver, row, uri, target)) {
                    MoveVerdict.Moved -> moved++
                    MoveVerdict.Unchanged, MoveVerdict.Revert -> failed++
                }
            } catch (_: SecurityException) {
                // No write access to a file owned by another app: ask for all of them in one dialog.
                pending += uri
            } catch (_: Exception) {
                failed++
            }
        }
        return OrganizeResult(moved, pending, skipped, failed)
    }

    private fun listMedia(resolver: ContentResolver): List<Row> {
        val projection = arrayOf(
            F._ID, F.VOLUME_NAME, F.DISPLAY_NAME, F.RELATIVE_PATH,
            F.DATE_TAKEN, F.DATE_MODIFIED, F.MIME_TYPE, F.SIZE,
        )
        val rows = mutableListOf<Row>()
        resolver.query(
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
            projection,
            "${F.RELATIVE_PATH} LIKE ?",
            arrayOf("DCIM/%"),
            "${F.DATE_TAKEN} ASC",
        )?.use { c ->
            val id = c.getColumnIndexOrThrow(F._ID)
            val volume = c.getColumnIndexOrThrow(F.VOLUME_NAME)
            val name = c.getColumnIndexOrThrow(F.DISPLAY_NAME)
            val path = c.getColumnIndexOrThrow(F.RELATIVE_PATH)
            val taken = c.getColumnIndexOrThrow(F.DATE_TAKEN)
            val modified = c.getColumnIndexOrThrow(F.DATE_MODIFIED)
            val mime = c.getColumnIndexOrThrow(F.MIME_TYPE)
            val size = c.getColumnIndexOrThrow(F.SIZE)
            while (c.moveToNext()) {
                val mimeType = c.getString(mime)
                if (!isMediaMime(mimeType)) continue
                rows += Row(
                    id = c.getLong(id),
                    volume = c.getString(volume) ?: MediaStore.VOLUME_EXTERNAL_PRIMARY,
                    name = c.getString(name) ?: continue,
                    path = c.getString(path) ?: continue,
                    dateTakenMs = if (c.isNull(taken)) 0L else c.getLong(taken),
                    dateModifiedMs = c.getLong(modified) * 1000L,
                    mime = mimeType,
                    size = if (c.isNull(size)) 0L else c.getLong(size),
                )
            }
        }
        return rows
    }

    /** The EXIF shoot date of an image, or null when it has none or cannot be read. */
    private fun readExifDate(resolver: ContentResolver, row: Row, currentYear: Int): YearMonth? {
        if (!ExifInterface.isSupportedMimeType(row.mime)) return null
        return try {
            val uri = row.uri()
            resolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                parseExifYearMonth(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL), currentYear)
                    ?: parseExifYearMonth(exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED), currentYear)
            }
        } catch (_: Exception) {
            null // Unreadable EXIF is not an error: MediaStore dates are the fallback.
        }
    }

    /** True if the target already holds this name. A failed lookup counts as "yes": leave the file. */
    private fun targetHasName(resolver: ContentResolver, row: Row, target: String): Boolean {
        return try {
            resolver.query(
                MediaStore.Files.getContentUri(row.volume),
                arrayOf(F._ID),
                "${F.RELATIVE_PATH} = ? AND ${F.DISPLAY_NAME} = ?",
                arrayOf(target, row.name),
                null,
            )?.use { it.count > 0 } ?: true
        } catch (_: Exception) {
            true
        }
    }

    /** Moves one file, verifies the result and reverts when it cannot be trusted. */
    private fun move(resolver: ContentResolver, row: Row, uri: Uri, target: String): MoveVerdict {
        var updateError: Exception? = null
        try {
            resolver.update(uri, ContentValues().apply { put(F.RELATIVE_PATH, target) }, null, null)
        } catch (e: SecurityException) {
            throw e // Nothing was changed; the caller asks for write access.
        } catch (e: Exception) {
            updateError = e // The update may have half-happened: judge by what is really there.
        }

        val verdict = judgeMove(
            originalPath = row.path,
            targetPath = target,
            pathNow = currentPath(resolver, uri),
            sizeBefore = row.size,
            sizeNow = openedSize(resolver, uri),
        )
        if (verdict == MoveVerdict.Revert) {
            val reverted = try {
                resolver.update(uri, ContentValues().apply { put(F.RELATIVE_PATH, row.path) }, null, null) > 0
            } catch (_: Exception) {
                false
            }
            if (!reverted) throw IllegalStateException("could not restore ${row.name}", updateError)
        }
        return verdict
    }

    private fun currentPath(resolver: ContentResolver, uri: Uri): String? =
        try {
            resolver.query(uri, arrayOf(MediaStore.Files.FileColumns.RELATIVE_PATH), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (_: Exception) {
            null
        }

    /** Size of the file when opened through MediaStore, null if it cannot be opened. */
    private fun openedSize(resolver: ContentResolver, uri: Uri): Long? =
        try {
            resolver.openFileDescriptor(uri, "r")?.use { it.statSize }
        } catch (_: Exception) {
            null
        }
}
