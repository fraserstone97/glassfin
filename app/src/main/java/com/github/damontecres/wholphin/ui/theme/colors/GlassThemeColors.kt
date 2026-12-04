package com.github.damontecres.wholphin.ui.theme.colors

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.darkColorScheme
import com.github.damontecres.wholphin.ui.theme.ThemeColors

/**
 * Glassfin's one palette: tvOS's dark appearance. Pages are black, platters (dialogs, menus,
 * cards) are Apple's #2C2C2E family, labels white with Apple's secondary/tertiary opacities, and
 * focus is a near-white plate with black text, as on every tvOS control. Used for the screens
 * still drawn with Wholphin's components, so they sit with the glass ones.
 */
val GlassThemeColors =
    object : ThemeColors {
        private val white = Color(0xFFFFFFFF)
        private val black = Color(0xFF000000)
        private val plate = Color(0xFFEBEBEB)
        private val platter = Color(0xFF2C2C2E)
        private val platterHigh = Color(0xFF3A3A3C)
        private val platterLow = Color(0xFF1C1C1E)
        private val secondaryLabel = Color(0x99EBEBF5)
        private val red = Color(0xFFFF453A)

        override val darkScheme: androidx.tv.material3.ColorScheme =
            darkColorScheme(
                primary = plate,
                onPrimary = black,
                primaryContainer = platterHigh,
                onPrimaryContainer = white,
                inversePrimary = black,
                secondary = Color(0xFF8E8E93),
                onSecondary = black,
                secondaryContainer = platter,
                onSecondaryContainer = white,
                tertiary = plate,
                onTertiary = black,
                tertiaryContainer = platterHigh,
                onTertiaryContainer = white,
                background = black,
                onBackground = white,
                surface = black,
                onSurface = white,
                surfaceVariant = platter,
                onSurfaceVariant = secondaryLabel,
                surfaceTint = Color(0xFF636366),
                inverseSurface = plate,
                inverseOnSurface = black,
                error = red,
                onError = white,
                errorContainer = Color(0xFF5C1A16),
                onErrorContainer = white,
                border = plate,
                borderVariant = Color(0x33FFFFFF),
                scrim = black,
            )

        override val lightScheme: androidx.tv.material3.ColorScheme = darkScheme

        override val darkSchemeMaterial: ColorScheme =
            androidx.compose.material3.darkColorScheme(
                primary = plate,
                onPrimary = black,
                primaryContainer = platterHigh,
                onPrimaryContainer = white,
                inversePrimary = black,
                secondary = Color(0xFF8E8E93),
                onSecondary = black,
                secondaryContainer = platter,
                onSecondaryContainer = white,
                tertiary = plate,
                onTertiary = black,
                tertiaryContainer = platterHigh,
                onTertiaryContainer = white,
                background = black,
                onBackground = white,
                surface = platter,
                onSurface = white,
                surfaceVariant = platter,
                onSurfaceVariant = secondaryLabel,
                surfaceTint = Color(0xFF636366),
                inverseSurface = plate,
                inverseOnSurface = black,
                error = red,
                onError = white,
                errorContainer = Color(0xFF5C1A16),
                onErrorContainer = white,
                outline = Color(0x33FFFFFF),
                outlineVariant = Color(0x1FFFFFFF),
                scrim = black,
                surfaceBright = platterHigh,
                surfaceContainer = platter,
                surfaceContainerHigh = platterHigh,
                surfaceContainerHighest = Color(0xFF48484A),
                surfaceContainerLow = platterLow,
                surfaceContainerLowest = black,
                surfaceDim = platterLow,
            )

        override val lightSchemeMaterial: ColorScheme = darkSchemeMaterial
    }
