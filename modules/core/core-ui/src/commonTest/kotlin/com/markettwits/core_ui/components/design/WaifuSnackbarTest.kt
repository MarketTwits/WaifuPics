package com.markettwits.core_ui.components.design

import androidx.compose.material3.SnackbarResult
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class WaifuSnackbarTest {
    @Test fun rapidNoticesReplaceThePreviousMessage() = runTest {
        val state = WaifuSnackbarState()
        val first = async(start = CoroutineStart.UNDISPATCHED) { state.showSnackbar("Failed", "Retry") }
        val next = async(start = CoroutineStart.UNDISPATCHED) { state.showSnackbar("Saved") }
        assertEquals(SnackbarResult.Dismissed, first.await())
        assertEquals("Saved", state.current?.message)
        state.current!!.result.complete(SnackbarResult.Dismissed)
        assertEquals(SnackbarResult.Dismissed, next.await())
        assertNull(state.current)
    }

    @Test fun undoHasPriorityAndOnlyTheLatestPendingMessageRemains() = runTest {
        val state = WaifuSnackbarState()
        val undo = async(start = CoroutineStart.UNDISPATCHED) { state.showSnackbar("Deleted", "Undo", true) }
        val first = async(start = CoroutineStart.UNDISPATCHED) { state.showSnackbar("Copied") }
        val second = async(start = CoroutineStart.UNDISPATCHED) { state.showSnackbar("Error", "Retry") }
        assertEquals(SnackbarResult.Dismissed, first.await())
        assertEquals("Undo", state.current?.action)
        state.current!!.result.complete(SnackbarResult.ActionPerformed)
        assertEquals(SnackbarResult.ActionPerformed, undo.await())
        assertEquals("Retry", state.current?.action)
        second.cancelAndJoin()
        assertNull(state.current)
    }

    @Test fun leavingPageClearsItsPendingRetryWithoutClosingUndo() = runTest {
        val state = WaifuSnackbarState()
        val retry = async(start = CoroutineStart.UNDISPATCHED) { state.showSnackbar("Failed", "Retry") }
        val undo = async(start = CoroutineStart.UNDISPATCHED) { state.showSnackbar("Deleted", "Undo", true) }
        retry.cancelAndJoin()
        assertEquals("Undo", state.current?.action)
        undo.cancelAndJoin()
        assertNull(state.current)
    }

    @Test fun albumUndoWaitsForDeletionAndRepeatedNoticesDoNotRestartTheTimer() = runTest {
        val state = WaifuSnackbarState()
        val saved = async(start = CoroutineStart.UNDISPATCHED) { state.showSnackbar("Saved") }
        val original = state.current
        assertEquals(SnackbarResult.Dismissed, state.showSnackbar("Saved"))
        assertSame(original, state.current)
        val album = async(start = CoroutineStart.UNDISPATCHED) {
            state.showSnackbar("Removed", "Undo", isAlbumUndo = true)
        }
        val deleted = async(start = CoroutineStart.UNDISPATCHED) { state.showSnackbar("Deleted", "Undo", true) }
        assertEquals("Deleted", state.current?.message)
        deleted.cancelAndJoin()
        assertEquals("Removed", state.current?.message)
        album.cancelAndJoin()
        assertSame(original, state.current)
        saved.cancelAndJoin()
        assertNull(state.current)
    }
}
