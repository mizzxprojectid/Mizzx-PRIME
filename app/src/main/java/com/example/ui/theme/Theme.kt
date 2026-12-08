package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = NeonRed,
    onPrimary = NeonRedOn,
    primaryContainer = NeonRedContainer,
    onPrimaryContainer = NeonRedOnContainer,

    secondary = NeonCyan,
    onSecondary = NeonCyanOn,
    // Sengaja merah gelap: indikator NavigationBar / chip terpilih
    // memakai secondaryContainer, jadi tampil merah (bukan cyan).
    secondaryContainer = NeonRedContainer,
    onSecondaryContainer = NeonRedOnContainer,

    tertiary = NeonAmber,
    onTertiary = NeonAmberOn,
    tertiaryContainer = NeonAmberContainer,
    onTertiaryContainer = NeonAmberOnContainer,

    background = PrimeBlack,
    onBackground = TextPrimaryDark,
    surface = PrimeSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = PrimeSurfaceMid,
    onSurfaceVariant = TextSecondaryDark,
    surfaceTint = NeonRed,

    surfaceContainerLowest = PrimeSurfaceLowest,
    surfaceContainerLow = PrimeSurfaceLow,
    surfaceContainer = PrimeSurfaceMid,
    surfaceContainerHigh = PrimeSurfaceHigh,
    surfaceContainerHighest = PrimeSurfaceHighest,

    outline = PrimeOutline,
    outlineVariant = PrimeOutlineSoft,

    error = ErrorDark,
    onError = ErrorOnDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = ErrorOnContainerDark
)

private val LightColorScheme = lightColorScheme(
    primary = RedPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = RedContainerLight,
    onPrimaryContainer = RedOnContainerLight,
    secondary = CyanSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = RedContainerLight,
    onSecondaryContainer = RedOnContainerLight,
    tertiary = AmberTertiaryLight,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = AmberOnContainerLight,
    background = LightBackground,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    outline = LightOutline,
    error = ErrorLight,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight
)

// Sudut lebih tegas dari sebelumnya (10/16/22) → terasa lebih "tajam"
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ShellBridgeTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !darkTheme
                insetsController.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
