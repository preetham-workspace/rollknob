package com.example.data

enum class ScrollDirection {
    DOWN,
    UP
}

enum class ScrollSpeedPreset(
    val badge: String,
    val label: String,
    val defaultPxPerSec: Float
) {
    SLOW("1", "Calm", 85f),
    MEDIUM("2", "Steady", 260f),
    FAST("3", "Swift", 520f),
    CUSTOM("C", "Custom", 160f);

    fun next(): ScrollSpeedPreset {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

data class KnobColorPreset(
    val id: String,
    val name: String,
    val argb: Long
)

val DefaultKnobColors = listOf(
    KnobColorPreset("obsidian", "Graphite", 0xFF18181B),
    KnobColorPreset("stone", "Warm Stone", 0xFF78716C),
    KnobColorPreset("slate", "Slate Blue", 0xFF3B82F6),
    KnobColorPreset("sage", "Sage", 0xFF10B981),
    KnobColorPreset("amber", "Amber", 0xFFD97706),
    KnobColorPreset("terracotta", "Coral", 0xFFE11D48),
    KnobColorPreset("indigo", "Iris", 0xFF6366F1),
    KnobColorPreset("pearl", "Chalk", 0xFFE4E4E7)
)

val SleepTimerOptions = listOf(0, 5, 15, 30)

data class KnobSettings(
    val colorArgb: Long = 0xFF18181B,
    val knobSizeDp: Int = 52,
    val idleOpacity: Float = 0.85f,
    val speedPreset: ScrollSpeedPreset = ScrollSpeedPreset.MEDIUM,
    val customSpeedPxPerSec: Float = 160f,
    val direction: ScrollDirection = ScrollDirection.DOWN,
    val hapticFeedback: Boolean = true,
    val snapToEdge: Boolean = true,
    val showSpeedBadge: Boolean = false,
    val darkTheme: Boolean = false,
    val sleepTimerMinutes: Int = 0,
    val overlayX: Int = -1,
    val overlayY: Int = -1
) {
    fun effectiveSpeedPxPerSec(): Float {
        return when (speedPreset) {
            ScrollSpeedPreset.SLOW -> ScrollSpeedPreset.SLOW.defaultPxPerSec
            ScrollSpeedPreset.MEDIUM -> ScrollSpeedPreset.MEDIUM.defaultPxPerSec
            ScrollSpeedPreset.FAST -> ScrollSpeedPreset.FAST.defaultPxPerSec
            ScrollSpeedPreset.CUSTOM -> customSpeedPxPerSec.coerceIn(5f, 950f)
        }
    }
}
