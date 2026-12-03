package com.gpssimlab.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.gpssimlab.data.ThemeMode

private val Teal = Color(0xFF0E7C86)
private val TealLight = Color(0xFF5EEAD4)
private val Navy = Color(0xFF0B3D5C)
private val Coral = Color(0xFFE5484D)

private val LightColors = lightColorScheme(
    primary = Teal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC8F1EE),
    onPrimaryContainer = Color(0xFF00363B),
    secondary = Navy,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3E6F5),
    onSecondaryContainer = Color(0xFF0B2233),
    tertiary = Color(0xFF3E63DD),
    error = Coral,
    background = Color(0xFFF7FAFC),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE6EEF2),
    surfaceContainer = Color(0xFFF0F5F8),
    surfaceContainerHigh = Color(0xFFEAF0F4),
    surfaceContainerHighest = Color(0xFFE3EBF0),
    outline = Color(0xFF6F7C84),
    outlineVariant = Color(0xFFC6D1D8),
)

private val DarkColors = darkColorScheme(
    primary = TealLight,
    onPrimary = Color(0xFF00363B),
    primaryContainer = Color(0xFF0A4F56),
    onPrimaryContainer = Color(0xFFC8F1EE),
    secondary = Color(0xFF9CC9EC),
    onSecondary = Color(0xFF0B2233),
    secondaryContainer = Color(0xFF1C3A50),
    onSecondaryContainer = Color(0xFFD3E6F5),
    tertiary = Color(0xFF9DB1FF),
    error = Color(0xFFFF9592),
    background = Color(0xFF0F1417),
    surface = Color(0xFF151B1F),
    surfaceVariant = Color(0xFF2A3439),
    surfaceContainer = Color(0xFF1A2125),
    surfaceContainerHigh = Color(0xFF20282D),
    surfaceContainerHighest = Color(0xFF283136),
    outline = Color(0xFF8A979E),
    outlineVariant = Color(0xFF3B464C),
)

private val AppTypography = Typography().let { t ->
    t.copy(
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

val MonoStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Whether the app is currently drawing in dark mode (used to dim map tiles). */
val LocalIsDarkTheme = staticCompositionLocalOf { false }

@Composable
fun GpsSimTheme(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val scheme = when {
        dynamicColor && dark -> dynamicDarkColorScheme(context)
        dynamicColor -> dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    CompositionLocalProvider(LocalIsDarkTheme provides dark) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
    }
}
