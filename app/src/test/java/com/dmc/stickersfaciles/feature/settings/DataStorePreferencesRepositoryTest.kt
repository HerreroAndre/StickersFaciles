package com.dmc.stickersfaciles.feature.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.dmc.stickersfaciles.core.settings.AppPreferences
import com.dmc.stickersfaciles.core.settings.AppTheme
import com.dmc.stickersfaciles.feature.settings.data.DataStorePreferencesRepository
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStorePreferencesRepositoryTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test fun emptyStoreUsesAutomaticThemeAndDynamicColors() = runTest {
        val job = SupervisorJob()
        try {
            val store = PreferenceDataStoreFactory.create(
                scope = CoroutineScope(StandardTestDispatcher(testScheduler) + job),
            ) { File(temporaryFolder.root, "empty.preferences_pb") }
            assertEquals(AppPreferences(), DataStorePreferencesRepository(store).preferences.first())
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test fun changingOnePreferencePreservesTheOther() = runTest {
        val job = SupervisorJob()
        try {
            val store = PreferenceDataStoreFactory.create(
                scope = CoroutineScope(StandardTestDispatcher(testScheduler) + job),
            ) { File(temporaryFolder.root, "updates.preferences_pb") }
            val repository = DataStorePreferencesRepository(store)
            repository.setTheme(AppTheme.DARK)
            repository.setDynamicColors(false)
            assertEquals(AppPreferences(AppTheme.DARK, false), repository.preferences.first())
            repository.setTheme(AppTheme.LIGHT)
            assertEquals(AppPreferences(AppTheme.LIGHT, false), repository.preferences.first())
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test fun preferencesSurviveClosingAndReopeningTheStore() = runTest {
        val file = File(temporaryFolder.root, "persistent.preferences_pb")
        val firstJob = SupervisorJob()
        try {
            val store = PreferenceDataStoreFactory.create(
                scope = CoroutineScope(StandardTestDispatcher(testScheduler) + firstJob),
            ) { file }
            val repository = DataStorePreferencesRepository(store)
            repository.setTheme(AppTheme.DARK)
            repository.setDynamicColors(false)
        } finally {
            firstJob.cancelAndJoin()
        }
        val secondJob = SupervisorJob()
        try {
            val reopenedStore = PreferenceDataStoreFactory.create(
                scope = CoroutineScope(StandardTestDispatcher(testScheduler) + secondJob),
            ) { file }
            assertEquals(
                AppPreferences(AppTheme.DARK, false),
                DataStorePreferencesRepository(reopenedStore).preferences.first(),
            )
        } finally {
            secondJob.cancelAndJoin()
        }
    }

    @Test fun unknownThemeFallsBackWithoutDiscardingOtherSettings() = runTest {
        val job = SupervisorJob()
        try {
            val store = PreferenceDataStoreFactory.create(
                scope = CoroutineScope(StandardTestDispatcher(testScheduler) + job),
            ) { File(temporaryFolder.root, "unknown.preferences_pb") }
            val repository = DataStorePreferencesRepository(store)
            repository.setDynamicColors(false)
            store.edit { it[stringPreferencesKey("theme")] = "future_theme" }
            assertEquals(AppPreferences(AppTheme.SYSTEM, false), repository.preferences.first())
        } finally {
            job.cancelAndJoin()
        }
    }
}
