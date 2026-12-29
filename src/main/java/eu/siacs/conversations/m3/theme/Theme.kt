package eu.siacs.conversations.m3.theme

import android.app.Activity
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/** Conversations brand palette (seed #006E1C), completed with M3 surface-container roles. */
val BrandLightScheme: ColorScheme =
    lightColorScheme(
        primary = Color(0xFF006E1C),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFF98F994),
        onPrimaryContainer = Color(0xFF002204),
        secondary = Color(0xFF52634F),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD5E8CF),
        onSecondaryContainer = Color(0xFF111F0F),
        tertiary = Color(0xFF38656A),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFBCEBF0),
        onTertiaryContainer = Color(0xFF002023),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFFAFAF4),
        onBackground = Color(0xFF1A1C19),
        surface = Color(0xFFFAFAF4),
        onSurface = Color(0xFF1A1C19),
        surfaceVariant = Color(0xFFDEE5D8),
        onSurfaceVariant = Color(0xFF424940),
        outline = Color(0xFF72796F),
        outlineVariant = Color(0xFFC2C9BD),
        inverseSurface = Color(0xFF2F312D),
        inverseOnSurface = Color(0xFFF0F1EB),
        inversePrimary = Color(0xFF7DDC7A),
        surfaceTint = Color(0xFF006E1C),
        surfaceDim = Color(0xFFDADBD5),
        surfaceBright = Color(0xFFFAFAF4),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF4F4EE),
        surfaceContainer = Color(0xFFEEEFE8),
        surfaceContainerHigh = Color(0xFFE8E9E3),
        surfaceContainerHighest = Color(0xFFE2E3DD),
    )

val BrandDarkScheme: ColorScheme =
    darkColorScheme(
        primary = Color(0xFF7DDC7A),
        onPrimary = Color(0xFF00390A),
        primaryContainer = Color(0xFF005313),
        onPrimaryContainer = Color(0xFF98F994),
        secondary = Color(0xFFBACCB3),
        onSecondary = Color(0xFF253423),
        secondaryContainer = Color(0xFF3B4B38),
        onSecondaryContainer = Color(0xFFD5E8CF),
        tertiary = Color(0xFFA0CFD4),
        onTertiary = Color(0xFF00363B),
        tertiaryContainer = Color(0xFF1F4D52),
        onTertiaryContainer = Color(0xFFBCEBF0),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        background = Color(0xFF121411),
        onBackground = Color(0xFFE2E3DD),
        surface = Color(0xFF121411),
        onSurface = Color(0xFFE2E3DD),
        surfaceVariant = Color(0xFF424940),
        onSurfaceVariant = Color(0xFFC2C9BD),
        outline = Color(0xFF8C9388),
        outlineVariant = Color(0xFF424940),
        inverseSurface = Color(0xFFE2E3DD),
        inverseOnSurface = Color(0xFF2F312D),
        inversePrimary = Color(0xFF006E1C),
        surfaceTint = Color(0xFF7DDC7A),
        surfaceDim = Color(0xFF121411),
        surfaceBright = Color(0xFF383A36),
        surfaceContainerLowest = Color(0xFF0C0F0C),
        surfaceContainerLow = Color(0xFF1A1C19),
        surfaceContainer = Color(0xFF1E201D),
        surfaceContainerHigh = Color(0xFF282B27),
        surfaceContainerHighest = Color(0xFF333531),
    )

/** Expressive shape scale: rounder than baseline, as per M3 Expressive. */
val ExpressiveShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(32.dp),
    )

/** User-facing theme preferences, mirrored from the legacy settings keys. */
data class ThemePrefs(val darkMode: Int, val dynamicColor: Boolean)

val LocalThemePrefs = staticCompositionLocalOf { ThemePrefs(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, true) }

@Composable
fun ConversationsTheme(
    prefs: ThemePrefs = LocalThemePrefs.current,
    content: @Composable () -> Unit,
) {
    val dark =
        when (prefs.darkMode) {
            AppCompatDelegate.MODE_NIGHT_YES -> true
            AppCompatDelegate.MODE_NIGHT_NO -> false
            else -> isSystemInDarkTheme()
        }
    val context = LocalContext.current
    val colorScheme =
        when {
            prefs.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            dark -> BrandDarkScheme
            else -> BrandLightScheme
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
    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        shapes = ExpressiveShapes,
        typography = ExpressiveTypography,
        content = content,
    )
}
