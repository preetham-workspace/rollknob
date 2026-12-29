package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DefaultKnobColors
import com.example.data.KnobSettings
import com.example.data.ScrollSpeedPreset
import com.example.ui.PermissionSnapshot
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MinimalPendingDot
import com.example.ui.theme.MinimalSuccessDot
import kotlin.math.roundToInt

@Composable
fun MinimalSectionHeader(
    title: String,
    trailing: String? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.2.sp
        )
        if (trailing != null) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun MinimalLaunchRow(
    isOverlayActive: Boolean,
    permissions: PermissionSnapshot,
    onPrimaryClick: () -> Unit,
    onOverlayPermissionClick: () -> Unit,
    onAccessibilityPermissionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Button(
            onClick = onPrimaryClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("launch_knob_button"),
            shape = RoundedCornerShape(14.dp),
            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isOverlayActive) {
                    MaterialTheme.colorScheme.surfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
                contentColor = if (isOverlayActive) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onPrimary
                }
            )
        ) {
            Text(
                text = when {
                    isOverlayActive -> "Hide knob"
                    !permissions.canDrawOverlays -> "Enable floating knob"
                    !permissions.isAccessibilityEnabled -> "Enable auto-scroll"
                    else -> "Show floating knob"
                },
                style = MaterialTheme.typography.labelLarge
            )
        }

        // Quiet inline readiness indicators only when attention is helpful
        if (!permissions.canDrawOverlays || !permissions.isAccessibilityEnabled) {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InlinePermissionStatus(
                    label = "Overlay",
                    granted = permissions.canDrawOverlays,
                    onClick = onOverlayPermissionClick,
                    testTag = "permission_overlay_chip"
                )
                InlinePermissionStatus(
                    label = "Auto-scroll",
                    granted = permissions.isAccessibilityEnabled,
                    onClick = onAccessibilityPermissionClick,
                    testTag = "permission_accessibility_chip"
                )
            }
        }
    }
}

@Composable
private fun InlinePermissionStatus(
    label: String,
    granted: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val dotColor = if (granted) MinimalSuccessDot else MinimalPendingDot
    TextButton(
        onClick = onClick,
        modifier = Modifier.testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (granted) "$label on" else "Allow $label",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun MinimalColorSection(
    selectedColorArgb: Long,
    onSelectColor: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColor = Color(selectedColorArgb)
    val presetName = DefaultKnobColors.firstOrNull { it.argb == selectedColorArgb }?.name ?: "Custom"
    var showHuePicker by remember { mutableStateOf(false) }

    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(activeColor.toArgb(), hsv)

    Column(modifier = modifier.fillMaxWidth()) {
        MinimalSectionHeader(title = "Color", trailing = presetName)
        Spacer(Modifier.height(10.dp))

        androidx.compose.foundation.lazy.LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(DefaultKnobColors.size) { index ->
                val preset = DefaultKnobColors[index]
                val isSelected = preset.argb == selectedColorArgb
                val swatchColor = Color(preset.argb)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { onSelectColor(preset.argb) }
                        .testTag("color_swatch_${preset.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .border(
                                    width = 1.5.dp,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    shape = CircleShape
                                )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(
                                width = 0.75.dp,
                                color = MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                    )
                }
            }
            item {
                IconButton(
                    onClick = { showHuePicker = !showHuePicker },
                    modifier = Modifier.testTag("toggle_custom_hue")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Custom color",
                        tint = if (showHuePicker) {
                            MaterialTheme.colorScheme.onBackground
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        AnimatedVisibility(visible = showHuePicker) {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    ) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Red,
                                    Color.Yellow,
                                    Color.Green,
                                    Color.Cyan,
                                    Color.Blue,
                                    Color.Magenta,
                                    Color.Red
                                )
                            )
                        )
                    }
                    Slider(
                        value = hsv[0],
                        onValueChange = { hue ->
                            val argbInt = android.graphics.Color.HSVToColor(
                                floatArrayOf(hue, 0.72f, 0.88f)
                            )
                            onSelectColor(argbInt.toLong() and 0xFFFFFFFFL)
                        },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(
                            thumbColor = activeColor,
                            activeTrackColor = Color.Transparent,
                            inactiveTrackColor = Color.Transparent
                        ),
                        modifier = Modifier.testTag("custom_hue_slider")
                    )
                }
            }
        }
    }
}

@Composable
fun MinimalSpeedSection(
    settings: KnobSettings,
    onSelectPreset: (ScrollSpeedPreset) -> Unit,
    onCustomSpeedChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        MinimalSectionHeader(
            title = "Speed",
            trailing = "${settings.effectiveSpeedPxPerSec().roundToInt()} px/s"
        )
        Spacer(Modifier.height(12.dp))

        // Clean segmented capsule: 1 | 2 | 3 | C
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ScrollSpeedPreset.entries.forEach { preset ->
                val selected = settings.speedPreset == preset
                val bg by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    label = "seg_bg"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(bg)
                        .clickable { onSelectPreset(preset) }
                        .testTag("speed_preset_${preset.badge}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = preset.badge,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 14.sp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Custom speed (C)",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${settings.customSpeedPxPerSec.roundToInt()} px/s",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val stepSize = when {
                settings.customSpeedPxPerSec <= 60f -> 5f
                settings.customSpeedPxPerSec <= 160f -> 10f
                else -> 20f
            }
            IconButton(
                onClick = {
                    onCustomSpeedChange((settings.customSpeedPxPerSec - stepSize).coerceAtLeast(5f))
                    if (settings.speedPreset != ScrollSpeedPreset.CUSTOM) {
                        onSelectPreset(ScrollSpeedPreset.CUSTOM)
                    }
                },
                modifier = Modifier.testTag("custom_speed_minus")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "Decrease custom speed",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            Slider(
                value = settings.customSpeedPxPerSec,
                onValueChange = { value ->
                    onCustomSpeedChange(value)
                    if (settings.speedPreset != ScrollSpeedPreset.CUSTOM) {
                        onSelectPreset(ScrollSpeedPreset.CUSTOM)
                    }
                },
                valueRange = 5f..950f,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.onBackground,
                    activeTrackColor = MaterialTheme.colorScheme.onBackground,
                    inactiveTrackColor = MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("custom_speed_slider")
            )
            IconButton(
                onClick = {
                    onCustomSpeedChange((settings.customSpeedPxPerSec + stepSize).coerceAtMost(950f))
                    if (settings.speedPreset != ScrollSpeedPreset.CUSTOM) {
                        onSelectPreset(ScrollSpeedPreset.CUSTOM)
                    }
                },
                modifier = Modifier.testTag("custom_speed_plus")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Increase custom speed",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun MinimalSliderRow(
    title: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.onBackground,
                activeTrackColor = MaterialTheme.colorScheme.onBackground,
                inactiveTrackColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
fun LabeledToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                uncheckedBorderColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
