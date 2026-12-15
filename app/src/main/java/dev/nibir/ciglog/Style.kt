package dev.nibir.ciglog

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.drawWithCache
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
    primary = Color(0xff161316), onPrimary = Color.White,
    primaryContainer = Color(0xffe3dcd0), onPrimaryContainer = Color.Black,
    secondary = Color(0xff717171), secondaryContainer = Color(0xffe3dcd0),
    onSecondaryContainer = Color.Black, tertiary = Color(0xffad380b), onTertiary = Color.White,
    surface = Color(0xffefece3), background = Color(0xffefece3),
    onSurface = Color(0xff241d1b), onBackground = Color(0xff241d1b),
    onSurfaceVariant = Color(0xff62564c), surfaceVariant = Color(0xffded8ce),
    surfaceContainer = Color(0xffe7e1d7), surfaceContainerLow = Color(0xffede7de),
    surfaceContainerHigh = Color(0xffe8e1d6), surfaceContainerHighest = Color(0xffe3dcd0),
    outline = Color(0xff797979), outlineVariant = Color(0xffd6cbbd),
    inverseSurface = Color(0xff232323), inverseOnSurface = Color.White, inversePrimary = Color.White
)
private val dark = darkColorScheme(
    primary = Color(0xfffffdf9), onPrimary = Color(0xff161316),
    primaryContainer = Color(0xff453027), onPrimaryContainer = Color.White,
    secondary = Color(0xff999999), secondaryContainer = Color(0xff3c2b24),
    onSecondaryContainer = Color.White, tertiary = Color(0xffff783c), onTertiary = Color.Black,
    surface = Color(0xff110d0c), background = Color(0xff110d0c),
    onSurface = Color(0xfffffdf9), onBackground = Color(0xfffffdf9),
    onSurfaceVariant = Color(0xffc9c0bb), surfaceVariant = Color(0xff342926),
    surfaceContainer = Color(0xff2c2324), surfaceContainerLow = Color(0xff211918),
    surfaceContainerHigh = Color(0xff352925), surfaceContainerHighest = Color(0xff453027),
    outline = Color(0xff858585), outlineVariant = Color(0xff493932),
    inverseSurface = Color(0xff453027), inverseOnSurface = Color.White, inversePrimary = Color.White
)

val panel = RoundedCornerShape(26.dp)
val chip = RoundedCornerShape(16.dp)
val orange = Color(0xffff6d29)

@Composable
fun Modifier.warmLight(): Modifier {
    val night = isNight
    return drawWithCache {
        val radius = minOf(size.width * 1.26f, size.height * .78f)
        val main = Brush.radialGradient(
            0f to if (night) Color(0xaa903712) else Color(0x34eb5e28),
            .5f to if (night) Color(0x53472214) else Color(0x14eb5e28),
            1f to Color.Transparent,
            center = Offset(-size.width * .13f, size.height * .37f), radius = radius.coerceAtLeast(1f)
        )
        val edge = Brush.radialGradient(
            listOf(if (night) Color(0x523e241c) else Color(0x0f766754), Color.Transparent),
            center = Offset(size.width, size.height * .84f), radius = radius.coerceAtLeast(1f)
        )
        onDrawBehind {
            drawRect(main)
            drawRect(edge)
        }
    }
}

@OptIn(ExperimentalTextApi::class)
private val manrope = FontFamily(
    *listOf(400, 500, 600, 700, 800).map { weight ->
        Font(R.font.manrope, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
    }.toTypedArray()
)

private fun font(size: Int, height: Int, weight: Int, tracking: Float = 0f) =
    TextStyle(fontFamily = manrope, fontSize = size.sp, lineHeight = height.sp,
        fontWeight = FontWeight(weight), letterSpacing = tracking.sp, fontFeatureSettings = "tnum")

fun display(size: Int, height: Int = size) = font(size, height, 700, -.042f * size)
private val types = Typography(
    displayLarge = display(100, 110), displayMedium = display(52, 55), displaySmall = display(40, 44),
    headlineLarge = display(40, 46), headlineMedium = display(31, 37), headlineSmall = display(26, 32),
    titleLarge = display(23, 29), titleMedium = font(17, 24, 700, -.25f),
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
    Cigarette("M2 15H22V19H2Z M16 15V19 M4 12C0 8 9 9 5 4 M9 11C6 9 12 7 9 3"),
    Download("M12 3V16M7 11L12 16L17 11M4 16V20H20V16"),
    Update("M4 10A8 8 0 0 1 18 6L20 9M20 4V9H15M20 14A8 8 0 0 1 6 18L4 15M4 20V15H9"),
    Heartbeat("M2 13H7L10 5L14 19L17 11H22"),
    Sun("M17 12A5 5 0 1 1 7 12A5 5 0 1 1 17 12M12 1V3M12 21V23M1 12H3M21 12H23M4 4L5.5 5.5M18.5 18.5L20 20M4 20L5.5 18.5M18.5 5.5L20 4"),
    Check("M4 12L10 18L20 6"),
    Close("M6 6L18 18M18 6L6 18"),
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

@Composable
fun actionColors() = ButtonDefaults.buttonColors(containerColor = orange, contentColor = Color(0xff241209))
