package com.dmc.stickersfaciles.feature.whatsapp.work

import android.content.Context
import androidx.work.*
import com.dmc.stickersfaciles.StickersFacilesApplication
import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class WorkSyncJobs(private val context: Context) : SyncJobs {
    private val manager get() = WorkManager.getInstance(context)
    override fun observe(ids: List<String>): kotlinx.coroutines.flow.Flow<Map<String, ScanState>> {
        if (ids.isEmpty()) return kotlinx.coroutines.flow.flowOf(emptyMap())
        return kotlinx.coroutines.flow.combine(ids.map { id ->
            manager.getWorkInfosForUniqueWorkFlow(scanName(id)).map { infos ->
                id to when {
                    infos.any { it.state == WorkInfo.State.RUNNING } -> ScanState.RUNNING
                    infos.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED } -> ScanState.QUEUED
                    infos.any { it.state == WorkInfo.State.FAILED } -> ScanState.FAILED
                    infos.any { it.state == WorkInfo.State.CANCELLED } -> ScanState.INTERRUPTED
                    else -> ScanState.IDLE
                }
            }
        }) { it.toMap() }
    }
    override suspend fun periodic(source: Source, options: SyncOptions) = withContext(Dispatchers.IO) {
        if (!shouldSchedule(source)) manager.cancelUniqueWork(periodicName(source.id)).result.get()
        else {
            val request = PeriodicWorkRequestBuilder<SourcePeriodicWorker>(options.intervalMinutes, TimeUnit.MINUTES)
                .setInitialDelay(options.intervalMinutes, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .setInputData(workDataOf("source" to source.id)).addTag("whatsapp-sources").build()
            manager.enqueueUniquePeriodicWork(periodicName(source.id), ExistingPeriodicWorkPolicy.UPDATE, request).result.get()
        }
        Unit
    }
    override suspend fun request(id: String, automatic: Boolean, force: Boolean) = enqueue(id, automatic, force, ExistingWorkPolicy.KEEP)
    suspend fun next(id: String, automatic: Boolean, force: Boolean) = enqueue(id, automatic, force, ExistingWorkPolicy.APPEND_OR_REPLACE)
    private suspend fun enqueue(id: String, automatic: Boolean, force: Boolean, policy: ExistingWorkPolicy) = withContext(Dispatchers.IO) {
        val request = OneTimeWorkRequestBuilder<SourceScanWorker>()
            .setInputData(workDataOf("source" to id, "automatic" to automatic, "force" to force))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).addTag("whatsapp-sources").build()
        manager.enqueueUniqueWork(scanName(id), policy, request).result.get()
        Unit
    }
    override suspend fun stopScan(id: String) = withContext(Dispatchers.IO) {
        manager.cancelUniqueWork(scanName(id)).result.get()
        Unit
    }
    override suspend fun cancel(id: String) = withContext(Dispatchers.IO) {
        manager.cancelUniqueWork(periodicName(id)).result.get()
        manager.cancelUniqueWork(scanName(id)).result.get()
        Unit
    }
}
@androidx.annotation.Keep
class SourcePeriodicWorker(context: Context, params: WorkerParameters, private val app: StickersFacilesApplication) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString("source") ?: return Result.failure()
        return try {
            val source = app.syncRepository.dao.source(id) ?: return Result.success()
            if (shouldSchedule(source.model())) app.syncJobs.request(id, true)
            Result.success()
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { if (runAttemptCount < 5) Result.retry() else Result.failure() }
    }
}
@androidx.annotation.Keep
class SourceScanWorker(context: Context, params: WorkerParameters, private val app: StickersFacilesApplication) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString("source") ?: return Result.failure()
        val automatic = inputData.getBoolean("automatic", false)
        val force = inputData.getBoolean("force", false)
        return try {
            val client = app.syncRepository.dao.source(id)?.model()?.client
            com.dmc.stickersfaciles.feature.whatsapp.data.SourceDiagnostics.record(applicationContext, LinkStage.SCAN_STARTED, client)
            val result = app.sourceScanner.batch(id, automatic, force)
            if (result == BatchResult.RETRY || result == BatchResult.STOP &&
                app.syncRepository.dao.source(id)?.access in listOf("REVOKED", "ERROR")) {
                com.dmc.stickersfaciles.feature.whatsapp.data.SourceDiagnostics.record(applicationContext, LinkStage.ERROR, client)
            }
            app.sourceNotifications.flush()
            when (result) {
                BatchResult.MORE -> {
                    app.syncRepository.continueIfAllowed(id, automatic) { app.syncJobs.next(id, automatic, force) }
                    Result.success()
                }
                BatchResult.RETRY -> if (runAttemptCount < 5) Result.retry() else Result.failure()
                BatchResult.STOP -> {
                    app.syncRepository.dao.source(id)?.let {
                        app.syncJobs.periodic(it.model(), (app.syncRepository.dao.options()?.model() ?: SyncOptions()))
                    }
                    Result.success()
                }
                BatchResult.COMPLETE -> Result.success()
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { if (runAttemptCount < 5) Result.retry() else Result.failure() }
    }
}
class SourceWorkerFactory(private val app: StickersFacilesApplication) : WorkerFactory() {
    override fun createWorker(context: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker? = when (workerClassName) {
        SourceScanWorker::class.java.name -> SourceScanWorker(context, workerParameters, app)
        SourcePeriodicWorker::class.java.name -> SourcePeriodicWorker(context, workerParameters, app)
        com.dmc.stickersfaciles.feature.trash.TrashMaintenanceWorker::class.java.name -> com.dmc.stickersfaciles.feature.trash.TrashMaintenanceWorker(context,workerParameters,app)
        else -> null
    }
}
