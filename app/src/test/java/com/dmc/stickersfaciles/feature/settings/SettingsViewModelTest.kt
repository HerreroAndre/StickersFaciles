package com.dmc.stickersfaciles.feature.settings

import androidx.lifecycle.ViewModelStore
import com.dmc.stickersfaciles.core.settings.AppPreferences
import com.dmc.stickersfaciles.core.settings.AppTheme
import com.dmc.stickersfaciles.core.settings.PreferencesRepository
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = ViewModelStore()

    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    private fun model(repository: PreferencesRepository) = SettingsViewModel(repository).also {
        store.put("settings", it)
    }

    @Test fun startsLoadingThenExposesPersistedSettings() = runTest(dispatcher) {
        val model = model(FakeRepository(AppPreferences(AppTheme.DARK, false)))
        assertTrue(model.uiState.value.isLoading)
        assertFalse(model.uiState.value.controlsEnabled)
        advanceUntilIdle()
        assertEquals(AppPreferences(AppTheme.DARK, false), model.uiState.value.preferences)
        assertTrue(model.uiState.value.controlsEnabled)
    }

    @Test fun changesAreAppliedFromRepositoryEmissions() = runTest(dispatcher) {
        val repository = FakeRepository()
        val model = model(repository)
        advanceUntilIdle()
        model.setTheme(AppTheme.LIGHT)
        advanceUntilIdle()
        model.setDynamicColors(false)
        advanceUntilIdle()
        assertEquals(AppPreferences(AppTheme.LIGHT, false), model.uiState.value.preferences)
        assertFalse(model.uiState.value.isSaving)
        assertNull(model.uiState.value.error)
    }

    @Test fun writeFailureKeepsLastSavedPreferencesAndCanBeRetried() = runTest(dispatcher) {
        val repository = FakeRepository()
        val model = model(repository)
        advanceUntilIdle()
        repository.failWrite = true
        model.setTheme(AppTheme.DARK)
        advanceUntilIdle()
        assertEquals(AppTheme.SYSTEM, model.uiState.value.preferences.theme)
        assertEquals(PreferencesError.WRITE, model.uiState.value.error)
        assertTrue(model.uiState.value.controlsEnabled)
        repository.failWrite = false
        model.setTheme(AppTheme.DARK)
        advanceUntilIdle()
        assertEquals(AppTheme.DARK, model.uiState.value.preferences.theme)
        assertNull(model.uiState.value.error)
    }

    @Test fun readFailureHasExplicitRetryAndDisabledControls() = runTest(dispatcher) {
        val repository = FakeRepository().apply { failRead = true }
        val model = model(repository)
        advanceUntilIdle()
        assertFalse(model.uiState.value.isLoading)
        assertEquals(PreferencesError.READ, model.uiState.value.error)
        assertFalse(model.uiState.value.controlsEnabled)
        repository.failRead = false
        model.retryLoading()
        advanceUntilIdle()
        assertNull(model.uiState.value.error)
        assertTrue(model.uiState.value.controlsEnabled)
    }

    @Test fun repeatedChangesWhileSavingDoNotRace() = runTest(dispatcher) {
        val repository = FakeRepository()
        val model = model(repository)
        advanceUntilIdle()
        val gate = CompletableDeferred<Unit>()
        repository.writeGate = gate
        model.setTheme(AppTheme.DARK)
        model.setTheme(AppTheme.LIGHT)
        assertTrue(model.uiState.value.isSaving)
        assertFalse(model.uiState.value.controlsEnabled)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(AppTheme.DARK, model.uiState.value.preferences.theme)
        assertEquals(1, repository.writes)
    }

    @Test fun externalPreferenceEmissionUpdatesTheUi() = runTest(dispatcher) {
        val repository = FakeRepository()
        val model = model(repository)
        advanceUntilIdle()
        repository.values.value = AppPreferences(AppTheme.DARK, false)
        advanceUntilIdle()
        assertEquals(AppPreferences(AppTheme.DARK, false), model.uiState.value.preferences)
    }

    @Test fun columnPreferenceComesFromSavedEmission() = runTest(dispatcher) {
        val repository = FakeRepository(AppPreferences(AppTheme.DARK, true))
        val model = model(repository)
        advanceUntilIdle()
        model.setLibraryColumns(3)
        advanceUntilIdle()
        assertEquals(AppPreferences(AppTheme.DARK, true, 3), model.uiState.value.preferences)
        assertFalse(model.uiState.value.isSaving)
    }

    @Test fun columnWriteFailureKeepsSavedValueAndCanRetry() = runTest(dispatcher) {
        val repository = FakeRepository()
        val model = model(repository)
        advanceUntilIdle()
        repository.failWrite = true
        model.setLibraryColumns(3)
        advanceUntilIdle()
        assertEquals(2, model.uiState.value.preferences.libraryColumns)
        assertEquals(PreferencesError.WRITE, model.uiState.value.error)
        repository.failWrite = false
        model.setLibraryColumns(3)
        advanceUntilIdle()
        assertEquals(3, model.uiState.value.preferences.libraryColumns)
        assertNull(model.uiState.value.error)
    }

    private class FakeRepository(initial: AppPreferences = AppPreferences()) : PreferencesRepository {
        val values = MutableStateFlow(initial)
        var failRead = false
        var failWrite = false
        var writes = 0
        var writeGate: CompletableDeferred<Unit>? = null
        override val preferences: Flow<AppPreferences> = flow {
            if (failRead) throw IOException("read failed")
            emitAll(values)
        }
        override suspend fun setTheme(theme: AppTheme) {
            beforeWrite()
            values.value = values.value.copy(theme = theme)
        }
        override suspend fun setDynamicColors(enabled: Boolean) {
            beforeWrite()
            values.value = values.value.copy(dynamicColors = enabled)
        }
        override suspend fun setLibraryColumns(columns: Int) {
            beforeWrite()
            values.value = values.value.copy(libraryColumns = com.dmc.stickersfaciles.core.settings.validLibraryColumns(columns))
        }
        private suspend fun beforeWrite() {
            writeGate?.await()
            if (failWrite) throw IOException("write failed")
            writes++
        }
    }
}
