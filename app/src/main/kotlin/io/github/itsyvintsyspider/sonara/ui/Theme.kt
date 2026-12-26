package io.github.itsyvintsyspider.sonara.ui

import android.content.Context
import android.graphics.Color.TRANSPARENT
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.itsyvintsyspider.sonara.R
import io.github.itsyvintsyspider.sonara.core.Look
import io.github.itsyvintsyspider.sonara.core.LookStyle
import io.github.itsyvintsyspider.sonara.core.TextStyleChoice
import io.github.itsyvintsyspider.sonara.core.ThemeMode
import io.github.itsyvintsyspider.sonara.core.toneColor

/** Parts of the style that Material's theme has no place for. */
class StyleExtras(val heroFont: FontFamily, val heroWeight: FontWeight, val nothing: Boolean)

val LocalStyleExtras = staticCompositionLocalOf { StyleExtras(FontFamily.Default, FontWeight.Black, false) }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SonaraTheme(look: Look, content: @Composable () -> Unit) {
    val dark = when (look.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    // The wallpaper's colours can change at any time, so only the others are remembered.
    val colors = if (look.accent.hue == null) colorsFor(context, look, dark) else remember(look, dark) { colorsFor(context, look, dark) }
    val nothing = look.style == LookStyle.NOTHING
    val typography = remember(look.text, nothing) {
        if (nothing) nothingTypography() else bodyFont(look.text)?.let(::typographyWith) ?: Typography()
    }
    val extras = remember(look.text, nothing) {
        if (nothing) StyleExtras(SERIF, FontWeight.Normal, true) else StyleExtras(heroFont(look.text), FontWeight.Black, false)
    }

    // Keeps the clock and navigation bar readable when the app's theme differs from the phone's.
    val activity = LocalActivity.current as? ComponentActivity
    LaunchedEffect(dark) {
        activity?.enableEdgeToEdge(
            SystemBarStyle.auto(TRANSPARENT, TRANSPARENT) { dark }, SystemBarStyle.auto(TRANSPARENT, TRANSPARENT) { dark },
        )
    }
    CompositionLocalProvider(LocalStyleExtras provides extras) {
        MaterialExpressiveTheme(
            colorScheme = colors,
            typography = typography,
            shapes = if (nothing) TIGHT_SHAPES else Shapes(),
            content = content,
        )
    }
}

/** The colours of [look], also for places outside the app such as widgets. */
fun colorsFor(context: Context, look: Look, dark: Boolean): ColorScheme {
    val hue = look.accent.hue
    val base = when {
        hue != null -> accentScheme(hue, look.accent.chroma, dark)
        dark -> dynamicDarkColorScheme(context)
        else -> dynamicLightColorScheme(context)
    }
    return if (dark && look.pureBlack) base.onBlack() else base
}

private fun ColorScheme.onBlack() = copy(
    background = Color.Black, surface = Color.Black, surfaceDim = Color.Black, surfaceContainerLowest = Color.Black,
    surfaceContainer = surfaceContainerLowest, surfaceContainerHigh = surfaceContainerLow, surfaceContainerHighest = surfaceContainer,
)

/** Material 3's standard tone for each role, in the chosen hue. */
private fun accentScheme(hue: Double, chroma: Double, dark: Boolean): ColorScheme {
    fun primary(tone: Int) = Color(toneColor(hue, chroma, tone))
    fun secondary(tone: Int) = Color(toneColor(hue, chroma / 3, tone))
    // Black and white keeps one strong red, for the title's dot and the right-hand curve.
    fun tertiary(tone: Int) =
        Color(if (chroma == 0.0) toneColor(35.0, 90.0, tone) else toneColor((hue + 60) % 360, 24.0, tone))
    fun neutral(tone: Int) = Color(toneColor(hue, chroma / 10, tone))
    fun variant(tone: Int) = Color(toneColor(hue, chroma / 6, tone))
    val mono = chroma == 0.0
    return if (dark) {
        darkColorScheme(
            primary = primary(if (mono) 100 else 80), onPrimary = primary(if (mono) 10 else 20), primaryContainer = primary(30), onPrimaryContainer = primary(90),
            inversePrimary = primary(40),
            secondary = secondary(80), onSecondary = secondary(20),
            secondaryContainer = secondary(30), onSecondaryContainer = secondary(90),
            tertiary = tertiary(if (mono) 55 else 80), onTertiary = tertiary(if (mono) 0 else 20),
            tertiaryContainer = tertiary(30), onTertiaryContainer = tertiary(90),
            background = neutral(6), onBackground = neutral(90), surface = neutral(6), onSurface = neutral(90),
            surfaceVariant = variant(30), onSurfaceVariant = variant(80), surfaceTint = primary(80),
            inverseSurface = neutral(90), inverseOnSurface = neutral(20), outline = variant(60), outlineVariant = variant(30),
            surfaceDim = neutral(6), surfaceBright = neutral(24), surfaceContainerLowest = neutral(4),
            surfaceContainerLow = neutral(10), surfaceContainer = neutral(12), surfaceContainerHigh = neutral(17),
            surfaceContainerHighest = neutral(22),
        )
    } else {
        lightColorScheme(
            primary = primary(if (mono) 0 else 40), onPrimary = primary(100), primaryContainer = primary(90), onPrimaryContainer = primary(10),
            inversePrimary = primary(80),
            secondary = secondary(40), onSecondary = secondary(100),
            secondaryContainer = secondary(90), onSecondaryContainer = secondary(10),
            tertiary = tertiary(40), onTertiary = tertiary(100),
            tertiaryContainer = tertiary(90), onTertiaryContainer = tertiary(10),
            background = neutral(98), onBackground = neutral(10), surface = neutral(98), onSurface = neutral(10),
            surfaceVariant = variant(90), onSurfaceVariant = variant(30), surfaceTint = primary(40),
            inverseSurface = neutral(20), inverseOnSurface = neutral(95), outline = variant(50), outlineVariant = variant(80),
            surfaceDim = neutral(87), surfaceBright = neutral(98), surfaceContainerLowest = neutral(100),
            surfaceContainerLow = neutral(96), surfaceContainer = neutral(94), surfaceContainerHigh = neutral(92),
            surfaceContainerHighest = neutral(90),
        )
    }
}

private val TIGHT_SHAPES = Shapes(
    extraSmall = RoundedCornerShape(2.dp), small = RoundedCornerShape(4.dp), medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp), extraLarge = RoundedCornerShape(10.dp),
)

@OptIn(ExperimentalTextApi::class)
private fun variable(resource: Int, weight: FontWeight, vararg more: FontVariation.Setting) =
    Font(resource, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight), *more))

private val INTER_TIGHT = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { variable(R.font.inter_tight, it) },
)
private val SERIF = FontFamily(Font(R.font.instrument_serif))
private val MONO = FontFamily(variable(R.font.geist_mono, FontWeight.Normal), variable(R.font.geist_mono, FontWeight.Medium))

/** Serif headings, monospace labels and Inter Tight body text, opened up a little because it is spaced for large sizes. */
private fun nothingTypography(): Typography = typographyWith(INTER_TIGHT).run {
    fun TextStyle.serif() = copy(fontFamily = SERIF, fontWeight = FontWeight.Normal)
    fun TextStyle.mono() = copy(fontFamily = MONO, fontWeight = FontWeight.Medium)
    fun TextStyle.body(spacing: Double) = copy(letterSpacing = spacing.em)
    copy(
        bodyLarge = bodyLarge.body(0.02), bodyMedium = bodyMedium.body(0.025), bodySmall = bodySmall.body(0.03),
        headlineLarge = headlineLarge.serif(), headlineMedium = headlineMedium.serif().copy(fontSize = 36.sp, lineHeight = 40.sp),
        headlineSmall = headlineSmall.serif(), titleLarge = titleLarge.serif().copy(fontSize = 26.sp),
        titleMedium = titleMedium.mono().copy(fontSize = 15.sp), titleSmall = titleSmall.mono(),
        labelLarge = labelLarge.mono(), labelMedium = labelMedium.mono(), labelSmall = labelSmall.mono(),
    )
}

private fun roundness(text: TextStyleChoice) = if (text == TextStyleChoice.ROUNDED) 100f else 0f

@OptIn(ExperimentalTextApi::class)
private fun flex(weight: FontWeight, width: Float, text: TextStyleChoice) = Font(
    R.font.google_sans_flex, weight,
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight.weight), FontVariation.width(width), FontVariation.Setting("ROND", roundness(text)),
    ),
)

/** Null keeps the phone's own font. */
private fun bodyFont(text: TextStyleChoice): FontFamily? = if (text == TextStyleChoice.PHONE) {
    null
} else {
    FontFamily(listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { flex(it, 100f, text) })
}

private fun heroFont(text: TextStyleChoice): FontFamily =
    if (text == TextStyleChoice.PHONE) FontFamily.Default else FontFamily(flex(FontWeight.Black, 125f, text))

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun typographyWith(font: FontFamily): Typography = Typography().run {
    fun TextStyle.styled() = copy(fontFamily = font)
    fun TextStyle.title() = copy(fontFamily = font, fontWeight = FontWeight.SemiBold)
    copy(
        displayLarge = displayLarge.styled(), displayMedium = displayMedium.styled(), displaySmall = displaySmall.styled(),
        headlineLarge = headlineLarge.title(), headlineMedium = headlineMedium.title(), headlineSmall = headlineSmall.title(),
        titleLarge = titleLarge.title(), titleMedium = titleMedium.title(), titleSmall = titleSmall.title(),
        bodyLarge = bodyLarge.styled(), bodyMedium = bodyMedium.styled(), bodySmall = bodySmall.styled(),
        labelLarge = labelLarge.styled(), labelMedium = labelMedium.styled(), labelSmall = labelSmall.styled(),
    )
}
