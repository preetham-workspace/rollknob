package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.knobDataStore: DataStore<Preferences> by preferencesDataStore(name = "rollknob_prefs")

class KnobPreferencesRepository(private val context: Context) {

    private object Keys {
        val COLOR_ARGB = longPreferencesKey("color_argb")
        val KNOB_SIZE_DP = intPreferencesKey("knob_size_dp")
        val IDLE_OPACITY = floatPreferencesKey("idle_opacity")
        val SPEED_PRESET = stringPreferencesKey("speed_preset")
        val CUSTOM_SPEED = floatPreferencesKey("custom_speed_px_per_sec")
        val DIRECTION = stringPreferencesKey("direction")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val SNAP_TO_EDGE = booleanPreferencesKey("snap_to_edge")
        val SHOW_SPEED_BADGE = booleanPreferencesKey("show_speed_badge")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val SLEEP_TIMER_MINUTES = intPreferencesKey("sleep_timer_minutes")
        val OVERLAY_X = intPreferencesKey("overlay_x")
        val OVERLAY_Y = intPreferencesKey("overlay_y")
    }

    val settingsFlow: Flow<KnobSettings> = context.knobDataStore.data.map { prefs ->
        val presetName = prefs[Keys.SPEED_PRESET]
        val preset = ScrollSpeedPreset.entries.firstOrNull { it.name == presetName }
            ?: ScrollSpeedPreset.MEDIUM
        val directionName = prefs[Keys.DIRECTION]
        val direction = ScrollDirection.entries.firstOrNull { it.name == directionName }
            ?: ScrollDirection.DOWN

        KnobSettings(
            colorArgb = prefs[Keys.COLOR_ARGB] ?: 0xFF18181B,
            knobSizeDp = (prefs[Keys.KNOB_SIZE_DP] ?: 52).coerceIn(40, 76),
            idleOpacity = (prefs[Keys.IDLE_OPACITY] ?: 0.85f).coerceIn(0.35f, 1.0f),
            speedPreset = preset,
            customSpeedPxPerSec = (prefs[Keys.CUSTOM_SPEED] ?: 160f).coerceIn(5f, 950f),
            direction = direction,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            snapToEdge = prefs[Keys.SNAP_TO_EDGE] ?: true,
            showSpeedBadge = prefs[Keys.SHOW_SPEED_BADGE] ?: false,
            darkTheme = prefs[Keys.DARK_THEME] ?: false,
            sleepTimerMinutes = (prefs[Keys.SLEEP_TIMER_MINUTES] ?: 0).coerceIn(0, 120),
            overlayX = prefs[Keys.OVERLAY_X] ?: -1,
            overlayY = prefs[Keys.OVERLAY_Y] ?: -1
        )
    }

    suspend fun setColor(colorArgb: Long) {
        context.knobDataStore.edit { it[Keys.COLOR_ARGB] = colorArgb }
    }

    suspend fun setKnobSize(sizeDp: Int) {
        context.knobDataStore.edit { it[Keys.KNOB_SIZE_DP] = sizeDp.coerceIn(44, 80) }
    }

    suspend fun setIdleOpacity(opacity: Float) {
        context.knobDataStore.edit { it[Keys.IDLE_OPACITY] = opacity.coerceIn(0.35f, 1.0f) }
    }

    suspend fun setSpeedPreset(preset: ScrollSpeedPreset) {
        context.knobDataStore.edit { it[Keys.SPEED_PRESET] = preset.name }
    }

    suspend fun cycleSpeedPreset(): ScrollSpeedPreset {
        var nextPreset = ScrollSpeedPreset.MEDIUM
        context.knobDataStore.edit { prefs ->
            val currentName = prefs[Keys.SPEED_PRESET]
            val current = ScrollSpeedPreset.entries.firstOrNull { it.name == currentName }
                ?: ScrollSpeedPreset.MEDIUM
            nextPreset = current.next()
            prefs[Keys.SPEED_PRESET] = nextPreset.name
        }
        return nextPreset
    }

    suspend fun setCustomSpeed(pxPerSec: Float) {
        context.knobDataStore.edit { it[Keys.CUSTOM_SPEED] = pxPerSec.coerceIn(5f, 950f) }
    }

    suspend fun setDirection(direction: ScrollDirection) {
        context.knobDataStore.edit { it[Keys.DIRECTION] = direction.name }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.knobDataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setSnapToEdge(enabled: Boolean) {
        context.knobDataStore.edit { it[Keys.SNAP_TO_EDGE] = enabled }
    }

    suspend fun setShowSpeedBadge(enabled: Boolean) {
        context.knobDataStore.edit { it[Keys.SHOW_SPEED_BADGE] = enabled }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.knobDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setSleepTimerMinutes(minutes: Int) {
        context.knobDataStore.edit { it[Keys.SLEEP_TIMER_MINUTES] = minutes.coerceIn(0, 120) }
    }

    suspend fun setOverlayPosition(x: Int, y: Int) {
        context.knobDataStore.edit {
            it[Keys.OVERLAY_X] = x
            it[Keys.OVERLAY_Y] = y
        }
    }

    suspend fun resetDefaults() {
        context.knobDataStore.edit { it.clear() }
    }
}
