package com.dmc.stickersfaciles

import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Usa nombres aleatorios y cancela únicamente sus propios trabajos. No espera intervalos reales. */
class SyncWorkTest {
    @Test fun uniqueWorkAndPeriodicUpdatesDoNotDuplicateActiveJobs() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val app = context.applicationContext as StickersFacilesApplication
        val manager = WorkManager.getInstance(context)
        val id = "test-" + java.util.UUID.randomUUID()
        val source = Source(id, SourceClient.CONSUMER, "content://fixture/tree/root", "Prueba", AccessState.READY, true, true, 1, null, null, null)
        app.sourceScanner.gate.lock()
        try {
            app.syncJobs.periodic(source, SyncOptions(30))
            app.syncJobs.periodic(source, SyncOptions(60))
            assertEquals(1, manager.getWorkInfosForUniqueWork(periodicName(id)).get().count { !it.state.isFinished })
            app.syncJobs.request(id, false); app.syncJobs.request(id, false)
            assertEquals(1, manager.getWorkInfosForUniqueWork(scanName(id)).get().count { !it.state.isFinished })
            app.syncJobs.cancel(id)
            assertTrue(manager.getWorkInfosForUniqueWork(periodicName(id)).get().all { it.state.isFinished })
            assertTrue(manager.getWorkInfosForUniqueWork(scanName(id)).get().all { it.state.isFinished })
        } finally {
            app.sourceScanner.gate.unlock()
            app.syncJobs.cancel(id)
        }
    }
}
