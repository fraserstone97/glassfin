package com.github.damontecres.wholphin.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.tv.material3.MaterialTheme
import com.github.damontecres.wholphin.preferences.AppThemeColors

val LocalTheme =
    compositionLocalOf<AppThemeColors> { AppThemeColors.PURPLE }

@Composable
fun WholphinTheme(
    darkTheme: Boolean = true,
    appThemeColors: AppThemeColors = AppThemeColors.PURPLE,
    content: @Composable () -> Unit,
) {
    // Glassfin draws everything in tvOS's dark palette, whatever Wholphin theme is chosen.
    val themeColors = com.github.damontecres.wholphin.ui.theme.colors.GlassThemeColors

    val colorScheme =
        when {
            darkTheme -> themeColors.darkScheme
            else -> themeColors.lightScheme
        }
    CompositionLocalProvider(LocalTheme provides appThemeColors) {
        androidx.compose.material3.MaterialTheme(
            colorScheme = themeColors.darkSchemeMaterial,
            typography = MaterialAppTypography,
        ) {
            MaterialTheme(
                colorScheme = themeColors.darkScheme,
                typography = AppTypography,
                content = content,
            )
        }
    }
}
