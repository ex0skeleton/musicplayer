package com.musicwiz.player.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.musicwiz.player.model.DarkModeOption

private val MusicWizCharcoalColorScheme = darkColorScheme(
    primary = MusicWizPurplePrimary,
    onPrimary = MusicWizPurpleOnPrimary,
    primaryContainer = MusicWizPurplePrimaryContainer,
    onPrimaryContainer = MusicWizPurpleOnPrimaryContainer,
    secondary = MusicWizPlumSecondary,
    onSecondary = MusicWizPlumOnSecondary,
    secondaryContainer = MusicWizPlumSecondaryContainer,
    onSecondaryContainer = MusicWizPlumOnSecondaryContainer,
    tertiary = MusicWizDuskTertiary,
    onTertiary = MusicWizDuskOnTertiary,
    tertiaryContainer = MusicWizDuskTertiaryContainer,
    onTertiaryContainer = MusicWizDuskOnTertiaryContainer,
    background = CharcoalBackground,
    onBackground = MusicWizTextPrimary,
    surface = CharcoalSurface,
    onSurface = MusicWizTextPrimary,
    surfaceVariant = CharcoalSurfaceContainerHigh,
    onSurfaceVariant = MusicWizTextSecondary,
    surfaceDim = CharcoalSurfaceDim,
    surfaceContainerLowest = CharcoalSurfaceContainerLowest,
    surfaceContainerLow = CharcoalSurfaceContainerLow,
    surfaceContainer = CharcoalSurfaceContainer,
    surfaceContainerHigh = CharcoalSurfaceContainerHigh,
    surfaceContainerHighest = CharcoalSurfaceContainerHighest,
    outline = MusicWizOutline,
    outlineVariant = MusicWizOutlineVariant,
    error = MusicWizError,
    onError = MusicWizOnError,
    errorContainer = MusicWizErrorContainer,
    onErrorContainer = MusicWizOnErrorContainer
)

private val MusicWizLightColorScheme = lightColorScheme(
    primary = MusicWizLightPrimary,
    onPrimary = MusicWizLightOnPrimary,
    primaryContainer = MusicWizLightPrimaryContainer,
    onPrimaryContainer = MusicWizLightOnPrimaryContainer,
    secondary = MusicWizLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = MusicWizLightSecondaryContainer,
    onSecondaryContainer = MusicWizLightTextPrimary,
    background = MusicWizLightBackground,
    onBackground = MusicWizLightTextPrimary,
    surface = MusicWizLightSurface,
    onSurface = MusicWizLightTextPrimary,
    surfaceVariant = Color(0xFFECE6F4),
    onSurfaceVariant = MusicWizLightTextSecondary,
    outline = Color(0xFFB5A9C9),
    outlineVariant = Color(0xFFDFD7EC),
    error = Color(0xFFB3261E),
    onError = Color.White
)

@Composable
fun MusicWizTheme(
    darkMode: DarkModeOption = DarkModeOption.ON,
    dynamicColor: Boolean = false,
    pureBlack: Boolean = false,
    highContrast: Boolean = false,
    content: @Composable () -> Unit
) {
    val useDark = when (darkMode) {
        DarkModeOption.ON -> true
        DarkModeOption.OFF -> false
        DarkModeOption.AUTO -> isSystemInDarkTheme()
    }
    val context = LocalContext.current

    var colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> MusicWizCharcoalColorScheme
        else -> MusicWizLightColorScheme
    }

    if (useDark && pureBlack) {
        colorScheme = colorScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0E0C12),
            surfaceContainer = Color(0xFF15121B)
        )
    }

    if (useDark && highContrast) {
        colorScheme = colorScheme.copy(
            onBackground = Color.White,
            onSurface = Color.White,
            outline = MusicWizPurplePrimary.copy(alpha = 0.7f)
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MusicWizTypography,
        content = content
    )
}
