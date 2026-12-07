package com.dmc.stickersfaciles.feature.whatsapp.data

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.room.withTransaction
import com.dmc.stickersfaciles.feature.whatsapp.domain.*
import com.dmc.stickersfaciles.MainActivity
import com.dmc.stickersfaciles.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class SourceNotifications(private val context: Context, private val repository: RoomSyncRepository) {
    companion object {
        const val REVIEW_ACTION = "com.dmc.stickersfaciles.REVIEW_IMPORTS"
        const val CHANNEL = "detected_stickers"
        private const val ID = 9301
    }
    private val lock = Mutex()
    fun allowed(): Boolean = (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
        NotificationManagerCompat.from(context).areNotificationsEnabled() && context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    suspend fun flush() = withContext(Dispatchers.IO) { lock.withLock { repository.scanner.gate.withLock delivery@ {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.sync_channel), NotificationManager.IMPORTANCE_LOW))
        val dao = repository.dao
        repository.database.withTransaction { repository.settle() }
        val options = dao.options() ?: OptionsRow()
        if (!options.notifications || !allowed() || manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) {
            manager.cancel(ID); return@delivery
        }
        val pending = dao.candidates().filter { it.state == "PENDING" && it.hash != null }
        if (pending.isEmpty()) { manager.cancel(ID); return@delivery }
        val new = pending.mapNotNull { it.hash }.distinct().filter { hash ->
            val content = dao.content(hash)
            shouldAnnounce(CandidateState.PENDING, content?.decision ?: "PENDING", content?.notified == true)
        }
        if (new.isEmpty() && manager.activeNotifications.none { it.id == ID }) return@delivery
        // Reclamar antes de publicar evita avisos repetidos tras interrupción; los candidatos siguen persistidos.
        repository.database.withTransaction { new.forEach { hash -> dao.content((dao.content(hash) ?: ContentRow(hash)).copy(notified = true)) } }
        try {
            val intent = Intent(context, MainActivity::class.java).setAction(REVIEW_ACTION).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val open = PendingIntent.getActivity(context, ID, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val public = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_detected_stickers)
                .setContentTitle(context.getString(R.string.app_name)).setContentText(context.getString(R.string.sync_notice_private)).build()
            val notification = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_detected_stickers)
                .setContentTitle(context.getString(R.string.sync_notice_title, pending.size))
                .setContentText(context.getString(R.string.sync_notice_open)).setContentIntent(open)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public)
                .setAutoCancel(true).setOnlyAlertOnce(true).setGroup("sticker_candidates").setGroupSummary(true).build()
            manager.notify(ID, notification)
        } catch (e: Exception) {
            repository.database.withTransaction { new.forEach { hash -> dao.content((dao.content(hash) ?: ContentRow(hash)).copy(notified = false)) } }
        }
    } } }
}
