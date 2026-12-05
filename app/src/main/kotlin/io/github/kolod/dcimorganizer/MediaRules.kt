package io.github.kolod.dcimorganizer

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/*
 * Pure decisions of the organizer: where a file belongs, and whether a move can be trusted.
 * No Android framework types, so everything here is unit-tested on the JVM.
 */

/** The year and month a file is filed under. */
data class YearMonth(val year: Int, val month: Int)

private val EXIF_DATE = Regex("""^\s*(\d{4}):(\d{2}):(\d{2})[ T]\d{2}:\d{2}:\d{2}""")

/** Cameras did not exist before this; "0000:00:00" and 1970/1980 defaults are rejected as unset. */
private const val EARLIEST_PLAUSIBLE_YEAR = 1990

/**
 * Reads the date out of an EXIF `DateTimeOriginal`-style value (`yyyy:MM:dd HH:mm:ss`).
 *
 * The fields are what the camera showed, so they are used as they are: no time-zone conversion
 * can move a photo taken at 23:50 into the next month. Returns null for a missing, malformed,
 * unset (`0000:00:00`), implausibly old or future value, so the caller can fall back.
 */
fun parseExifYearMonth(raw: String?, currentYear: Int): YearMonth? {
    val m = EXIF_DATE.find(raw ?: return null) ?: return null
    val year = m.groupValues[1].toInt()
    val month = m.groupValues[2].toInt()
    val day = m.groupValues[3].toInt()
    if (year !in EARLIEST_PLAUSIBLE_YEAR..currentYear + 1) return null
    if (month !in 1..12 || day !in 1..31) return null
    return YearMonth(year, month)
}

/** `DCIM/<year>/<MM>/`, month zero-padded, always with a trailing slash. */
fun targetRelativePath(date: YearMonth): String =
    "DCIM/${date.year}/${String.format(Locale.US, "%02d", date.month)}/"

/**
 * Target folder from MediaStore timestamps: [dateTakenMs] wins if positive, otherwise
 * [dateModifiedMs]. The zone splits the instant into year and month.
 */
fun computeTargetRelativePath(
    dateTakenMs: Long,
    dateModifiedMs: Long,
    timeZone: TimeZone = TimeZone.getDefault(),
): String {
    val dateMs = if (dateTakenMs > 0) dateTakenMs else dateModifiedMs
    val cal = Calendar.getInstance(timeZone).apply { timeInMillis = dateMs }
    return targetRelativePath(YearMonth(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1))
}

/**
 * Date priority: the EXIF shoot date (what the camera recorded), then MediaStore `DATE_TAKEN`,
 * then `DATE_MODIFIED`.
 */
fun resolveTargetRelativePath(
    exifDate: YearMonth?,
    dateTakenMs: Long,
    dateModifiedMs: Long,
    timeZone: TimeZone = TimeZone.getDefault(),
): String =
    if (exifDate != null) targetRelativePath(exifDate)
    else computeTargetRelativePath(dateTakenMs, dateModifiedMs, timeZone)

/** True for images and videos only; null, blank and look-alike types are rejected. */
fun isMediaMime(mimeType: String?): Boolean {
    if (mimeType.isNullOrEmpty()) return false
    return mimeType.startsWith("image/") || mimeType.startsWith("video/")
}

enum class MoveVerdict {
    /** The file is at the target and still intact. */
    Moved,

    /** Something is off after the update: put the file back where it was. */
    Revert,

    /** The file is still where it was; nothing to undo. */
    Unchanged,
}

/**
 * Judges the state read back from MediaStore after an update, so that a photo is either moved
 * successfully or left in place, never lost.
 *
 * @param pathNow `RELATIVE_PATH` read back after the update, null if the row is gone.
 * @param sizeBefore `SIZE` before the move, 0 if unknown.
 * @param sizeNow size of the file opened at its new location, null if it could not be opened.
 */
fun judgeMove(
    originalPath: String,
    targetPath: String,
    pathNow: String?,
    sizeBefore: Long,
    sizeNow: Long?,
): MoveVerdict = when {
    pathNow == null || pathNow == originalPath -> MoveVerdict.Unchanged
    pathNow != targetPath -> MoveVerdict.Revert
    sizeNow == null -> MoveVerdict.Revert
    sizeBefore > 0 && sizeNow != sizeBefore -> MoveVerdict.Revert
    else -> MoveVerdict.Moved
}
