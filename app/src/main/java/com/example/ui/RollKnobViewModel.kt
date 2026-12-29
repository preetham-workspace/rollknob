package com.example.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.text.TextUtils
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.KnobPreferencesRepository
import com.example.data.KnobSettings
import com.example.data.ScrollDirection
import com.example.data.ScrollSpeedPreset
import com.example.service.RollKnobAccessibilityService
import com.example.service.RollKnobOverlayService
import com.example.service.RuntimeStatus
import com.example.service.ScrollRuntimeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
    HOME("Studio"),
    SETTINGS("Settings")
}

data class PermissionSnapshot(
    val canDrawOverlays: Boolean = false,
    val isAccessibilityEnabled: Boolean = false
)

data class RollKnobUiState(
    val settings: KnobSettings = KnobSettings(),
    val runtime: RuntimeStatus = RuntimeStatus(),
    val permissions: PermissionSnapshot = PermissionSnapshot(),
    val activeTab: AppTab = AppTab.HOME,
    val isPreviewScrolling: Boolean = false,
    val isPreviewMenuOpen: Boolean = false,
    val promptAccessibilityNext: Boolean = false,
    val speedToastLabel: String? = null
)

class RollKnobViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = KnobPreferencesRepository(application.applicationContext)

    private val permissionsFlow = MutableStateFlow(readPermissions(application.applicationContext))
    private val localUiFlow = MutableStateFlow(LocalUiState())

    private data class LocalUiState(
        val activeTab: AppTab = AppTab.HOME,
        val isPreviewScrolling: Boolean = false,
        val isPreviewMenuOpen: Boolean = false,
        val pendingLaunchAfterPermission: Boolean = false,
        val promptAccessibilityNext: Boolean = false,
        val speedToastLabel: String? = null
    )

    val uiState: StateFlow<RollKnobUiState> = combine(
        repository.settingsFlow,
        ScrollRuntimeState.status,
        permissionsFlow,
        localUiFlow
    ) { settings, runtime, permissions, local ->
        RollKnobUiState(
            settings = settings,
            runtime = runtime,
            permissions = permissions,
            activeTab = local.activeTab,
            isPreviewScrolling = local.isPreviewScrolling,
            isPreviewMenuOpen = local.isPreviewMenuOpen,
            promptAccessibilityNext = local.promptAccessibilityNext,
            speedToastLabel = local.speedToastLabel
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = RollKnobUiState(permissions = readPermissions(application.applicationContext))
    )

    fun refreshPermissions() {
        val context = getApplication<Application>().applicationContext
        val snapshot = readPermissions(context)
        permissionsFlow.value = snapshot
        if (snapshot.isAccessibilityEnabled && RollKnobAccessibilityService.instance != null) {
            ScrollRuntimeState.setAccessibilityConnected(true)
        }

        val local = localUiFlow.value
        if (local.pendingLaunchAfterPermission && snapshot.canDrawOverlays) {
            if (snapshot.isAccessibilityEnabled) {
                localUiFlow.update {
                    it.copy(
                        pendingLaunchAfterPermission = false,
                        promptAccessibilityNext = false
                    )
                }
                if (!ScrollRuntimeState.status.value.isOverlayActive) {
                    RollKnobOverlayService.start(context)
                }
            } else {
                // Step 1 done -> smoothly prompt Step 2 (Auto-scroll)
                localUiFlow.update {
                    it.copy(promptAccessibilityNext = true)
                }
            }
        }
    }

    fun requestGuidedLaunch() {
        localUiFlow.update {
            it.copy(
                pendingLaunchAfterPermission = true,
                promptAccessibilityNext = false
            )
        }
    }

    fun clearAccessibilityPrompt() {
        localUiFlow.update {
            it.copy(
                pendingLaunchAfterPermission = false,
                promptAccessibilityNext = false
            )
        }
    }

    fun launchOverlayNow() {
        val context = getApplication<Application>().applicationContext
        localUiFlow.update {
            it.copy(
                pendingLaunchAfterPermission = false,
                promptAccessibilityNext = false
            )
        }
        if (Settings.canDrawOverlays(context) && !ScrollRuntimeState.status.value.isOverlayActive) {
            RollKnobOverlayService.start(context)
        }
    }

    fun selectTab(tab: AppTab) {
        localUiFlow.update { it.copy(activeTab = tab) }
    }

    fun setColor(argb: Long) {
        viewModelScope.launch { repository.setColor(argb) }
    }

    fun setKnobSize(sizeDp: Int) {
        viewModelScope.launch { repository.setKnobSize(sizeDp) }
    }

    fun setIdleOpacity(opacity: Float) {
        viewModelScope.launch { repository.setIdleOpacity(opacity) }
    }

    fun setSpeedPreset(preset: ScrollSpeedPreset) {
        viewModelScope.launch { repository.setSpeedPreset(preset) }
    }

    fun cycleSpeedPreset() {
        viewModelScope.launch {
            val next = repository.cycleSpeedPreset()
            localUiFlow.update {
                it.copy(speedToastLabel = "Speed ${next.badge} · ${next.label}")
            }
        }
    }

    fun clearSpeedToast() {
        localUiFlow.update { it.copy(speedToastLabel = null) }
    }

    fun setCustomSpeed(pxPerSec: Float) {
        viewModelScope.launch { repository.setCustomSpeed(pxPerSec) }
    }

    fun setDirection(direction: ScrollDirection) {
        viewModelScope.launch { repository.setDirection(direction) }
    }

    fun setHapticFeedback(enabled: Boolean) {
        viewModelScope.launch { repository.setHapticFeedback(enabled) }
    }

    fun setSnapToEdge(enabled: Boolean) {
        viewModelScope.launch { repository.setSnapToEdge(enabled) }
    }

    fun setShowSpeedBadge(enabled: Boolean) {
        viewModelScope.launch { repository.setShowSpeedBadge(enabled) }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { repository.setDarkTheme(enabled) }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        viewModelScope.launch { repository.setSleepTimerMinutes(minutes) }
    }

    fun togglePreviewScrolling() {
        localUiFlow.update {
            it.copy(
                isPreviewScrolling = !it.isPreviewScrolling,
                isPreviewMenuOpen = false
            )
        }
    }

    fun startPreviewScrolling(direction: ScrollDirection) {
        viewModelScope.launch { repository.setDirection(direction) }
        localUiFlow.update {
            it.copy(
                isPreviewScrolling = true,
                isPreviewMenuOpen = false
            )
        }
    }

    fun setPreviewScrolling(scrolling: Boolean) {
        localUiFlow.update { it.copy(isPreviewScrolling = scrolling) }
    }

    fun togglePreviewMenu() {
        localUiFlow.update { it.copy(isPreviewMenuOpen = !it.isPreviewMenuOpen) }
    }

    fun dismissPreviewMenu() {
        localUiFlow.update { it.copy(isPreviewMenuOpen = false) }
    }

    fun toggleOverlayService() {
        val context = getApplication<Application>().applicationContext
        if (ScrollRuntimeState.status.value.isOverlayActive) {
            RollKnobOverlayService.stop(context)
        } else if (Settings.canDrawOverlays(context)) {
            RollKnobOverlayService.start(context)
        }
    }

    fun resetDefaults() {
        viewModelScope.launch {
            repository.resetDefaults()
            localUiFlow.update {
                it.copy(
                    isPreviewScrolling = false,
                    isPreviewMenuOpen = false,
                    speedToastLabel = "Defaults restored"
                )
            }
        }
    }

    private fun readPermissions(context: Context): PermissionSnapshot {
        val canDraw = Settings.canDrawOverlays(context)
        val accessibilityEnabled = isAccessibilityServiceEnabled(context)
        return PermissionSnapshot(
            canDrawOverlays = canDraw,
            isAccessibilityEnabled = accessibilityEnabled
        )
    }

    private fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expectedComponent = ComponentName(context, RollKnobAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val componentNameString = splitter.next()
            val enabledComponent = ComponentName.unflattenFromString(componentNameString)
            if (enabledComponent != null && enabledComponent == expectedComponent) {
                return true
            }
        }
        return false
    }
}
