package io.github.kolod.dcimorganizer

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the status line shows. Strings are resolved in the composable, never here. */
sealed interface Status {
    data object Idle : Status
    data object Organizing : Status

    /** [moved] files moved over all passes; [notMoved] files that are still where they were. */
    data class Done(val moved: Int, val notMoved: Int) : Status

    data class Error(val message: String?) : Status
    data object PermissionRequired : Status
}

data class OrganizerUiState(
    val status: Status = Status.Idle,
    /** The screen should show the system dialog granting write access to these files. */
    val writeRequest: List<Uri>? = null,
) {
    val isOrganizing: Boolean get() = status is Status.Organizing
}

/**
 * Drives the two-pass flow: organize, ask for write access to files owned by other apps in one
 * dialog, organize again. Survives rotation; the work itself only changes the folder of a file.
 */
class OrganizerViewModel(
    private val organizer: Organizer,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _state = MutableStateFlow(OrganizerUiState())
    val state: StateFlow<OrganizerUiState> = _state.asStateFlow()

    private var movedSoFar = 0
    private var pending: List<Uri> = emptyList()
    private var notMovedLastPass = 0
    private var askedForWrite = false

    /** Starts a run; the caller has already made sure the read permissions are granted. */
    fun organize() {
        if (_state.value.isOrganizing) return
        movedSoFar = 0
        pending = emptyList()
        askedForWrite = false
        runPass()
    }

    fun onReadPermissionDenied() {
        _state.value = OrganizerUiState(Status.PermissionRequired)
    }

    /** The screen has launched the write dialog for [OrganizerUiState.writeRequest]. */
    fun writeRequestShown() {
        _state.update { it.copy(writeRequest = null) }
    }

    /** The user answered the write dialog. A late answer after process death has nothing to act on. */
    fun onWriteRequestResult(granted: Boolean) {
        if (pending.isEmpty() || _state.value.isOrganizing) return
        if (granted) {
            runPass()
        } else {
            _state.value = OrganizerUiState(Status.Done(movedSoFar, notMovedLastPass))
            pending = emptyList()
        }
    }

    private fun runPass() {
        _state.value = OrganizerUiState(Status.Organizing)
        viewModelScope.launch {
            val outcome = withContext(io) {
                try {
                    Result.success(organizer.organize())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
            outcome.onFailure { _state.value = OrganizerUiState(Status.Error(it.message)) }
            outcome.onSuccess(::onPassFinished)
        }
    }

    private fun onPassFinished(result: OrganizeResult) {
        movedSoFar += result.moved
        // A pass re-reads everything, so files left behind earlier are counted again; only the
        // latest pass says what is still unmoved.
        notMovedLastPass = result.skipped + result.failed + result.pendingPermissionUris.size
        pending = result.pendingPermissionUris
        if (pending.isNotEmpty() && !askedForWrite) {
            askedForWrite = true
            // Keep a tentative "Done" visible while the system dialog is in front.
            _state.value = OrganizerUiState(Status.Done(movedSoFar, notMovedLastPass), writeRequest = pending)
        } else {
            pending = emptyList()
            _state.value = OrganizerUiState(Status.Done(movedSoFar, notMovedLastPass))
        }
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory = viewModelFactory {
            initializer { OrganizerViewModel(PhotoOrganizer(application)) }
        }
    }
}
