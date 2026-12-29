package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.AppTab
import com.example.ui.RollKnobUiState
import com.example.ui.RollKnobViewModel
import com.example.ui.components.AccessibilityPermissionDialog
import com.example.ui.components.KnobPreviewPlayground
import com.example.ui.components.LabeledToggleRow
import com.example.ui.components.MinimalColorSection
import com.example.ui.components.MinimalLaunchRow
import com.example.ui.components.MinimalSectionHeader
import com.example.ui.components.MinimalSliderRow
import com.example.ui.components.MinimalSpeedSection
import com.example.ui.components.OverlayPermissionDialog
import com.example.data.SleepTimerOptions
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MinimalPendingDot
import com.example.ui.theme.MinimalSuccessDot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun RollKnobApp(
    uiState: RollKnobUiState,
    viewModel: RollKnobViewModel,
    onRequestOverlayPermission: () -> Unit,
    onRequestAccessibilityPermission: () -> Unit,
    onEnsureNotificationPermission: () -> Unit = {}
) {
    val accentColor = Color(uiState.settings.colorArgb)
    val snackbarHostState = remember { SnackbarHostState() }
    var showOverlayDialog by remember { mutableStateOf(false) }
    var showAccessibilityDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = uiState.activeTab != AppTab.HOME) {
        viewModel.selectTab(AppTab.HOME)
    }

    LaunchedEffect(uiState.speedToastLabel) {
        val message = uiState.speedToastLabel ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearSpeedToast()
    }

    // Step 2 of guided setup: once Overlay is granted, automatically prompt Auto-scroll service
    LaunchedEffect(uiState.promptAccessibilityNext) {
        if (uiState.promptAccessibilityNext) {
            showAccessibilityDialog = true
        }
    }

    if (showOverlayDialog) {
        OverlayPermissionDialog(
            accentColor = MaterialTheme.colorScheme.primary,
            onContinue = {
                showOverlayDialog = false
                onRequestOverlayPermission()
            },
            onDismiss = {
                showOverlayDialog = false
                viewModel.clearAccessibilityPrompt()
            }
        )
    }

    if (showAccessibilityDialog) {
        AccessibilityPermissionDialog(
            accentColor = MaterialTheme.colorScheme.primary,
            onContinue = {
                showAccessibilityDialog = false
                onRequestAccessibilityPermission()
            },
            onDismiss = {
                showAccessibilityDialog = false
                if (uiState.promptAccessibilityNext && uiState.permissions.canDrawOverlays) {
                    viewModel.launchOverlayNow()
                } else {
                    viewModel.clearAccessibilityPrompt()
                }
            }
        )
    }

    val onPrimaryLaunchAction: () -> Unit = {
        when {
            uiState.runtime.isOverlayActive -> viewModel.toggleOverlayService()
            !uiState.permissions.canDrawOverlays -> {
                viewModel.requestGuidedLaunch()
                showOverlayDialog = true
            }
            !uiState.permissions.isAccessibilityEnabled -> {
                onEnsureNotificationPermission()
                viewModel.requestGuidedLaunch()
                showAccessibilityDialog = true
            }
            else -> {
                onEnsureNotificationPermission()
                viewModel.toggleOverlayService()
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            val isExpanded = maxWidth >= 720.dp

            when (uiState.activeTab) {
                AppTab.HOME -> MinimalHomeScreen(
                    uiState = uiState,
                    isExpanded = isExpanded,
                    onPrimaryLaunch = onPrimaryLaunchAction,
                    onOpenOverlayDisclosure = { showOverlayDialog = true },
                    onOpenAccessibilityDisclosure = { showAccessibilityDialog = true },
                    onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                    viewModel = viewModel
                )

                AppTab.SETTINGS -> MinimalSettingsScreen(
                    uiState = uiState,
                    accentColor = accentColor,
                    onBack = { viewModel.selectTab(AppTab.HOME) },
                    onOpenOverlayDisclosure = { showOverlayDialog = true },
                    onOpenAccessibilityDisclosure = { showAccessibilityDialog = true },
                    viewModel = viewModel
                )
            }
        }
    }
}

@Composable
private fun MinimalHomeScreen(
    uiState: RollKnobUiState,
    isExpanded: Boolean,
    onPrimaryLaunch: () -> Unit,
    onOpenOverlayDisclosure: () -> Unit,
    onOpenAccessibilityDisclosure: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: RollKnobViewModel
) {
    if (isExpanded) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1040.dp)
                .padding(horizontal = 32.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(36.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                MinimalHomeHeader(
                    darkTheme = uiState.settings.darkTheme,
                    onToggleTheme = { viewModel.setDarkTheme(!uiState.settings.darkTheme) },
                    onOpenSettings = onOpenSettings
                )
                Spacer(Modifier.height(20.dp))
                KnobPreviewPlayground(
                    settings = uiState.settings,
                    isScrolling = uiState.isPreviewScrolling,
                    isMenuOpen = uiState.isPreviewMenuOpen,
                    onToggleScroll = viewModel::togglePreviewScrolling,
                    onPauseScroll = { viewModel.setPreviewScrolling(false) },
                    onScrollDirectionFromMenu = viewModel::startPreviewScrolling,
                    onCycleSpeed = viewModel::cycleSpeedPreset,
                    onToggleMenu = viewModel::togglePreviewMenu,
                    onDismissMenu = viewModel::dismissPreviewMenu,
                    onOpenSettings = onOpenSettings
                )
                Spacer(Modifier.height(20.dp))
                MinimalLaunchRow(
                    isOverlayActive = uiState.runtime.isOverlayActive,
                    permissions = uiState.permissions,
                    onPrimaryClick = onPrimaryLaunch,
                    onOverlayPermissionClick = onOpenOverlayDisclosure,
                    onAccessibilityPermissionClick = onOpenAccessibilityDisclosure
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(top = 56.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                item {
                    MinimalColorSection(
                        selectedColorArgb = uiState.settings.colorArgb,
                        onSelectColor = viewModel::setColor
                    )
                }
                item { HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline) }
                item {
                    MinimalSpeedSection(
                        settings = uiState.settings,
                        onSelectPreset = viewModel::setSpeedPreset,
                        onCustomSpeedChange = viewModel::setCustomSpeed
                    )
                }
                item { HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline) }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        MinimalSectionHeader(title = "Dimensions")
                        MinimalSliderRow(
                            title = "Size",
                            valueText = "${uiState.settings.knobSizeDp} dp",
                            value = uiState.settings.knobSizeDp.toFloat(),
                            valueRange = 40f..76f,
                            onValueChange = { viewModel.setKnobSize(it.roundToInt()) },
                            testTag = "knob_size_slider"
                        )
                        MinimalSliderRow(
                            title = "Opacity",
                            valueText = "${(uiState.settings.idleOpacity * 100).roundToInt()}%",
                            value = uiState.settings.idleOpacity,
                            valueRange = 0.35f..1.0f,
                            onValueChange = viewModel::setIdleOpacity,
                            testTag = "knob_opacity_slider"
                        )
                    }
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            item {
                MinimalHomeHeader(
                    darkTheme = uiState.settings.darkTheme,
                    onToggleTheme = { viewModel.setDarkTheme(!uiState.settings.darkTheme) },
                    onOpenSettings = onOpenSettings
                )
            }
            item {
                KnobPreviewPlayground(
                    settings = uiState.settings,
                    isScrolling = uiState.isPreviewScrolling,
                    isMenuOpen = uiState.isPreviewMenuOpen,
                    onToggleScroll = viewModel::togglePreviewScrolling,
                    onPauseScroll = { viewModel.setPreviewScrolling(false) },
                    onScrollDirectionFromMenu = viewModel::startPreviewScrolling,
                    onCycleSpeed = viewModel::cycleSpeedPreset,
                    onToggleMenu = viewModel::togglePreviewMenu,
                    onDismissMenu = viewModel::dismissPreviewMenu,
                    onOpenSettings = onOpenSettings
                )
            }
            item {
                MinimalLaunchRow(
                    isOverlayActive = uiState.runtime.isOverlayActive,
                    permissions = uiState.permissions,
                    onPrimaryClick = onPrimaryLaunch,
                    onOverlayPermissionClick = onOpenOverlayDisclosure,
                    onAccessibilityPermissionClick = onOpenAccessibilityDisclosure
                )
            }
            item { HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline) }
            item {
                MinimalColorSection(
                    selectedColorArgb = uiState.settings.colorArgb,
                    onSelectColor = viewModel::setColor
                )
            }
            item { HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline) }
            item {
                MinimalSpeedSection(
                    settings = uiState.settings,
                    onSelectPreset = viewModel::setSpeedPreset,
                    onCustomSpeedChange = viewModel::setCustomSpeed
                )
            }
            item { HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MinimalSectionHeader(title = "Dimensions")
                    Spacer(Modifier.height(2.dp))
                    MinimalSliderRow(
                        title = "Size",
                        valueText = "${uiState.settings.knobSizeDp} dp",
                        value = uiState.settings.knobSizeDp.toFloat(),
                        valueRange = 40f..76f,
                        onValueChange = { viewModel.setKnobSize(it.roundToInt()) },
                        testTag = "knob_size_slider"
                    )
                    MinimalSliderRow(
                        title = "Opacity",
                        valueText = "${(uiState.settings.idleOpacity * 100).roundToInt()}%",
                        value = uiState.settings.idleOpacity,
                        valueRange = 0.35f..1.0f,
                        onValueChange = viewModel::setIdleOpacity,
                        testTag = "knob_opacity_slider"
                    )
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun MinimalHomeHeader(
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "RollKnob",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onToggleTheme,
                modifier = Modifier.testTag("toggle_dark_theme")
            ) {
                Icon(
                    imageVector = if (darkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                    contentDescription = "Toggle theme",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("nav_tab_settings")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.cd_open_settings),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun MinimalSettingsScreen(
    uiState: RollKnobUiState,
    accentColor: Color,
    onBack: () -> Unit,
    onOpenOverlayDisclosure: () -> Unit,
    onOpenAccessibilityDisclosure: () -> Unit,
    viewModel: RollKnobViewModel
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 560.dp),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        item {
            Column {
                MinimalSectionHeader(title = "Permissions")
                Spacer(Modifier.height(6.dp))
                MinimalPermissionRow(
                    title = "Display over other apps",
                    granted = uiState.permissions.canDrawOverlays,
                    onClick = onOpenOverlayDisclosure
                )
                HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
                MinimalPermissionRow(
                    title = "Auto-scroll service",
                    granted = uiState.permissions.isAccessibilityEnabled,
                    onClick = onOpenAccessibilityDisclosure
                )
            }
        }

        item {
            Column {
                MinimalSectionHeader(title = "Behavior")
                Spacer(Modifier.height(4.dp))
                LabeledToggleRow(
                    title = "Snap to edge",
                    subtitle = "Dock gently against screen borders",
                    checked = uiState.settings.snapToEdge,
                    onCheckedChange = viewModel::setSnapToEdge,
                    testTag = "toggle_snap_edge"
                )
                HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
                LabeledToggleRow(
                    title = "Show speed on knob",
                    subtitle = "Display 1, 2, 3, or C inside the resting disc",
                    checked = uiState.settings.showSpeedBadge,
                    onCheckedChange = viewModel::setShowSpeedBadge,
                    testTag = "toggle_speed_badge"
                )
                HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
                LabeledToggleRow(
                    title = "Haptic feedback",
                    checked = uiState.settings.hapticFeedback,
                    onCheckedChange = viewModel::setHapticFeedback,
                    testTag = "toggle_haptics"
                )
            }
        }

        item {
            Column {
                MinimalSectionHeader(
                    title = "Sleep timer",
                    trailing = if (uiState.settings.sleepTimerMinutes == 0) {
                        "Off"
                    } else {
                        "${uiState.settings.sleepTimerMinutes} min"
                    }
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SleepTimerOptions.forEach { minutes ->
                        val selected = uiState.settings.sleepTimerMinutes == minutes
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.surface else Color.Transparent
                                )
                                .clickable { viewModel.setSleepTimerMinutes(minutes) }
                                .testTag("sleep_timer_$minutes"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (minutes == 0) "Off" else "${minutes}m",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 13.sp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Automatically pauses scrolling after the chosen time.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outline)
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Tip: Drag the floating knob to the bottom × target to hide it, or add the RollKnob Quick Settings tile in your status bar.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "RollKnob only performs vertical swipe gestures. It never reads, stores, or transmits anything on your screen.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            TextButton(
                onClick = viewModel::resetDefaults,
                modifier = Modifier.testTag("reset_defaults_button")
            ) {
                Text(
                    text = "Reset defaults",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun MinimalPermissionRow(
    title: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    val dotColor = if (granted) MinimalSuccessDot else MinimalPendingDot
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = if (granted) "On" else "Allow",
            style = MaterialTheme.typography.labelMedium,
            color = if (granted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground
        )
    }
}
