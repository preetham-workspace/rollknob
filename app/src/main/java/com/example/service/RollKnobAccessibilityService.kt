package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.res.Configuration
import android.graphics.Path
import android.os.Build
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityEvent
import com.example.data.KnobPreferencesRepository
import com.example.data.KnobSettings
import com.example.data.ScrollDirection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs

/**
 * Intelligent unbroken-glide auto-scroll engine:
 * - Generation-guarded loop (`activeRunId`) eliminates rapid pause -> resume races.
 * - Optional sleep timer auto-pauses scrolling after 5, 15, or 30 minutes.
 * - Re-adapts swipe geometry cleanly on screen rotation.
 * - Chained continueStroke chunks glide smoothly from 5 px/s up to 950 px/s with
 *   seamless momentum handoff between passes and auto-pause on manual touch.
 */
class RollKnobAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var repository: KnobPreferencesRepository
    private var currentSettings: KnobSettings = KnobSettings()
    private var scrollJob: Job? = null
    private var sleepTimerJob: Job? = null

    @Volatile
    private var stopRequested: Boolean = false

    @Volatile
    private var activeRunId: Long = 0L

    @Volatile
    private var pendingRestart: Boolean = false

    @Volatile
    private var orientationEpoch: Int = 0

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        repository = KnobPreferencesRepository(applicationContext)
        ScrollRuntimeState.setAccessibilityConnected(true)

        serviceScope.launch {
            repository.settingsFlow.collect { settings ->
                val timerChanged = settings.sleepTimerMinutes != currentSettings.sleepTimerMinutes
                currentSettings = settings
                if (timerChanged && ScrollRuntimeState.status.value.isSystemScrolling) {
                    scheduleSleepTimer()
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        orientationEpoch++
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Privacy by design: RollKnob never reads window or event content.
    }

    override fun onInterrupt() {
        stopScrolling()
    }

    override fun onDestroy() {
        stopScrolling()
        ScrollRuntimeState.setAccessibilityConnected(false)
        if (instance === this) {
            instance = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    fun toggleScrolling(): Boolean {
        return if (scrollJob?.isActive == true && !stopRequested) {
            stopScrolling()
            false
        } else {
            startScrolling()
            true
        }
    }

    fun startScrolling(directionOverride: ScrollDirection? = null) {
        if (directionOverride != null) {
            currentSettings = currentSettings.copy(direction = directionOverride)
        }
        val runId = ++activeRunId
        stopRequested = false
        ScrollRuntimeState.setPausedByUserTouch(false)
        ScrollRuntimeState.setSystemScrolling(true)
        scheduleSleepTimer()

        if (scrollJob?.isActive == true) {
            // Prior job may be wrapping up its 48ms lift; ensure a fresh run starts if it exits
            pendingRestart = true
            return
        }
        launchScrollLoop(runId)
    }

    private fun launchScrollLoop(runId: Long) {
        pendingRestart = false
        scrollJob = serviceScope.launch {
            var consecutiveRejects = 0
            try {
                while (isActive && !stopRequested && runId == activeRunId) {
                    val outcome = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        runContinuousGlidePass(runId)
                    } else {
                        dispatchLegacySingleStroke()
                    }

                    when (outcome) {
                        StrokeOutcome.COMPLETED -> consecutiveRejects = 0
                        StrokeOutcome.CANCELLED_BY_USER -> {
                            ScrollRuntimeState.setPausedByUserTouch(true)
                            stopRequested = true
                            break
                        }
                        StrokeOutcome.REJECTED -> {
                            consecutiveRejects++
                            if (consecutiveRejects >= 3) {
                                stopRequested = true
                                break
                            }
                            delay(80L)
                        }
                    }
                }
            } finally {
                scrollJob = null
                if (pendingRestart && !stopRequested) {
                    val nextId = activeRunId
                    launchScrollLoop(nextId)
                } else if (stopRequested) {
                    sleepTimerJob?.cancel()
                    sleepTimerJob = null
                    ScrollRuntimeState.setSystemScrolling(false)
                }
            }
        }
    }

    fun stopScrolling() {
        stopRequested = true
        pendingRestart = false
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            scrollJob?.cancel()
            scrollJob = null
        }
        ScrollRuntimeState.setSystemScrolling(false)
    }

    private fun scheduleSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        val minutes = currentSettings.sleepTimerMinutes
        if (minutes <= 0) return
        sleepTimerJob = serviceScope.launch {
            delay(minutes * 60_000L)
            if (!stopRequested) {
                stopScrolling()
            }
        }
    }

    private enum class StrokeOutcome {
        COMPLETED,
        CANCELLED_BY_USER,
        REJECTED
    }

    private suspend fun runContinuousGlidePass(runId: Long): StrokeOutcome {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return StrokeOutcome.REJECTED

        val passOrientation = orientationEpoch
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels.toFloat()
        val height = metrics.heightPixels.toFloat()
        val density = metrics.density
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop.toFloat().coerceAtLeast(8f)

        val statusBarPx = getSystemDimenPx("status_bar_height")
        val navBarPx = getSystemDimenPx("navigation_bar_height")

        // Slightly centered lane keeps touches clear of side icons, avatars, FABs, and the floating knob
        val knobOnRight = ScrollRuntimeState.status.value.knobOnRightSide
        val laneX = if (knobOnRight) width * 0.40f else width * 0.60f
        val passDirection = currentSettings.direction

        // Asymmetric safe vertical track:
        // - Scrolling UP (finger drags DOWN): start well below status bar, notification pull-down,
        //   toolbars, search bars, and top tab strips so downward drags never conflict with top UI.
        // - Scrolling DOWN (finger drags UP): start safely above bottom nav bars & gesture pills.
        val minEndTop = (statusBarPx + 72f * density).coerceAtLeast(height * 0.20f)
        val safeUpStartY = (statusBarPx + 148f * density).coerceAtLeast(height * 0.36f)
        val safeBottom = (height - navBarPx - 76f * density).coerceAtMost(height * 0.82f)

        val topLimit: Float
        val bottomLimit: Float
        val startY: Float
        val endLimitY: Float
        val sign: Float

        if (passDirection == ScrollDirection.DOWN) {
            topLimit = minEndTop.coerceAtMost(height * 0.42f)
            bottomLimit = safeBottom.coerceAtLeast(topLimit + 120f * density).coerceAtMost(height * 0.86f)
            startY = bottomLimit
            endLimitY = topLimit
            sign = -1f
        } else {
            topLimit = safeUpStartY.coerceAtMost(height * 0.48f)
            bottomLimit = safeBottom.coerceAtLeast(topLimit + 110f * density).coerceAtMost(height * 0.86f)
            startY = topLimit
            endLimitY = bottomLimit
            sign = 1f
        }

        var curY = startY
        var elapsedMs = 0L
        val maxPassDurationMs = 50_000L

        val primeTargetY = (curY + sign * (touchSlop + 2f)).coerceIn(topLimit, bottomLimit)
        val primePath = Path().apply {
            moveTo(laneX, curY)
            lineTo(laneX, primeTargetY)
        }
        val initialSpeed = currentSettings.effectiveSpeedPxPerSec().coerceAtLeast(5f)
        val primeDurationMs = if (initialSpeed >= 120f) 28L else 55L
        var activeStroke = GestureDescription.StrokeDescription(primePath, 0L, primeDurationMs, true)
        val primeResult = dispatchAndAwait(GestureDescription.Builder().addStroke(activeStroke).build())
        if (primeResult != StrokeOutcome.COMPLETED) return primeResult

        curY = primeTargetY
        elapsedMs += primeDurationMs

        while (!stopRequested &&
            runId == activeRunId &&
            passOrientation == orientationEpoch &&
            currentSettings.direction == passDirection &&
            elapsedMs < maxPassDurationMs &&
            abs(endLimitY - curY) > 1.5f
        ) {
            val speedSetting = currentSettings.effectiveSpeedPxPerSec().coerceAtLeast(5f)
            val chunkMs = when {
                speedSetting < 80f -> 480L
                speedSetting < 260f -> 520L
                else -> 420L
            }
            val pxPerSec = (speedSetting * density / 2.8f).coerceAtLeast(2.5f)
            val stepPx = pxPerSec * (chunkMs / 1000f)

            val nextY = if (passDirection == ScrollDirection.DOWN) {
                (curY - stepPx).coerceAtLeast(endLimitY)
            } else {
                (curY + stepPx).coerceAtMost(endLimitY)
            }

            val reachedEnd = abs(nextY - endLimitY) <= 1.0f
            val actualDistance = abs(nextY - curY)
            val actualChunkMs = ((actualDistance / pxPerSec) * 1000f).toLong().coerceIn(24L, chunkMs)
            val hitDurationLimit = (elapsedMs + actualChunkMs) >= maxPassDurationMs
            val isContinuingPass = !stopRequested &&
                runId == activeRunId &&
                passOrientation == orientationEpoch &&
                currentSettings.direction == passDirection

            val keepFingerDown = !(reachedEnd || hitDurationLimit) || !isContinuingPass

            val chunkPath = Path().apply {
                moveTo(laneX, curY)
                lineTo(laneX, nextY)
            }

            val nextStroke = activeStroke.continueStroke(chunkPath, 0L, actualChunkMs, keepFingerDown)
            val outcome = dispatchAndAwait(GestureDescription.Builder().addStroke(nextStroke).build())
            if (outcome != StrokeOutcome.COMPLETED) return outcome

            activeStroke = nextStroke
            curY = nextY
            elapsedMs += actualChunkMs

            if (!keepFingerDown) {
                return StrokeOutcome.COMPLETED
            }
        }

        val settlePath = Path().apply {
            moveTo(laneX, curY)
            lineTo(laneX, curY)
        }
        val liftStroke = activeStroke.continueStroke(settlePath, 0L, 48L, false)
        return dispatchAndAwait(GestureDescription.Builder().addStroke(liftStroke).build())
    }

    private suspend fun dispatchLegacySingleStroke(): StrokeOutcome {
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels.toFloat()
        val height = metrics.heightPixels.toFloat()
        val density = metrics.density

        val knobOnRight = ScrollRuntimeState.status.value.knobOnRightSide
        val x = if (knobOnRight) width * 0.40f else width * 0.60f
        val statusBarPx = getSystemDimenPx("status_bar_height")
        val navBarPx = getSystemDimenPx("navigation_bar_height")
        val safeUpStartY = (statusBarPx + 148f * density).coerceAtLeast(height * 0.36f).coerceAtMost(height * 0.48f)
        val safeBottom = (height - navBarPx - 76f * density).coerceAtMost(height * 0.82f)
        val safeDownEndY = (statusBarPx + 72f * density).coerceAtLeast(height * 0.20f).coerceAtMost(height * 0.42f)

        val speedSetting = currentSettings.effectiveSpeedPxPerSec().coerceAtLeast(5f)
        val pxPerSec = (speedSetting * density / 2.8f).coerceAtLeast(2.5f)
        val startY = if (currentSettings.direction == ScrollDirection.DOWN) safeBottom else safeUpStartY
        val endY = if (currentSettings.direction == ScrollDirection.DOWN) safeDownEndY else safeBottom
        val distance = abs(endY - startY).coerceAtLeast(60f * density)
        val durationMs = ((distance / pxPerSec) * 1000f).toLong().coerceIn(250L, 12_000L)

        val path = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        return dispatchAndAwait(GestureDescription.Builder().addStroke(stroke).build())
    }

    private fun getSystemDimenPx(name: String): Int {
        val resId = resources.getIdentifier(name, "dimen", "android")
        return if (resId > 0) resources.getDimensionPixelSize(resId) else 0
    }

    private suspend fun dispatchAndAwait(gesture: GestureDescription): StrokeOutcome =
        suspendCancellableCoroutine { cont ->
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(StrokeOutcome.COMPLETED)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(StrokeOutcome.CANCELLED_BY_USER)
                    }
                },
                null
            )
            if (!dispatched && cont.isActive) {
                cont.resume(StrokeOutcome.REJECTED)
            }
        }

    companion object {
        @Volatile
        var instance: RollKnobAccessibilityService? = null
            private set
    }
}
