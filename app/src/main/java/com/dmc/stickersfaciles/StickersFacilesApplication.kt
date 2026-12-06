package com.dmc.stickersfaciles

import android.app.Application
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.dmc.stickersfaciles.core.settings.PreferencesRepository
import com.dmc.stickersfaciles.feature.settings.data.DataStorePreferencesRepository
import java.io.File

class StickersFacilesApplication : Application() {
    // Una instancia por proceso; noBackupFilesDir refuerza la política de almacenamiento local.
    val preferencesRepository: PreferencesRepository by lazy {
        DataStorePreferencesRepository(
            PreferenceDataStoreFactory.create {
                File(noBackupFilesDir, "appearance.preferences_pb")
            }
        )
    }
}
