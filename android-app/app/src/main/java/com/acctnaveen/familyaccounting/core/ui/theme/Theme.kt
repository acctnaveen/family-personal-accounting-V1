
package com.acctnaveen.familyaccounting.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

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
    error = ErrorColor
)

@Composable
fun FamilyAccountingTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) {
        FamilyDarkColors
    } else {
        FamilyLightColors
    }

    MaterialTheme(
        colorScheme = colors,
        typography = MaterialTheme.typography,
        content = content
    )
}
