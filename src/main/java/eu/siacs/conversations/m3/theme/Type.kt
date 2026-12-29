package eu.siacs.conversations.m3.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import eu.siacs.conversations.R

private fun flex(weight: Int, width: Float = 100f): Font =
    Font(
        resId = R.font.roboto_flex,
        weight = FontWeight(weight),
        variationSettings =
            FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
    )

/** Roboto Flex, the variable typeface used by Material 3 Expressive. */
val RobotoFlex: FontFamily =
    FontFamily(
        flex(300),
        flex(400),
        flex(500),
        flex(600),
        flex(700),
        flex(800),
    )

/** Wide, heavy cut of Roboto Flex for hero/display moments. */
val RobotoFlexDisplay: FontFamily =
    FontFamily(
        flex(400, 112f),
        flex(600, 116f),
        flex(800, 120f),
    )

private val base = Typography()

private fun TextStyle.flex() = copy(fontFamily = RobotoFlex)

private fun TextStyle.display(weight: FontWeight) =
    copy(fontFamily = RobotoFlexDisplay, fontWeight = weight)

val ExpressiveTypography: Typography =
    Typography(
        displayLarge = base.displayLarge.display(FontWeight.Normal),
        displayMedium = base.displayMedium.display(FontWeight.Normal),
        displaySmall = base.displaySmall.display(FontWeight.Normal),
        headlineLarge = base.headlineLarge.display(FontWeight.Normal),
        headlineMedium = base.headlineMedium.display(FontWeight.Normal),
        headlineSmall = base.headlineSmall.flex(),
        titleLarge = base.titleLarge.flex(),
        titleMedium = base.titleMedium.flex(),
        titleSmall = base.titleSmall.flex(),
        bodyLarge = base.bodyLarge.flex(),
        bodyMedium = base.bodyMedium.flex(),
        bodySmall = base.bodySmall.flex(),
        labelLarge = base.labelLarge.flex(),
        labelMedium = base.labelMedium.flex(),
        labelSmall = base.labelSmall.flex(),
        displayLargeEmphasized = base.displayLargeEmphasized.display(FontWeight.ExtraBold),
        displayMediumEmphasized = base.displayMediumEmphasized.display(FontWeight.ExtraBold),
        displaySmallEmphasized = base.displaySmallEmphasized.display(FontWeight.ExtraBold),
        headlineLargeEmphasized = base.headlineLargeEmphasized.display(FontWeight.SemiBold),
        headlineMediumEmphasized = base.headlineMediumEmphasized.display(FontWeight.SemiBold),
        headlineSmallEmphasized = base.headlineSmallEmphasized.display(FontWeight.SemiBold),
        titleLargeEmphasized = base.titleLargeEmphasized.flex(),
        titleMediumEmphasized = base.titleMediumEmphasized.flex(),
        titleSmallEmphasized = base.titleSmallEmphasized.flex(),
        bodyLargeEmphasized = base.bodyLargeEmphasized.flex(),
        bodyMediumEmphasized = base.bodyMediumEmphasized.flex(),
        bodySmallEmphasized = base.bodySmallEmphasized.flex(),
        labelLargeEmphasized = base.labelLargeEmphasized.flex(),
        labelMediumEmphasized = base.labelMediumEmphasized.flex(),
        labelSmallEmphasized = base.labelSmallEmphasized.flex(),
    )
