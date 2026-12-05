package io.github.kolod.dcimorganizer

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OrganizerViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    /** Plays back scripted passes and records how many ran. */
    private class FakeOrganizer(vararg passes: Any) : Organizer {
        private val queue = ArrayDeque(passes.toList())
        var calls = 0

        override fun organize(): OrganizeResult {
            calls++
            return when (val next = queue.removeFirst()) {
                is OrganizeResult -> next
                is Exception -> throw next
                else -> error("bad script")
            }
        }
    }

    // Uri is an Android stub in JVM tests; the view model only passes the list along and counts it.
    private fun uris(n: Int): List<Uri> = List(n) { Uri.EMPTY }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(organizer: Organizer) = OrganizerViewModel(organizer, dispatcher)

    @Test
    fun startsIdle() {
        assertEquals(Status.Idle, viewModel(FakeOrganizer()).state.value.status)
    }

    @Test
    fun aCleanRunReportsTheMovedCount() = runTest(dispatcher) {
        val vm = viewModel(FakeOrganizer(OrganizeResult(moved = 3)))
        vm.organize()
        assertEquals(Status.Organizing, vm.state.value.status)
        advanceUntilIdle()
        assertEquals(Status.Done(moved = 3, notMoved = 0), vm.state.value.status)
        assertNull(vm.state.value.writeRequest)
    }

    @Test
    fun nothingToDoIsDoneWithZero() = runTest(dispatcher) {
        val vm = viewModel(FakeOrganizer(OrganizeResult(moved = 0)))
        vm.organize()
        advanceUntilIdle()
        assertEquals(Status.Done(0, 0), vm.state.value.status)
    }

    @Test
    fun skippedAndFailedFilesAreReportedAsNotMoved() = runTest(dispatcher) {
        val vm = viewModel(FakeOrganizer(OrganizeResult(moved = 2, skipped = 1, failed = 2)))
        vm.organize()
        advanceUntilIdle()
        assertEquals(Status.Done(moved = 2, notMoved = 3), vm.state.value.status)
    }

    @Test
    fun anExceptionBecomesAnErrorAndAllowsAnotherRun() = runTest(dispatcher) {
        val vm = viewModel(FakeOrganizer(IllegalStateException("boom"), OrganizeResult(moved = 1)))
        vm.organize()
        advanceUntilIdle()
        assertEquals(Status.Error("boom"), vm.state.value.status)
        vm.organize()
        advanceUntilIdle()
        assertEquals(Status.Done(1, 0), vm.state.value.status)
    }

    @Test
    fun aSecondTapWhileRunningIsIgnored() = runTest(dispatcher) {
        val fake = FakeOrganizer(OrganizeResult(moved = 1))
        val vm = viewModel(fake)
        vm.organize()
        vm.organize()
        advanceUntilIdle()
        assertEquals(1, fake.calls)
    }

    @Test
    fun deniedReadPermissionIsShownAndNothingRuns() {
        val fake = FakeOrganizer()
        val vm = viewModel(fake)
        vm.onReadPermissionDenied()
        assertEquals(Status.PermissionRequired, vm.state.value.status)
        assertEquals(0, fake.calls)
    }

    @Test
    fun filesNeedingWriteAccessAreRequestedOnceAndMovedOnApproval() = runTest(dispatcher) {
        val fake = FakeOrganizer(
            OrganizeResult(moved = 2, pendingPermissionUris = uris(3)),
            OrganizeResult(moved = 3),
        )
        val vm = viewModel(fake)
        vm.organize()
        advanceUntilIdle()
        assertEquals(3, vm.state.value.writeRequest?.size)
        assertEquals(Status.Done(moved = 2, notMoved = 3), vm.state.value.status) // tentative

        vm.writeRequestShown()
        assertNull(vm.state.value.writeRequest)
        vm.onWriteRequestResult(granted = true)
        advanceUntilIdle()
        assertEquals(Status.Done(moved = 5, notMoved = 0), vm.state.value.status)
        assertEquals(2, fake.calls)
    }

    @Test
    fun denyingWriteAccessKeepsWhatWasMovedAndReportsTheRestAsSkipped() = runTest(dispatcher) {
        val fake = FakeOrganizer(OrganizeResult(moved = 2, pendingPermissionUris = uris(3)))
        val vm = viewModel(fake)
        vm.organize()
        advanceUntilIdle()
        vm.writeRequestShown()
        vm.onWriteRequestResult(granted = false)
        assertEquals(Status.Done(moved = 2, notMoved = 3), vm.state.value.status)
        assertEquals(1, fake.calls)
    }

    @Test
    fun filesStillBlockedAfterApprovalAreNotRequestedAgain() = runTest(dispatcher) {
        val fake = FakeOrganizer(
            OrganizeResult(moved = 0, pendingPermissionUris = uris(2)),
            OrganizeResult(moved = 1, pendingPermissionUris = uris(1)),
        )
        val vm = viewModel(fake)
        vm.organize()
        advanceUntilIdle()
        vm.writeRequestShown()
        vm.onWriteRequestResult(granted = true)
        advanceUntilIdle()
        assertNull(vm.state.value.writeRequest)
        assertEquals(Status.Done(moved = 1, notMoved = 1), vm.state.value.status)
    }

    @Test
    fun aWriteAnswerWithNothingPendingIsIgnored() = runTest(dispatcher) {
        val fake = FakeOrganizer()
        val vm = viewModel(fake)
        vm.onWriteRequestResult(granted = true) // e.g. the process was recreated behind the dialog
        advanceUntilIdle()
        assertEquals(Status.Idle, vm.state.value.status)
        assertEquals(0, fake.calls)
    }

    @Test
    fun aNewRunStartsFromZero() = runTest(dispatcher) {
        val vm = viewModel(FakeOrganizer(OrganizeResult(moved = 4), OrganizeResult(moved = 1)))
        vm.organize()
        advanceUntilIdle()
        vm.organize()
        advanceUntilIdle()
        assertTrue(vm.state.value.status == Status.Done(1, 0))
    }
}
