package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val GradeLedgerColorScheme = lightColorScheme(
    primary = IndigoPrimary,
    onPrimary = PureWhite,
    primaryContainer = IndigoSoft,
    onPrimaryContainer = IndigoDark,
    secondary = EmeraldPrimary,
    onSecondary = PureWhite,
    secondaryContainer = EmeraldSoft,
    onSecondaryContainer = EmeraldDark,
    tertiary = AmberPrimary,
    onTertiary = PureWhite,
    tertiaryContainer = AmberSoft,
    onTertiaryContainer = AmberDark,
    background = SlateBackground,
    onBackground = Slate900,
    surface = PureWhite,
    onSurface = Slate900,
    surfaceVariant = SlateSurfaceMuted,
    onSurfaceVariant = Slate600,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = SlateBackground,
    surfaceContainer = SlateSurfaceMuted,
    surfaceContainerHigh = SlateBorder,
    outline = SlateBorder,
    outlineVariant = SlateBorderStrong,
    error = RoseError,
    onError = PureWhite,
    errorContainer = RoseSoft,
    onErrorContainer = RoseError
)

private val GradeLedgerShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun GradeLedgerTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = true
            }
        }
    }

    MaterialTheme(
        colorScheme = GradeLedgerColorScheme,
        typography = Typography,
        shapes = GradeLedgerShapes,
        content = content
    )
}
