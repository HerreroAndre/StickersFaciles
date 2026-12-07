package com.dmc.stickersfaciles.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.core.settings.AppTheme
import com.dmc.stickersfaciles.core.ui.AppSpacing
import com.dmc.stickersfaciles.core.ui.ScreenContent

@Composable
fun SettingsScreen(
    padding: PaddingValues,
    state: SettingsUiState,
    dynamicColorsSupported: Boolean,
    versionName: String,
    onThemeChange: (AppTheme) -> Unit,
    onDynamicColorsChange: (Boolean) -> Unit,
    onDismissError: () -> Unit,
    integrationSettings: @Composable () -> Unit = {},
) {
    ScreenContent(padding) {
        Text(stringResource(R.string.appearance_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.theme_title), style = MaterialTheme.typography.titleMedium)
        Column(Modifier.selectableGroup()) {
            AppTheme.entries.forEach { theme ->
                val label = when (theme) {
                    AppTheme.SYSTEM -> R.string.theme_system
                    AppTheme.LIGHT -> R.string.theme_light
                    AppTheme.DARK -> R.string.theme_dark
                }
                Row(
                    modifier = Modifier.fillMaxWidth().selectable(
                        selected = state.preferences.theme == theme,
                        enabled = state.controlsEnabled,
                        role = Role.RadioButton,
                        onClick = { onThemeChange(theme) },
                    ).padding(vertical = 12.dp, horizontal = AppSpacing.small),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.medium),
                ) {
                    RadioButton(selected = state.preferences.theme == theme, onClick = null,
                        enabled = state.controlsEnabled)
                    Column {
                        Text(stringResource(label))
                        if (theme == AppTheme.SYSTEM) {
                            Text(stringResource(R.string.theme_system_description),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().toggleable(
                    value = state.preferences.dynamicColors && dynamicColorsSupported,
                    enabled = dynamicColorsSupported && state.controlsEnabled,
                    role = Role.Switch,
                    onValueChange = onDynamicColorsChange,
                ).padding(AppSpacing.medium),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.medium),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.small)) {
                    Text(stringResource(R.string.dynamic_colors_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(if (dynamicColorsSupported) R.string.dynamic_colors_description else R.string.dynamic_colors_unavailable),
                        style = MaterialTheme.typography.bodyMedium)
                }
                Switch(
                    checked = state.preferences.dynamicColors && dynamicColorsSupported,
                    onCheckedChange = null,
                    enabled = dynamicColorsSupported && state.controlsEnabled,
                )
            }
        }
        if (state.isSaving) {
            Text(stringResource(R.string.saving_preferences),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        if (state.error == PreferencesError.WRITE) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(AppSpacing.medium)) {
                    Text(stringResource(R.string.preferences_write_error),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onDismissError) { Text(stringResource(R.string.dismiss_error)) }
                }
            }
        }
        integrationSettings()
        Text(stringResource(R.string.about_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.app_version, versionName))
        Text(stringResource(R.string.development_status), style = MaterialTheme.typography.labelLarge)
        Text(stringResource(R.string.app_description))
        Text(stringResource(R.string.app_privacy), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
