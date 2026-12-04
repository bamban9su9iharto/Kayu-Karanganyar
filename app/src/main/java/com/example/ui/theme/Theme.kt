package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/**
 * Token warna tambahan khusus untuk HAS-Grid, status jaringan, dan status penguncian nota.
 */
@Immutable
data class KayuExtendedColors(
    val systemBlue: Color,
    val systemGreen: Color,
    val systemOrange: Color,
    val systemRed: Color,
    val systemTeal: Color,
    val teakAmber: Color,
    val zebraEven: Color,
    val zebraOdd: Color,
    val hairlineDivider: Color,
    val textSecondary: Color,
    val groupHeaderBg: Color,
    val subGroupHeaderBg: Color
)

val LocalKayuColors = staticCompositionLocalOf {
    KayuExtendedColors(
        systemBlue = AppleColors.SystemBlueLight,
        systemGreen = AppleColors.SystemGreenLight,
        systemOrange = AppleColors.SystemOrangeLight,
        systemRed = AppleColors.SystemRedLight,
        systemTeal = AppleColors.SystemTealLight,
        teakAmber = AppleColors.TeakAmberLight,
        zebraEven = AppleColors.LightZebraEven,
        zebraOdd = AppleColors.LightZebraOdd,
        hairlineDivider = AppleColors.LightDivider,
        textSecondary = AppleColors.LightTextSecondary,
        groupHeaderBg = Color(0xFFE7EFEA),
        subGroupHeaderBg = Color(0xFFF0F4F8)
    )
}

private val LightColorScheme = lightColorScheme(
    primary = AppleColors.ForestPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6EADF),
    onPrimaryContainer = Color(0xFF0E291C),
    secondary = AppleColors.SystemBlueLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEBFF),
    onSecondaryContainer = Color(0xFF002E63),
    tertiary = AppleColors.TeakAmberLight,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFCE8D2),
    onTertiaryContainer = Color(0xFF4A2804),
    background = AppleColors.LightBackground,
    onBackground = AppleColors.LightTextPrimary,
    surface = AppleColors.LightSurface,
    onSurface = AppleColors.LightTextPrimary,
    surfaceVariant = AppleColors.LightSurfaceVariant,
    onSurfaceVariant = AppleColors.LightTextSecondary,
    outline = AppleColors.LightDivider,
    outlineVariant = Color(0xFFE2E2E8),
    error = AppleColors.SystemRedLight,
    onError = Color.White,
    errorContainer = Color(0xFFFFE5E5),
    onErrorContainer = Color(0xFF690005)
)

private val DarkColorScheme = darkColorScheme(
    primary = AppleColors.ForestPrimaryDark,
    onPrimary = Color(0xFF062114),
    primaryContainer = Color(0xFF19442E),
    onPrimaryContainer = Color(0xFFC8F7DC),
    secondary = AppleColors.SystemBlueDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF0A3366),
    onSecondaryContainer = Color(0xFFD6E9FF),
    tertiary = AppleColors.TeakAmberDark,
    onTertiary = Color(0xFF331B02),
    tertiaryContainer = Color(0xFF4D2E0B),
    onTertiaryContainer = Color(0xFFFFE5C7),
    background = AppleColors.DarkBackground,
    onBackground = AppleColors.DarkTextPrimary,
    surface = AppleColors.DarkSurface,
    onSurface = AppleColors.DarkTextPrimary,
    surfaceVariant = AppleColors.DarkSurfaceVariant,
    onSurfaceVariant = AppleColors.DarkTextSecondary,
    outline = AppleColors.DarkDivider,
    outlineVariant = Color(0xFF2C2C2E),
    error = AppleColors.SystemRedDark,
    onError = Color.White,
    errorContainer = Color(0xFF5C1111),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val AppleShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

/**
 * Tema utama aplikasi Kayu Karanganyar dengan dukungan penuh Edge-to-Edge
 * dan sinkronisasi ikon status bar terhadap Light/Dark Mode.
 */
@Composable
fun KayuKaranganyarTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) {
        KayuExtendedColors(
            systemBlue = AppleColors.SystemBlueDark,
            systemGreen = AppleColors.SystemGreenDark,
            systemOrange = AppleColors.SystemOrangeDark,
            systemRed = AppleColors.SystemRedDark,
            systemTeal = AppleColors.SystemTealDark,
            teakAmber = AppleColors.TeakAmberDark,
            zebraEven = AppleColors.DarkZebraEven,
            zebraOdd = AppleColors.DarkZebraOdd,
            hairlineDivider = AppleColors.DarkDivider,
            textSecondary = AppleColors.DarkTextSecondary,
            groupHeaderBg = Color(0xFF182E22),
            subGroupHeaderBg = Color(0xFF1E2630)
        )
    } else {
        KayuExtendedColors(
            systemBlue = AppleColors.SystemBlueLight,
            systemGreen = AppleColors.SystemGreenLight,
            systemOrange = AppleColors.SystemOrangeLight,
            systemRed = AppleColors.SystemRedLight,
            systemTeal = AppleColors.SystemTealLight,
            teakAmber = AppleColors.TeakAmberLight,
            zebraEven = AppleColors.LightZebraEven,
            zebraOdd = AppleColors.LightZebraOdd,
            hairlineDivider = AppleColors.LightDivider,
            textSecondary = AppleColors.LightTextSecondary,
            groupHeaderBg = Color(0xFFE7EFEA),
            subGroupHeaderBg = Color(0xFFEDF3FA)
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalKayuColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppleShapes,
            content = content
        )
    }
}
