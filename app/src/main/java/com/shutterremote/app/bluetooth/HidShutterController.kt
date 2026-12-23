package com.shutterremote.app.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.Executors

data class PairedDeviceItem(
    val name: String,
    val address: String,
    val isConnected: Boolean,
    val isConnecting: Boolean
)

enum class HidConnectionStatus {
    NO_BLUETOOTH,
    PERMISSION_REQUIRED,
    BLUETOOTH_OFF,
    INITIALIZING,
    READY,
    CONNECTING,
    CONNECTED,
    ERROR
}

data class HidControllerState(
    val status: HidConnectionStatus = HidConnectionStatus.INITIALIZING,
    val connectedDeviceName: String? = null,
    val connectedDeviceAddress: String? = null,
    val pairedDevices: List<PairedDeviceItem> = emptyList(),
    val errorMessage: String? = null
)

class HidShutterController(private val appContext: Context) {

    companion object {
        private const val TAG = "HidShutterController"
        private const val PRESS_DURATION_MS = 85L

        fun requiredPermissions(): Array<String> {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_ADVERTISE
                )
            } else {
                emptyArray()
            }
        }

        fun hasRequiredPermissions(context: Context): Boolean {
            return requiredPermissions().all { perm ->
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
            }
        }
    }

    private val bluetoothManager: BluetoothManager? =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter

    private val executor = Executors.newSingleThreadExecutor()
    private val sendMutex = Mutex()

    private var hidDevice: BluetoothHidDevice? = null
    private var connectedDevice: BluetoothDevice? = null
    private var connectingDeviceAddress: String? = null
    private var isAppRegistered = false
    private var isProxyRequested = false
    private var isReceiverRegistered = false

    private val _state = MutableStateFlow(HidControllerState())
    val state: StateFlow<HidControllerState> = _state.asStateFlow()

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val btState = intent.getIntExtra(
                        BluetoothAdapter.EXTRA_STATE,
                        BluetoothAdapter.ERROR
                    )
                    if (btState == BluetoothAdapter.STATE_ON) {
                        start()
                    } else if (btState == BluetoothAdapter.STATE_OFF) {
                        handleBluetoothTurnedOff()
                    }
                }

                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    refreshPairedDevices()
                }
            }
        }
    }

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            hidDevice = proxy as? BluetoothHidDevice
            registerHidProfile()
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            hidDevice = null
            connectedDevice = null
            connectingDeviceAddress = null
            isAppRegistered = false
            isProxyRequested = false
            _state.update {
                it.copy(
                    status = HidConnectionStatus.INITIALIZING,
                    connectedDeviceName = null,
                    connectedDeviceAddress = null
                )
            }
            refreshPairedDevices()
        }
    }

    private val hidCallback = object : BluetoothHidDevice.Callback() {
        @SuppressLint("MissingPermission")
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            Log.d(TAG, "onAppStatusChanged: registered=$registered, plugged=${pluggedDevice?.address}")
            isAppRegistered = registered
            if (!registered) {
                connectedDevice = null
                connectingDeviceAddress = null
                _state.update {
                    it.copy(
                        status = if (bluetoothAdapter?.isEnabled == true) {
                            HidConnectionStatus.ERROR
                        } else {
                            HidConnectionStatus.BLUETOOTH_OFF
                        },
                        connectedDeviceName = null,
                        connectedDeviceAddress = null,
                        errorMessage = if (bluetoothAdapter?.isEnabled == true) {
                            "Profil Bluetooth HID tidak dapat didaftarkan pada perangkat ini."
                        } else {
                            null
                        }
                    )
                }
                refreshPairedDevices()
                return
            }

            // Check if a device is already connected right after registration
            val active = pluggedDevice ?: runCatching {
                hidDevice?.connectedDevices?.firstOrNull()
            }.getOrNull()

            val isAlreadyConnected = active != null && runCatching {
                hidDevice?.getConnectionState(active) == BluetoothProfile.STATE_CONNECTED
            }.getOrDefault(false)

            if (isAlreadyConnected && active != null) {
                connectedDevice = active
                connectingDeviceAddress = null
                _state.update {
                    it.copy(
                        status = HidConnectionStatus.CONNECTED,
                        connectedDeviceName = safeDeviceName(active),
                        connectedDeviceAddress = active.address,
                        errorMessage = null
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        status = HidConnectionStatus.READY,
                        errorMessage = null
                    )
                }
            }
            refreshPairedDevices()
        }

        @SuppressLint("MissingPermission")
        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            Log.d(TAG, "onConnectionStateChanged: device=${device.address}, state=$state")
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    connectedDevice = device
                    connectingDeviceAddress = null
                    _state.update {
                        it.copy(
                            status = HidConnectionStatus.CONNECTED,
                            connectedDeviceName = safeDeviceName(device),
                            connectedDeviceAddress = device.address,
                            errorMessage = null
                        )
                    }
                }

                BluetoothProfile.STATE_CONNECTING -> {
                    connectingDeviceAddress = device.address
                    _state.update {
                        it.copy(
                            status = HidConnectionStatus.CONNECTING,
                            errorMessage = null
                        )
                    }
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (connectedDevice?.address == device.address) {
                        connectedDevice = null
                    }
                    if (connectingDeviceAddress == device.address) {
                        connectingDeviceAddress = null
                    }
                    _state.update {
                        it.copy(
                            status = if (connectedDevice != null) {
                                HidConnectionStatus.CONNECTED
                            } else if (isAppRegistered) {
                                HidConnectionStatus.READY
                            } else {
                                HidConnectionStatus.INITIALIZING
                            },
                            connectedDeviceName = connectedDevice?.let { d -> safeDeviceName(d) },
                            connectedDeviceAddress = connectedDevice?.address
                        )
                    }
                }
            }
            refreshPairedDevices()
        }

        @SuppressLint("MissingPermission")
        override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
            try {
                hidDevice?.replyReport(device, type, id, byteArrayOf(HidDescriptor.MASK_RELEASE))
            } catch (e: SecurityException) {
                Log.w(TAG, "SecurityException on replyReport", e)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onSetReport(device: BluetoothDevice, type: Byte, id: Byte, data: ByteArray) {
            try {
                hidDevice?.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS)
            } catch (e: SecurityException) {
                Log.w(TAG, "SecurityException on reportError", e)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onSetProtocol(device: BluetoothDevice, protocol: Byte) {
            try {
                hidDevice?.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS)
            } catch (e: SecurityException) {
                Log.w(TAG, "SecurityException on onSetProtocol", e)
            }
        }
    }

    fun start() {
        registerReceiverIfNeeded()

        val adapter = bluetoothAdapter
        if (adapter == null) {
            _state.update {
                it.copy(
                    status = HidConnectionStatus.NO_BLUETOOTH,
                    errorMessage = "Perangkat ini tidak memiliki dukungan Bluetooth."
                )
            }
            return
        }

        if (!hasRequiredPermissions(appContext)) {
            _state.update {
                it.copy(
                    status = HidConnectionStatus.PERMISSION_REQUIRED,
                    errorMessage = null
                )
            }
            return
        }

        if (!adapter.isEnabled) {
            _state.update {
                it.copy(
                    status = HidConnectionStatus.BLUETOOTH_OFF,
                    connectedDeviceName = null,
                    connectedDeviceAddress = null,
                    errorMessage = null
                )
            }
            return
        }

        refreshPairedDevices()

        if (hidDevice != null) {
            if (!isAppRegistered) {
                registerHidProfile()
            }
            return
        }

        if (!isProxyRequested) {
            _state.update {
                it.copy(status = HidConnectionStatus.INITIALIZING, errorMessage = null)
            }
            val ok = adapter.getProfileProxy(
                appContext,
                profileListener,
                BluetoothProfile.HID_DEVICE
            )
            isProxyRequested = ok
            if (!ok) {
                _state.update {
                    it.copy(
                        status = HidConnectionStatus.ERROR,
                        errorMessage = "Gagal mengakses profil Bluetooth HID di perangkat ini."
                    )
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun registerHidProfile() {
        val device = hidDevice ?: return
        if (!hasRequiredPermissions(appContext)) {
            _state.update { it.copy(status = HidConnectionStatus.PERMISSION_REQUIRED) }
            return
        }

        val sdpSettings = BluetoothHidDeviceAppSdpSettings(
            "Shutter Remote",
            "Bluetooth Camera Remote Shutter",
            "ShutterRemote",
            BluetoothHidDevice.SUBCLASS2_REMOTE_CONTROL,
            HidDescriptor.CONSUMER_CONTROL_DESCRIPTOR
        )

        try {
            val submitted = device.registerApp(
                sdpSettings,
                null,
                null,
                executor,
                hidCallback
            )
            if (!submitted) {
                _state.update {
                    it.copy(
                        status = HidConnectionStatus.ERROR,
                        errorMessage = "Gagal mendaftarkan layanan HID. Coba matikan lalu nyalakan ulang Bluetooth."
                    )
                }
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Missing Bluetooth permission while registering HID app", e)
            _state.update { it.copy(status = HidConnectionStatus.PERMISSION_REQUIRED) }
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshPairedDevices() {
        val adapter = bluetoothAdapter ?: return
        if (!hasRequiredPermissions(appContext) || !adapter.isEnabled) {
            _state.update { it.copy(pairedDevices = emptyList()) }
            return
        }

        try {
            val bonded = adapter.bondedDevices.orEmpty()
            val items = bonded.map { device ->
                PairedDeviceItem(
                    name = safeDeviceName(device),
                    address = device.address,
                    isConnected = connectedDevice?.address == device.address,
                    isConnecting = connectingDeviceAddress == device.address
                )
            }.sortedWith(
                compareByDescending<PairedDeviceItem> { it.isConnected }
                    .thenByDescending { it.isConnecting }
                    .thenBy { it.name.lowercase() }
            )
            _state.update { it.copy(pairedDevices = items) }
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot read bondedDevices", e)
        }
    }

    @SuppressLint("MissingPermission")
    fun connectToDevice(address: String) {
        val adapter = bluetoothAdapter ?: return
        val proxy = hidDevice ?: return
        if (!hasRequiredPermissions(appContext)) {
            _state.update { it.copy(status = HidConnectionStatus.PERMISSION_REQUIRED) }
            return
        }

        try {
            val target = adapter.bondedDevices?.firstOrNull { it.address == address }
                ?: adapter.getRemoteDevice(address)

            // Disconnect existing host first if connecting to a different phone
            connectedDevice?.let { current ->
                if (current.address != target.address) {
                    proxy.disconnect(current)
                }
            }

            connectingDeviceAddress = target.address
            _state.update {
                it.copy(status = HidConnectionStatus.CONNECTING, errorMessage = null)
            }
            refreshPairedDevices()

            val initiated = proxy.connect(target)
            if (!initiated) {
                connectingDeviceAddress = null
                _state.update {
                    it.copy(
                        status = if (connectedDevice != null) {
                            HidConnectionStatus.CONNECTED
                        } else {
                            HidConnectionStatus.READY
                        },
                        errorMessage = "Tidak bisa menghubungkan ke ${safeDeviceName(target)}. Pastikan Bluetooth HP target aktif."
                    )
                }
                refreshPairedDevices()
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException connecting to device", e)
            _state.update { it.copy(status = HidConnectionStatus.PERMISSION_REQUIRED) }
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnectCurrent() {
        val proxy = hidDevice ?: return
        val current = connectedDevice ?: return
        if (!hasRequiredPermissions(appContext)) return
        try {
            proxy.disconnect(current)
        } catch (e: SecurityException) {
            Log.w(TAG, "SecurityException disconnecting", e)
        }
    }

    /**
     * Triggers a Volume Up press & release HID report, which acts as the native
     * camera shutter button on both Android and iOS devices.
     */
    @SuppressLint("MissingPermission")
    suspend fun triggerShutter(): Boolean = sendMutex.withLock {
        val proxy = hidDevice ?: return@withLock false
        val host = connectedDevice ?: return@withLock false
        if (!hasRequiredPermissions(appContext)) return@withLock false

        try {
            val pressed = proxy.sendReport(
                host,
                HidDescriptor.REPORT_ID_CONSUMER,
                byteArrayOf(HidDescriptor.MASK_VOLUME_UP)
            )
            if (!pressed) return@withLock false

            delay(PRESS_DURATION_MS)

            proxy.sendReport(
                host,
                HidDescriptor.REPORT_ID_CONSUMER,
                byteArrayOf(HidDescriptor.MASK_RELEASE)
            )
            true
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException sending HID shutter report", e)
            false
        }
    }

    private fun handleBluetoothTurnedOff() {
        connectedDevice = null
        connectingDeviceAddress = null
        isAppRegistered = false
        hidDevice = null
        isProxyRequested = false
        _state.update {
            it.copy(
                status = HidConnectionStatus.BLUETOOTH_OFF,
                connectedDeviceName = null,
                connectedDeviceAddress = null,
                pairedDevices = emptyList(),
                errorMessage = null
            )
        }
    }

    private fun registerReceiverIfNeeded() {
        if (isReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(
            appContext,
            bluetoothReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        isReceiverRegistered = true
    }

    @SuppressLint("MissingPermission")
    private fun safeDeviceName(device: BluetoothDevice): String {
        return try {
            device.name?.takeIf { it.isNotBlank() } ?: device.address
        } catch (_: SecurityException) {
            device.address
        }
    }

    @SuppressLint("MissingPermission")
    fun release() {
        if (isReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(bluetoothReceiver) }
            isReceiverRegistered = false
        }
        val proxy = hidDevice
        if (proxy != null) {
            runCatching {
                if (hasRequiredPermissions(appContext)) {
                    connectedDevice?.let { proxy.disconnect(it) }
                    if (isAppRegistered) {
                        proxy.unregisterApp()
                    }
                }
            }
            runCatching {
                bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy)
            }
        }
        hidDevice = null
        connectedDevice = null
        connectingDeviceAddress = null
        isAppRegistered = false
        isProxyRequested = false
        executor.shutdown()
    }
}
