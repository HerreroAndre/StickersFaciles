package com.dmc.stickersfaciles

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.work.Configuration
import com.dmc.stickersfaciles.core.library.data.*
import com.dmc.stickersfaciles.core.settings.PreferencesRepository
import com.dmc.stickersfaciles.feature.settings.data.DataStorePreferencesRepository
import com.dmc.stickersfaciles.feature.whatsapp.data.*
import com.dmc.stickersfaciles.feature.whatsapp.work.*
import com.dmc.stickersfaciles.feature.whatsapp.experimentalUsesTree
import java.io.File
import kotlinx.coroutines.*

class StickersFacilesApplication : Application(), Configuration.Provider {
    // In-process trusted handoff only; never populated from MainActivity extras.
    val sharedDraft = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val database: LibraryDatabase by lazy {
        Room.databaseBuilder(this, LibraryDatabase::class.java, File(noBackupFilesDir, "library.db").absolutePath)
            .addMigrations(MIGRATION_1_2, com.dmc.stickersfaciles.feature.whatsapp.export.data.MIGRATION_2_3, com.dmc.stickersfaciles.feature.whatsapp.export.data.MIGRATION_3_4, com.dmc.stickersfaciles.feature.whatsapp.export.data.MIGRATION_4_5, com.dmc.stickersfaciles.feature.whatsapp.export.data.MIGRATION_5_6, MIGRATION_6_7).build()
    }
    val sessionCache by lazy { com.dmc.stickersfaciles.core.storage.CacheSessions(cacheDir) }
    val libraryRepository by lazy {
        RoomLibraryRepository(database, PrivateMediaStore(File(noBackupFilesDir, "media")), contentResolver, coldCleanup = true,
            retention = LibraryMediaAudit(File(noBackupFilesDir,"editor"),File(noBackupFilesDir,"media/recovery"))::reason)
    }
    val storageRepository by lazy {
        com.dmc.stickersfaciles.feature.storage.StorageRepository(this,database,libraryRepository,sessionCache)
    }
    val editorRepository by lazy {
        com.dmc.stickersfaciles.feature.editor.EditorRepository(
            com.dmc.stickersfaciles.feature.editor.DraftFiles(File(noBackupFilesDir, "editor")),
            contentResolver, libraryRepository, sessionCache.directory("editor"), audioDiagnostic = { diagnostic ->
                // Only fixed stage names and numeric codec metadata; never paths, samples or exception messages.
                if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0)
                    android.util.Log.d("StickerAudio", diagnostic)
            })
    }
    val exportRepository by lazy {
        com.dmc.stickersfaciles.feature.whatsapp.export.data.ExportRepository(database, libraryRepository,
            com.dmc.stickersfaciles.feature.whatsapp.export.data.ExportFiles(File(noBackupFilesDir, "exports")))
    }
    val exportClients by lazy { com.dmc.stickersfaciles.feature.whatsapp.export.data.ExportClients(this) }
    val sourceDocuments by lazy { AccessibleDocuments(this) }
    val sourceScanner by lazy { SourceScanner(database, sourceDocuments, diagnostic = { stage, client, count, duplicates ->
        SourceDiagnostics.outcome(this, stage, client, count, duplicates)
    }) }
    val syncJobs by lazy { WorkSyncJobs(this) }
    val syncRepository by lazy {
        RoomSyncRepository(this, database, sourceDocuments, sourceScanner, syncJobs, libraryRepository) { experimentalUsesTree(this, it) }
    }
    val sourceNotifications by lazy { SourceNotifications(this, syncRepository) }
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(SourceWorkerFactory(this)).build()
    override fun onCreate() {
        super.onCreate()
        com.dmc.stickersfaciles.feature.whatsapp.export.data.ExportDiagnostics.configure(this)
        applicationScope.launch {
            try {
                com.dmc.stickersfaciles.feature.trash.scheduleTrashMaintenance(this@StickersFacilesApplication)
                libraryRepository.maintainTrash()
            } catch(e: CancellationException) { throw e } catch(_: Exception) { /* Retry on next open. */ }
        }
        applicationScope.launch { try { syncRepository.initialize() } catch (_: Exception) { /* Reintentable al abrir la integración. */ } }
        applicationScope.launch {
            try {
                database.invalidationTracker.createFlow("MediaAsset").collect { sourceNotifications.flush() }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* La lectura de la UI conserva su propio estado de error. */ }
        }
    }
    fun reviewSourcesOnOpen() {
        applicationScope.launch { try { libraryRepository.maintainTrash() } catch(e: CancellationException) { throw e } catch(_: Exception) {} }
        applicationScope.launch {
            try { syncRepository.initialize(); syncRepository.onOpen() } catch (_: Exception) {}
        }
    }
    val preferencesRepository: PreferencesRepository by lazy {
        DataStorePreferencesRepository(
            PreferenceDataStoreFactory.create { File(noBackupFilesDir, "appearance.preferences_pb") }
        )
    }
}
