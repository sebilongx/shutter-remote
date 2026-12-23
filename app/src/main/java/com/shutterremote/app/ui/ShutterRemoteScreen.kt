package com.shutterremote.app.ui

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import com.shutterremote.app.bluetooth.HidConnectionStatus
import com.shutterremote.app.ui.components.DeviceConnectionSheet
import com.shutterremote.app.ui.components.ShutterButton
import com.shutterremote.app.ui.theme.RemoteColors

private val TIMER_OPTIONS = listOf(0, 3, 5, 10)
private val INTERVAL_PRESETS = listOf(2, 3, 5, 10, 30)
private val SHOT_LIMIT_PRESETS = listOf(0, 10, 30, 60, 120)

@Composable
fun ShutterRemoteScreen(
    viewModel: ShutterViewModel,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onMakeDiscoverable: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showDeviceSheet by remember { mutableStateOf(false) }

    // Keep screen awake during active countdown or timelapse
    DisposableEffect(uiState.isBusy) {
        val window = (context as? Activity)?.window
        if (uiState.isBusy) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Haptic pulse when shutter fires
    LaunchedEffect(uiState.shutterPulseId) {
        if (uiState.shutterPulseId > 0L) {
            vibrateHaptic(context, durationMs = 45L, amplitude = 210)
        }
    }

    // Light haptic tick on countdown
    LaunchedEffect(uiState.countdownTickId) {
        if (uiState.countdownTickId > 0L) {
            vibrateHaptic(context, durationMs = 20L, amplitude = 95)
        }
    }

    // Transient feedback snackbar
    LaunchedEffect(uiState.toastMessage) {
        val msg = uiState.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    Scaffold(
        containerColor = RemoteColors.Background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar with status pill
            TopHeaderBar(
                uiState = uiState,
                onConnectionClick = {
                    when (uiState.hidState.status) {
                        HidConnectionStatus.PERMISSION_REQUIRED -> onRequestPermissions()
                        HidConnectionStatus.BLUETOOTH_OFF -> onEnableBluetooth()
                        else -> {
                            viewModel.refreshDevices()
                            showDeviceSheet = true
                        }
                    }
                }
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Contextual status/setup card when not connected
            if (!uiState.isConnected) {
                ConnectionPromptBanner(
                    status = uiState.hidState.status,
                    errorMessage = uiState.hidState.errorMessage,
                    onRequestPermissions = onRequestPermissions,
                    onEnableBluetooth = onEnableBluetooth,
                    onOpenDevices = {
                        viewModel.refreshDevices()
                        showDeviceSheet = true
                    }
                )
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Mode switcher: Shutter vs Timelapse
            ModeSegmentedControl(
                selectedMode = uiState.mode,
                enabled = !uiState.isBusy,
                onSelect = viewModel::setMode
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Center control panel (scrollable on smaller screens)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (uiState.mode) {
                    ShutterMode.SINGLE -> {
                        TimerSelectorCard(
                            title = "Timer Countdown",
                            selectedSeconds = uiState.timerSeconds,
                            enabled = !uiState.isBusy,
                            onSelect = viewModel::setTimerSeconds
                        )
                        SingleModeHintCard(
                            sessionShots = uiState.sessionShots,
                            connectedDevice = uiState.hidState.connectedDeviceName
                        )
                    }

                    ShutterMode.TIMELAPSE -> {
                        if (uiState.isTimelapseRunning) {
                            TimelapseLiveHudCard(uiState = uiState)
                        } else {
                            IntervalConfigCard(
                                intervalSeconds = uiState.intervalSeconds,
                                shotLimit = uiState.shotLimit,
                                timerSeconds = uiState.timerSeconds,
                                onIntervalChange = viewModel::setIntervalSeconds,
                                onShotLimitChange = viewModel::setShotLimit,
                                onTimerChange = viewModel::setTimerSeconds
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Hero Shutter Button
            ShutterButton(
                isConnected = uiState.isConnected,
                mode = uiState.mode,
                countdownRemaining = uiState.countdownRemaining,
                isTimelapseRunning = uiState.isTimelapseRunning,
                timelapseProgress = uiState.nextShotProgress,
                shutterPulseId = uiState.shutterPulseId,
                onClick = viewModel::onShutterPressed
            )

            // Subtle physical volume key mirror toggle
            VolumeKeyMirrorPill(
                enabled = uiState.mirrorVolumeKey,
                onToggle = viewModel::toggleMirrorVolumeKey
            )
        }
    }

    if (showDeviceSheet) {
        DeviceConnectionSheet(
            hidState = uiState.hidState,
            onDismiss = { showDeviceSheet = false },
            onMakeDiscoverable = onMakeDiscoverable,
            onRefreshDevices = viewModel::refreshDevices,
            onConnectDevice = { address ->
                viewModel.connectDevice(address)
                showDeviceSheet = false
            },
            onDisconnectDevice = {
                viewModel.disconnectDevice()
            }
        )
    }
}

@Composable
private fun TopHeaderBar(
    uiState: ShutterUiState,
    onConnectionClick: () -> Unit
) {
    val status = uiState.hidState.status
    val statusColor = when (status) {
        HidConnectionStatus.CONNECTED -> RemoteColors.ConnectedEmerald
        HidConnectionStatus.CONNECTING, HidConnectionStatus.INITIALIZING -> RemoteColors.WarningAmber
        HidConnectionStatus.ERROR, HidConnectionStatus.NO_BLUETOOTH -> RemoteColors.ErrorRed
        else -> RemoteColors.TextSecondary
    }

    val statusText = when (status) {
        HidConnectionStatus.CONNECTED -> uiState.hidState.connectedDeviceName ?: "Terhubung"
        HidConnectionStatus.CONNECTING -> "Menghubungkan..."
        HidConnectionStatus.READY -> "Hubungkan HP"
        HidConnectionStatus.BLUETOOTH_OFF -> "Bluetooth Mati"
        HidConnectionStatus.PERMISSION_REQUIRED -> "Perlu Izin"
        HidConnectionStatus.INITIALIZING -> "Menyiapkan..."
        HidConnectionStatus.NO_BLUETOOTH -> "Tidak Didukung"
        HidConnectionStatus.ERROR -> "HID Error"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = "Shutter Remote",
                color = RemoteColors.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Bluetooth HID Camera Trigger",
                color = RemoteColors.TextSecondary,
                fontSize = 11.sp
            )
        }

        Surface(
            onClick = onConnectionClick,
            shape = RoundedCornerShape(999.dp),
            color = RemoteColors.Surface,
            border = BorderStroke(
                width = 1.dp,
                color = if (status == HidConnectionStatus.CONNECTED) {
                    RemoteColors.ConnectedEmerald.copy(alpha = 0.45f)
                } else {
                    RemoteColors.Border
                }
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = when (status) {
                        HidConnectionStatus.CONNECTED -> Icons.Rounded.BluetoothConnected
                        HidConnectionStatus.BLUETOOTH_OFF -> Icons.Rounded.BluetoothDisabled
                        else -> Icons.Rounded.Bluetooth
                    },
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = statusText,
                    color = RemoteColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ConnectionPromptBanner(
    status: HidConnectionStatus,
    errorMessage: String?,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onOpenDevices: () -> Unit
) {
    val (title, subtitle, actionLabel, action) = when (status) {
        HidConnectionStatus.PERMISSION_REQUIRED -> Quad(
            "Izin Bluetooth Diperlukan",
            "Izinkan akses Bluetooth agar HP ini bisa menyamar sebagai remote shutter.",
            "Berikan Izin",
            onRequestPermissions
        )

        HidConnectionStatus.BLUETOOTH_OFF -> Quad(
            "Bluetooth Sedang Mati",
            "Nyalakan Bluetooth untuk terhubung ke HP kamera target.",
            "Nyalakan",
            onEnableBluetooth
        )

        HidConnectionStatus.ERROR, HidConnectionStatus.NO_BLUETOOTH -> Quad(
            "Profil Bluetooth HID Bermasalah",
            errorMessage ?: "Perangkat ini tidak mendukung profil Bluetooth HID.",
            "Coba Lagi",
            onOpenDevices
        )

        else -> Quad(
            "Belum Terhubung ke HP Target",
            "Pair lewat Bluetooth ke Android atau iPhone target, lalu buka kamera bawaannya.",
            "Hubungkan",
            onOpenDevices
        )
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = RemoteColors.Surface,
        border = BorderStroke(1.dp, RemoteColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = RemoteColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = RemoteColors.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Button(
                onClick = action,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RemoteColors.AccentBlue,
                    contentColor = Color.White
                )
            ) {
                Text(text = actionLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ModeSegmentedControl(
    selectedMode: ShutterMode,
    enabled: Boolean,
    onSelect: (ShutterMode) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = RemoteColors.Surface,
        border = BorderStroke(1.dp, RemoteColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ModeTabItem(
                label = "Shutter",
                icon = Icons.Rounded.CameraAlt,
                selected = selectedMode == ShutterMode.SINGLE,
                enabled = enabled,
                onClick = { onSelect(ShutterMode.SINGLE) },
                modifier = Modifier.weight(1f)
            )
            ModeTabItem(
                label = "Timelapse",
                icon = Icons.Rounded.Timelapse,
                selected = selectedMode == ShutterMode.TIMELAPSE,
                enabled = enabled,
                onClick = { onSelect(ShutterMode.TIMELAPSE) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ModeTabItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(11.dp),
        color = if (selected) RemoteColors.SurfaceElevated else Color.Transparent,
        modifier = modifier.height(42.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) RemoteColors.TextPrimary else RemoteColors.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                color = if (selected) RemoteColors.TextPrimary else RemoteColors.TextSecondary,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun TimerSelectorCard(
    title: String,
    selectedSeconds: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = RemoteColors.Surface,
        border = BorderStroke(1.dp, RemoteColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = RemoteColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    color = RemoteColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TIMER_OPTIONS.forEach { sec ->
                    val selected = selectedSeconds == sec
                    SelectableChip(
                        label = if (sec == 0) "Off" else "${sec}s",
                        selected = selected,
                        enabled = enabled,
                        onClick = { onSelect(sec) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SingleModeHintCard(
    sessionShots: Int,
    connectedDevice: String?
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = RemoteColors.Surface,
        border = BorderStroke(1.dp, RemoteColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Sinyal Shutter (Volume Up)",
                    color = RemoteColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "$sessionShots jepretan",
                    color = RemoteColors.ConnectedEmerald,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = "• Mode Foto di HP target → langsung menjepret foto.\n" +
                    "• Mode Video di HP target → mulai / hentikan rekaman.\n" +
                    if (connectedDevice != null) "• Target aktif: $connectedDevice"
                    else "• Mendukung kamera bawaan Android & iPhone.",
                color = RemoteColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun IntervalConfigCard(
    intervalSeconds: Int,
    shotLimit: Int,
    timerSeconds: Int,
    onIntervalChange: (Int) -> Unit,
    onShotLimitChange: (Int) -> Unit,
    onTimerChange: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = RemoteColors.Surface,
        border = BorderStroke(1.dp, RemoteColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Interval setting
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Interval Jepret",
                        color = RemoteColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    StepperControl(
                        valueLabel = "${intervalSeconds} dtk",
                        onDecrement = { onIntervalChange(intervalSeconds - 1) },
                        onIncrement = { onIntervalChange(intervalSeconds + 1) },
                        canDecrement = intervalSeconds > 1,
                        canIncrement = intervalSeconds < 300
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    INTERVAL_PRESETS.forEach { sec ->
                        SelectableChip(
                            label = "${sec}s",
                            selected = intervalSeconds == sec,
                            enabled = true,
                            onClick = { onIntervalChange(sec) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Shot limit setting
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Jumlah Jepretan",
                        color = RemoteColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    StepperControl(
                        valueLabel = if (shotLimit == 0) "∞" else "$shotLimit foto",
                        onDecrement = {
                            val next = if (shotLimit <= 1) 0 else shotLimit - 1
                            onShotLimitChange(next)
                        },
                        onIncrement = {
                            val next = if (shotLimit == 0) 5 else shotLimit + 5
                            onShotLimitChange(next)
                        },
                        canDecrement = shotLimit > 0,
                        canIncrement = shotLimit < 999
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SHOT_LIMIT_PRESETS.forEach { limit ->
                        SelectableChip(
                            label = if (limit == 0) "∞" else limit.toString(),
                            selected = shotLimit == limit,
                            enabled = true,
                            onClick = { onShotLimitChange(limit) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Optional start countdown
            Column {
                Text(
                    text = "Timer Awal",
                    color = RemoteColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TIMER_OPTIONS.forEach { sec ->
                        SelectableChip(
                            label = if (sec == 0) "Off" else "${sec}s",
                            selected = timerSeconds == sec,
                            enabled = true,
                            onClick = { onTimerChange(sec) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Summary footer
            val summaryText = if (shotLimit == 0) {
                "Jepret tiap $intervalSeconds detik tanpa batas hingga dihentikan."
            } else {
                val estTotalSec = (shotLimit - 1).coerceAtLeast(0) * intervalSeconds + timerSeconds
                "$shotLimit jepretan • Estimasi durasi ${formatDuration(estTotalSec)}"
            }
            Text(
                text = summaryText,
                color = RemoteColors.TextSecondary,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun TimelapseLiveHudCard(uiState: ShutterUiState) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = RemoteColors.Surface,
        border = BorderStroke(1.dp, RemoteColors.ShutterCrimson.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(RemoteColors.ShutterCrimson)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (uiState.countdownRemaining != null) {
                            "TIMELAPSE DIMULAI..."
                        } else {
                            "TIMELAPSE BERJALAN"
                        },
                        color = RemoteColors.ShutterCrimson,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }
                Text(
                    text = formatDuration(uiState.elapsedSeconds),
                    color = RemoteColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TelemetryMetric(
                    label = "Jepretan",
                    value = if (uiState.shotLimit == 0) {
                        "${uiState.shotsTaken} / ∞"
                    } else {
                        "${uiState.shotsTaken} / ${uiState.shotLimit}"
                    },
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetric(
                    label = "Berikutnya",
                    value = if (uiState.countdownRemaining != null) {
                        "${uiState.countdownRemaining}s"
                    } else {
                        "${uiState.nextShotRemainingSec}s"
                    },
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetric(
                    label = "Interval",
                    value = "${uiState.intervalSeconds}s",
                    modifier = Modifier.weight(1f)
                )
            }

            LinearProgressIndicator(
                progress = { uiState.nextShotProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = RemoteColors.ShutterCrimson,
                trackColor = RemoteColors.SurfaceElevated
            )

            Text(
                text = "Layar dijaga tetap menyala selama timelapse berlangsung. Tekan tombol merah di bawah untuk berhenti.",
                color = RemoteColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
    }
}

@Composable
private fun TelemetryMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            color = RemoteColors.TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = RemoteColors.TextSecondary,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun StepperControl(
    valueLabel: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    canDecrement: Boolean,
    canIncrement: Boolean
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = onDecrement,
            enabled = canDecrement,
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(RemoteColors.SurfaceElevated)
        ) {
            Icon(
                imageVector = Icons.Rounded.Remove,
                contentDescription = "Kurangi",
                tint = if (canDecrement) RemoteColors.TextPrimary else RemoteColors.Border,
                modifier = Modifier.size(16.dp)
            )
        }

        Text(
            text = valueLabel,
            color = RemoteColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(64.dp)
        )

        IconButton(
            onClick = onIncrement,
            enabled = canIncrement,
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(RemoteColors.SurfaceElevated)
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Tambah",
                tint = if (canIncrement) RemoteColors.TextPrimary else RemoteColors.Border,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun SelectableChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            RemoteColors.ShutterCrimson.copy(alpha = 0.18f)
        } else {
            RemoteColors.SurfaceElevated
        },
        border = BorderStroke(
            1.dp,
            if (selected) RemoteColors.ShutterCrimson else RemoteColors.Border
        ),
        modifier = modifier.height(38.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = if (selected) RemoteColors.TextPrimary else RemoteColors.TextSecondary,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun VolumeKeyMirrorPill(
    enabled: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.VolumeUp,
            contentDescription = null,
            tint = if (enabled) RemoteColors.ConnectedEmerald else RemoteColors.TextSecondary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = if (enabled) {
                "Tombol fisik Vol+ HP ini juga memicu shutter"
            } else {
                "Pemicu tombol fisik Vol+: Nonaktif"
            },
            color = RemoteColors.TextSecondary,
            fontSize = 12.sp
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

private fun formatDuration(totalSeconds: Int): String {
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

private fun vibrateHaptic(context: Context, durationMs: Long, amplitude: Int) {
    runCatching {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator?.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
    }
}
