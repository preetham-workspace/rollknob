package com.example.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.KnobSettings
import com.example.data.ScrollDirection
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.contrastingForeground
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private val ReaderSampleParagraphs = listOf(
    "A good tool disappears while you use it. RollKnob stays quietly at the edge of your display until you need hands-free scrolling.",
    "Tap once to start gliding through articles, feeds, documents, or recipes at your chosen pace. Tap again to pause immediately.",
    "Press and hold the disc to slide it anywhere on screen. Release near a border and it settles cleanly out of the way.",
    "If you scroll manually with your finger, intelligent auto-scroll pauses automatically so it never fights your thumb.",
    "Double-tap while paused to open the slim quick menu: switch direction, cycle speed through 1, 2, 3, and C, or open settings.",
    "Custom mode lets you dial in exact scroll speed — from a slow, unhurried reading rhythm to rapid skimming across long pages."
)

@Composable
fun KnobPreviewPlayground(
    settings: KnobSettings,
    isScrolling: Boolean,
    isMenuOpen: Boolean,
    onToggleScroll: () -> Unit,
    onPauseScroll: () -> Unit = onToggleScroll,
    onScrollDirectionFromMenu: (ScrollDirection) -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val latestSettings by rememberUpdatedState(settings)
    val latestIsScrolling by rememberUpdatedState(isScrolling)
    val latestIsMenuOpen by rememberUpdatedState(isMenuOpen)
    val latestOnToggleScroll by rememberUpdatedState(onToggleScroll)
    val latestOnPauseScroll by rememberUpdatedState(onPauseScroll)
    val latestOnToggleMenu by rememberUpdatedState(onToggleMenu)
    val latestOnDismissMenu by rememberUpdatedState(onDismissMenu)

    val isUserDraggingFeed by listState.interactionSource.collectIsDraggedAsState()
    var smartPausedNotice by remember { mutableStateOf(false) }

    // Intelligent pause: if the user drags the text manually, immediately step aside
    LaunchedEffect(isUserDraggingFeed) {
        if (isUserDraggingFeed && latestIsScrolling) {
            smartPausedNotice = true
            latestOnPauseScroll()
        }
    }

    LaunchedEffect(isScrolling) {
        if (isScrolling) {
            smartPausedNotice = false
        }
    }

    // Quiet auto-hide timer matching the real overlay menu (resets whenever speed preset changes)
    LaunchedEffect(isMenuOpen, settings.speedPreset) {
        if (!isMenuOpen) return@LaunchedEffect
        delay(4500L)
        latestOnDismissMenu()
    }

    // Apply configured sleep timer to preview scrolling too
    LaunchedEffect(isScrolling, settings.sleepTimerMinutes) {
        if (!isScrolling || settings.sleepTimerMinutes <= 0) return@LaunchedEffect
        delay(settings.sleepTimerMinutes * 60_000L)
        latestOnPauseScroll()
    }

    val loopedParagraphs = remember {
        buildList {
            repeat(6) { round ->
                ReaderSampleParagraphs.forEachIndexed { idx, text ->
                    add("${round}_$idx" to text)
                }
            }
        }
    }

    // Smooth ease-in velocity multiplier so scrolling starts smoothly instead of jerking
    val velocityRamp = remember { Animatable(0f) }
    LaunchedEffect(isScrolling) {
        if (isScrolling) {
            velocityRamp.animateTo(1f, animationSpec = tween(durationMillis = 220))
        } else {
            velocityRamp.snapTo(0f)
        }
    }

    LaunchedEffect(isScrolling) {
        if (!isScrolling) return@LaunchedEffect
        var lastNanos = withFrameNanos { it }
        // Sub-pixel accumulator prevents LazyColumn from dropping < 1px deltas at ultra-low speeds (5..40)
        var pendingPx = 0f
        while (true) {
            val now = withFrameNanos { it }
            val dtSec = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.04f)
            lastNanos = now

            val ramp = velocityRamp.value
            val speedPx = latestSettings.effectiveSpeedPxPerSec() * density.density * 0.36f * ramp
            val sign = if (latestSettings.direction == ScrollDirection.DOWN) 1f else -1f
            pendingPx += sign * speedPx * dtSec

            val wholePx = pendingPx.toInt()
            if (wholePx != 0) {
                val consumed = listState.scrollBy(wholePx.toFloat())
                pendingPx -= consumed
                if (ramp >= 0.9f && abs(consumed) < 0.01f) {
                    pendingPx = 0f
                    if (latestSettings.direction == ScrollDirection.DOWN) {
                        listState.scrollToItem(0)
                    } else {
                        listState.scrollToItem(loopedParagraphs.lastIndex)
                    }
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(268.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(
                    width = 0.75.dp,
                    color = MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(18.dp)
                )
        ) {
            val knobSizeDp = settings.knobSizeDp.dp
            val containerWidthPx = with(density) { maxWidth.toPx() }
            val containerHeightPx = with(density) { maxHeight.toPx() }
            val knobSizePx = with(density) { knobSizeDp.toPx() }
            val edgePadPx = with(density) { 14.dp.toPx() }

            val maxX = (containerWidthPx - knobSizePx - edgePadPx).coerceAtLeast(edgePadPx)
            val maxY = (containerHeightPx - knobSizePx - edgePadPx).coerceAtLeast(edgePadPx)

            val animX = remember { Animatable(maxX) }
            val animY = remember { Animatable((containerHeightPx * 0.42f).coerceIn(edgePadPx, maxY)) }
            var isDraggingKnob by remember { mutableStateOf(false) }
            var initialized by remember { mutableStateOf(false) }

            LaunchedEffect(maxX, maxY) {
                if (!initialized) {
                    animX.snapTo(maxX)
                    animY.snapTo((containerHeightPx * 0.42f).coerceIn(edgePadPx, maxY))
                    initialized = true
                } else {
                    animX.snapTo(animX.value.coerceIn(edgePadPx, maxX))
                    animY.snapTo(animY.value.coerceIn(edgePadPx, maxY))
                }
            }

            // Reading canvas (underneath gesture detector)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                items(loopedParagraphs, key = { it.first }) { (_, paragraph) ->
                    Text(
                        text = paragraph,
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                    )
                }
            }

            // Stationary parent-coordinate gesture interceptor:
            // ONLY intercepts touches that land on the knob (no coordinate feedback loop, ZERO jumping!)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(maxX, maxY, knobSizePx, edgePadPx) {
                        val touchSlopPx = viewConfiguration.touchSlop * 1.8f
                        val holdTimeoutMs = 340L
                        val doubleTapWindowMs = 220L
                        var pendingTapJob: Job? = null
                        var lastTapTimestamp = 0L

                        awaitEachGesture {
                            val down = awaitFirstDown(
                                requireUnconsumed = false,
                                pass = PointerEventPass.Initial
                            )
                            val knobLeft = animX.value
                            val knobTop = animY.value
                            val hitPad = with(density) { 8.dp.toPx() }
                            val hitKnob = down.position.x in (knobLeft - hitPad)..(knobLeft + knobSizePx + hitPad) &&
                                down.position.y in (knobTop - hitPad)..(knobTop + knobSizePx + hitPad)

                            if (!hitKnob) {
                                // Only dismiss menu if tap is outside both the knob AND the menu capsule
                                if (latestIsMenuOpen) {
                                    val menuWidthPx = with(density) { 48.dp.toPx() }
                                    val menuHeightPx = with(density) { 206.dp.toPx() }
                                    val gapPx = with(density) { 8.dp.toPx() }
                                    val knobCenterY = knobTop + knobSizePx / 2f
                                    val onBottom = knobCenterY > (containerHeightPx / 2f)
                                    val menuLeft = (knobLeft + (knobSizePx - menuWidthPx) / 2f)
                                        .coerceIn(
                                            edgePadPx,
                                            (containerWidthPx - menuWidthPx - edgePadPx).coerceAtLeast(edgePadPx)
                                        )
                                    val rawMenuY = if (onBottom) knobTop - menuHeightPx - gapPx else knobTop + knobSizePx + gapPx
                                    val menuTop = rawMenuY.coerceIn(
                                        edgePadPx,
                                        (containerHeightPx - menuHeightPx - edgePadPx).coerceAtLeast(edgePadPx)
                                    )
                                    val hitMenu = down.position.x in menuLeft..(menuLeft + menuWidthPx) &&
                                        down.position.y in menuTop..(menuTop + menuHeightPx)
                                    if (!hitMenu) {
                                        latestOnDismissMenu()
                                    }
                                }
                                return@awaitEachGesture
                            }

                            // Consume initial down on the knob so the feed underneath does not scroll
                            down.consume()
                            val downPos = down.position
                            val startKnobX = animX.value
                            val startKnobY = animY.value
                            var dragging = false

                            // Hold timer triggers smooth drag mode
                            val holdJob = scope.launch {
                                delay(holdTimeoutMs)
                                dragging = true
                                isDraggingKnob = true
                                latestOnDismissMenu()
                                if (latestSettings.hapticFeedback) {
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                }
                            }

                            while (true) {
                                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                val pointer = event.changes.firstOrNull { it.id == down.id } ?: break

                                if (!pointer.pressed) {
                                    pointer.consume()
                                    holdJob.cancel()
                                    break
                                }

                                val totalDx = pointer.position.x - downPos.x
                                val totalDy = pointer.position.y - downPos.y
                                val distance = hypot(totalDx, totalDy)

                                if (!dragging && distance > touchSlopPx) {
                                    holdJob.cancel()
                                    dragging = true
                                    isDraggingKnob = true
                                    latestOnDismissMenu()
                                }

                                if (dragging) {
                                    pointer.consume()
                                    val nextX = (startKnobX + totalDx).coerceIn(edgePadPx, maxX)
                                    val nextY = (startKnobY + totalDy).coerceIn(edgePadPx, maxY)
                                    scope.launch {
                                        animX.snapTo(nextX)
                                        animY.snapTo(nextY)
                                    }
                                } else {
                                    pointer.consume()
                                }
                            }

                            if (dragging) {
                                isDraggingKnob = false
                                if (latestSettings.snapToEdge) {
                                    val snapX = if (animX.value < (edgePadPx + maxX) / 2f) edgePadPx else maxX
                                    scope.launch {
                                        animX.animateTo(snapX, spring(dampingRatio = 0.80f, stiffness = 480f))
                                    }
                                }
                            } else {
                                // Clean tap on knob!
                                if (latestIsScrolling) {
                                    // INSTANT 0ms PAUSE when scrolling — never eaten by double-tap delay!
                                    pendingTapJob?.cancel()
                                    pendingTapJob = null
                                    lastTapTimestamp = 0L
                                    if (latestSettings.hapticFeedback) {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    }
                                    latestOnPauseScroll()
                                } else if (latestIsMenuOpen) {
                                    pendingTapJob?.cancel()
                                    pendingTapJob = null
                                    lastTapTimestamp = 0L
                                    latestOnDismissMenu()
                                } else {
                                    val now = System.currentTimeMillis()
                                    if (now - lastTapTimestamp <= doubleTapWindowMs) {
                                        pendingTapJob?.cancel()
                                        pendingTapJob = null
                                        lastTapTimestamp = 0L
                                        if (latestSettings.hapticFeedback) {
                                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        }
                                        latestOnToggleMenu()
                                    } else {
                                        lastTapTimestamp = now
                                        pendingTapJob?.cancel()
                                        pendingTapJob = scope.launch {
                                            delay(doubleTapWindowMs)
                                            if (latestSettings.hapticFeedback) {
                                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                            }
                                            latestOnToggleScroll()
                                        }
                                    }
                                }
                            }
                        }
                    }
            )

            val isKnobOnBottom = (animY.value + knobSizePx / 2f) > (containerHeightPx / 2f)

            // Vertical double-tap menu capsule
            androidx.compose.animation.AnimatedVisibility(
                visible = isMenuOpen,
                enter = fadeIn(tween(130)) + scaleIn(spring(stiffness = 550f), initialScale = 0.9f),
                exit = fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.9f),
                modifier = Modifier.offset {
                    val menuWidthPx = with(density) { 48.dp.toPx() }
                    val menuHeightPx = with(density) { 206.dp.toPx() }
                    val gapPx = with(density) { 8.dp.toPx() }
                    val clampedX = (animX.value + (knobSizePx - menuWidthPx) / 2f)
                        .coerceIn(
                            edgePadPx,
                            (containerWidthPx - menuWidthPx - edgePadPx).coerceAtLeast(edgePadPx)
                        )
                    val rawY = if (isKnobOnBottom) {
                        animY.value - menuHeightPx - gapPx
                    } else {
                        animY.value + knobSizePx + gapPx
                    }
                    val clampedY = rawY.coerceIn(
                        edgePadPx,
                        (containerHeightPx - menuHeightPx - edgePadPx).coerceAtLeast(edgePadPx)
                    )
                    IntOffset(clampedX.roundToInt(), clampedY.roundToInt())
                }
            ) {
                MinimalKnobMenuCapsule(
                    settings = settings,
                    onScrollDown = {
                        if (settings.hapticFeedback) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onScrollDirectionFromMenu(ScrollDirection.DOWN)
                    },
                    onScrollUp = {
                        if (settings.hapticFeedback) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onScrollDirectionFromMenu(ScrollDirection.UP)
                    },
                    onCycleSpeed = {
                        if (settings.hapticFeedback) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onCycleSpeed()
                    },
                    onOpenSettings = {
                        if (settings.hapticFeedback) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onOpenSettings()
                    }
                )
            }

            // Pure visual knob (no pointerInput here -> zero coordinate jump!)
            MinimalKnobVisual(
                settings = settings,
                isScrolling = isScrolling,
                isDragging = isDraggingKnob,
                isMenuOpen = isMenuOpen,
                modifier = Modifier
                    .offset { IntOffset(animX.value.roundToInt(), animY.value.roundToInt()) }
                    .size(knobSizeDp)
                    .testTag("preview_floating_knob")
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = when {
                    smartPausedNotice -> "Paused for manual scroll · tap knob to resume"
                    isScrolling -> "Tap knob to pause · scroll text to take over"
                    else -> "Tap to scroll · Hold to move · 2× tap for menu"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (isScrolling) "ON" else "OFF",
                style = MaterialTheme.typography.labelSmall,
                color = if (isScrolling) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun MinimalKnobVisual(
    settings: KnobSettings,
    isScrolling: Boolean,
    isDragging: Boolean,
    isMenuOpen: Boolean,
    modifier: Modifier = Modifier
) {
    val fill = Color(settings.colorArgb)
    val ink = fill.contrastingForeground()
    val knobAlpha = if (isScrolling || isDragging || isMenuOpen) 0.96f else settings.idleOpacity

    val infinite = rememberInfiniteTransition(label = "minimal_spin")
    val spinAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "minimal_arc"
    )

    val isLightFill = (0.299f * fill.red + 0.587f * fill.green + 0.114f * fill.blue) > 0.62f
    val rimColor = if (isLightFill) {
        Color.Black.copy(alpha = if (isMenuOpen || isDragging) 0.28f else 0.14f)
    } else {
        Color.White.copy(alpha = if (isMenuOpen || isDragging) 0.45f else 0.20f)
    }

    Box(
        modifier = modifier
            .alpha(knobAlpha)
            .shadow(
                elevation = if (isDragging) 10.dp else 3.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.25f),
                spotColor = Color.Black.copy(alpha = 0.25f)
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)

            drawCircle(color = fill, radius = radius, center = center)

            drawCircle(
                color = rimColor,
                radius = radius - 0.5.dp.toPx(),
                center = center,
                style = Stroke(width = if (isMenuOpen) 1.5.dp.toPx() else 0.9.dp.toPx())
            )

            if (isScrolling) {
                val inset = 3.5.dp.toPx()
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                drawArc(
                    color = ink,
                    startAngle = spinAngle,
                    sweepAngle = 78f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            if (!(settings.showSpeedBadge && !isScrolling)) {
                val g = radius * 0.25f
                val stroke = Stroke(
                    width = 1.8.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
                if (isScrolling) {
                    val halfH = g * 0.85f
                    val dx = g * 0.55f
                    drawLine(
                        color = ink,
                        start = Offset(center.x - dx, center.y - halfH),
                        end = Offset(center.x - dx, center.y + halfH),
                        strokeWidth = 1.9.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = ink,
                        start = Offset(center.x + dx, center.y - halfH),
                        end = Offset(center.x + dx, center.y + halfH),
                        strokeWidth = 1.9.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                } else {
                    val path = Path().apply {
                        if (settings.direction == ScrollDirection.DOWN) {
                            moveTo(center.x - g, center.y - g * 0.35f)
                            lineTo(center.x, center.y + g * 0.5f)
                            lineTo(center.x + g, center.y - g * 0.35f)
                        } else {
                            moveTo(center.x - g, center.y + g * 0.35f)
                            lineTo(center.x, center.y - g * 0.5f)
                            lineTo(center.x + g, center.y + g * 0.35f)
                        }
                    }
                    drawPath(path = path, color = ink.copy(alpha = 0.88f), style = stroke)
                }
            }
        }

        if (settings.showSpeedBadge && !isScrolling) {
            Text(
                text = settings.speedPreset.badge,
                color = ink,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (settings.knobSizeDp * 0.30f).sp
            )
        }
    }
}

@Composable
private fun MinimalKnobMenuCapsule(
    settings: KnobSettings,
    onScrollDown: () -> Unit,
    onScrollUp: () -> Unit,
    onCycleSpeed: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val bgColor = MaterialTheme.colorScheme.surface
    val activeInk = MaterialTheme.colorScheme.onSurface
    val mutedInk = MaterialTheme.colorScheme.onSurfaceVariant
    val dividerColor = MaterialTheme.colorScheme.outline
    val knobColor = Color(settings.colorArgb)
    val accentUsable = remember(knobColor, bgColor) {
        val diff = abs(knobColor.red - bgColor.red) +
            abs(knobColor.green - bgColor.green) +
            abs(knobColor.blue - bgColor.blue)
        if (diff > 0.35f) knobColor else activeInk
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = bgColor.copy(alpha = 0.96f),
        shadowElevation = 6.dp,
        modifier = Modifier
            .width(48.dp)
            .border(0.75.dp, dividerColor, RoundedCornerShape(24.dp))
            .testTag("preview_knob_menu")
    ) {
        Column(
            modifier = Modifier.padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(onClick = onScrollDown)
                    .testTag("menu_scroll_down"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowDownward,
                    contentDescription = stringResource(R.string.cd_scroll_down),
                    tint = if (settings.direction == ScrollDirection.DOWN) accentUsable else mutedInk,
                    modifier = Modifier.size(18.dp)
                )
            }

            Box(
                Modifier
                    .width(18.dp)
                    .height(0.75.dp)
                    .background(dividerColor)
            )

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(onClick = onScrollUp)
                    .testTag("menu_scroll_up"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowUpward,
                    contentDescription = stringResource(R.string.cd_scroll_up),
                    tint = if (settings.direction == ScrollDirection.UP) accentUsable else mutedInk,
                    modifier = Modifier.size(18.dp)
                )
            }

            Box(
                Modifier
                    .width(18.dp)
                    .height(0.75.dp)
                    .background(dividerColor)
            )

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(onClick = onCycleSpeed)
                    .testTag("menu_cycle_speed"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = settings.speedPreset.badge,
                    color = activeInk,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }

            Box(
                Modifier
                    .width(18.dp)
                    .height(0.75.dp)
                    .background(dividerColor)
            )

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(onClick = onOpenSettings)
                    .testTag("menu_open_settings"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = stringResource(R.string.cd_open_settings),
                    tint = mutedInk,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
