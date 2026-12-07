package com.dmc.stickersfaciles.feature.whatsapp

import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IntegrationViewModelTest {
    private class Fake : SyncRepository {
        val data = MutableStateFlow(SyncSnapshot())
        var readFailure = false
        var fail = false
        var block = false
        val calls = mutableListOf<String>()
        override val snapshot: Flow<SyncSnapshot> get() = if (readFailure) flow { throw IOException() } else data
        override suspend fun link(client: SourceClient, uri: String, flags: Int) { calls += "link" }
        override suspend fun unlink(id: String) { calls += "unlink:$id" }
        override suspend fun automatic(id: String, enabled: Boolean) { calls += "auto:$enabled" }
        override suspend fun options(options: SyncOptions) { data.value = data.value.copy(options = options) }
        override suspend fun scan(id: String, force: Boolean) { if (fail) throw IOException(); calls += "scan:$id" }
        override suspend fun stopScan(id: String) { calls += "stop:$id" }
        override suspend fun ignore(ids: Set<String>) { calls += "ignore" }
        override suspend fun importSelected(ids: Set<String>, progress: (ImportSummary) -> Unit) {
            progress(ImportSummary(done = 1, total = ids.size, imported = 1))
            if (block) awaitCancellation()
            progress(ImportSummary(done = ids.size, total = ids.size, imported = 1, duplicates = ids.size - 1))
        }
    }
    @Test fun loadsPersistentSnapshotAndRecoversReadFailures() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = Fake().apply { readFailure = true }
            val vm = IntegrationViewModel(fake)
            assertTrue(vm.state.value.loading)
            runCurrent(); assertTrue(vm.state.value.error)
            fake.readFailure = false; vm.retry(); runCurrent()
            assertFalse(vm.state.value.error)
            fake.data.value = SyncSnapshot(options = SyncOptions(intervalMinutes = 180))
            runCurrent(); assertEquals(180, vm.state.value.data.options.intervalMinutes.toInt())
        } finally { Dispatchers.resetMain() }
    }
    @Test fun deniedNotificationsDoNotPreventManualScanningOrImporting() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = Fake()
            val vm = IntegrationViewModel(fake)
            vm.scan("source"); runCurrent()
            assertEquals(listOf("scan:source"), fake.calls)
            assertTrue(vm.state.value.queued)
            assertFalse(vm.state.value.data.options.notifications)
            vm.import(setOf("a", "b")); runCurrent()
            assertEquals(1, vm.state.value.progress.imported)
            assertEquals(1, vm.state.value.progress.duplicates)
        } finally { Dispatchers.resetMain() }
    }
    @Test fun cancellationsKeepCompletedImportResultsAndRejectConcurrentMutations() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = Fake().apply { block = true }
            val vm = IntegrationViewModel(fake)
            vm.import(setOf("a", "b")); runCurrent()
            vm.scan("no"); runCurrent()
            assertTrue(fake.calls.isEmpty())
            vm.cancel(); runCurrent()
            assertTrue(vm.state.value.cancelled)
            assertEquals(1, vm.state.value.progress.imported)
            assertFalse(vm.state.value.busy)
        } finally { Dispatchers.resetMain() }
    }
    @Test fun errorsDoNotClaimSuccessfulScanningAndJobsCanBeStopped() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = Fake().apply { fail = true }
            val vm = IntegrationViewModel(fake)
            vm.scan("source"); runCurrent()
            assertTrue(vm.state.value.error)
            assertFalse(vm.state.value.queued)
            vm.stopScan("source"); runCurrent()
            assertEquals(listOf("stop:source"), fake.calls)
        } finally { Dispatchers.resetMain() }
    }
    @Test fun settingsPersistThroughRepositoryAndRefreshNotifications() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val fake = Fake()
            var updates = 0
            val vm = IntegrationViewModel(fake) { updates++ }
            runCurrent()
            vm.options(SyncOptions(60, true, false)); runCurrent()
            assertEquals(SyncOptions(60, true, false), vm.state.value.data.options)
            assertEquals(1, updates)
        } finally { Dispatchers.resetMain() }
    }
}
