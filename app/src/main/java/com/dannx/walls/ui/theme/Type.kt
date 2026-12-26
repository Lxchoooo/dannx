package com.dannx.walls.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.dannx.walls.R

/**
 * Google Sans Flex es la tipografía de Material 3 Expressive y la licencia
 * OFL permite incluirla. Se usan instancias estáticas del TTF variable
 * generadas con `scripts/generate_font_instances.py`: cada rol lleva su
 * corte óptico y un ancho expandido (display 118, headline 114, título 110,
 * cuerpo 104), que es el gesto visual de la familia.
 */
private val DisplayFlex = FontFamily(
    Font(R.font.google_sans_flex_display_regular, FontWeight.Normal),
    Font(R.font.google_sans_flex_display_medium, FontWeight.Medium),
)

private val HeadlineFlex = FontFamily(
    Font(R.font.google_sans_flex_headline_regular, FontWeight.Normal),
    Font(R.font.google_sans_flex_headline_medium, FontWeight.Medium),
)

private val TitleFlex = FontFamily(
    Font(R.font.google_sans_flex_title_regular, FontWeight.Normal),
    Font(R.font.google_sans_flex_title_medium, FontWeight.Medium),
    Font(R.font.google_sans_flex_title_bold, FontWeight.Bold),
)

private val BodyFlex = FontFamily(
    Font(R.font.google_sans_flex_body_regular, FontWeight.Normal),
    Font(R.font.google_sans_flex_body_medium, FontWeight.Medium),
    Font(R.font.google_sans_flex_body_bold, FontWeight.Bold),
)

private fun style(
    family: FontFamily,
    size: Int,
    lineHeight: Int,
    weight: FontWeight,
    tracking: Double = 0.0,
): TextStyle = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.sp,
)

private val Regular = FontWeight.Normal
private val Medium = FontWeight.Medium
private val Bold = FontWeight.Bold

/**
 * Escala tipográfica expresiva: tamaños y alturas de línea del spec, más los
 * quince estilos *emphasized* que crean contraste de peso sin cambiar el
 * layout.
 */
internal val DannXTypography: Typography = Typography().copy(
    displayLarge = style(DisplayFlex, 57, 64, Regular),
    displayMedium = style(DisplayFlex, 45, 52, Regular),
    displaySmall = style(DisplayFlex, 36, 44, Regular),
    headlineLarge = style(HeadlineFlex, 32, 40, Regular),
    headlineMedium = style(HeadlineFlex, 28, 36, Regular),
    headlineSmall = style(HeadlineFlex, 24, 32, Regular),
    titleLarge = style(TitleFlex, 22, 28, Regular),
    titleMedium = style(TitleFlex, 16, 24, Medium),
    titleSmall = style(TitleFlex, 14, 20, Medium),
    bodyLarge = style(BodyFlex, 16, 24, Regular),
    bodyMedium = style(BodyFlex, 14, 20, Regular),
    bodySmall = style(BodyFlex, 12, 16, Regular, tracking = 0.1),
    labelLarge = style(BodyFlex, 14, 20, Medium),
    labelMedium = style(BodyFlex, 12, 16, Medium, tracking = 0.1),
    labelSmall = style(BodyFlex, 11, 16, Medium, tracking = 0.1),

    displayLargeEmphasized = style(DisplayFlex, 57, 64, Medium),
    displayMediumEmphasized = style(DisplayFlex, 45, 52, Medium),
    displaySmallEmphasized = style(DisplayFlex, 36, 44, Medium),
    headlineLargeEmphasized = style(HeadlineFlex, 32, 40, Medium),
    headlineMediumEmphasized = style(HeadlineFlex, 28, 36, Medium),
    headlineSmallEmphasized = style(HeadlineFlex, 24, 32, Medium),
    titleLargeEmphasized = style(TitleFlex, 22, 28, Medium),
    titleMediumEmphasized = style(TitleFlex, 16, 24, Bold),
    titleSmallEmphasized = style(TitleFlex, 14, 20, Bold),
    bodyLargeEmphasized = style(BodyFlex, 16, 24, Medium),
    bodyMediumEmphasized = style(BodyFlex, 14, 20, Medium),
    bodySmallEmphasized = style(BodyFlex, 12, 16, Medium, tracking = 0.1),
    labelLargeEmphasized = style(BodyFlex, 14, 20, Bold),
    labelMediumEmphasized = style(BodyFlex, 12, 16, Bold, tracking = 0.1),
    labelSmallEmphasized = style(BodyFlex, 11, 16, Bold, tracking = 0.1),
)
