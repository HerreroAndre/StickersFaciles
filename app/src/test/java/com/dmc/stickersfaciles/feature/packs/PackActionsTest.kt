package com.dmc.stickersfaciles.feature.packs

import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.feature.library.LibraryViewModel
import java.io.File
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Before
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PackActionsTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setup() { Dispatchers.setMain(dispatcher) }
    @After fun cleanup() { Dispatchers.resetMain() }
    private class Repository : LibraryRepository {
        val asset = Asset("asset", "h", "p", "image/png", 1, 32, 32, false)
        override val library = MutableStateFlow(Library(
            stickers = listOf("a", "b", "c").map { Sticker(it, it, StickerType.STATIC, asset, false, 1, 1) },
            packs = listOf(Pack("p", "Grupo", 1, 1)),
            memberships = listOf("a", "b", "c").mapIndexed { i, id -> Membership("p", id, i) },
        ))
        var failSave = false
        var failMove = false
        var hold: CompletableDeferred<Unit>? = null
        var moves = 0
        val saves = mutableListOf<String?>()
        override suspend fun savePack(id: String?, name: String) {
            hold?.await()
            if (failSave || name.isBlank()) throw IOException()
            saves += id
            library.value = library.value.copy(packs = library.value.packs + Pack(requireNotNull(id), name.trim().take(120), 1, 1))
        }
        override suspend fun move(packId: String, stickerId: String, offset: Int) {
            if (failMove) throw IOException()
            moves++
            val order = packMembers(library.value, packId).map { it.id }
            val result = movePackPreview(order, stickerId, order.indexOf(stickerId) + offset)
            library.value = library.value.copy(memberships = result.mapIndexed { i, id -> Membership(packId, id, i) })
        }
        override suspend fun import(source: String) = false
        override suspend fun reconcile() = 0
        override fun file(path: String) = File(path)
        override suspend fun renameSticker(id: String, name: String) {}
        override suspend fun favorite(ids: Set<String>, value: Boolean) {}
        override suspend fun saveTag(id: String?, name: String) {}
        override suspend fun deleteTag(id: String) {}
        override suspend fun label(ids: Set<String>, tagId: String, assigned: Boolean) {}
        override suspend fun deletePack(id: String) {}
        override suspend fun membership(ids: Set<String>, packId: String, assigned: Boolean) {}
    }
    @Test fun createContinuesWithExactPersistedIdentityAndAllowsEmptyPack() = runTest(dispatcher) {
        val repo = Repository(); val vm = LibraryViewModel(repo)
        var opened: String? = null
        vm.createPack("Nuevo") { opened = it }
        assertNull(opened)
        runCurrent()
        assertEquals(repo.saves.single(), opened)
        assertEquals("Nuevo", vm.state.value.library.packs.first { it.id == opened }.name)
        assertTrue(packMembers(repo.library.value, requireNotNull(opened)).isEmpty())
    }
    @Test fun failedCreationNeverOpensOrClaimsASavedPackage() = runTest(dispatcher) {
        val repo = Repository().apply { failSave = true }; val vm = LibraryViewModel(repo)
        var opened = false
        vm.createPack("Nuevo") { opened = true }
        runCurrent()
        assertFalse(opened); assertTrue(vm.state.value.error); assertFalse(vm.packBusy.value)
        assertTrue(repo.saves.isEmpty())
    }
    @Test fun rapidDuplicateSubmissionIsIgnoredWhileSaving() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val repo = Repository().apply { hold = gate }; val vm = LibraryViewModel(repo)
        vm.createPack("Uno") {}
        vm.createPack("Dos") {}
        runCurrent(); assertTrue(vm.packBusy.value)
        gate.complete(Unit); runCurrent()
        assertEquals(1, repo.saves.size); assertFalse(vm.packBusy.value)
    }
    @Test fun competingDropCompletesAsRejectedWithoutLeavingTheGestureWaiting() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val repo = Repository().apply { hold = gate }; val vm = LibraryViewModel(repo)
        vm.createPack("Pendiente") {}
        runCurrent()
        var rejected: Boolean? = null
        vm.movePackSticker("p", "a", 2, listOf("a", "b", "c")) { rejected = it }
        assertEquals(false, rejected)
        assertEquals(0, repo.moves)
        assertTrue(vm.packBusy.value)
        gate.complete(Unit); runCurrent()
        assertFalse(vm.packBusy.value)
    }
    @Test fun dropPersistsOneMoveAndExposesNewOrderBeforeCompletion() = runTest(dispatcher) {
        val repo = Repository(); val vm = LibraryViewModel(repo)
        var completed = false
        vm.movePackSticker("p", "a", 2, listOf("a", "b", "c")) { completed = it
            assertEquals(listOf("b", "c", "a"), packMembers(vm.state.value.library, "p").map { s -> s.id })
        }
        assertEquals(0, repo.moves)
        runCurrent()
        assertTrue(completed); assertEquals(1, repo.moves)
        assertEquals(3, repo.library.value.memberships.size)
    }
    @Test fun moveFailureKeepsPersistedOrderAndReportsRecoverableError() = runTest(dispatcher) {
        val repo = Repository().apply { failMove = true }; val vm = LibraryViewModel(repo)
        var result: Boolean? = null
        vm.movePackSticker("p", "a", 2, listOf("a", "b", "c")) { result = it }
        runCurrent()
        assertEquals(false, result); assertTrue(vm.state.value.error)
        assertEquals(listOf("a", "b", "c"), packMembers(repo.library.value, "p").map { it.id })
        assertFalse(vm.packBusy.value)
    }
    @Test fun changedMembershipInvalidatesOldDragInsteadOfMovingWrongIndex() = runTest(dispatcher) {
        val repo = Repository(); val vm = LibraryViewModel(repo)
        repo.library.value = repo.library.value.copy(memberships = repo.library.value.memberships.drop(1))
        var result: Boolean? = null
        vm.movePackSticker("p", "c", 0, listOf("a", "b", "c")) { result = it }
        runCurrent()
        assertEquals(false, result); assertEquals(0, repo.moves)
        assertEquals(listOf("b", "c"), packMembers(repo.library.value, "p").map { it.id })
    }
    @Test fun noOpDropDoesNotWritePositions() = runTest(dispatcher) {
        val repo = Repository(); val vm = LibraryViewModel(repo)
        vm.movePackSticker("p", "b", 1, listOf("a", "b", "c")) {}
        runCurrent()
        assertEquals(0, repo.moves)
    }
    @Test fun accessibleUpDownMovesUseTheSamePersistence() = runTest(dispatcher) {
        val repo = Repository(); val vm = LibraryViewModel(repo)
        vm.movePackSticker("p", "c", 1, listOf("a", "b", "c")) {}
        runCurrent()
        vm.movePackSticker("p", "c", 0, listOf("a", "c", "b")) {}
        runCurrent()
        assertEquals(listOf("c", "a", "b"), packMembers(repo.library.value, "p").map { it.id })
        assertEquals(2, repo.moves)
    }
}
