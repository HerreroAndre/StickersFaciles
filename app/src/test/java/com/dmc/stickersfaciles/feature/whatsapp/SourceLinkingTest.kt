package com.dmc.stickersfaciles.feature.whatsapp

import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SourceLinkingTest {
    private fun source(client: SourceClient = SourceClient.CONSUMER, persisted: Boolean = true) =
        Source("source", client, "granted", "Source", if (persisted) AccessState.READY else AccessState.TEMPORARY,
            persisted, false, 1, null, null, null)
    private class Repo : SyncRepository {
        val data = MutableStateFlow(SyncSnapshot())
        override val snapshot = data
        val calls = mutableListOf<String>()
        var failScan = false
        var failLink = false
        var linkedFlags = 0
        override suspend fun link(client: SourceClient, uri: String, flags: Int) {
            if (failLink) throw SecurityException()
            linkedFlags = flags; calls += "link:$client:$uri"
        }
        override suspend fun unlink(id: String) {}
        override suspend fun automatic(id: String, enabled: Boolean) {}
        override suspend fun options(options: SyncOptions) {}
        override suspend fun scan(id: String, force: Boolean) {
            calls += "scan:$id"; if (failScan) throw java.io.IOException()
        }
        override suspend fun stopScan(id: String) {}
        override suspend fun ignore(ids: Set<String>) {}
        override suspend fun importSelected(ids: Set<String>, progress: (ImportSummary) -> Unit) {}
    }
    private class Access : SourceLinkAccess {
        var result = LinkLocation(suggestions = listOf("suggestion1", "suggestion2"))
        var failure: LinkIssue? = null
        var blockConsumer = false
        var previous: Source? = null
        val events = mutableListOf<Pair<SourceClient, LinkStage>>()
        override suspend fun suggestions(client: SourceClient) = listOf(client.name + ":initial")
        override suspend fun locate(client: SourceClient, previous: Source?, report: (LinkStage) -> Unit): LinkLocation {
            this.previous = previous
            report(LinkStage.CHECKING)
            if (blockConsumer && client == SourceClient.CONSUMER) awaitCancellation()
            failure?.let { throw SourceAccessFailure(it) }
            return result
        }
        override suspend fun selected(client: SourceClient, uri: String, report: (LinkStage) -> Unit): String {
            report(LinkStage.URI_VALIDATED)
            failure?.let { throw SourceAccessFailure(it) }
            return "effective"
        }
        override fun diagnostic(client: SourceClient, stage: LinkStage, flags: Int?) { events += client to stage }
    }
    private fun mainTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try { block() } finally { Dispatchers.resetMain() }
    }

    @Test fun candidatePathsSeparateClientsModernAndLegacy() {
        assertEquals(2, ClientSourceLocations.paths(SourceClient.CONSUMER).size)
        assertTrue(ClientSourceLocations.paths(SourceClient.BUSINESS).all { "Business" in it })
        assertTrue(ClientSourceLocations.paths(SourceClient.CONSUMER).none { "Business" in it })
        assertEquals("com.whatsapp.w4b", ClientSourceLocations.packageName(SourceClient.BUSINESS))
    }
    @Test fun volumeIdsDoNotAssumePrimaryAndAreBounded() {
        val ids = ClientSourceLocations.documentIds(SourceClient.CONSUMER, listOf("ABCD-1234", "ABCD-1234", "bad/path", "bad:id", ""))
        assertEquals(2, ids.size)
        assertTrue(ids.all { it.startsWith("ABCD-1234:") })
    }
    @Test fun ancestorComparisonRequiresVolumeAndDirectoryBoundary() {
        assertEquals(listOf("Media", "WhatsApp Stickers"), ClientSourceLocations.relativeSegments("primary:WhatsApp", "primary:WhatsApp/Media/WhatsApp Stickers"))
        assertNull(ClientSourceLocations.relativeSegments("primary:Whats", "primary:WhatsApp/Media"))
        assertNull(ClientSourceLocations.relativeSegments("CARD:WhatsApp", "primary:WhatsApp/Media"))
        assertNull(ClientSourceLocations.relativeSegments("primary:", "primary:../private"))
        assertEquals(emptyList<String>(), ClientSourceLocations.relativeSegments("primary:WhatsApp", "primary:WhatsApp"))
    }
    @Test fun reusableAccessQueuesScanWithoutAskingForAuthorization() = mainTest {
        val repo = Repo().apply { data.value = SyncSnapshot(sources = listOf(source())) }
        val access = Access().apply { result = LinkLocation(reusable = "existing") }
        val vm = IntegrationViewModel(repo, access)
        vm.connect(SourceClient.CONSUMER); runCurrent()
        assertEquals("source", access.previous?.id)
        assertEquals(listOf("link:CONSUMER:existing"), repo.calls)
        assertEquals(LinkStage.SCAN_QUEUED, vm.state.value.links[SourceClient.CONSUMER]?.stage)
    }
    @Test fun noGrantRequestsAuthorizationAndCyclesSuggestions() = mainTest {
        val vm = IntegrationViewModel(Repo(), Access())
        vm.connect(SourceClient.BUSINESS); runCurrent()
        assertEquals(LinkStage.NEEDS_AUTHORIZATION, vm.state.value.links[SourceClient.BUSINESS]?.stage)
        assertEquals("suggestion1", vm.state.value.links[SourceClient.BUSINESS]?.initialUri)
        vm.anotherLocation(SourceClient.BUSINESS)
        assertEquals("suggestion2", vm.state.value.links[SourceClient.BUSINESS]?.initialUri)
    }
    @Test fun cancellingSelectorKeepsOldSourceAndNeverLinks() = mainTest {
        val repo = Repo().apply { data.value = SyncSnapshot(sources = listOf(source())) }
        val vm = IntegrationViewModel(repo, Access())
        vm.pickerOpened(SourceClient.CONSUMER)
        vm.pickerResult(SourceClient.CONSUMER, false, null, 0); runCurrent()
        assertTrue(repo.calls.isEmpty())
        assertEquals("source", vm.state.value.data.sources.single().id)
        assertEquals(LinkStage.CANCELLED, vm.state.value.links[SourceClient.CONSUMER]?.stage)
    }
    @Test fun invalidAndReadDeniedResultsAreDistinct() = mainTest {
        val repo = Repo(); val vm = IntegrationViewModel(repo, Access())
        vm.pickerResult(SourceClient.CONSUMER, true, null, 1)
        assertEquals(LinkIssue.INVALID_RESULT, vm.state.value.links[SourceClient.CONSUMER]?.issue)
        vm.pickerResult(SourceClient.BUSINESS, true, "tree", 0)
        assertEquals(LinkIssue.DENIED, vm.state.value.links[SourceClient.BUSINESS]?.issue)
        runCurrent(); assertTrue(repo.calls.isEmpty())
    }
    @Test fun temporaryAndPersistableFlagsArePassedWithoutInventingWrite() = mainTest {
        val repo = Repo(); val vm = IntegrationViewModel(repo, Access())
        vm.pickerResult(SourceClient.CONSUMER, true, "tree", 1); runCurrent()
        assertEquals(1, repo.linkedFlags)
        vm.pickerResult(SourceClient.CONSUMER, true, "tree", 65); runCurrent()
        assertEquals(65, repo.linkedFlags)
        assertEquals(0, repo.linkedFlags and 2)
        assertFalse(shouldSchedule(source(persisted = false).copy(automatic = true)))
    }
    @Test fun failedSelectionPreservesSourceAndRetryRequestsFreshConsent() = mainTest {
        val repo = Repo().apply { data.value = SyncSnapshot(sources = listOf(source())); failLink = true }
        val vm = IntegrationViewModel(repo, Access())
        vm.pickerResult(SourceClient.CONSUMER, true, "tree", 1); runCurrent()
        assertEquals(LinkIssue.DENIED, vm.state.value.links[SourceClient.CONSUMER]?.issue)
        vm.retryLink(SourceClient.CONSUMER); runCurrent()
        assertEquals(LinkStage.NEEDS_AUTHORIZATION, vm.state.value.links[SourceClient.CONSUMER]?.stage)
        assertEquals("source", vm.state.value.data.sources.single().id)
    }
    @Test fun scanRetryRepeatsTheFailedOperation() = mainTest {
        val repo = Repo().apply { failScan = true }; val vm = IntegrationViewModel(repo, Access())
        vm.scan("one"); runCurrent(); assertTrue(vm.state.value.error)
        repo.failScan = false; vm.retry(); runCurrent()
        assertEquals(listOf("scan:one", "scan:one"), repo.calls)
        assertFalse(vm.state.value.error)
    }
    @Test fun clientsHaveIndependentOperationsAndCancellation() = mainTest {
        val access = Access().apply { blockConsumer = true }
        val vm = IntegrationViewModel(Repo(), access)
        vm.connect(SourceClient.CONSUMER); vm.connect(SourceClient.BUSINESS); runCurrent()
        assertEquals(LinkStage.CHECKING, vm.state.value.links[SourceClient.CONSUMER]?.stage)
        assertEquals(LinkStage.NEEDS_AUTHORIZATION, vm.state.value.links[SourceClient.BUSINESS]?.stage)
        vm.cancelLink(SourceClient.CONSUMER); runCurrent()
        assertEquals(LinkStage.CANCELLED, vm.state.value.links[SourceClient.CONSUMER]?.stage)
        assertEquals(LinkStage.NEEDS_AUTHORIZATION, vm.state.value.links[SourceClient.BUSINESS]?.stage)
    }
    @Test fun missingClientAndRevokedAccessDoNotClaimSuccessfulLink() = mainTest {
        val repo = Repo(); val access = Access().apply { failure = LinkIssue.CLIENT_MISSING }
        val vm = IntegrationViewModel(repo, access)
        vm.connect(SourceClient.CONSUMER); runCurrent()
        assertEquals(LinkIssue.CLIENT_MISSING, vm.state.value.links[SourceClient.CONSUMER]?.issue)
        access.failure = LinkIssue.REVOKED
        vm.pickerResult(SourceClient.BUSINESS, true, "tree", 1); runCurrent()
        assertEquals(LinkIssue.REVOKED, vm.state.value.links[SourceClient.BUSINESS]?.issue)
        assertTrue(repo.calls.isEmpty())
    }
    @Test fun punctualImportHasGuidanceWithoutCreatingASource() = mainTest {
        val repo = Repo(); val vm = IntegrationViewModel(repo, Access())
        assertEquals("BUSINESS:initial", vm.manualInitialUri(SourceClient.BUSINESS))
        vm.manualResult(SourceClient.BUSINESS, true, true, 1); runCurrent()
        assertTrue(repo.calls.isEmpty())
        assertTrue(vm.state.value.data.sources.isEmpty())
        assertEquals(LinkStage.URI_RECEIVED, vm.state.value.links[SourceClient.BUSINESS]?.stage)
    }
}
