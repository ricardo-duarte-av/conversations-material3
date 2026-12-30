package eu.siacs.conversations.m3.theme

import android.app.Activity
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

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
data class ThemePrefs(
    val darkMode: Int,
    val dynamicColor: Boolean,
    val avatarColors: Boolean = true,
    /** Sent messages filled with the accent color; otherwise a quieter tonal container. */
    val colorfulBubbles: Boolean = true,
    /** Sender avatars next to incoming group messages. */
    val groupAvatars: Boolean = true,
    /** Larger message text. */
    val largeFont: Boolean = false,
)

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
            else -> schemeFromSeed(BRAND_SEED, dark)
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
