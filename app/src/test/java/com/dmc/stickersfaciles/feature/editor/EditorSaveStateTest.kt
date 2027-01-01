package com.dmc.stickersfaciles.feature.editor

import com.dmc.stickersfaciles.feature.editor.animation.AnimationSelection
import com.dmc.stickersfaciles.feature.editor.audio.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class EditorSaveStateTest {
    private fun project(animated: Boolean = false, audio: Boolean = false) = EditorProject(
        "00000000-0000-0000-0000-000000000001", "Nuevo", "a".repeat(64), 64, 64,
        if (animated) "image/webp" else "image/png", 1, 1, 0, EditRecipe(width = 64, height = 64),
        if (animated) AnimatedEdit(8_000_000, AnimationSelection(0, 3_000_000)) else null,
        if (audio) SoundEdit.initial("b".repeat(64), 100, AudioTrackInfo(0, "audio/raw", 48000, 1, 2_000_000, 0, null)) else null)
    private fun request(destination: EditorSaveDestination = EditorSaveDestination.EXPORT) =
        EditorSaveRequest(project().id, EditorSaveForm("Nuevo", true, setOf("tag"), setOf("pack")), destination)

    @Test fun staticSaveAndExportAreAvailable() {
        val state = EditorUiState(project = project())
        assertTrue(editorCanSave(state)); assertTrue(editorCanSaveAndExport(state))
    }
    @Test fun animationSaveAndExportAreAvailable() {
        val state = EditorUiState(project = project(true))
        assertTrue(editorCanSave(state)); assertTrue(editorCanSaveAndExport(state))
    }
    @Test fun staticSoundDoesNotDisableExportOrRemoveAudio() {
        val p = project(audio = true)
        assertTrue(editorCanSaveAndExport(EditorUiState(project = p))); assertNotNull(p.sound)
    }
    @Test fun animationWithSoundDoesNotDisableExport() {
        assertTrue(editorCanSaveAndExport(EditorUiState(project = project(true, true))))
    }
    @Test fun localValidLongAnimationCanReachWizardWithoutBeingRecropped() {
        val p = project(true).let { it.copy(animation = AnimatedEdit(20_000_000, AnimationSelection(0, 20_000_000))) }
        assertFalse(p.animation!!.whatsappCompatible)
        assertTrue(editorCanSaveAndExport(EditorUiState(project = p)))
        assertEquals(20_000_000L, p.animation.selection.endUs)
    }
    @Test fun localInvalidAnimationCannotSaveOrReachExport() {
        val p = project(true).copy(animation = AnimatedEdit(31_000_000, AnimationSelection(0, 31_000_000)))
        val state = EditorUiState(project = p)
        assertFalse(editorCanSave(state)); assertFalse(editorCanSaveAndExport(state))
    }
    @Test fun busyRenderingAndProvisionalAudioCannotStartSave() {
        val s = EditorUiState(project = project())
        listOf(s.copy(busy = true), s.copy(rendering = true), s.copy(soundTool = SoundToolState())).forEach {
            assertFalse(editorCanSave(it)); assertFalse(editorCanSaveAndExport(it))
        }
    }
    @Test fun busyExportKeepsLocalSaveAvailableButBlocksWizardEntry() {
        val state = EditorUiState(project = project(true, true))
        assertTrue(editorCanSave(state)); assertFalse(editorCanSaveAndExport(state, exportAvailable = false))
    }
    @Test fun noProjectCannotSave() { assertFalse(editorCanSave(EditorUiState())); assertFalse(editorCanSaveAndExport(EditorUiState())) }
    @Test fun advancedAndOrganizationStartCollapsedWithPreviousDefaults() {
        val f = EditorSaveForm()
        assertFalse(f.favorite); assertFalse(f.advancedExpanded); assertFalse(f.organizationExpanded)
        assertTrue(f.tags.isEmpty()); assertTrue(f.packs.isEmpty())
    }
    @Test fun exceptionDuringExitPreservesConfirmedIdentityForRetry() = runTest {
        val flow = EditorSaveContinuation()
        try { flow.run(request(), { "saved" }, {}, { error("draft write") }, { fail() }); fail() }
        catch (_: IllegalStateException) { }
        assertEquals("saved", flow.receipt?.stickerId)
        flow.run(request(), { error("duplicate") }, {}, { true }, { assertEquals("saved", it.stickerId) })
    }
    @Test fun saveStampOnlyConfirmsSameProjectRevision() {
        val p = project()
        val stamp = DraftSaveStamp(p.id, p.revision)
        assertTrue(stamp.matches(p)); assertFalse(stamp.matches(p.copy(revision = 1)))
        assertFalse(stamp.matches(p.copy(id = "another"))); assertFalse(stamp.matches(null))
    }
    @Test fun receiptSurvivesSavedStateWithoutChangingDestinationOrIdentity() {
        val r = EditorSaveReceipt(project().id, "saved", "Nombre", EditorSaveDestination.EXPORT)
        assertEquals(r, EditorSaveReceipt.restore(r.savedState()))
    }
    @Test fun invalidSavedStateIsIgnored() {
        assertNull(EditorSaveReceipt.restore(null)); assertNull(EditorSaveReceipt.restore(listOf("short")))
        assertNull(EditorSaveReceipt.restore(listOf("p", "id", "name", "invalid")))
    }
    @Test fun navigationOnlyRunsAfterCommitAndSuccessfulClose() = runTest {
        val events = mutableListOf<String>()
        val flow = EditorSaveContinuation()
        flow.run(request(), { events += "commit"; "persisted" }, { events += "confirmed" },
            { events += "close"; true }, { events += it.stickerId })
        assertEquals(listOf("commit", "confirmed", "close", "persisted"), events)
        assertNull(flow.receipt)
    }
    @Test fun libraryDestinationKeepsItsOwnSavedIdentity() = runTest {
        val flow = EditorSaveContinuation()
        flow.run(request(EditorSaveDestination.LIBRARY), { "library-id" }, {}, { true }, {
            assertEquals(EditorSaveDestination.LIBRARY, it.destination); assertEquals("library-id", it.stickerId)
        })
    }
    @Test fun commitFailureDoesNotCloseOrNavigateAndCanRetry() = runTest {
        val flow = EditorSaveContinuation()
        var close = 0; var navigated = 0
        try { flow.run(request(), { error("write") }, {}, { close++; true }, { navigated++ }); fail() }
        catch (_: IllegalStateException) { }
        assertNull(flow.receipt); assertEquals(0, close); assertEquals(0, navigated)
        flow.run(request(), { "saved" }, {}, { close++; true }, { navigated++ })
        assertEquals(1, close); assertEquals(1, navigated)
    }
    @Test fun concurrentPulsesCannotCommitOrNavigateTwice() = runTest {
        val flow = EditorSaveContinuation()
        val started = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        var commits = 0; var navigation = 0
        val first = launch {
            flow.run(request(), { commits++; started.complete(Unit); release.await(); "saved" }, {}, { true }, { navigation++ })
        }
        started.await()
        flow.run(request(), { commits++; "duplicate" }, {}, { true }, { navigation++ })
        assertEquals(1, commits); assertEquals(0, navigation)
        release.complete(Unit); first.join()
        assertEquals(1, commits); assertEquals(1, navigation)
    }
    @Test fun callbackAfterDeliveryCannotSaveOrNavigateAgain() = runTest {
        val flow = EditorSaveContinuation()
        var commits = 0; var navigation = 0
        repeat(3) { flow.run(request(), { commits++; "saved" }, {}, { true }, { navigation++ }) }
        assertEquals(1, commits); assertEquals(1, navigation)
    }
    @Test fun failedExitRetainsIdentityAndRetryNeverCommitsAgain() = runTest {
        val flow = EditorSaveContinuation()
        var commits = 0; var navigation = 0
        flow.run(request(), { commits++; "saved" }, {}, { false }, { navigation++ })
        assertEquals("saved", flow.receipt!!.stickerId); assertEquals(0, navigation)
        flow.run(request(), { commits++; "wrong" }, {}, { true }, { navigation++; assertEquals("saved", it.stickerId) })
        assertEquals(1, commits); assertEquals(1, navigation)
    }
    @Test fun retryCannotReplaceConfirmedDestinationNameOrIdentity() = runTest {
        val flow = EditorSaveContinuation()
        flow.run(request(), { "saved" }, {}, { false }, {})
        flow.run(request(EditorSaveDestination.LIBRARY).copy(form = EditorSaveForm("changed")),
            { error("must not save") }, {}, { true }, {
                assertEquals(EditorSaveDestination.EXPORT, it.destination); assertEquals("Nuevo", it.name)
            })
    }
    @Test fun restoredReceiptFinishesWithoutRenderingOrSavingAnotherSticker() = runTest {
        val receipt = EditorSaveReceipt(project().id, "persisted", "Nombre", EditorSaveDestination.EXPORT)
        EditorSaveContinuation(EditorSaveReceipt.restore(receipt.savedState())).run(request(),
            { error("must not save") }, {}, { true }, { assertEquals(receipt, it) })
    }
    @Test fun cancelledPrecommitDoesNotAnnounceSuccessAndAllowsRetry() = runTest {
        val flow = EditorSaveContinuation()
        var completed = 0
        val started = CompletableDeferred<Unit>()
        val job = launch { flow.run(request(), { started.complete(Unit); awaitCancellation() }, { fail() }, { fail(); true }, { fail() }) }
        started.await(); job.cancelAndJoin()
        assertNull(flow.receipt)
        flow.run(request(), { "retry" }, {}, { true }, { completed++ })
        assertEquals(1, completed)
    }
    @Test fun cancelledExitKeepsConfirmedReceiptForRetry() = runTest {
        val flow = EditorSaveContinuation()
        val closing = CompletableDeferred<Unit>()
        val job = launch { flow.run(request(), { "saved" }, {}, { closing.complete(Unit); awaitCancellation() }, { fail() }) }
        closing.await(); job.cancelAndJoin()
        assertEquals("saved", flow.receipt?.stickerId)
        flow.run(request(), { error("duplicate") }, {}, { true }, { assertEquals("saved", it.stickerId) })
    }
    @Test fun exportCancellationDoesNotUndoLocalCommitOrReplayHandoff() = runTest {
        val stored = mutableSetOf<String>(); var handoffs = 0
        val flow = EditorSaveContinuation()
        flow.run(request(), { stored += "saved"; "saved" }, {}, { true }, { handoffs++ })
        // Leaving the external wizard has no callback that mutates this confirmed local identity.
        flow.run(request(), { stored += "duplicate"; "duplicate" }, {}, { true }, { handoffs++ })
        assertEquals(setOf("saved"), stored); assertEquals(1, handoffs)
    }
    @Test fun wrongProjectCannotReceiveRestoredHandoff() = runTest {
        val flow = EditorSaveContinuation(EditorSaveReceipt("other-project", "saved", "Nombre", EditorSaveDestination.EXPORT))
        try { flow.run(request(), { fail(); "wrong" }, {}, { fail(); true }, { fail() }); fail() }
        catch (_: IllegalStateException) { }
    }
}
