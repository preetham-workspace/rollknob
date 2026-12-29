package com.example.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class RuntimeStatus(
    val isOverlayActive: Boolean = false,
    val isAccessibilityConnected: Boolean = false,
    val isSystemScrolling: Boolean = false,
    val knobOnRightSide: Boolean = true,
    val pausedByUserTouch: Boolean = false,
    val lastGestureNotice: String? = null
)

object ScrollRuntimeState {
    private val _status = MutableStateFlow(RuntimeStatus())
    val status: StateFlow<RuntimeStatus> = _status.asStateFlow()

    fun setKnobOnRightSide(onRight: Boolean) {
        _status.update { it.copy(knobOnRightSide = onRight) }
    }

    fun setPausedByUserTouch(paused: Boolean) {
        _status.update { it.copy(pausedByUserTouch = paused) }
    }

    fun setOverlayActive(active: Boolean) {
        _status.update { it.copy(isOverlayActive = active) }
    }

    fun setAccessibilityConnected(connected: Boolean) {
        _status.update {
            it.copy(
                isAccessibilityConnected = connected,
                isSystemScrolling = if (!connected) false else it.isSystemScrolling
            )
        }
    }

    fun setSystemScrolling(scrolling: Boolean) {
        _status.update { it.copy(isSystemScrolling = scrolling) }
    }

    fun setGestureNotice(message: String?) {
        _status.update { it.copy(lastGestureNotice = message) }
    }
}
