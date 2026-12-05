package io.github.kolod.dcimorganizer

import android.net.Uri

/**
 * Outcome of one organize pass.
 *
 * @property moved files relocated and verified at their new place.
 * @property pendingPermissionUris files the app may not modify yet (owned by other apps). Hand them
 *   to `MediaStore.createWriteRequest` and run another pass.
 * @property skipped files left in place because the target already holds a file with that name.
 * @property failed files left in place because the move failed or could not be verified.
 */
data class OrganizeResult(
    val moved: Int,
    val pendingPermissionUris: List<Uri> = emptyList(),
    val skipped: Int = 0,
    val failed: Int = 0,
)

/** The boundary between the view model and MediaStore: a real implementation and a test fake. */
fun interface Organizer {
    /** Blocking; call off the main thread. */
    fun organize(): OrganizeResult
}
