package com.dmc.stickersfaciles.feature.library

import com.dmc.stickersfaciles.core.library.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    private class FakeRepository : LibraryRepository {
        val values = MutableStateFlow(Library())
        override val library: Flow<Library> get() = if (failRead) flow { throw IOException() } else values
        var failRead = false
        val calls = mutableListOf<String>()
        var missing = 0
        var favoriteChange: Pair<Set<String>, Boolean>? = null
        val labelChanges = mutableListOf<Triple<Set<String>, String, Boolean>>()
        val packChanges = mutableListOf<Triple<Set<String>, String, Boolean>>()
        var trashed = emptySet<String>()
        override suspend fun reconcile() = missing
        override suspend fun import(source: String): Boolean {
            calls += source
            if (source == "wait") awaitCancellation()
            if (source == "bad") throw IOException()
            return source != "duplicate"
        }
        override fun file(path: String) = File(path)
        override suspend fun renameSticker(id: String, name: String) { throw IOException() }
        override suspend fun favorite(ids: Set<String>, value: Boolean) { favoriteChange = ids.toSet() to value }
        override suspend fun moveToTrash(ids: Set<String>): TrashToken {
            trashed = ids.toSet(); return TrashToken(ids.associateWith { 1L })
        }
        override suspend fun saveTag(id: String?, name: String) {}
        override suspend fun deleteTag(id: String) {}
        override suspend fun label(ids: Set<String>, tagId: String, assigned: Boolean) { labelChanges += Triple(ids.toSet(), tagId, assigned) }
        override suspend fun savePack(id: String?, name: String) {}
        override suspend fun deletePack(id: String) {}
        override suspend fun membership(ids: Set<String>, packId: String, assigned: Boolean) { packChanges += Triple(ids.toSet(), packId, assigned) }
        override suspend fun move(packId: String, stickerId: String, offset: Int) {}
    }
    @Test fun bulkFavoritesUseExactlyTheRequestedIdentities() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val repo = FakeRepository()
            val vm = LibraryViewModel(repo)
            vm.action { favorite(setOf("a", "b"), true) }
            runCurrent()
            assertEquals(setOf("a", "b") to true, repo.favoriteChange)
            vm.action { favorite(setOf("b"), false) }
            runCurrent()
            assertEquals(setOf("b") to false, repo.favoriteChange)
        } finally { Dispatchers.resetMain() }
    }
    @Test fun organizationDelegatesAssignAndRemoveWithoutDeletingStickers() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val repo = FakeRepository()
            val vm = LibraryViewModel(repo)
            vm.action { membership(setOf("a", "b"), "pack", true); label(setOf("a", "b"), "tag", true) }
            runCurrent()
            vm.action { membership(setOf("b"), "pack", false); label(setOf("a"), "tag", false) }
            runCurrent()
            assertEquals(listOf(Triple(setOf("a", "b"), "pack", true), Triple(setOf("b"), "pack", false)), repo.packChanges)
            assertEquals(listOf(Triple(setOf("a", "b"), "tag", true), Triple(setOf("a"), "tag", false)), repo.labelChanges)
            assertTrue(repo.trashed.isEmpty())
        } finally { Dispatchers.resetMain() }
    }
    @Test fun bulkTrashExposesUndoTokenForExactSelection() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val repo = FakeRepository()
            val vm = LibraryViewModel(repo)
            vm.trash(setOf("a", "b"))
            runCurrent()
            assertEquals(setOf("a", "b"), repo.trashed)
            val token = requireNotNull(vm.trashUndo.value)
            assertEquals(setOf("a", "b"), token.generations.keys)
            vm.dismissUndo(token)
            assertNull(vm.trashUndo.value)
        } finally { Dispatchers.resetMain() }
    }

    @Test fun observesRepositoryAndRecoversFromReadError() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val repo = FakeRepository().apply { failRead = true }
            val vm = LibraryViewModel(repo)
            assertTrue(vm.state.value.loading)
            runCurrent()
            assertTrue(vm.state.value.error)
            repo.failRead = false
            vm.retry()
            runCurrent()
            assertFalse(vm.state.value.loading)
            assertFalse(vm.state.value.error)
            repo.values.value = Library(tags = listOf(Tag("t", "Casa")))
            runCurrent()
            assertEquals("Casa", vm.state.value.library.tags.single().name)
            vm.action { renameSticker("s", "nuevo") }
            runCurrent()
            assertTrue(vm.state.value.error)
        } finally { Dispatchers.resetMain() }
    }
    @Test fun repairedFileCountStaysUpdatedAfterLaterLibraryEmissions() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val repo = FakeRepository().apply { missing = 1 }
            val vm = LibraryViewModel(repo)
            runCurrent()
            assertEquals(1, vm.state.value.missingFiles)
            repo.missing = 0
            vm.import(listOf("ok"))
            runCurrent()
            assertEquals(0, vm.state.value.missingFiles)
            repo.values.value = Library(tags = listOf(Tag("t", "Nueva")))
            runCurrent()
            assertEquals(0, vm.state.value.missingFiles)
        } finally { Dispatchers.resetMain() }
    }
    @Test fun batchContinuesAfterFailureAndCountsDuplicates() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val repo = FakeRepository()
            val vm = LibraryViewModel(repo)
            vm.import(listOf("ok", "bad", "duplicate", "ok2"))
            runCurrent()
            assertEquals(4, vm.progress.value.completed)
            assertEquals(2, vm.progress.value.imported)
            assertEquals(1, vm.progress.value.duplicates)
            assertEquals(listOf(2), vm.progress.value.errors)
            assertFalse(vm.progress.value.running)
            assertEquals(4, repo.calls.size)
        } finally { Dispatchers.resetMain() }
    }
    @Test fun cancelRetainsCompletedResultsAndPreventsFollowingImports() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val repo = FakeRepository()
            val vm = LibraryViewModel(repo)
            vm.import(listOf("ok", "wait", "never"))
            runCurrent()
            vm.cancelImport()
            runCurrent()
            assertEquals(1, vm.progress.value.imported)
            assertTrue(vm.progress.value.cancelled)
            assertFalse(vm.progress.value.running)
            assertEquals(listOf("ok", "wait"), repo.calls)
        } finally { Dispatchers.resetMain() }
    }
}
