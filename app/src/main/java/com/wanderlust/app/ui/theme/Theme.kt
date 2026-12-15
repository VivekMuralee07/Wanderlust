package com.wanderlust.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.wanderlust.app.R

val Night = Color(0xFF0B1026)
val NightRaised = Color(0xFF141B3A)
val NightCard = Color(0xFF1B2347)
val Coral = Color(0xFFFF6B6B)
val Gold = Color(0xFFFFC857)
val Teal = Color(0xFF2EC4B6)
val Violet = Color(0xFF7B61FF)
val Sky = Color(0xFF9BF6FF)
val Mist = Color(0xFFC9D0EC)   // secondary text on dark — brighter than before for contrast

data class TripPalette(val name: String, val colors: List<Color>, val accent: Color) {
    val brush get() = Brush.linearGradient(colors)
    val vertical get() = Brush.verticalGradient(colors)
}

val TripPalettes = listOf(
    TripPalette("Sunset", listOf(Color(0xFFFF6B6B), Color(0xFFFF8E53), Color(0xFFFFC857)), Color(0xFFFF6B6B)),
    TripPalette("Ocean", listOf(Color(0xFF0F4C81), Color(0xFF2EC4B6), Color(0xFF9BF6FF)), Color(0xFF2EC4B6)),
    TripPalette("Aurora", listOf(Color(0xFF7B61FF), Color(0xFF2EC4B6), Color(0xFFB8F2E6)), Color(0xFF7B61FF)),
    TripPalette("Desert", listOf(Color(0xFFC0392B), Color(0xFFE67E22), Color(0xFFF6D186)), Color(0xFFE67E22)),
    TripPalette("Midnight", listOf(Color(0xFF141E30), Color(0xFF243B55), Color(0xFF7B61FF)), Color(0xFF8E7BFF)),
    TripPalette("Blossom", listOf(Color(0xFFF72585), Color(0xFFB5179E), Color(0xFFFFAFCC)), Color(0xFFF72585)),
    TripPalette("Forest", listOf(Color(0xFF134E5E), Color(0xFF71B280), Color(0xFFD8F3DC)), Color(0xFF71B280)),
)

fun palette(index: Int) = TripPalettes[((index % TripPalettes.size) + TripPalettes.size) % TripPalettes.size]

private val darkColors = darkColorScheme(
    primary = Coral, onPrimary = Color.White,
    secondary = Gold, onSecondary = Night,
    tertiary = Teal,
    background = Night, onBackground = Color.White,
    surface = NightRaised, onSurface = Color.White,
    surfaceVariant = NightCard, onSurfaceVariant = Mist,
    surfaceContainer = NightRaised, surfaceContainerHigh = NightCard,
    surfaceContainerHighest = Color(0xFF232C55), surfaceContainerLow = Color(0xFF10163A),
    outline = Color(0xFF3A4475), outlineVariant = Color(0xFF2A3360),
)

private val lightColors = lightColorScheme(
    primary = Color(0xFFE0484F), onPrimary = Color.White,
    secondary = Color(0xFFB7791F), onSecondary = Color.White,
    tertiary = Color(0xFF168C82),
    background = Color(0xFFF6F4FB), onBackground = Color(0xFF151933),
    surface = Color.White, onSurface = Color(0xFF151933),
    surfaceVariant = Color(0xFFECE9F5), onSurfaceVariant = Color(0xFF4A4F6A),
    surfaceContainer = Color(0xFFF1EEF8), surfaceContainerHigh = Color(0xFFEAE6F4),
    surfaceContainerHighest = Color(0xFFE3DEF0), surfaceContainerLow = Color(0xFFF8F6FC),
    outline = Color(0xFFB4B0C8), outlineVariant = Color(0xFFDAD6E8),
)

// Fraunces (headings) + Inter (text), bundled variable fonts — SIL Open Font License (assets/licenses)
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun fraunces(w: Int) = Font(R.font.fraunces, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun inter(w: Int) = Font(R.font.inter, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

val Display = FontFamily(fraunces(400), fraunces(600), fraunces(700), fraunces(800))
val Body = FontFamily(inter(400), inter(500), inter(600), inter(700))

private val typography = Typography().let { t ->
    fun TextStyle.body() = copy(fontFamily = Body)
    t.copy(
        displayLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 48.sp, lineHeight = 52.sp),
        displayMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 42.sp),
        displaySmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp),
        headlineLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 36.sp),
        headlineMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 32.sp),
        headlineSmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
        titleLarge = t.titleLarge.body().copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.body().copy(fontWeight = FontWeight.SemiBold),
        titleSmall = t.titleSmall.body(),
        bodyLarge = t.bodyLarge.body(), bodyMedium = t.bodyMedium.body(), bodySmall = t.bodySmall.body(),
        labelLarge = t.labelLarge.body().copy(fontWeight = FontWeight.SemiBold), labelMedium = t.labelMedium.body(), labelSmall = t.labelSmall.body(),
    )
}

/** True when the current theme is dark — glass surfaces and the like adapt to it. */
val LocalIsDark = staticCompositionLocalOf { true }

/** Translucent "glass" fill that works on the current background. */
@Composable
fun glass(alpha: Float = 0.07f): Color = if (LocalIsDark.current) Color.White.copy(alpha = alpha) else Color(0xFF1B1F3B).copy(alpha = alpha * 0.7f)

/** Background color of the current theme (was the fixed [Night]). */
@Composable
fun appBackground(): Color = MaterialTheme.colorScheme.background

enum class ThemeMode(val label: String) { SYSTEM("Follow system"), DARK("Dark"), LIGHT("Light") }

@Composable
fun WanderlustTheme(mode: ThemeMode = ThemeMode.DARK, dynamicColor: Boolean = false, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.DARK -> true; ThemeMode.LIGHT -> false }
    val context = LocalContext.current
    val scheme: ColorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColors
        else -> lightColors
    }
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        // status-bar icons: dark icons on light screens; restored when an immersive screen leaves
        androidx.compose.runtime.DisposableEffect(dark) {
            val window = (view.context as? android.app.Activity)?.window
            val controller = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
            val before = controller?.isAppearanceLightStatusBars
            controller?.isAppearanceLightStatusBars = !dark
            controller?.isAppearanceLightNavigationBars = !dark
            onDispose { if (before != null) { controller.isAppearanceLightStatusBars = before; controller.isAppearanceLightNavigationBars = before } }
        }
    }
    MaterialTheme(colorScheme = scheme, typography = typography) {
        CompositionLocalProvider(LocalContentColor provides scheme.onBackground, LocalIsDark provides dark, content = content)
    }
}

/** Showcase screens (home, visual itinerary, journal story, lock screen) always use the immersive dark look. */
@Composable
fun ImmersiveDark(content: @Composable () -> Unit) = WanderlustTheme(ThemeMode.DARK, dynamicColor = false, content = content)
