package com.shutterremote.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shutterremote.app.bluetooth.HidConnectionStatus
import com.shutterremote.app.bluetooth.HidControllerState
import com.shutterremote.app.bluetooth.PairedDeviceItem
import com.shutterremote.app.ui.theme.RemoteColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceConnectionSheet(
    hidState: HidControllerState,
    onDismiss: () -> Unit,
    onMakeDiscoverable: () -> Unit,
    onRefreshDevices: () -> Unit,
    onConnectDevice: (String) -> Unit,
    onDisconnectDevice: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RemoteColors.Surface,
        contentColor = RemoteColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Koneksi Bluetooth Remote",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = RemoteColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Hubungkan ke Android atau iPhone target tanpa instal aplikasi di HP target.",
                fontSize = 13.sp,
                color = RemoteColors.TextSecondary,
                lineHeight = 18.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Quick Discoverable CTA
            Button(
                onClick = onMakeDiscoverable,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RemoteColors.AccentBlue,
                    contentColor = Color.White
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.BluetoothSearching,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Buat HP Ini Terlihat (Pairing Baru)",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Concise pairing steps
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = RemoteColors.SurfaceElevated,
                border = BorderStroke(1.dp, RemoteColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Cara Pair Cepat (Android & iPhone)",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = RemoteColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "1. Tap tombol \"Buat HP Ini Terlihat\" di atas.\n" +
                            "2. Buka Pengaturan Bluetooth di HP target lalu pair ke HP ini.\n" +
                            "3. Jika sudah pernah pair, cukup pilih perangkat di bawah.\n" +
                            "4. Buka aplikasi Kamera bawaan di HP target & tekan Shutter.",
                        fontSize = 12.sp,
                        color = RemoteColors.TextSecondary,
                        lineHeight = 18.sp
                    )
                }
            }

            if (hidState.errorMessage != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RemoteColors.ErrorRed.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, RemoteColors.ErrorRed.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = hidState.errorMessage,
                        color = RemoteColors.ErrorRed,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Paired devices header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Perangkat Terpasang (${hidState.pairedDevices.size})",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = RemoteColors.TextPrimary
                )
                IconButton(onClick = onRefreshDevices) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Segarkan daftar",
                        tint = RemoteColors.TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (hidState.pairedDevices.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = RemoteColors.Background,
                    border = BorderStroke(1.dp, RemoteColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bluetooth,
                            contentDescription = null,
                            tint = RemoteColors.TextSecondary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Belum ada perangkat Bluetooth terpasang.",
                            fontSize = 13.sp,
                            color = RemoteColors.TextSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((hidState.pairedDevices.size.coerceAtMost(4) * 74).dp)
                ) {
                    items(hidState.pairedDevices, key = { it.address }) { device ->
                        PairedDeviceRow(
                            device = device,
                            isHidReady = hidState.status == HidConnectionStatus.READY ||
                                hidState.status == HidConnectionStatus.CONNECTED ||
                                hidState.status == HidConnectionStatus.CONNECTING,
                            onConnect = { onConnectDevice(device.address) },
                            onDisconnect = onDisconnectDevice
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PairedDeviceRow(
    device: PairedDeviceItem,
    isHidReady: Boolean,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (device.isConnected) {
            RemoteColors.ConnectedEmerald.copy(alpha = 0.12f)
        } else {
            RemoteColors.SurfaceElevated
        },
        border = BorderStroke(
            1.dp,
            if (device.isConnected) RemoteColors.ConnectedEmerald.copy(alpha = 0.45f)
            else RemoteColors.Border
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        if (device.isConnected) RemoteColors.ConnectedEmerald.copy(alpha = 0.2f)
                        else RemoteColors.Background
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (device.isConnected) {
                        Icons.Rounded.BluetoothConnected
                    } else {
                        Icons.Rounded.PhoneAndroid
                    },
                    contentDescription = null,
                    tint = if (device.isConnected) RemoteColors.ConnectedEmerald else RemoteColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = RemoteColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        device.isConnected -> "Terhubung • Siap jepret"
                        device.isConnecting -> "Menghubungkan..."
                        else -> device.address
                    },
                    fontSize = 12.sp,
                    color = if (device.isConnected) RemoteColors.ConnectedEmerald else RemoteColors.TextSecondary
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            if (device.isConnected) {
                OutlinedButton(
                    onClick = onDisconnect,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, RemoteColors.Border)
                ) {
                    Text(
                        text = "Putus",
                        fontSize = 12.sp,
                        color = RemoteColors.TextPrimary
                    )
                }
            } else {
                Button(
                    onClick = onConnect,
                    enabled = isHidReady && !device.isConnecting,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RemoteColors.ShutterCrimson,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = if (device.isConnecting) "..." else "Hubung",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
