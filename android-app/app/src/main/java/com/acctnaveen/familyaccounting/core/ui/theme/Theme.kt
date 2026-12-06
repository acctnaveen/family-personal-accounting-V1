package com.acctnaveen.familyaccounting.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

private val FamilyLightColors = lightColorScheme(
    primary = ElectricBlue,
    onPrimary = LightSurface,
    primaryContainer = Color(0xFFE3ECFF),
    onPrimaryContainer = NavyDark,
    secondary = TealPrimary,
    onSecondary = LightSurface,
    secondaryContainer = TealLight,
    onSecondaryContainer = NavyDark,
    tertiary = VioletAccent,
    onTertiary = LightSurface,
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightBorder,
    onSurfaceVariant = LightSecondaryText,
    outline = LightSecondaryText,
    outlineVariant = LightBorder,
    surfaceTint = ElectricBlue,
    error = ErrorColor
)

private val FamilyDarkColors = darkColorScheme(
    primary = Color(0xFF75A7FF),
    onPrimary = Color(0xFF071426),
    primaryContainer = Color(0xFF173B70),
    onPrimaryContainer = Color(0xFFDCE9FF),
    secondary = Color(0xFF5CE1D5),
    onSecondary = Color(0xFF062B2A),
    secondaryContainer = Color(0xFF124B4A),
    onSecondaryContainer = Color(0xFFB9FFF7),
    tertiary = Color(0xFFC4A5FF),
    onTertiary = Color(0xFF28104F),
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkBorder,
    onSurfaceVariant = DarkSecondaryText,
    outline = DarkSecondaryText,
    outlineVariant = DarkBorder,
    surfaceTint = CyanAccent,
    error = Color(0xFFFF7777)
)

private val FamilyShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp)
)

private val FamilyTypography = Typography().let { base ->
    base.copy(
        headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Bold),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    )
}

@Composable
fun FamilyAccountingTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) FamilyDarkColors else FamilyLightColors
    MaterialTheme(
        colorScheme = colors,
        typography = FamilyTypography,
        shapes = FamilyShapes,
        content = content
    )
}
