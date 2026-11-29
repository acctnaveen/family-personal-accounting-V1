package com.acctnaveen.familyaccounting.core.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable

private val AppColorScheme = lightColorScheme(
    primary = Primary,
    secondary = Secondary,
    background = Background
)

@Composable
fun FamilyAccountingTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AppColorScheme,
        content = content
    )
}
