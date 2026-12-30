package com.dmc.stickersfaciles.feature.whatsapp

import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ImportDiscoveryViewModelTest {
    private class Repository : SyncRepository {
        override val snapshot = MutableStateFlow(SyncSnapshot())
        val linked = mutableListOf<Pair<SourceClient,String>>()
        var fail = false
        override suspend fun link(client: SourceClient, uri: String, flags: Int) { if(fail) throw SecurityException(); linked += client to uri }
        override suspend fun unlink(id: String) {}
        override suspend fun automatic(id: String, enabled: Boolean) {}
        override suspend fun options(options: SyncOptions) {}
        override suspend fun scan(id: String, force: Boolean) {}
        override suspend fun stopScan(id: String) {}
        override suspend fun ignore(ids: Set<String>) {}
        override suspend fun importSelected(ids: Set<String>, progress: (ImportSummary) -> Unit) { fail("Discovery must not import") }
    }
    private class Access : SourceLinkAccess {
        var consumerInstalled = true
        var result = LinkLocation(indexed = IndexedResult.PERMISSION_REQUIRED)
        var revoked = false
        override suspend fun installed(client: SourceClient) = client == SourceClient.CONSUMER && consumerInstalled
        override suspend fun locate(client: SourceClient, previous: Source?, report: (LinkStage) -> Unit): LinkLocation {
            if(revoked) throw SecurityException()
            return result
        }
        override suspend fun selected(client: SourceClient, uri: String, report: (LinkStage) -> Unit) = uri
    }
    private fun check(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try { block() } finally { Dispatchers.resetMain() }
    }
    @Test fun searchDetectsClientsIndependentlyAndDoesNotImport() = check {
        val repo = Repository(); val vm = IntegrationViewModel(repo, Access())
        vm.search(); runCurrent()
        assertEquals(true, vm.state.value.installed[SourceClient.CONSUMER])
        assertEquals(false, vm.state.value.installed[SourceClient.BUSINESS])
        assertTrue(repo.linked.isEmpty())
    }
    @Test fun noPermissionOffersAlternativesRatherThanClaimingEmpty() = check {
        val vm = IntegrationViewModel(Repository(), Access())
        vm.connect(SourceClient.CONSUMER); runCurrent()
        assertEquals(IndexedResult.PERMISSION_REQUIRED, vm.state.value.links[SourceClient.CONSUMER]?.indexed)
        assertTrue(vm.state.value.data.candidates.isEmpty())
        assertEquals(LinkStage.NEEDS_AUTHORIZATION, vm.state.value.links[SourceClient.CONSUMER]?.stage)
    }
    @Test fun unindexedIsDifferentFromAccessFailure() = check {
        val access = Access().apply { result = LinkLocation(indexed = IndexedResult.EMPTY_OR_UNINDEXED) }
        val vm = IntegrationViewModel(Repository(), access)
        vm.connect(SourceClient.CONSUMER); runCurrent()
        assertEquals(IndexedResult.EMPTY_OR_UNINDEXED, vm.state.value.links[SourceClient.CONSUMER]?.indexed)
        access.result = LinkLocation(indexed = IndexedResult.UNAVAILABLE)
        vm.connect(SourceClient.CONSUMER); runCurrent()
        assertEquals(IndexedResult.UNAVAILABLE, vm.state.value.links[SourceClient.CONSUMER]?.indexed)
    }
    @Test fun fullIndexedDiscoveryUsesExistingRepository() = check {
        val repo = Repository()
        val access = Access()
        val vm = IntegrationViewModel(repo, access)
        vm.connect(SourceClient.CONSUMER); runCurrent()
        assertEquals(IndexedResult.PERMISSION_REQUIRED, vm.state.value.links[SourceClient.CONSUMER]?.indexed)
        access.result = LinkLocation(reusable = IndexedSources.uri(SourceClient.CONSUMER))
        vm.connect(SourceClient.CONSUMER); runCurrent()
        assertEquals(listOf(SourceClient.CONSUMER to IndexedSources.uri(SourceClient.CONSUMER)), repo.linked)
        assertEquals(LinkStage.SCAN_QUEUED, vm.state.value.links[SourceClient.CONSUMER]?.stage)
        assertEquals(IndexedResult.NOT_CHECKED, vm.state.value.links[SourceClient.CONSUMER]?.indexed)
    }
    @Test fun partialAccessHasExplicitRecoveryState() = check {
        val access = Access().apply { result = LinkLocation(indexed = IndexedResult.PARTIAL) }
        val vm = IntegrationViewModel(Repository(), access)
        vm.connect(SourceClient.CONSUMER); runCurrent()
        assertEquals(IndexedResult.PARTIAL, vm.state.value.links[SourceClient.CONSUMER]?.indexed)
        vm.authorize(SourceClient.CONSUMER)
        assertEquals(IndexedResult.NOT_CHECKED, vm.state.value.links[SourceClient.CONSUMER]?.indexed)
        assertEquals(LinkStage.NEEDS_AUTHORIZATION, vm.state.value.links[SourceClient.CONSUMER]?.stage)
    }
    @Test fun absentClientDoesNotPreventReusingAuthorizedFiles() = check {
        val repo = Repository()
        val access = Access().apply { consumerInstalled = false; result = LinkLocation(reusable = "existing-grant") }
        val vm = IntegrationViewModel(repo, access)
        vm.connect(SourceClient.CONSUMER); runCurrent()
        assertEquals(false, vm.state.value.installed[SourceClient.CONSUMER])
        assertEquals("existing-grant", repo.linked.single().second)
    }
    @Test fun failedReplacementKeepsSourceAndDoesNotClaimScanQueued() = check {
        val repo = Repository().apply {
            fail = true
            snapshot.value = SyncSnapshot(sources = listOf(Source("old",SourceClient.CONSUMER,"old-uri","",AccessState.READY,true,false,0,null,null,null)))
        }
        val vm = IntegrationViewModel(repo, Access().apply { result = LinkLocation(reusable = "replacement") })
        vm.connect(SourceClient.CONSUMER); runCurrent()
        assertEquals("old", vm.state.value.data.sources.single().id)
        assertEquals(LinkStage.ERROR, vm.state.value.links[SourceClient.CONSUMER]?.stage)
        assertTrue(repo.linked.isEmpty())
    }
    @Test fun revocationIsRecoverableAndOtherClientStateSurvives() = check {
        val access = Access(); val vm = IntegrationViewModel(Repository(), access)
        vm.connect(SourceClient.BUSINESS); runCurrent()
        access.revoked = true
        vm.connect(SourceClient.CONSUMER); runCurrent()
        assertEquals(LinkIssue.DENIED, vm.state.value.links[SourceClient.CONSUMER]?.issue)
        assertEquals(IndexedResult.PERMISSION_REQUIRED, vm.state.value.links[SourceClient.BUSINESS]?.indexed)
    }
}
