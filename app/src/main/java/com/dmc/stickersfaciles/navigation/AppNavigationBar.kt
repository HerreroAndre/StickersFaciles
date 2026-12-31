package com.dmc.stickersfaciles.navigation

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dmc.stickersfaciles.core.ui.AppDimensions
import com.dmc.stickersfaciles.core.ui.AppIcons

/** Barra raíz reemplazable por un slot contextual; no contiene estado de selección de Biblioteca. */
@Composable
internal fun AppNavigationBar(
    route: String,
    onNavigate: (MainDestination) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    NavigationBar(
        containerColor = colors.surfaceContainer,
        contentColor = colors.onSurface,
        tonalElevation = 0.dp,
    ) {
        MainDestination.entries.forEach { destination ->
            NavigationBarItem(
                modifier = Modifier.heightIn(min = AppDimensions.minimumTouchTarget)
                    .testTag("nav_" + destination.route),
                selected = route == destination.route,
                onClick = { onNavigate(destination) },
                icon = {
                    Icon(
                        imageVector = when (destination) {
                            MainDestination.LIBRARY -> AppIcons.Library
                            MainDestination.PACKS -> AppIcons.Packs
                            MainDestination.CREATE -> AppIcons.Create
                            MainDestination.WHATSAPP -> AppIcons.Chat
                        },
                        // La etiqueta proporciona el nombre al único nodo seleccionable M3 (Role.Tab).
                        contentDescription = null,
                        modifier = Modifier.size(AppDimensions.icon),
                    )
                },
                label = {
                    Text(
                        stringResource(destination.label),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.onSecondaryContainer,
                    selectedTextColor = colors.onSurface,
                    indicatorColor = colors.secondaryContainer,
                    unselectedIconColor = colors.onSurfaceVariant,
                    unselectedTextColor = colors.onSurfaceVariant,
                ),
            )
        }
    }
}
