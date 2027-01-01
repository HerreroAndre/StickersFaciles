package com.dmc.stickersfaciles.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import com.dmc.stickersfaciles.core.ui.ErrorMessage
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.material3.TopAppBarDefaults
import com.dmc.stickersfaciles.core.ui.AppDimensions
import com.dmc.stickersfaciles.core.ui.AppMotion
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.settings.AppTheme
import com.dmc.stickersfaciles.core.ui.AppIcons
import com.dmc.stickersfaciles.core.ui.AppSpacing
import com.dmc.stickersfaciles.feature.editor.CreateScreen
import com.dmc.stickersfaciles.feature.library.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import com.dmc.stickersfaciles.feature.packs.PacksScreen
import com.dmc.stickersfaciles.feature.settings.PreferencesError
import com.dmc.stickersfaciles.feature.settings.SettingsScreen
import com.dmc.stickersfaciles.feature.settings.SettingsUiState
import com.dmc.stickersfaciles.feature.whatsapp.WhatsAppScreen

internal enum class MainDestination(val route: String, val label: Int) {
    LIBRARY("library", R.string.nav_library),
    PACKS("packs", R.string.nav_packs),
    CREATE("create", R.string.nav_create),
    WHATSAPP("whatsapp", R.string.nav_whatsapp),
}

private const val SETTINGS_ROUTE = "settings"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickersFacilesApp(
    settings: SettingsUiState,
    dynamicColorsSupported: Boolean,
    versionName: String,
    onThemeChange: (AppTheme) -> Unit,
    onDynamicColorsChange: (Boolean) -> Unit,
    onRetryPreferences: () -> Unit,
    onDismissError: () -> Unit,
    libraryViewModel: com.dmc.stickersfaciles.feature.library.LibraryViewModel? = null,
    integrationViewModel: com.dmc.stickersfaciles.feature.whatsapp.IntegrationViewModel? = null,
    candidateImages: com.dmc.stickersfaciles.feature.whatsapp.CandidateImages? = null,
    notificationsAllowed: () -> Boolean = { false },
    candidateRequest: Int = 0,
    trashRequest: Int = 0,
    sharedDraft: String? = null,
    onSharedDraftOpened: (String) -> Unit = {},
    exportViewModel: com.dmc.stickersfaciles.feature.whatsapp.export.ExportViewModel? = null,
    editorViewModel: com.dmc.stickersfaciles.feature.editor.EditorViewModel? = null,
    showMainNavigation: Boolean = true,
    contextualBottomBar: (@Composable () -> Unit)? = null,
    onLibraryColumnsChange: (Int) -> Unit = {},
) {
    if (settings.isLoading || settings.error == PreferencesError.READ) {
        PreferencesStartup(settings.isLoading, onRetryPreferences)
        return
    }

    val navController = rememberNavController()
    var libraryBrowser by rememberSaveable(stateSaver = LibraryBrowserSaver) { mutableStateOf(LibraryBrowserState()) }
    var organizingIds by rememberSaveable { mutableStateOf(listOf<String>()) }
    val libraryState = libraryViewModel?.state?.collectAsStateWithLifecycle()?.value ?: LibraryUiState(loading = false)
    val selectedIds = libraryBrowser.selection.ids.intersect(libraryBrowser.visible(libraryState.library).map { it.id }.toSet())
    val snackbar = remember { SnackbarHostState() }
    val feedbackScope = androidx.compose.runtime.rememberCoroutineScope()
    val savedMessage = stringResource(R.string.save_success)
    val exportBusyFlow = remember(exportViewModel) { exportViewModel?.state?.map { it.busy }?.distinctUntilChanged() }
    val exportBusy = exportBusyFlow?.collectAsStateWithLifecycle(initialValue = true)?.value == true
    val undo = libraryViewModel?.trashUndo?.collectAsStateWithLifecycle()?.value
    val movedMessage = stringResource(R.string.trash_moved)
    val undoLabel = stringResource(R.string.trash_undo)
    LaunchedEffect(undo) {
        undo?.let { token ->
            if (token.generations.isNotEmpty() && snackbar.showSnackbar(movedMessage, undoLabel,
                    withDismissAction = true) == SnackbarResult.ActionPerformed) libraryViewModel.undoTrash(token)
            libraryViewModel?.dismissUndo(token)
        }
    }
    val openDetail: (String) -> Unit = { id ->
        if (activeDetailSticker(libraryState.library, id) != null)
            navController.navigate("sticker/" + android.net.Uri.encode(id)) { launchSingleTop = true }
    }
    var exportSelection by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(listOf<String>()) }
    var exportName by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("") }
    var managerPack by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var managerIncoming by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(listOf<String>()) }
    var localPackRequest by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var exportSource by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val openExport: (List<String>, String, String?) -> Unit = { ids, name, source ->
        if (exportViewModel?.state?.value?.busy != true) {
            exportViewModel?.clear()
            exportSelection = ids; exportName = name; exportSource = source
        }
        navController.navigate("export") { launchSingleTop = true }
    }
    com.dmc.stickersfaciles.feature.whatsapp.export.ExportLauncher(exportViewModel)
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route ?: MainDestination.LIBRARY.route
    val isCandidates = route == "candidates?source={source}"
    val isDetail = route == "sticker/{stickerId}"
    val isSettings = isDetail || route == "storage" || route == "trash" || route == SETTINGS_ROUTE || isCandidates || route == "export" || route == "exportManager" || route == "editor"
    androidx.compose.runtime.LaunchedEffect(candidateRequest) {
        if (candidateRequest > 0) navController.navigate("candidates") { launchSingleTop = true }
    }
    val sharedEditorFlow = androidx.compose.runtime.remember(editorViewModel) {
        editorViewModel?.state?.map { it.busy to it.project?.id }?.distinctUntilChanged()
    }
    val sharedEditorState = if(sharedDraft != null) sharedEditorFlow?.collectAsStateWithLifecycle(initialValue = true to null)?.value else null
    var sharedOpening by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(sharedDraft, sharedEditorState?.first, sharedEditorState?.second) {
        if(sharedDraft != null && editorViewModel != null && sharedEditorState?.first == false) {
            if(sharedEditorState.second == sharedDraft) {
                navController.navigate("editor") { launchSingleTop = true }
                onSharedDraftOpened(sharedDraft)
            } else if(sharedOpening != sharedDraft) {
                sharedOpening = sharedDraft
                editorViewModel.open(sharedDraft)
                navController.navigate("editor") { launchSingleTop = true }
            }
        }
    }
    androidx.compose.runtime.LaunchedEffect(trashRequest) {
        if(trashRequest > 0) navController.navigate("trash") { launchSingleTop = true }
    }
    val conflicts = libraryViewModel?.repository?.trashConflicts?.collectAsStateWithLifecycle(initialValue = emptySet())?.value.orEmpty()
    if(conflicts.isNotEmpty()) androidx.compose.material3.AlertDialog(
        onDismissRequest = { libraryViewModel?.repository?.dismissTrashConflict() },
        title = { Text(stringResource(R.string.trash_title)) },
        text = { Text(stringResource(R.string.trash_import_conflict)) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = {
            libraryViewModel?.repository?.dismissTrashConflict()
            navController.navigate("trash") { launchSingleTop = true }
        }) { Text(stringResource(R.string.trash_review)) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { libraryViewModel?.repository?.dismissTrashConflict() }) { Text(stringResource(R.string.cancel)) } })
    val current = MainDestination.entries.firstOrNull { it.route == route } ?: MainDestination.LIBRARY

    if (organizingIds.isNotEmpty()) OrganizeDialog(organizingIds.toSet(), libraryState.library, libraryViewModel) { organizingIds = emptyList() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            if (route != "editor" && !isDetail && route != MainDestination.PACKS.route) TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                title = {
                    Text(stringResource(
                        if (route == "storage") R.string.storage_title
                        else if (route == "trash") R.string.trash_title
                        else if (route == "exportManager") R.string.manage_title
                        else if (route == "export") R.string.export_action
                        else if (isCandidates) R.string.sync_candidates
                        else if (isSettings) R.string.settings_title
                        else if (current == MainDestination.LIBRARY) R.string.nav_library
                        else current.label
                    ), style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() })
                },
                navigationIcon = {
                    if (isSettings) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(AppIcons.Back, contentDescription = stringResource(R.string.navigate_back),
                                modifier = Modifier.size(AppDimensions.icon))
                        }
                    }
                },
                actions = {
                    if (current == MainDestination.LIBRARY && !isSettings) {
                        IconButton(onClick = {
                            navController.navigate(SETTINGS_ROUTE) { launchSingleTop = true }
                        }) {
                            Icon(AppIcons.Settings, contentDescription = stringResource(R.string.open_settings),
                                modifier = Modifier.size(AppDimensions.icon))
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (!isSettings) {
                if (contextualBottomBar != null) contextualBottomBar()
                else if (route == MainDestination.LIBRARY.route && libraryBrowser.selection.active)
                    LibrarySelectionBar(selectedIds, libraryViewModel,
                        onExit = { libraryBrowser = libraryBrowser.copy(selection = StickerSelection()) },
                        onOrganize = { organizingIds = selectedIds.toList() },
                        onExport = { openExport(selectedIds.toList(), "", null) })
                else if (showMainNavigation) AppNavigationBar(route, navController::navigateMain)
            }
        },
    ) { padding ->
        NavHost(
            navController, startDestination = MainDestination.LIBRARY.route,
            enterTransition = { fadeIn(tween(AppMotion.navigationMillis)) },
            exitTransition = { fadeOut(tween(AppMotion.navigationMillis)) },
            popEnterTransition = { fadeIn(tween(AppMotion.navigationMillis)) },
            popExitTransition = { fadeOut(tween(AppMotion.navigationMillis)) },
        ) {
            composable(MainDestination.LIBRARY.route) {
                LibraryScreen(
                    padding,
                    onCreate = { navController.navigateMain(MainDestination.CREATE) },
                    vm = libraryViewModel,
                    onOpenDetail = openDetail,
                    columns = settings.preferences.libraryColumns,
                    onColumnsChange = onLibraryColumnsChange,
                    columnsEnabled = settings.controlsEnabled,
                    preferenceError = settings.error == PreferencesError.WRITE,
                    browser = libraryBrowser,
                    onBrowserChange = { libraryBrowser = it },
                )
            }
            composable(MainDestination.PACKS.route) { PacksScreen(padding, libraryViewModel, openExport, localPackRequest, onOpenDetail = openDetail) }
            composable(MainDestination.CREATE.route) { CreateScreen(padding, editorViewModel, libraryViewModel) { navController.navigate("editor") } }
            composable("sticker/{stickerId}", arguments = listOf(androidx.navigation.navArgument("stickerId") {
                type = androidx.navigation.NavType.StringType
            })) { entry ->
                StickerDetailScreen(entry.arguments?.getString("stickerId").orEmpty(),
                    libraryState.library, libraryViewModel, padding,
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> editorViewModel?.create(sticker = id); navController.navigate("editor") },
                    onExport = openExport, loading = libraryState.loading, error = libraryState.error)
            }
            composable("editor") {
                com.dmc.stickersfaciles.feature.editor.EditorScreen(padding, editorViewModel, libraryViewModel,
                    onClose = { navController.popBackStack() },
                    onLibrary = {
                        navController.popBackStack(); navController.navigateMain(MainDestination.LIBRARY)
                        feedbackScope.launch { snackbar.showSnackbar(savedMessage) }
                    },
                    onExport = { ids, name, source ->
                        navController.popBackStack(); openExport(ids, name, source)
                        feedbackScope.launch { snackbar.showSnackbar(savedMessage) }
                    }, exportAvailable = !exportBusy, exportReady = { exportViewModel?.state?.value?.busy != true })
            }
            composable(MainDestination.WHATSAPP.route) {
                WhatsAppScreen(padding, integrationViewModel, libraryVm = libraryViewModel,
                    onReview = { id -> navController.navigate(if (id == null) "candidates" else "candidates?source=$id") { launchSingleTop = true } },
                    onManualImport = { navController.navigateMain(MainDestination.LIBRARY) },
                    exportVm = exportViewModel, onExport = { openExport(emptyList(), "", null) },
                    onManage = { managerPack = null; managerIncoming = emptyList(); navController.navigate("exportManager") })
            }
            composable("candidates?source={source}", arguments = listOf(androidx.navigation.navArgument("source") {
                type = androidx.navigation.NavType.StringType; nullable = true; defaultValue = null
            })) { entry ->
                com.dmc.stickersfaciles.feature.whatsapp.CandidatesScreen(padding, integrationViewModel, candidateImages, entry.arguments?.getString("source"))
            }
            composable("export") {
                com.dmc.stickersfaciles.feature.whatsapp.export.ExportScreen(padding, libraryViewModel, exportViewModel, exportSelection, exportName, exportSource,
                    onAddTo = { id, ids -> managerPack = id; managerIncoming = ids; navController.navigate("exportManager") },
                    onEdit = { id -> editorViewModel?.create(sticker=id);navController.navigate("editor") })
            }
            composable("exportManager") {
                com.dmc.stickersfaciles.feature.whatsapp.export.ExportManagerScreen(padding, exportViewModel, libraryViewModel, managerPack, managerIncoming,
                    onLocal = { id -> localPackRequest = id; navController.navigateMain(MainDestination.PACKS) })
            }
            composable("storage") {
                val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as? com.dmc.stickersfaciles.StickersFacilesApplication
                if(app != null && libraryViewModel != null) {
                    val factory = androidx.compose.runtime.remember(app) {
                        androidx.lifecycle.viewmodel.viewModelFactory { initializer { com.dmc.stickersfaciles.feature.storage.StorageViewModel(app.storageRepository) } }
                    }
                    val vm: com.dmc.stickersfaciles.feature.storage.StorageViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = factory)
                    com.dmc.stickersfaciles.feature.storage.StorageScreen(padding,vm,libraryViewModel,
                        onTrash = { navController.navigate("trash") },
                        onOpenDetail = openDetail)
                }
            }
            composable("trash") {
                libraryViewModel?.let { library ->
                    val factory = androidx.compose.runtime.remember(library.repository) {
                        androidx.lifecycle.viewmodel.viewModelFactory { initializer { com.dmc.stickersfaciles.feature.trash.TrashViewModel(library.repository) } }
                    }
                    val trashVm: com.dmc.stickersfaciles.feature.trash.TrashViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = factory)
                    com.dmc.stickersfaciles.feature.trash.TrashScreen(padding,trashVm,library)
                }
            }
            composable(SETTINGS_ROUTE) {
                SettingsScreen(padding, settings, dynamicColorsSupported, versionName,
                    onThemeChange, onDynamicColorsChange, onDismissError,
                    integrationSettings = {
                        androidx.compose.material3.TextButton(onClick = { navController.navigate("storage") }) { Text(stringResource(R.string.storage_title)) }
                        androidx.compose.material3.TextButton(onClick = { navController.navigate("trash") }) { Text(stringResource(R.string.trash_title)) }
                        com.dmc.stickersfaciles.feature.whatsapp.SyncSettings(integrationViewModel, notificationsAllowed)
                    })
            }
        }
    }
}

private fun NavHostController.navigateMain(destination: MainDestination) {
    if (currentDestination?.route == destination.route) return
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun PreferencesStartup(isLoading: Boolean, onRetry: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.safeDrawingPadding().padding(AppSpacing.large),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.medium, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (isLoading) CircularProgressIndicator()
            if (isLoading) {
                Text(stringResource(R.string.loading_preferences), style = MaterialTheme.typography.bodyLarge)
            } else {
                ErrorMessage(stringResource(R.string.preferences_read_error), onRetry)
            }
        }
    }
}
