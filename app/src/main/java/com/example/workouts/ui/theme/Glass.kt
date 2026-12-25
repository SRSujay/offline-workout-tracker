package com.example.workouts.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.workouts.data.ThemeMode

/**
 * The "Glass" design: a dark surface lit by one soft coloured light per muscle day, translucent
 * glass controls over it, one bright pill per screen. See CLAUDE.md "Design (final)".
 */
class GlassPalette(
    val dark: Boolean,
    val surface: Color,
    val text: Color,
    val textSecondary: Color,
    val textFaint: Color,
    val glassFill: Color,
    val glassEdge: Color,
    val glassHighlight: Color,
    val glassWell: Color,
    val pill: Color,
    val onPill: Color,
    val shadow: Color,
)

val DarkPalette = GlassPalette(
    dark = true,
    surface = Color(0xFF060609),
    text = Color.White,
    textSecondary = Color.White.copy(alpha = 0.62f),
    textFaint = Color.White.copy(alpha = 0.40f),
    glassFill = Color.White.copy(alpha = 0.09f),
    glassEdge = Color.White.copy(alpha = 0.17f),
    glassHighlight = Color.White.copy(alpha = 0.32f),
    glassWell = Color.Black.copy(alpha = 0.28f),
    pill = Color.White.copy(alpha = 0.95f),
    onPill = Color(0xFF0B0B0F),
    shadow = Color.Black.copy(alpha = 0.45f),
)

val LightPalette = GlassPalette(
    dark = false,
    surface = Color(0xFFF4F3F6),
    text = Color(0xFF101014),
    textSecondary = Color(0xFF101014).copy(alpha = 0.60f),
    textFaint = Color(0xFF101014).copy(alpha = 0.38f),
    glassFill = Color.White.copy(alpha = 0.55f),
    glassEdge = Color.White.copy(alpha = 0.9f),
    glassHighlight = Color.White,
    glassWell = Color.Black.copy(alpha = 0.05f),
    pill = Color(0xFF101014),
    onPill = Color.White,
    shadow = Color.Black.copy(alpha = 0.12f),
)

/** One light per muscle day. Index by sortOrder; names are matched first so renamed days keep their light. */
data class DayLight(val primary: Color, val secondary: Color, val tint: Color)

object DayLights {
    val ember = DayLight(Color(0xFFFF7638), Color(0xFFFF4678), Color(0xFFFFB38F))
    val rose = DayLight(Color(0xFFFF4678), Color(0xFFFF7638), Color(0xFFFFA3C0))
    val blue = DayLight(Color(0xFF5280FF), Color(0xFF7A5CFF), Color(0xFFA9BDFF))
    val violet = DayLight(Color(0xFF965AFF), Color(0xFFFF4678), Color(0xFFCDB2FF))
    val teal = DayLight(Color(0xFF3CC8D2), Color(0xFF5280FF), Color(0xFFA6ECF0))
    val green = DayLight(Color(0xFF5ADC8C), Color(0xFF3CC8D2), Color(0xFFB4F3CB))
    val neutral = DayLight(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.2f), Color.White)

    private val byOrder = listOf(rose, ember, blue, violet, teal, green)

    fun forDay(name: String, sortOrder: Int): DayLight = when (name.trim().lowercase()) {
        "chest" -> rose
        "triceps", "tricep" -> ember
        "back" -> blue
        "biceps", "bicep" -> violet
        "shoulders", "shoulder" -> teal
        "legs", "leg" -> green
        else -> byOrder.getOrElse(sortOrder) { neutral }
    }
}

val LocalPalette = staticCompositionLocalOf { DarkPalette }

val GlassTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold, fontSize = 64.sp, lineHeight = 60.sp, letterSpacing = (-3).sp),
    displayMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold, fontSize = 48.sp, lineHeight = 48.sp, letterSpacing = (-2).sp),
    displaySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, lineHeight = 36.sp, letterSpacing = (-1.2).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 23.sp, lineHeight = 30.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 1.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 1.1.sp),
)

@Composable
fun WorkoutsTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val palette = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) darkColorScheme(
        background = palette.surface, surface = palette.surface, onBackground = palette.text, onSurface = palette.text,
        primary = palette.pill, onPrimary = palette.onPill,
    ) else lightColorScheme(
        background = palette.surface, surface = palette.surface, onBackground = palette.text, onSurface = palette.text,
        primary = palette.pill, onPrimary = palette.onPill,
    )
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = scheme, typography = GlassTypography, content = content)
    }
}

/** Full-screen surface with the day's light. Two soft radial lights, nothing else. */
@Composable
fun LitSurface(light: DayLight, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val p = LocalPalette.current
    val strength = if (p.dark) 1f else 0.55f
    Box(
        modifier
            .fillMaxSize()
            .background(p.surface)
            .drawWithContent {
                val w = size.width
                val h = size.height
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(light.primary.copy(alpha = 0.66f * strength), light.primary.copy(alpha = 0.26f * strength), Color.Transparent),
                        center = Offset(w * 0.12f, h * 0.06f),
                        radius = w * 0.95f,
                    ),
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(light.secondary.copy(alpha = 0.24f * strength), Color.Transparent),
                        center = Offset(w * 0.98f, h * 0.02f),
                        radius = w * 0.62f,
                    ),
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF5A6EFF).copy(alpha = 0.14f * strength), Color.Transparent),
                        center = Offset(w * 0.95f, h * 0.98f),
                        radius = w * 0.8f,
                    ),
                )
                drawContent()
            },
        content = content,
    )
}

/** A glass panel: translucent fill, hairline edge, a highlight along the top edge. */
fun Modifier.glass(radius: Dp, palette: GlassPalette, fill: Color? = null, clip: Boolean = true): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .then(if (clip) Modifier.clip(shape) else Modifier)
        .background(fill ?: palette.glassFill, shape)
        .border(1.dp, palette.glassEdge, shape)
        .drawWithContent {
            drawContent()
            val r = radius.toPx()
            drawLine(
                brush = Brush.horizontalGradient(listOf(Color.Transparent, palette.glassHighlight, Color.Transparent)),
                start = Offset(r, 0.75f.dp.toPx()),
                end = Offset(size.width - r, 0.75f.dp.toPx()),
                strokeWidth = 1.2f.dp.toPx(),
            )
        }
}

/** A sunken well inside a glass panel (used for the big numbers). */
fun Modifier.well(radius: Dp, palette: GlassPalette): Modifier =
    this.background(palette.glassWell, RoundedCornerShape(radius))

@Suppress("unused")
private fun Stroke.unused() = Unit
