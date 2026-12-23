package com.shutterremote.app

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.shutterremote.app.bluetooth.HidShutterController
import com.shutterremote.app.ui.ShutterRemoteScreen
import com.shutterremote.app.ui.ShutterViewModel
import com.shutterremote.app.ui.theme.ShutterRemoteTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ShutterViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.onPermissionsUpdated()
    }

    private val enableBluetoothLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onPermissionsUpdated()
    }

    private val discoverableLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshDevices()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (!HidShutterController.hasRequiredPermissions(this)) {
            requestBluetoothPermissions()
        }

        setContent {
            ShutterRemoteTheme {
                ShutterRemoteScreen(
                    viewModel = viewModel,
                    onRequestPermissions = ::requestBluetoothPermissions,
                    onEnableBluetooth = ::requestEnableBluetooth,
                    onMakeDiscoverable = ::requestDiscoverable
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDevices()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP && event?.repeatCount == 0) {
            if (viewModel.onPhysicalVolumeUpPressed()) {
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun requestBluetoothPermissions() {
        val perms = HidShutterController.requiredPermissions()
        if (perms.isNotEmpty()) {
            permissionLauncher.launch(perms)
        } else {
            viewModel.onPermissionsUpdated()
        }
    }

    private fun requestEnableBluetooth() {
        if (!HidShutterController.hasRequiredPermissions(this)) {
            requestBluetoothPermissions()
            return
        }
        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
        enableBluetoothLauncher.launch(intent)
    }

    private fun requestDiscoverable() {
        if (!HidShutterController.hasRequiredPermissions(this)) {
            requestBluetoothPermissions()
            return
        }
        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
        }
        discoverableLauncher.launch(intent)
    }
}
