
package com.acctnaveen.familyaccounting.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight

private val FamilyLightColors = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = LightSurface,
    primaryContainer = TealLight,
    onPrimaryContainer = NavyDark,
    secondary = TealPrimary,
    onSecondary = LightSurface,
    tertiary = AmberAccent,
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightBorder,
    onSurfaceVariant = LightSecondaryText,
    outline = LightSecondaryText,
    outlineVariant = LightBorder,
    surfaceTint = TealPrimary,
    error = ErrorColor
)

private val FamilyDarkColors = darkColorScheme(
    primary = TealPrimary,
    onPrimary = DarkBackground,
    primaryContainer = NavyPrimary,
    onPrimaryContainer = DarkText,
    secondary = TealLight,
    onSecondary = NavyDark,
    tertiary = AmberAccent,
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkBorder,
    onSurfaceVariant = DarkSecondaryText,
    outline = DarkSecondaryText,
    outlineVariant = DarkBorder,
    surfaceTint = TealLight,
    error = ErrorColor
)

private val FamilyTypography = Typography().let { base ->
    base.copy(
        headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Bold),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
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
        content = content
    )
}
