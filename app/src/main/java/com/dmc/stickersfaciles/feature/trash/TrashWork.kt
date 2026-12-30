package com.dmc.stickersfaciles.feature.trash

import android.content.Context
import androidx.work.*
import com.dmc.stickersfaciles.StickersFacilesApplication
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

const val REVIEW_TRASH_ACTION = "com.dmc.stickersfaciles.REVIEW_TRASH"
const val TRASH_WORK_NAME = "library.trash.maintenance"
fun scheduleTrashMaintenance(context: Context) {
    val request = PeriodicWorkRequestBuilder<TrashMaintenanceWorker>(24,TimeUnit.HOURS)
        .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build()).build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(TRASH_WORK_NAME,ExistingPeriodicWorkPolicy.KEEP,request)
}
@androidx.annotation.Keep
class TrashMaintenanceWorker(context: Context, params: WorkerParameters, private val app: StickersFacilesApplication) : CoroutineWorker(context,params) {
    override suspend fun doWork(): Result = try {
        app.libraryRepository.maintainTrash()
        Result.success()
    } catch(e: CancellationException) { throw e }
    catch(_: Exception) { if(runAttemptCount < 5) Result.retry() else Result.failure() }
}
