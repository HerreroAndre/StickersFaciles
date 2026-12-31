package com.dmc.stickersfaciles.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class JadeColorSchemeTest {
    @Test fun lightContentPairsMeetNormalTextContrast() = verifyText(JadeLightColorScheme)
    @Test fun darkContentPairsMeetNormalTextContrast() = verifyText(JadeDarkColorScheme)

    @Test fun functionalOutlinesRemainVisibleOnContainers() {
        listOf(JadeLightColorScheme, JadeDarkColorScheme).forEach { scheme ->
            surfaces(scheme).forEach { surface -> checkContrast(scheme.outline, surface, 3.0) }
        }
    }

    private fun verifyText(c: ColorScheme) {
        listOf(
            c.onPrimary to c.primary, c.onPrimaryContainer to c.primaryContainer,
            c.onSecondary to c.secondary, c.onSecondaryContainer to c.secondaryContainer,
            c.onTertiary to c.tertiary, c.onTertiaryContainer to c.tertiaryContainer,
            c.onBackground to c.background, c.onError to c.error,
            c.onErrorContainer to c.errorContainer, c.inverseOnSurface to c.inverseSurface,
            c.onSurfaceVariant to c.surfaceVariant,
            c.onPrimaryFixed to c.primaryFixed, c.onPrimaryFixed to c.primaryFixedDim,
            c.onPrimaryFixedVariant to c.primaryFixed, c.onPrimaryFixedVariant to c.primaryFixedDim,
            c.onSecondaryFixed to c.secondaryFixed, c.onSecondaryFixed to c.secondaryFixedDim,
            c.onSecondaryFixedVariant to c.secondaryFixed, c.onSecondaryFixedVariant to c.secondaryFixedDim,
            c.onTertiaryFixed to c.tertiaryFixed, c.onTertiaryFixed to c.tertiaryFixedDim,
            c.onTertiaryFixedVariant to c.tertiaryFixed, c.onTertiaryFixedVariant to c.tertiaryFixedDim,
        ).forEach { (foreground, background) -> checkContrast(foreground, background, 4.5) }
        surfaces(c).forEach { surface ->
            checkContrast(c.onSurface, surface, 4.5)
            checkContrast(c.onSurfaceVariant, surface, 4.5)
        }
    }

    private fun surfaces(c: ColorScheme) = listOf(
        c.background, c.surface, c.surfaceBright, c.surfaceDim, c.surfaceContainerLowest,
        c.surfaceContainerLow, c.surfaceContainer, c.surfaceContainerHigh, c.surfaceContainerHighest,
    )

    // WCAG sRGB; no Android, dispositivo ni afirmación de contraste de contenido editable/dinámico.
    private fun luminance(c: Color): Double {
        fun linear(value: Float): Double = value.toDouble().let {
            if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linear(c.red) + 0.7152 * linear(c.green) + 0.0722 * linear(c.blue)
    }

    private fun checkContrast(foreground: Color, background: Color, minimum: Double) {
        val a = luminance(foreground)
        val b = luminance(background)
        val ratio = (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
        assertTrue("Contrast $ratio < $minimum ($foreground on $background)", ratio >= minimum)
    }
}
