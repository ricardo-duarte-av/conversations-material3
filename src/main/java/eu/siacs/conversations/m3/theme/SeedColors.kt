@file:Suppress("RestrictedApi")

package eu.siacs.conversations.m3.theme

import android.annotation.SuppressLint
import android.util.LruCache
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.QuantizerCelebi
import com.google.android.material.color.utilities.SchemeTonalSpot
import com.google.android.material.color.utilities.Score
import eu.siacs.conversations.m3.model.AvatarKey
import eu.siacs.conversations.m3.ui.components.LocalAvatarLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Preference key: tint each chat with colors from its avatar. */
const val AVATAR_COLORS_KEY = "m3_avatar_colors"

/** Seed for the fallback scheme when dynamic (wallpaper) color is unavailable or disabled. */
const val BRAND_SEED: Int = 0xFF3A7D44.toInt()

private val schemeCache = LruCache<Long, ColorScheme>(32)

/**
 * Builds a full Material 3 color scheme from one seed color with the platform's own algorithm
 * (Tonal Spot, the variant Android uses for wallpaper-based dynamic color).
 */
@SuppressLint("RestrictedApi")
fun schemeFromSeed(seed: Int, dark: Boolean): ColorScheme {
    val cacheKey = (seed.toLong() shl 1) or (if (dark) 1L else 0L)
    schemeCache.get(cacheKey)?.let { return it }
    val s = SchemeTonalSpot(Hct.fromInt(seed), dark, 0.0)
    val m = MaterialDynamicColors()
    fun c(color: com.google.android.material.color.utilities.DynamicColor) = Color(color.getArgb(s))
    val scheme =
        ColorScheme(
            primary = c(m.primary()),
            onPrimary = c(m.onPrimary()),
            primaryContainer = c(m.primaryContainer()),
            onPrimaryContainer = c(m.onPrimaryContainer()),
            inversePrimary = c(m.inversePrimary()),
            secondary = c(m.secondary()),
            onSecondary = c(m.onSecondary()),
            secondaryContainer = c(m.secondaryContainer()),
            onSecondaryContainer = c(m.onSecondaryContainer()),
            tertiary = c(m.tertiary()),
            onTertiary = c(m.onTertiary()),
            tertiaryContainer = c(m.tertiaryContainer()),
            onTertiaryContainer = c(m.onTertiaryContainer()),
            background = c(m.background()),
            onBackground = c(m.onBackground()),
            surface = c(m.surface()),
            onSurface = c(m.onSurface()),
            surfaceVariant = c(m.surfaceVariant()),
            onSurfaceVariant = c(m.onSurfaceVariant()),
            surfaceTint = c(m.surfaceTint()),
            inverseSurface = c(m.inverseSurface()),
            inverseOnSurface = c(m.inverseOnSurface()),
            error = c(m.error()),
            onError = c(m.onError()),
            errorContainer = c(m.errorContainer()),
            onErrorContainer = c(m.onErrorContainer()),
            outline = c(m.outline()),
            outlineVariant = c(m.outlineVariant()),
            scrim = c(m.scrim()),
            surfaceBright = c(m.surfaceBright()),
            surfaceDim = c(m.surfaceDim()),
            surfaceContainer = c(m.surfaceContainer()),
            surfaceContainerHigh = c(m.surfaceContainerHigh()),
            surfaceContainerHighest = c(m.surfaceContainerHighest()),
            surfaceContainerLow = c(m.surfaceContainerLow()),
            surfaceContainerLowest = c(m.surfaceContainerLowest()),
            primaryFixed = c(m.primaryFixed()),
            primaryFixedDim = c(m.primaryFixedDim()),
            onPrimaryFixed = c(m.onPrimaryFixed()),
            onPrimaryFixedVariant = c(m.onPrimaryFixedVariant()),
            secondaryFixed = c(m.secondaryFixed()),
            secondaryFixedDim = c(m.secondaryFixedDim()),
            onSecondaryFixed = c(m.onSecondaryFixed()),
            onSecondaryFixedVariant = c(m.onSecondaryFixedVariant()),
            tertiaryFixed = c(m.tertiaryFixed()),
            tertiaryFixedDim = c(m.tertiaryFixedDim()),
            onTertiaryFixed = c(m.onTertiaryFixed()),
            onTertiaryFixedVariant = c(m.onTertiaryFixedVariant()),
        )
    schemeCache.put(cacheKey, scheme)
    return scheme
}

/** The most suitable seed color of an image (the same scoring Android applies to wallpapers). */
@SuppressLint("RestrictedApi")
fun seedFromImage(image: ImageBitmap): Int? {
    val pixels = IntArray(image.width * image.height)
    image.readPixels(pixels)
    val opaque = pixels.filter { (it ushr 24) == 0xFF }.toIntArray()
    if (opaque.isEmpty()) return null
    return Score.score(QuantizerCelebi.quantize(opaque, 128), 1).firstOrNull()
}

/**
 * Re-themes [content] from a chat's avatar: the seed comes from the avatar picture when there is
 * one, else from the contact's generated color. Light/dark follows the surrounding theme.
 */
@Composable
fun AvatarTheme(enabled: Boolean, avatar: AvatarKey?, fallbackColor: Int, content: @Composable () -> Unit) {
    if (!enabled) {
        content()
        return
    }
    val loader = LocalAvatarLoader.current
    val sizePx = with(LocalDensity.current) { 64.dp.roundToPx() }
    val seed by
        produceState<Int?>(null, avatar, fallbackColor) {
            val image = avatar?.let { loader.load(it, sizePx) }
            value = image?.let { withContext(Dispatchers.Default) { seedFromImage(it) } } ?: fallbackColor.takeIf { it != 0 }
        }
    val current = seed
    if (current == null) {
        content()
        return
    }
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val scheme = remember(current, dark) { schemeFromSeed(current, dark) }
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MaterialTheme.motionScheme,
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography,
        content = content,
    )
}
