package com.dmc.stickersfaciles.feature.editor

import org.junit.Assert.*
import org.junit.Test

class EditorWorkspaceStateTest {
    @Test fun startsWithCanvasAndNoOpenTool() { assertEquals(-1, EditorWorkspaceState().tool) }
    @Test fun allVisualToolsRemainReachableThroughTheirGroups() {
        assertEquals((0..10).toList(), (0..10).filter { editorToolGroup(it) != null })
        assertEquals(EditorToolGroup.ADJUST, editorToolGroup(0))
        assertEquals(EditorToolGroup.MORE, editorToolGroup(7))
    }
    @Test fun primaryGroupsHaveExistingDefaults() {
        assertEquals(listOf(1, 3, 4, 5, 10, 6), EditorToolGroup.entries.map(::editorDefaultTool))
    }
    @Test fun selectingToolRevealsItsControls() {
        assertEquals(EditorWorkspaceState(4, true), EditorWorkspaceState(1, false).select(4, false, false, false))
    }
    @Test fun foldingRetainsTheActiveTool() {
        assertEquals(EditorWorkspaceState(4, false), EditorWorkspaceState(4).togglePanel())
    }
    @Test fun reexpandingDoesNotResetTool() { assertEquals(EditorWorkspaceState(7), EditorWorkspaceState(7, false).reveal()) }
    @Test fun foldingNeverCompletesProvisionalCrop() {
        val pending = EditorWorkspaceState(0).togglePanel()
        assertTrue(pending.cropping)
        assertFalse(pending.expanded)
        assertFalse(pending.canSelect(4, false, false, false))
    }
    @Test fun cropBlocksEveryIncompatibleTool() {
        val state = EditorWorkspaceState(0)
        (1..10).forEach { assertFalse(state.canSelect(it, true, false, false)) }
    }
    @Test fun currentCropRemainsSelectableToRevealControls() {
        assertEquals(EditorWorkspaceState(0, true), EditorWorkspaceState(0, false).select(0, false, false, false))
    }
    @Test fun explicitCropCompletionExitsCropForBothApplyAndCancelPresentation() {
        assertEquals(EditorWorkspaceState(-1, false), EditorWorkspaceState(0).finishCrop())
    }
    @Test fun finishingCropOutsideCropDoesNothing() {
        val state = EditorWorkspaceState(4)
        assertSame(state, state.finishCrop())
    }
    @Test fun busyEditorDoesNotSwitchTools() {
        val state = EditorWorkspaceState(4)
        assertSame(state, state.select(7, true, true, false))
    }
    @Test fun staticProjectDoesNotOfferTemporalTools() {
        assertFalse(EditorWorkspaceState().canSelect(8, false, false, false))
        assertFalse(EditorWorkspaceState().canSelect(9, false, false, false))
    }
    @Test fun animatedProjectRetainsDurationAndSpeed() {
        assertTrue(EditorWorkspaceState().canSelect(8, true, false, false))
        assertTrue(EditorWorkspaceState().canSelect(9, true, false, false))
    }
    @Test fun pendingSoundCannotBeDiscardedBySwitchingTool() {
        assertFalse(EditorWorkspaceState(10).canSelect(4, true, false, true))
        assertTrue(EditorWorkspaceState(10).canSelect(10, true, false, true))
    }
    @Test fun invalidToolsNeverBecomeActive() {
        assertEquals(-1, EditorWorkspaceState().select(11, true, false, false).tool)
        assertEquals(-1, EditorWorkspaceState().select(-2, true, false, false).tool)
    }
    @Test fun allPrimaryDefaultsAreUsableForStaticAndAnimatedProjects() {
        listOf(false, true).forEach { animated ->
            EditorToolGroup.entries.forEach { group ->
                val tool = editorDefaultTool(group)
                assertEquals(tool, EditorWorkspaceState().select(tool, animated, false, false).tool)
            }
        }
    }
    @Test fun rejectedSelectionDoesNotExpandOrReplaceThePendingTool() {
        val crop = EditorWorkspaceState(0, false)
        assertSame(crop, crop.select(7, true, false, false))
        val sound = EditorWorkspaceState(10, false)
        assertSame(sound, sound.select(3, true, false, true))
        assertSame(sound, sound.select(10, true, true, true))
    }
}
