package com.github.damontecres.wholphin.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.tv.material3.Typography
import com.github.damontecres.wholphin.ui.glass.InterFamily

private fun TextStyle.inter() = copy(fontFamily = InterFamily)

private val tvBase = Typography()

/** Wholphin's type scale, set in Inter (Glassfin's stand-in for SF Pro, as Glass Home uses). */
val AppTypography =
    Typography(
        displayLarge = tvBase.displayLarge.inter(),
        displayMedium = tvBase.displayMedium.inter(),
        displaySmall = tvBase.displaySmall.inter(),
        headlineLarge = tvBase.headlineLarge.inter(),
        headlineMedium = tvBase.headlineMedium.inter(),
        headlineSmall = tvBase.headlineSmall.inter(),
        titleLarge = tvBase.titleLarge.inter(),
        titleMedium = tvBase.titleMedium.inter(),
        titleSmall = tvBase.titleSmall.inter(),
        bodyLarge = tvBase.bodyLarge.inter(),
        bodyMedium = tvBase.bodyMedium.inter(),
        bodySmall = tvBase.bodySmall.inter(),
        labelLarge = tvBase.labelLarge.inter(),
        labelMedium = tvBase.labelMedium.inter(),
        labelSmall = tvBase.labelSmall.inter(),
    )

private val m3Base = androidx.compose.material3.Typography()

val MaterialAppTypography =
    androidx.compose.material3.Typography(
        displayLarge = m3Base.displayLarge.inter(),
        displayMedium = m3Base.displayMedium.inter(),
        displaySmall = m3Base.displaySmall.inter(),
        headlineLarge = m3Base.headlineLarge.inter(),
        headlineMedium = m3Base.headlineMedium.inter(),
        headlineSmall = m3Base.headlineSmall.inter(),
        titleLarge = m3Base.titleLarge.inter(),
        titleMedium = m3Base.titleMedium.inter(),
        titleSmall = m3Base.titleSmall.inter(),
        bodyLarge = m3Base.bodyLarge.inter(),
        bodyMedium = m3Base.bodyMedium.inter(),
        bodySmall = m3Base.bodySmall.inter(),
        labelLarge = m3Base.labelLarge.inter(),
        labelMedium = m3Base.labelMedium.inter(),
        labelSmall = m3Base.labelSmall.inter(),
    )
