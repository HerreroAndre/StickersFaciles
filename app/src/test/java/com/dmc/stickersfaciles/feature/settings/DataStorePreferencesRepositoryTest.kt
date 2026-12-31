package com.dmc.stickersfaciles.feature.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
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

    @Test fun emptyStoreUsesAutomaticThemeAndJade() = runTest {
        val job = SupervisorJob()
        try {
            val store = PreferenceDataStoreFactory.create(
                scope = CoroutineScope(StandardTestDispatcher(testScheduler) + job),
            ) { File(temporaryFolder.root, "empty.preferences_pb") }
            assertEquals(AppPreferences(AppTheme.SYSTEM, false), DataStorePreferencesRepository(store).preferences.first())
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test fun storedDynamicOptInSurvivesReopeningAndThemeChange() = runTest {
        val file = File(temporaryFolder.root, "existing_opt_in.preferences_pb")
        val oldJob = SupervisorJob()
        try {
            val oldStore = PreferenceDataStoreFactory.create(
                scope = CoroutineScope(StandardTestDispatcher(testScheduler) + oldJob),
            ) { file }
            // Claves persistidas anteriores a8C, sin pasar por defaults nuevos.
            oldStore.edit {
                it[booleanPreferencesKey("dynamic_colors")] = true
                it[stringPreferencesKey("theme")] = AppTheme.DARK.name
            }
        } finally {
            oldJob.cancelAndJoin()
        }
        val job = SupervisorJob()
        try {
            val reopened = PreferenceDataStoreFactory.create(
                scope = CoroutineScope(StandardTestDispatcher(testScheduler) + job),
            ) { file }
            val repository = DataStorePreferencesRepository(reopened)
            assertEquals(AppPreferences(AppTheme.DARK, true), repository.preferences.first())
            repository.setTheme(AppTheme.LIGHT)
            assertEquals(AppPreferences(AppTheme.LIGHT, true), repository.preferences.first())
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test fun existingThemeWithoutDynamicKeyUsesJadeWithoutWritingADefault() = runTest {
        val job = SupervisorJob()
        try {
            val store = PreferenceDataStoreFactory.create(
                scope = CoroutineScope(StandardTestDispatcher(testScheduler) + job),
            ) { File(temporaryFolder.root, "existing_theme.preferences_pb") }
            store.edit { it[stringPreferencesKey("theme")] = AppTheme.DARK.name }
            val repository = DataStorePreferencesRepository(store)
            assertEquals(AppPreferences(AppTheme.DARK, false), repository.preferences.first())
            assertEquals(null, store.data.first()[booleanPreferencesKey("dynamic_colors")])
            repository.setDynamicColors(true)
            assertEquals(AppPreferences(AppTheme.DARK, true), repository.preferences.first())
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

    @Test fun columnsSurviveReopeningAndPreserveOtherVisualChoices() = runTest {
        val file = File(temporaryFolder.root, "columns.preferences_pb")
        val firstJob = SupervisorJob()
        try {
            val store = PreferenceDataStoreFactory.create(
                scope = CoroutineScope(StandardTestDispatcher(testScheduler) + firstJob),
            ) { file }
            val repository = DataStorePreferencesRepository(store)
            assertEquals(2, repository.preferences.first().libraryColumns)
            repository.setTheme(AppTheme.DARK)
            repository.setDynamicColors(true)
            repository.setLibraryColumns(3)
        } finally { firstJob.cancelAndJoin() }
        val job = SupervisorJob()
        try {
            val store = PreferenceDataStoreFactory.create(
                scope = CoroutineScope(StandardTestDispatcher(testScheduler) + job),
            ) { file }
            val repository = DataStorePreferencesRepository(store)
            assertEquals(AppPreferences(AppTheme.DARK, true, 3), repository.preferences.first())
            repository.setTheme(AppTheme.LIGHT)
            assertEquals(AppPreferences(AppTheme.LIGHT, true, 3), repository.preferences.first())
            repository.setLibraryColumns(2)
            assertEquals(AppPreferences(AppTheme.LIGHT, true, 2), repository.preferences.first())
        } finally { job.cancelAndJoin() }
    }

    @Test fun malformedColumnPreferenceFallsBackWithoutResettingExistingChoices() = runTest {
        val job = SupervisorJob()
        try {
            val store = PreferenceDataStoreFactory.create(
                scope = CoroutineScope(StandardTestDispatcher(testScheduler) + job),
            ) { File(temporaryFolder.root, "invalid_columns.preferences_pb") }
            val repository = DataStorePreferencesRepository(store)
            repository.setDynamicColors(true)
            store.edit { it[androidx.datastore.preferences.core.intPreferencesKey("library_columns")] = 99 }
            assertEquals(AppPreferences(AppTheme.SYSTEM, true, 2), repository.preferences.first())
            assertEquals(99, store.data.first()[androidx.datastore.preferences.core.intPreferencesKey("library_columns")])
            repository.setLibraryColumns(-1)
            assertEquals(AppPreferences(AppTheme.SYSTEM, true, 2), repository.preferences.first())
        } finally { job.cancelAndJoin() }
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
