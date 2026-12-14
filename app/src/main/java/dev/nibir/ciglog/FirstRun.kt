package dev.nibir.ciglog

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
internal fun FirstRun(appearance: Int, changeAppearance: (Int) -> Unit, finish: () -> Unit) {
    val context = LocalContext.current
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    var wide by rememberSaveable { mutableStateOf(true) }
    var manualPin by rememberSaveable { mutableStateOf(false) }
    val page = pager.currentPage
    val position = { pager.currentPage + pager.currentPageOffsetFraction }
    val scroll = rememberScrollState()
    LaunchedEffect(pager.settledPage) { scroll.scrollTo(0) }

    fun move(to: Int) {
        scope.launch {
            pager.animateScrollToPage(to, animationSpec = tween(700, easing = CubicBezierEasing(.3f, 0f, .12f, 1f)))
        }
    }
    BackHandler(enabled = page > 0) { move(page - 1) }
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 540.dp).fillMaxSize()) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).heightIn(min = 56.dp),
                    contentAlignment = Alignment.Center) {
                    if (page > 0) Box(Modifier.align(Alignment.CenterStart)) {
                        MarkButton(Mark.Back, "Back") { move(page - 1) }
                    }
                    val color = palette.onSurface
                    Canvas(Modifier.size(66.dp, 10.dp).semantics {
                        contentDescription = "Step ${page + 1} of 3"
                    }) {
                        var left = 0f
                        repeat(3) { i ->
                            val focus = (1 - abs(i - position())).coerceIn(0f, 1f)
                            val w = (8 + 24 * focus).dp.toPx()
                            drawRoundRect(color.copy(alpha = .18f + .82f * focus),
                                Offset(left, 1.dp.toPx()), Size(w, 8.dp.toPx()), CornerRadius(5.dp.toPx()))
                            left += w + 9.dp.toPx()
                        }
                    }
                    TextButton(finish, Modifier.align(Alignment.CenterEnd)) {
                        Text(if (page < 2) "Skip" else "Later", style = type.titleSmall)
                    }
                }
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                    val fontScale = LocalDensity.current.fontScale
                    val compact = maxWidth < 372.dp || maxHeight < 582.dp || fontScale > 1.07f
                    val short = maxHeight < 426.dp || fontScale > 1.25f
                    val copyHeight = when {
                        short -> 192.dp
                        compact -> 255.dp
                        else -> 309.dp
                    }
                    val hero = (maxHeight - copyHeight * fontScale).coerceIn(
                        112.dp, minOf(445.dp, maxWidth * 1.1f).coerceAtLeast(112.dp))
                    val titles = if (short) listOf("One tap.", "Your day.", "Home widget.") else listOf("One tap,\none entry.", "Your day,\nhour by hour.", "Log right\nfrom home.")
                    val details = listOf(
                        "Tap “Log cigarette” to save the time. You can undo a tap right away.",
                        "Each dot marks a cigarette on a 24-hour dial. Stats shows when you smoke most.",
                        "Tap the + to log without opening the app. Tap the count to see your day."
                    )
                    Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
                        HorizontalPager(pager, Modifier.fillMaxWidth(), beyondViewportPageCount = 2,
                            verticalAlignment = Alignment.Top) { i ->
                            Column(Modifier.fillMaxWidth().padding(horizontal = gutter)) {
                                Spacer(Modifier.height(hero))
                                Column(Modifier.graphicsLayer {
                                    val distance = abs(position() - i).coerceAtMost(1f)
                                    alpha = 1 - distance.ease(.08f, .7f)
                                    translationY = 25.dp.toPx() * distance
                                }) {
                                    Text(titles[i], style = if (short) type.headlineMedium else if (compact) type.displaySmall else type.displayMedium,
                                        modifier = Modifier.semantics { heading() })
                                    Spacer(Modifier.height(10.dp))
                                    Text(details[i], style = if (compact) type.bodyMedium else type.bodyLarge,
                                        color = palette.onSurfaceVariant)
                                    Spacer(Modifier.height(if (compact) 14.dp else 22.dp))
                                    when (i) {
                                        0 -> Row(Modifier.heightIn(min = 48.dp),
                                            verticalAlignment = Alignment.CenterVertically) {
                                            Glyph(Mark.Lock, 18.dp, palette.onSurface)
                                            Spacer(Modifier.width(9.dp))
                                            Text("Your log stays on this phone.", style = type.labelMedium)
                                        }
                                        1 -> ChoiceRow(listOf("System", "Light", "Dark"), appearance, changeAppearance)
                                        2 -> if (manualPin) {
                                            Text(PIN_INSTRUCTIONS, style = type.titleSmall,
                                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                                        } else {
                                            ChoiceRow(listOf("Compact  2 × 1", "Daily dial  4 × 2"),
                                                if (wide) 1 else 0) { wide = it == 1 }
                                        }
                                    }
                                    Spacer(Modifier.height(14.dp))
                                }
                            }
                        }
                        // One scene spans all three pages, following a finger or a button press.
                        SetupArtwork(Modifier.fillMaxWidth().height(hero), position, wide)
                    }
                }
                val pin = page == 2 && !manualPin
                Button(onClick = {
                    if (!pager.isScrollInProgress) {
                        when {
                            page < 2 -> move(page + 1)
                            pin -> {
                                val widget = if (wide) WideWidget::class.java else CounterWidget::class.java
                                if (requestWidget(context, widget)) finish() else manualPin = true
                            }
                            else -> finish()
                        }
                    }
                }, modifier = Modifier.fillMaxWidth().padding(horizontal = gutter, vertical = 12.dp)
                    .heightIn(min = 62.dp), shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.onSurface, contentColor = palette.surface)) {
                    Text(when {
                        pin -> "Add widget"
                        page == 2 -> "Open journal"
                        else -> "Continue"
                    }, style = type.titleMedium)
                    Spacer(Modifier.width(12.dp))
                    Glyph(if (pin) Mark.Widget else Mark.Arrow, 20.dp)
                }
            }
        }
    }
}
