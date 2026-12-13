package dlxs.cloude.r50i.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dlxs.cloude.r50i.R50iState
import dlxs.cloude.r50i.TouchAction
import dlxs.cloude.r50i.TouchConfig
import dlxs.cloude.r50i.bluetooth.ConnectionUiState
import dlxs.cloude.r50i.data.EqPreset
import dlxs.cloude.r50i.data.EqPresetStore

@Composable
fun SoundcoreDashboard(
    connectionState: ConnectionUiState,
    onRequestPermissions: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onRefreshOrConnect: () -> Unit,
    onApplyEq: (List<Byte>) -> Unit,
    onSetGamingMode: (Boolean) -> Unit,
    onSetPromptTones: (Boolean) -> Unit,
    onRemapTouch: (left: Boolean, gestureId: UByte, action: TouchAction) -> Unit,
    onRingEarbud: (left: Boolean, ring: Boolean) -> Unit
) {
    val palette = LocalSoundcorePalette.current
    val context = LocalContext.current

    val hardware: R50iState? = (connectionState as? ConnectionUiState.Connected)?.hardware
    val isConnected = hardware != null

    val previewState = hardware ?: remember {
        R50iState(
            leftBattery = 255u,
            rightBattery = 255u,
            isGamingMode = false,
            promptTones = true,
            firmwareVersion = "--.--",
            eqGains = List(8) { 0.toByte() },
            touchMappings = TouchConfig(
                leftSingleTap = TouchAction.PLAY_PAUSE,
                rightSingleTap = TouchAction.PLAY_PAUSE,
                leftDoubleTap = TouchAction.PREVIOUS_TRACK,
                rightDoubleTap = TouchAction.NEXT_TRACK,
                leftHold = TouchAction.VOICE_ASSISTANT,
                rightHold = TouchAction.VOICE_ASSISTANT
            )
        )
    }

    var eqGainsDraft by remember { mutableStateOf(previewState.eqGains) }
    LaunchedEffect(hardware?.eqGains) {
        if (hardware != null) {
            eqGainsDraft = hardware.eqGains
        }
    }

    var customPresets by remember { mutableStateOf(EqPresetStore.loadCustomPresets(context)) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var ringLeft by remember { mutableStateOf(false) }
    var ringRight by remember { mutableStateOf(false) }

    LaunchedEffect(isConnected) {
        if (!isConnected) {
            ringLeft = false
            ringRight = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Header
        HeaderBar(
            connectionState = connectionState,
            firmwareVersion = previewState.firmwareVersion,
            onRefresh = onRefreshOrConnect
        )

        // Inline status action banner when offline / permission needed
        if (!isConnected) {
            StatusActionBanner(
                connectionState = connectionState,
                onRequestPermissions = onRequestPermissions,
                onOpenBluetoothSettings = onOpenBluetoothSettings,
                onReconnect = onRefreshOrConnect
            )
        }

        // 2. Telemetry Hero Card
        SectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                EarbudsGraphic(
                    leftConnected = isConnected && previewState.leftBattery != 255.toUByte(),
                    rightConnected = isConnected && previewState.rightBattery != 255.toUByte(),
                    leftRinging = ringLeft,
                    rightRinging = ringRight,
                    primaryColor = palette.textPrimary,
                    mutedColor = palette.textSecondary,
                    modifier = Modifier.size(width = 112.dp, height = 78.dp)
                )

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        BatteryReadout(
                            label = "L",
                            level = previewState.leftBattery,
                            connected = isConnected
                        )
                        BatteryReadout(
                            label = "R",
                            level = previewState.rightBattery,
                            connected = isConnected
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RingButton(
                            label = "Ring L",
                            active = ringLeft,
                            enabled = isConnected && previewState.leftBattery != 255.toUByte(),
                            onClick = {
                                val next = !ringLeft
                                ringLeft = next
                                if (next) ringRight = false
                                onRingEarbud(true, next)
                            }
                        )
                        RingButton(
                            label = "Ring R",
                            active = ringRight,
                            enabled = isConnected && previewState.rightBattery != 255.toUByte(),
                            onClick = {
                                val next = !ringRight
                                ringRight = next
                                if (next) ringLeft = false
                                onRingEarbud(false, next)
                            }
                        )
                    }
                }
            }
        }

        // 3. Equalizer Section
        SectionCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Equalizer,
                            contentDescription = null,
                            tint = palette.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "EQUALIZER",
                            style = TabularMonoStyle.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.sp
                            ),
                            color = palette.textPrimary
                        )
                    }

                    Text(
                        text = "+ Save",
                        style = TabularMonoStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = palette.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { showSaveDialog = true }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                val allPresets = remember(customPresets) {
                    EqPresetStore.builtInPresets + customPresets
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allPresets.forEach { preset ->
                        val selected = eqGainsDraft == preset.gains
                        PresetChip(
                            preset = preset,
                            selected = selected,
                            onSelect = {
                                eqGainsDraft = preset.gains
                                if (isConnected) onApplyEq(preset.gains)
                            },
                            onDelete = if (!preset.isBuiltIn) {
                                { customPresets = EqPresetStore.deleteCustomPreset(context, preset.name) }
                            } else null
                        )
                    }
                }

                EqualizerCanvas(
                    gains = eqGainsDraft,
                    enabled = isConnected,
                    onGainsPreview = { eqGainsDraft = it },
                    onGainsCommit = { if (isConnected) onApplyEq(it) }
                )
            }
        }

        // 4. Touch Controls Section
        SectionCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "TOUCH CONTROLS",
                    style = TabularMonoStyle.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp
                    ),
                    color = palette.textPrimary
                )

                TouchRow(
                    gestureLabel = "1x Tap",
                    leftAction = previewState.touchMappings.leftSingleTap,
                    rightAction = previewState.touchMappings.rightSingleTap,
                    enabled = isConnected,
                    onLeftSelected = { onRemapTouch(true, 2u, it) },
                    onRightSelected = { onRemapTouch(false, 2u, it) }
                )
                TouchRow(
                    gestureLabel = "2x Tap",
                    leftAction = previewState.touchMappings.leftDoubleTap,
                    rightAction = previewState.touchMappings.rightDoubleTap,
                    enabled = isConnected,
                    onLeftSelected = { onRemapTouch(true, 0u, it) },
                    onRightSelected = { onRemapTouch(false, 0u, it) }
                )
                TouchRow(
                    gestureLabel = "Hold 2s",
                    leftAction = previewState.touchMappings.leftHold,
                    rightAction = previewState.touchMappings.rightHold,
                    enabled = isConnected,
                    onLeftSelected = { onRemapTouch(true, 1u, it) },
                    onRightSelected = { onRemapTouch(false, 1u, it) }
                )
            }
        }

        // 5. Hardware Switches
        SectionCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "HARDWARE",
                    style = TabularMonoStyle.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp
                    ),
                    color = palette.textPrimary
                )

                HardwareToggleRow(
                    title = "Gaming Mode",
                    subtitle = "Low-latency RF sync",
                    checked = previewState.isGamingMode,
                    enabled = isConnected,
                    onCheckedChange = onSetGamingMode
                )

                HardwareToggleRow(
                    title = "Prompt Tones",
                    subtitle = "Touch & status audio cues",
                    checked = previewState.promptTones,
                    enabled = isConnected,
                    onCheckedChange = onSetPromptTones
                )
            }
        }
    }

    if (showSaveDialog) {
        SavePresetDialog(
            onDismiss = { showSaveDialog = false },
            onSave = { name ->
                customPresets = EqPresetStore.saveCustomPreset(context, name, eqGainsDraft)
                showSaveDialog = false
            }
        )
    }
}

@Composable
private fun HeaderBar(
    connectionState: ConnectionUiState,
    firmwareVersion: String,
    onRefresh: () -> Unit
) {
    val palette = LocalSoundcorePalette.current
    val (dotColor, statusText) = when (connectionState) {
        is ConnectionUiState.Connected -> palette.statusConnected to "FW $firmwareVersion"
        is ConnectionUiState.Connecting -> palette.statusWarning to "LINKING"
        is ConnectionUiState.PermissionRequired -> palette.statusWarning to "NO PERM"
        is ConnectionUiState.BluetoothDisabled -> palette.statusDisconnected to "BT OFF"
        is ConnectionUiState.DeviceNotBonded -> palette.statusDisconnected to "UNPAIRED"
        is ConnectionUiState.Error -> palette.statusWarning to "RETRY"
        ConnectionUiState.Disconnected -> palette.statusDisconnected to "IDLE"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = "ANKER",
                style = TabularMonoStyle.copy(
                    fontSize = 10.sp,
                    letterSpacing = 2.2.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = palette.textSecondary
            )
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "soundcore",
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    letterSpacing = (-0.5).sp,
                    color = palette.textPrimary
                )
                Text(
                    text = "R50i",
                    style = TabularMonoStyle.copy(fontSize = 11.sp),
                    color = palette.textSecondary,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.border)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = statusText,
                        style = TabularMonoStyle.copy(fontSize = 11.sp),
                        color = palette.textPrimary
                    )
                }
            }

            IconButton(
                onClick = onRefresh,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = AppIcons.Refresh,
                    contentDescription = "Refresh",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun StatusActionBanner(
    connectionState: ConnectionUiState,
    onRequestPermissions: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onReconnect: () -> Unit
) {
    val palette = LocalSoundcorePalette.current
    val (msg, actionLabel, onAction) = when (connectionState) {
        ConnectionUiState.PermissionRequired -> Triple(
            "Bluetooth permission required to access paired R50i.",
            "Grant",
            onRequestPermissions
        )
        ConnectionUiState.BluetoothDisabled -> Triple(
            "Bluetooth is turned off.",
            "Enable",
            onOpenBluetoothSettings
        )
        ConnectionUiState.DeviceNotBonded -> Triple(
            "No paired Soundcore R50i found. Pair in Android Bluetooth settings.",
            "Pair",
            onOpenBluetoothSettings
        )
        is ConnectionUiState.Connecting -> Triple(
            "Opening RFCOMM link to ${connectionState.deviceName}…",
            "Retry",
            onReconnect
        )
        is ConnectionUiState.Error -> Triple(
            connectionState.message,
            "Retry",
            onReconnect
        )
        else -> Triple(
            "Socket closed while idle.",
            "Connect",
            onReconnect
        )
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = AppIcons.Bluetooth,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = msg,
                    fontSize = 12.sp,
                    color = palette.textSecondary
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = palette.accent,
                modifier = Modifier.clickable(onClick = onAction)
            ) {
                Text(
                    text = actionLabel,
                    style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    color = palette.onAccent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    val palette = LocalSoundcorePalette.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}

@Composable
private fun BatteryReadout(label: String, level: UByte, connected: Boolean) {
    val palette = LocalSoundcorePalette.current
    val display = if (!connected || level == 255.toUByte()) "--%" else "${level}%"
    Text(
        text = "$label: $display",
        style = TabularMonoStyle.copy(
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold
        ),
        color = if (!connected || level == 255.toUByte()) palette.textSecondary else palette.textPrimary
    )
}

@Composable
private fun RingButton(
    label: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSoundcorePalette.current
    val bg = when {
        active -> palette.accent
        else -> palette.surfaceElevated
    }
    val fg = when {
        active -> palette.onAccent
        enabled -> palette.textPrimary
        else -> palette.textSecondary.copy(alpha = 0.5f)
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, if (active) palette.accent else palette.border),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = AppIcons.Bell,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                color = fg
            )
        }
    }
}

@Composable
private fun PresetChip(
    preset: EqPreset,
    selected: Boolean,
    onSelect: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val palette = LocalSoundcorePalette.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) palette.accent else palette.surfaceElevated,
        border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onSelect)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = preset.name,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) palette.onAccent else palette.textPrimary
            )
            if (onDelete != null) {
                Text(
                    text = "×",
                    fontSize = 13.sp,
                    color = if (selected) palette.onAccent else palette.textSecondary,
                    modifier = Modifier.clickable(onClick = onDelete)
                )
            }
        }
    }
}

@Composable
private fun TouchRow(
    gestureLabel: String,
    leftAction: TouchAction,
    rightAction: TouchAction,
    enabled: Boolean,
    onLeftSelected: (TouchAction) -> Unit,
    onRightSelected: (TouchAction) -> Unit
) {
    val palette = LocalSoundcorePalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = gestureLabel,
            style = TabularMonoStyle.copy(fontSize = 12.sp),
            color = palette.textSecondary,
            modifier = Modifier.width(62.dp)
        )
        TouchActionDropdown(
            sidePrefix = "L",
            selected = leftAction,
            enabled = enabled,
            onSelected = onLeftSelected,
            modifier = Modifier.weight(1f)
        )
        TouchActionDropdown(
            sidePrefix = "R",
            selected = rightAction,
            enabled = enabled,
            onSelected = onRightSelected,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun TouchActionDropdown(
    sidePrefix: String,
    selected: TouchAction,
    enabled: Boolean,
    onSelected: (TouchAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSoundcorePalette.current
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = palette.surfaceElevated,
            border = BorderStroke(1.dp, palette.border),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = enabled) { expanded = true }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 9.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$sidePrefix: ${selected.shortLabel()}",
                    fontSize = 11.sp,
                    maxLines = 1,
                    color = if (enabled) palette.textPrimary else palette.textSecondary
                )
                Icon(
                    imageVector = AppIcons.ChevronDown,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            TouchAction.entries.forEach { action ->
                DropdownMenuItem(
                    text = { Text(text = action.fullLabel(), fontSize = 13.sp) },
                    onClick = {
                        expanded = false
                        onSelected(action)
                    }
                )
            }
        }
    }
}

@Composable
private fun HardwareToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalSoundcorePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textPrimary
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = palette.textSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccent,
                checkedTrackColor = palette.accent,
                uncheckedThumbColor = palette.textSecondary,
                uncheckedTrackColor = palette.surfaceElevated,
                uncheckedBorderColor = palette.border
            )
        )
    }
}

@Composable
private fun SavePresetDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Custom EQ", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                placeholder = { Text("Preset name") }
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onSave(name) },
                enabled = name.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun TouchAction.shortLabel(): String = when (this) {
    TouchAction.VOLUME_UP -> "Vol +"
    TouchAction.VOLUME_DOWN -> "Vol -"
    TouchAction.PLAY_PAUSE -> "Play"
    TouchAction.NEXT_TRACK -> "Next"
    TouchAction.PREVIOUS_TRACK -> "Prev"
    TouchAction.VOICE_ASSISTANT -> "Assist"
    TouchAction.GAMING_MODE -> "Game"
    TouchAction.NONE -> "None"
}

private fun TouchAction.fullLabel(): String = when (this) {
    TouchAction.VOLUME_UP -> "Volume Up"
    TouchAction.VOLUME_DOWN -> "Volume Down"
    TouchAction.PLAY_PAUSE -> "Play / Pause"
    TouchAction.NEXT_TRACK -> "Next Track"
    TouchAction.PREVIOUS_TRACK -> "Previous Track"
    TouchAction.VOICE_ASSISTANT -> "Voice Assistant"
    TouchAction.GAMING_MODE -> "Gaming Mode"
    TouchAction.NONE -> "None (Disabled)"
}
