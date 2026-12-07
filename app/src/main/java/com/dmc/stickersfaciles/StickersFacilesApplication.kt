package com.dmc.stickersfaciles

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.dmc.stickersfaciles.core.settings.PreferencesRepository
import com.dmc.stickersfaciles.feature.settings.data.DataStorePreferencesRepository
import java.io.File

class StickersFacilesApplication : Application() {
    val libraryRepository: com.dmc.stickersfaciles.core.library.LibraryRepository by lazy {
        val database = androidx.room.Room.databaseBuilder(
            this, com.dmc.stickersfaciles.core.library.data.LibraryDatabase::class.java,
            File(noBackupFilesDir, "library.db").absolutePath
        ).build()
        com.dmc.stickersfaciles.core.library.data.RoomLibraryRepository(
            database,
            com.dmc.stickersfaciles.core.library.data.PrivateMediaStore(File(noBackupFilesDir, "media")),
            contentResolver
        )
    }
    // Una instancia por proceso; noBackupFilesDir refuerza la política de almacenamiento local.
    val preferencesRepository: PreferencesRepository by lazy {
        DataStorePreferencesRepository(
            PreferenceDataStoreFactory.create {
                File(noBackupFilesDir, "appearance.preferences_pb")
            }
        )
    }
}
