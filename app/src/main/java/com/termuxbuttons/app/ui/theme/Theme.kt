package com.termuxbuttons.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val LightScheme = lightColorScheme(
    primary = Color(0xFF00855C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB9F5DC),
    onPrimaryContainer = Color(0xFF002114),
    secondary = Color(0xFF3F6B5B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC2E9D9),
    onSecondaryContainer = Color(0xFF0B2018),
    tertiary = Color(0xFF8B5A00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDF9E),
    onTertiaryContainer = Color(0xFF2A1A00),
    background = Color(0xFFF3F8F4),
    onBackground = Color(0xFF101915),
    surface = Color(0xFFF9FCFA),
    onSurface = Color(0xFF101915),
    surfaceVariant = Color(0xFFDCE9E0),
    onSurfaceVariant = Color(0xFF3D4A43),
    outline = Color(0xFF707A73),
    outlineVariant = Color(0xFFBEC9C1),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF5FE3AE),
    onPrimary = Color(0xFF003826),
    primaryContainer = Color(0xFF005139),
    onPrimaryContainer = Color(0xFFB9F5DC),
    secondary = Color(0xFFA6D2BE),
    onSecondary = Color(0xFF0B3527),
    secondaryContainer = Color(0xFF274E3F),
    onSecondaryContainer = Color(0xFFC2E9D9),
    tertiary = Color(0xFFFFC86B),
    onTertiary = Color(0xFF452D00),
    tertiaryContainer = Color(0xFF664500),
    onTertiaryContainer = Color(0xFFFFDF9E),
    background = Color(0xFF0C100E),
    onBackground = Color(0xFFE2E9E4),
    surface = Color(0xFF121816),
    onSurface = Color(0xFFE2E9E4),
    surfaceVariant = Color(0xFF2C3831),
    onSurfaceVariant = Color(0xFFBEC9C1),
    outline = Color(0xFF89948C),
    outlineVariant = Color(0xFF3F4B43),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFFFDAD6)
)

/** Cantos bem arredondados, no espirito do Material 3 Expressive. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TermuxButtonsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkScheme
        else -> LightScheme
    }
    MaterialTheme(
        colorScheme = colorScheme,
        shapes = AppShapes,
        content = content
    )
}
