package com.dmc.stickersfaciles.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.dmc.stickersfaciles.R

// TTF locales sin modificar. Procedencia, revisión, hashes y OFL en assets/licenses/FONTS-NOTICE.txt.
// La variación explícita evita simular pesos sobre el peso por defecto de cada archivo variable.
@OptIn(ExperimentalTextApi::class)
val Manrope = FontFamily(
    Font(R.font.manrope_variable, weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.manrope_variable, weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.manrope_variable, weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))),
)

@OptIn(ExperimentalTextApi::class)
val Roboto = FontFamily(
    Font(R.font.roboto_variable, weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400), FontVariation.width(100f))),
    Font(R.font.roboto_variable, weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500), FontVariation.width(100f))),
)

private fun title(size: Int, line: Int, weight: FontWeight = FontWeight.SemiBold) = TextStyle(
    fontFamily = Manrope, fontWeight = weight, fontSize = size.sp,
    lineHeight = line.sp, letterSpacing = 0.sp,
)

private fun text(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, tracking: Float = 0f) = TextStyle(
    fontFamily = Roboto, fontWeight = weight, fontSize = size.sp,
    lineHeight = line.sp, letterSpacing = tracking.sp,
)

// Todos los roles M3 quedan definidos; tamaños sp conservan el escalado del sistema.
val Typography = Typography(
    displayLarge = title(57, 64),
    displayMedium = title(45, 52),
    displaySmall = title(36, 44),
    headlineLarge = title(32, 40),
    headlineMedium = title(28, 36),
    headlineSmall = title(24, 32),
    titleLarge = title(24, 32),
    titleMedium = title(18, 26),
    titleSmall = title(16, 24, FontWeight.Medium),
    bodyLarge = text(16, 24, tracking = 0.5f),
    bodyMedium = text(14, 20, tracking = 0.25f),
    bodySmall = text(12, 18),
    labelLarge = text(14, 20, FontWeight.Medium, 0.1f),
    labelMedium = text(12, 18, FontWeight.Medium, 0.5f),
    labelSmall = text(12, 18, FontWeight.Medium, 0.5f),
)
