package com.example.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.KnobPreferencesRepository
import com.example.data.KnobSettings
import com.example.data.ScrollDirection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

class RollKnobOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var repository: KnobPreferencesRepository
    private lateinit var windowManager: WindowManager
    private lateinit var knobView: KnobFloatingView
    private lateinit var knobParams: WindowManager.LayoutParams
    private var menuView: KnobMenuView? = null
    private var menuParams: WindowManager.LayoutParams? = null
    private var dismissView: KnobDismissTargetView? = null
    private var dismissParams: WindowManager.LayoutParams? = null
    private var isOverDismissTarget: Boolean = false
    private var speedToast: Toast? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val autoHideMenuRunnable = Runnable { hideMenu() }

    private var currentSettings: KnobSettings = KnobSettings()
    private var isScrolling: Boolean = false
    private var isMenuOpen: Boolean = false
    private var isKnobAttached: Boolean = false
    private var snapAnimator: ValueAnimator? = null

    override fun onCreate() {
        super.onCreate()
        repository = KnobPreferencesRepository(applicationContext)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        createNotificationChannel()
        startForegroundCompat()

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        setupKnobOverlay()
        observeState()
        ScrollRuntimeState.setOverlayActive(true)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            RollKnobAccessibilityService.instance?.stopScrolling()
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!isKnobAttached) return
        val displayW = resources.displayMetrics.widthPixels
        val displayH = resources.displayMetrics.heightPixels

        // Re-clamp knob safely inside new portrait/landscape bounds
        val safeTop = dpToPx(24)
        val safeBottom = (displayH - knobParams.height - dpToPx(24)).coerceAtLeast(safeTop)
        knobParams.y = knobParams.y.coerceIn(safeTop, safeBottom)
        if (currentSettings.snapToEdge) {
            val margin = dpToPx(8)
            val maxRight = (displayW - knobParams.width - margin).coerceAtLeast(margin)
            val keepRight = ScrollRuntimeState.status.value.knobOnRightSide
            knobParams.x = if (keepRight) maxRight else margin
        } else {
            knobParams.x = knobParams.x.coerceIn(0, (displayW - knobParams.width).coerceAtLeast(0))
        }
        runCatching { windowManager.updateViewLayout(knobView, knobParams) }
        updateKnobSideState()

        if (isMenuOpen) {
            positionMenuRelativeToKnob()
        }
        if (dismissView != null) {
            updateDismissPosition()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        snapAnimator?.cancel()
        speedToast?.cancel()
        speedToast = null
        mainHandler.removeCallbacksAndMessages(null)
        RollKnobAccessibilityService.instance?.stopScrolling()
        hideMenu()
        hideDismissTarget()
        if (isKnobAttached) {
            runCatching { windowManager.removeView(knobView) }
            isKnobAttached = false
        }
        ScrollRuntimeState.setOverlayActive(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun observeState() {
        serviceScope.launch {
            combine(
                repository.settingsFlow,
                ScrollRuntimeState.status
            ) { settings, runtime ->
                settings to runtime.isSystemScrolling
            }.collect { (settings, scrolling) ->
                val sizeChanged = settings.knobSizeDp != currentSettings.knobSizeDp
                currentSettings = settings
                isScrolling = scrolling
                if (isKnobAttached) {
                    if (sizeChanged) {
                        val sizePx = dpToPx(settings.knobSizeDp + 6)
                        knobParams.width = sizePx
                        knobParams.height = sizePx
                        runCatching { windowManager.updateViewLayout(knobView, knobParams) }
                    }
                    knobView.updateState(settings, scrolling, menuOpen = isMenuOpen)
                    if (isMenuOpen) {
                        menuView?.updateState(settings, scrolling)
                        positionMenuRelativeToKnob()
                    }
                    dismissView?.updateState(isOverDismissTarget, settings.darkTheme)
                }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupKnobOverlay() {
        val density = resources.displayMetrics.density
        val displayW = resources.displayMetrics.widthPixels
        val displayH = resources.displayMetrics.heightPixels

        val sizePx = dpToPx(currentSettings.knobSizeDp + 6)
        val initialX = if (currentSettings.overlayX >= 0) {
            currentSettings.overlayX.coerceIn(0, (displayW - sizePx).coerceAtLeast(0))
        } else {
            (displayW - sizePx - (10 * density).toInt()).coerceAtLeast(0)
        }
        val initialY = if (currentSettings.overlayY >= 0) {
            currentSettings.overlayY.coerceIn(0, (displayH - sizePx).coerceAtLeast(0))
        } else {
            (displayH * 0.45f).toInt()
        }

        val windowType = overlayWindowType()

        knobParams = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
        }

        updateKnobSideState()

        knobView = KnobFloatingView(this).apply {
            contentDescription = getString(R.string.cd_floating_knob)
            updateState(currentSettings, isScrolling)
        }

        attachGestureHandler(knobView)

        runCatching {
            windowManager.addView(knobView, knobParams)
            isKnobAttached = true
        }.onFailure {
            stopSelf()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachGestureHandler(view: View) {
        val touchSlop = (ViewConfiguration.get(this).scaledTouchSlop * 2.2f).toInt()
        val doubleTapTimeout = 230L
        val holdToMoveMs = 360L

        var initialX = 0
        var initialY = 0
        var downRawX = 0f
        var downRawY = 0f
        var isDragging = false
        var pendingSingleTapRunnable: Runnable? = null
        var lastTapTime = 0L

        val enterDragModeRunnable = Runnable {
            isDragging = true
            hideMenu()
            showDismissTarget()
            performHaptic()
            knobView.updateState(currentSettings, isScrolling, dragging = true, menuOpen = false)
        }

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    initialX = knobParams.x
                    initialY = knobParams.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    isDragging = false
                    isOverDismissTarget = false
                    mainHandler.postDelayed(enterDragModeRunnable, holdToMoveMs)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        mainHandler.removeCallbacks(enterDragModeRunnable)
                        isDragging = true
                        hideMenu()
                        showDismissTarget()
                        knobView.updateState(currentSettings, isScrolling, dragging = true, menuOpen = false)
                    }
                    if (isDragging) {
                        val displayW = resources.displayMetrics.widthPixels
                        val displayH = resources.displayMetrics.heightPixels
                        knobParams.x = (initialX + dx).coerceIn(0, (displayW - knobParams.width).coerceAtLeast(0))
                        knobParams.y = (initialY + dy).coerceIn(dpToPx(24), (displayH - knobParams.height - dpToPx(20)).coerceAtLeast(0))
                        runCatching { windowManager.updateViewLayout(knobView, knobParams) }
                        updateKnobSideState()
                        checkDismissHover()
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(enterDragModeRunnable)
                    if (isDragging) {
                        val shouldDismiss = isOverDismissTarget && event.actionMasked == MotionEvent.ACTION_UP
                        hideDismissTarget()
                        if (shouldDismiss) {
                            performHaptic()
                            RollKnobAccessibilityService.instance?.stopScrolling()
                            showSingleToast("RollKnob hidden")
                            stopSelf()
                            return@setOnTouchListener true
                        }
                        knobView.updateState(currentSettings, isScrolling, dragging = false, menuOpen = isMenuOpen)
                        if (currentSettings.snapToEdge) {
                            snapKnobToNearestEdge()
                        } else {
                            persistPosition(knobParams.x, knobParams.y)
                        }
                    } else if (event.actionMasked == MotionEvent.ACTION_UP) {
                        // PRIORITY 1: Scrolling active -> pause IMMEDIATELY (0ms delay)
                        if (isScrolling) {
                            pendingSingleTapRunnable?.let { mainHandler.removeCallbacks(it) }
                            pendingSingleTapRunnable = null
                            lastTapTime = 0L
                            performHaptic()
                            RollKnobAccessibilityService.instance?.stopScrolling()
                            return@setOnTouchListener true
                        }

                        // PRIORITY 2: Menu open -> close cleanly
                        if (isMenuOpen) {
                            pendingSingleTapRunnable?.let { mainHandler.removeCallbacks(it) }
                            pendingSingleTapRunnable = null
                            lastTapTime = 0L
                            performHaptic()
                            hideMenu()
                            return@setOnTouchListener true
                        }

                        // PRIORITY 3: Idle -> single tap starts scroll, double tap opens vertical menu
                        val now = System.currentTimeMillis()
                        if (now - lastTapTime <= doubleTapTimeout) {
                            pendingSingleTapRunnable?.let { mainHandler.removeCallbacks(it) }
                            pendingSingleTapRunnable = null
                            lastTapTime = 0L
                            performHaptic()
                            showMenu()
                        } else {
                            lastTapTime = now
                            val singleTap = Runnable {
                                performHaptic()
                                startScrollingFromKnob()
                            }
                            pendingSingleTapRunnable = singleTap
                            mainHandler.postDelayed(singleTap, doubleTapTimeout)
                        }
                    }
                    true
                }

                else -> false
            }
        }
    }

    private fun showDismissTarget() {
        if (dismissView != null) return
        val sizePx = dpToPx(64)
        val view = KnobDismissTargetView(this).apply {
            updateState(isHovered = false, isDarkMode = currentSettings.darkTheme)
        }
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        dismissView = view
        dismissParams = params
        updateDismissPosition()

        runCatching {
            windowManager.addView(view, params)
            view.alpha = 0f
            view.animate().alpha(1f).setDuration(140L).start()
        }
    }

    private fun updateDismissPosition() {
        val view = dismissView ?: return
        val params = dismissParams ?: return
        val displayW = resources.displayMetrics.widthPixels
        val displayH = resources.displayMetrics.heightPixels
        params.x = (displayW - params.width) / 2
        params.y = (displayH - params.height - dpToPx(44)).coerceAtLeast(dpToPx(60))
        if (view.isAttachedToWindow) {
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    private fun checkDismissHover() {
        val params = dismissParams ?: return
        val knobCenterX = knobParams.x + knobParams.width / 2f
        val knobCenterY = knobParams.y + knobParams.height / 2f
        val targetCenterX = params.x + params.width / 2f
        val targetCenterY = params.y + params.height / 2f
        val dist = hypot(knobCenterX - targetCenterX, knobCenterY - targetCenterY)
        val hovering = dist <= dpToPx(76)
        if (hovering != isOverDismissTarget) {
            isOverDismissTarget = hovering
            if (hovering) performHaptic()
            dismissView?.updateState(hovering, currentSettings.darkTheme)
        }
    }

    private fun hideDismissTarget() {
        isOverDismissTarget = false
        val view = dismissView ?: return
        runCatching { windowManager.removeView(view) }
        dismissView = null
        dismissParams = null
    }

    private fun startScrollingFromKnob() {
        val accessibility = RollKnobAccessibilityService.instance
        if (accessibility == null) {
            showSingleToast("Enable Auto-scroll service in Settings.")
            openMainApp()
            return
        }
        updateKnobSideState()
        accessibility.startScrolling()
    }

    private fun updateKnobSideState() {
        val displayW = resources.displayMetrics.widthPixels
        val onRight = (knobParams.x + knobParams.width / 2) >= (displayW / 2)
        ScrollRuntimeState.setKnobOnRightSide(onRight)
    }

    private fun showMenu() {
        if (isMenuOpen) return
        val view = KnobMenuView(
            context = this,
            onScrollDown = {
                performHaptic()
                serviceScope.launch { repository.setDirection(ScrollDirection.DOWN) }
                hideMenu()
                RollKnobAccessibilityService.instance?.startScrolling(ScrollDirection.DOWN)
            },
            onScrollUp = {
                performHaptic()
                serviceScope.launch { repository.setDirection(ScrollDirection.UP) }
                hideMenu()
                RollKnobAccessibilityService.instance?.startScrolling(ScrollDirection.UP)
            },
            onCycleSpeed = {
                performHaptic()
                resetMenuAutoHideTimer()
                serviceScope.launch {
                    val next = repository.cycleSpeedPreset()
                    showSingleToast("Speed ${next.badge} · ${next.label}")
                }
            },
            onOpenSettings = {
                performHaptic()
                hideMenu()
                openMainApp()
            }
        ).apply {
            updateState(currentSettings, isScrolling)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        menuView = view
        menuParams = params
        positionMenuRelativeToKnob()

        runCatching {
            windowManager.addView(view, params)
            isMenuOpen = true
            knobView.updateState(currentSettings, isScrolling, menuOpen = true)
            resetMenuAutoHideTimer()
        }
    }

    private fun resetMenuAutoHideTimer() {
        mainHandler.removeCallbacks(autoHideMenuRunnable)
        mainHandler.postDelayed(autoHideMenuRunnable, MENU_AUTO_HIDE_MS)
    }

    private fun positionMenuRelativeToKnob() {
        val view = menuView ?: return
        val params = menuParams ?: return
        val displayW = resources.displayMetrics.widthPixels
        val displayH = resources.displayMetrics.heightPixels
        val menuApproxW = dpToPx(48)
        val menuApproxH = dpToPx(208)
        val gap = dpToPx(8)

        val isOnBottomHalf = (knobParams.y + knobParams.height / 2) > (displayH / 2)
        params.x = (knobParams.x + (knobParams.width - menuApproxW) / 2)
            .coerceIn(dpToPx(8), (displayW - menuApproxW - dpToPx(8)).coerceAtLeast(dpToPx(8)))
        params.y = if (isOnBottomHalf) {
            (knobParams.y - menuApproxH - gap).coerceAtLeast(dpToPx(32))
        } else {
            (knobParams.y + knobParams.height + gap)
                .coerceAtMost((displayH - menuApproxH - dpToPx(32)).coerceAtLeast(dpToPx(32)))
        }

        if (isMenuOpen && view.isAttachedToWindow) {
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    private fun hideMenu() {
        mainHandler.removeCallbacks(autoHideMenuRunnable)
        val view = menuView ?: return
        runCatching { windowManager.removeView(view) }
        menuView = null
        menuParams = null
        isMenuOpen = false
        if (isKnobAttached) {
            knobView.updateState(currentSettings, isScrolling, menuOpen = false)
        }
    }

    private fun snapKnobToNearestEdge() {
        val displayW = resources.displayMetrics.widthPixels
        val margin = dpToPx(8)
        val maxRight = (displayW - knobParams.width - margin).coerceAtLeast(margin)
        val targetX = if (knobParams.x + knobParams.width / 2 < displayW / 2) margin else maxRight
        val startX = knobParams.x

        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(startX, targetX).apply {
            duration = 200L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                knobParams.x = anim.animatedValue as Int
                if (isKnobAttached) {
                    runCatching { windowManager.updateViewLayout(knobView, knobParams) }
                }
            }
            start()
        }
        ScrollRuntimeState.setKnobOnRightSide(targetX > displayW / 2)
        persistPosition(targetX, knobParams.y)
    }

    private fun persistPosition(x: Int, y: Int) {
        serviceScope.launch {
            repository.setOverlayPosition(x, y)
        }
    }

    private fun showSingleToast(message: String) {
        speedToast?.cancel()
        speedToast = Toast.makeText(this, message, Toast.LENGTH_SHORT).also { it.show() }
    }

    private fun openMainApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
    }

    private fun performHaptic() {
        if (!currentSettings.hapticFeedback) return
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(14L, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(14L)
        }
    }

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_description)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun startForegroundCompat() {
        val openIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, RollKnobOverlayService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, getString(R.string.notification_action_stop), stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    companion object {
        const val ACTION_STOP = "com.example.action.STOP_OVERLAY"
        private const val CHANNEL_ID = "rollknob_overlay_channel"
        private const val NOTIFICATION_ID = 4201
        private const val MENU_AUTO_HIDE_MS = 4500L

        fun start(context: Context) {
            val intent = Intent(context, RollKnobOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RollKnobOverlayService::class.java))
        }
    }
}
