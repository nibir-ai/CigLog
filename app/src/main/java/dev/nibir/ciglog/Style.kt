package dev.nibir.ciglog

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val light = lightColorScheme(
    primary = Color(0xff282536), onPrimary = Color.White,
    primaryContainer = Color(0xffEAE6F8), onPrimaryContainer = Color(0xff15131A),
    secondary = Color(0xff6E59C8), secondaryContainer = Color(0xffEEEAF9),
    onSecondaryContainer = Color(0xff191629), tertiary = Color(0xffEE674A),
    onTertiary = Color(0xff1C1B21),
    surface = Color(0xffFBF8F1), background = Color(0xffFBF8F1),
    onSurface = Color(0xff17161B), onBackground = Color(0xff17161B),
    onSurfaceVariant = Color(0xff66636C), surfaceVariant = Color(0xffEBEAE9),
    surfaceContainer = Color(0xffEEECED), surfaceContainerLow = Color(0xffF5F4F2),
    surfaceContainerHigh = Color(0xffEBEAEB), surfaceContainerHighest = Color(0xffE6E4E6),
    outline = Color(0xff87838B), outlineVariant = Color(0xffE0DFDF),
    inverseSurface = Color(0xff242328), inverseOnSurface = Color.White, inversePrimary = Color(0xffC7BAFF)
)
private val dark = darkColorScheme(
    primary = Color(0xffF9F8F5), onPrimary = Color(0xff101012),
    primaryContainer = Color(0xff252529), onPrimaryContainer = Color.White,
    secondary = Color(0xffB69AFC), secondaryContainer = Color(0xff222225),
    onSecondaryContainer = Color(0xffF8F6FB), tertiary = Color(0xffFF936A),
    onTertiary = Color(0xff131316),
    surface = Color(0xff080809), background = Color(0xff080809),
    onSurface = Color(0xffFAF9F6), onBackground = Color(0xffFAF9F6),
    onSurfaceVariant = Color(0xffABA9B2), surfaceVariant = Color(0xff222225),
    surfaceContainer = Color(0xff18181B), surfaceContainerLow = Color(0xff121214),
    surfaceContainerHigh = Color(0xff202024), surfaceContainerHighest = Color(0xff29292E),
    outline = Color(0xff87868C), outlineVariant = Color(0xff2B2A30),
    inverseSurface = Color(0xff28282C), inverseOnSurface = Color.White, inversePrimary = Color(0xffC7BAFF)
)

@OptIn(ExperimentalTextApi::class)
private val manrope = FontFamily(
    *listOf(400, 500, 600, 700, 800).map { weight ->
        Font(R.font.manrope, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
    }.toTypedArray()
)

private fun font(size: Int, height: Int, weight: Int, tracking: Float = 0f) =
    TextStyle(fontFamily = manrope, fontSize = size.sp, lineHeight = height.sp,
        fontWeight = FontWeight(weight), letterSpacing = tracking.sp, fontFeatureSettings = "tnum")

@OptIn(ExperimentalTextApi::class)
val editorial = FontFamily(
    *listOf(500, 600, 700).map { weight ->
        Font(R.font.editorial, FontWeight(weight), variationSettings = FontVariation.Settings(
            FontVariation.weight(weight), FontVariation.Setting("opsz", 48f)))
    }.toTypedArray()
)

private fun serif(size: Int, height: Int, weight: Int = 600, tracking: Float = -.5f) =
    font(size, height, weight, tracking).copy(fontFamily = editorial, fontFeatureSettings = "lnum")

private val types = Typography(
    displayLarge = serif(100, 105, 600, -3.8f), displayMedium = serif(56, 59, 600, -1.8f),
    displaySmall = serif(40, 45, 600, -1.25f),
    headlineLarge = serif(42, 48, 600, -1.1f), headlineMedium = serif(31, 37, 600, -.7f),
    headlineSmall = serif(26, 32, 600, -.45f),
    titleLarge = serif(23, 28, 600, -.3f), titleMedium = font(17, 24, 700, -.25f),
    titleSmall = font(15, 21, 700, -.1f),
    bodyLarge = font(16, 24, 500), bodyMedium = font(14, 21, 500), bodySmall = font(13, 18, 500),
    labelLarge = font(16, 22, 800, -.2f), labelMedium = font(14, 20, 700), labelSmall = font(12, 17, 700)
)

val palette: ColorScheme @Composable get() = MaterialTheme.colorScheme
val type: Typography @Composable get() = MaterialTheme.typography
val isNight: Boolean @Composable get() = palette.surface.luminance() < 0.3f
val gutter = 24.dp

@Composable
fun CigLogTheme(night: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (night) dark else light, typography = types, content = content)
}

enum class Mark(val path: String) {
    Today("M4 10L10.5 4Q12 2.5 13.5 4L20 10V19Q20 21 18 21H6Q4 21 4 19Z M9.5 21V15Q9.5 14 10.5 14H13.5Q14.5 14 14.5 15V21"),
    Chart("M4 20V13Q4 12 5 12H6Q7 12 7 13V20Z M10.5 20V5Q10.5 4 11.5 4H12.5Q13.5 4 13.5 5V20Z M17 20V9Q17 8 18 8H19Q20 8 20 9V20Z"),
    History("M3 4V10H9 M3.4 10A9 9 0 1 1 4 16 M12 7V12L15.5 14"),
    Clock("M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12 M12 7V12L15.5 14"),
    Plus("M4 12H20 M12 4V20"),
    Gear("M9.5 4L10.3 2H13.7L14.5 4L17 5.5L19.2 5.2L21 8.3L19.6 10.1V13.9L21 15.7L19.2 18.8L17 18.5L14.5 20L13.7 22H10.3L9.5 20L7 18.5L4.8 18.8L3 15.7L4.4 13.9V10.1L3 8.3L4.8 5.2L7 5.5Z M15.5 12A3.5 3.5 0 1 1 8.5 12A3.5 3.5 0 1 1 15.5 12"),
    Arrow("M4 12H20M13 5L20 12L13 19"),
    Back("M20 12H4M11 5L4 12L11 19"),
    Next("M9 6L15 12L9 18"),
    Date("M5 5H19Q21 5 21 7V19Q21 21 19 21H5Q3 21 3 19V7Q3 5 5 5Z M8 3V7M16 3V7M3 10H21M8 15H9"),
    Bin("M3.5 6H20.5M6 6L7 20Q7 21 9 21H15Q17 21 17 20L18 6M9 6V3H15V6M10 10V17M14 10V17"),
    Widget("M3 3H10V10H3ZM14 3H21V10H14ZM3 14H10V21H3ZM14 17.5H21M17.5 14V21"),
    Download("M12 3V16M7 11L12 16L17 11M4 16V20H20V16"),
    Heartbeat("M2 13H7L10 5L14 19L17 11H22"),
    Sun("M17 12A5 5 0 1 1 7 12A5 5 0 1 1 17 12M12 1V3M12 21V23M1 12H3M21 12H23M4 4L5.5 5.5M18.5 18.5L20 20M4 20L5.5 18.5M18.5 5.5L20 4"),
    Check("M4 12L10 18L20 6"),
    Lock("M5 10H19V21H5ZM8 10V7A4 4 0 1 1 16 7V10M12 14V17")
}

@Composable
fun Glyph(mark: Mark, size: Dp = 24.dp, color: Color = LocalContentColor.current, width: Float = 1.9f) {
    val path = remember(mark) { PathParser().parsePathString(mark.path).toPath() }
    Canvas(Modifier.size(size)) {
        scale(this.size.width / 24f, pivot = Offset.Zero) {
            drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun MarkButton(mark: Mark, label: String, tinted: Boolean = false, onClick: () -> Unit) {
    IconButton(onClick, Modifier.semantics { contentDescription = label }) {
        Box(Modifier.size(41.dp).then(if (tinted) Modifier.background(
            palette.surfaceVariant, CircleShape
        ) else Modifier), contentAlignment = Alignment.Center) {
            Glyph(mark, 23.dp, palette.onSurface)
        }
    }
}

