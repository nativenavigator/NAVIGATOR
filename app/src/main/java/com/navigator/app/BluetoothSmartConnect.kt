
package com.navigator.app

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.util.UUID

data class SmartDevice(
    val name: String,
    val address: String
)

@SuppressLint("MissingPermission")
@Composable
fun BluetoothSmartConnect() {
    val context = LocalContext.current

    val manager = remember {
        context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    }

    val adapter = manager.adapter
    val handler = remember { Handler(Looper.getMainLooper()) }

    val gold = Color(0xFFD6A84F)
    val white = Color.White

    // Royal Enfield Tripper Pod protocol identifiers.
    // These are unofficial identifiers and must be verified on the bike.
    val tripperServiceUUID =
        UUID.fromString("01FF0100-BA5E-F4EE-5CA1-EB1E5E4B1CE0")

    val tripperCharacteristicUUID =
        UUID.fromString("01FF0101-BA5E-F4EE-5CA1-EB1E5E4B1CE0")

    var devices by remember { mutableStateOf<List<SmartDevice>>(emptyList()) }
    var status by remember { mutableStateOf("Ready to scan") }
    var scanning by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf(false) }
    var connecting by remember { mutableStateOf(false) }
    var connectedName by remember { mutableStateOf("") }

    var serviceDetails by remember { mutableStateOf<List<String>>(emptyList()) }
    var characteristicDetails by remember {
        mutableStateOf<List<String>>(emptyList())
    }

    val activeGatt = remember { arrayOfNulls<BluetoothGatt>(1) }
    val scanCallbackRef = remember { arrayOfNulls<ScanCallback>(1) }

    fun permissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun hasPermissions(): Boolean {
        return permissions().all {
            ContextCompat.checkSelfPermission(context, it) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun stopScan() {
        scanCallbackRef[0]?.let { callback ->
            try {
                adapter?.bluetoothLeScanner?.stopScan(callback)
            } catch (_: Exception) {
            }
        }

        scanCallbackRef[0] = null
        scanning = false
    }

    val scanTimeout = remember {
        Runnable {
            scanCallbackRef[0]?.let { callback ->
                try {
                    adapter?.bluetoothLeScanner?.stopScan(callback)
                } catch (_: Exception) {
                }
            }

            scanCallbackRef[0] = null
            scanning = false

            if (status.startsWith("Scanning")) {
                status = "Scan completed"
            }
        }
    }

    fun disconnect() {
        handler.removeCallbacks(scanTimeout)

        val oldGatt = activeGatt[0]
        activeGatt[0] = null

        try {
            oldGatt?.disconnect()
            oldGatt?.close()
        } catch (_: Exception) {
        }

        connected = false
        connecting = false
        connectedName = ""
        serviceDetails = emptyList()
        characteristicDetails = emptyList()
        status = "Disconnected"
    }

    fun startScan() {
        if (!hasPermissions()) {
            status = "Bluetooth permission required"
            return
        }

        if (adapter == null) {
            status = "Bluetooth is not supported on this phone"
            return
        }

        if (!adapter.isEnabled) {
            status = "Please turn ON Bluetooth"
            return
        }

        stopScan()
        handler.removeCallbacks(scanTimeout)

        devices = emptyList()
        status = "Starting BLE scan..."

        try {
            val paired = adapter.bondedDevices.map { device ->
                SmartDevice(
                    name = device.name ?: "Paired device",
                    address = device.address
                )
            }

            devices = paired

            val scanner = adapter.bluetoothLeScanner

            if (scanner == null) {
                status = "BLE scanner is unavailable"
                return
            }

            val callback = object : ScanCallback() {

                override fun onScanResult(
                    callbackType: Int,
                    result: ScanResult
                ) {
                    val device = result.device

                    val item = SmartDevice(
                        name = result.scanRecord?.deviceName
                            ?: device.name
                            ?: "Unknown BLE device",
                        address = device.address
                    )

                    handler.post {
                        if (scanning) {
                            devices = devices.filterNot {
                                it.address == item.address
                            } + item
                        }
                    }
                }

                override fun onBatchScanResults(
                    results: MutableList<ScanResult>
                ) {
                    results.forEach { result ->
                        onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES, result)
                    }
                }

                override fun onScanFailed(errorCode: Int) {
                    handler.post {
                        scanning = false
                        status = "Scan failed. Android error: $errorCode"
                    }
                }
            }

            scanCallbackRef[0] = callback
            scanning = true
            status = "Scanning for BLE devices..."

            scanner.startScan(callback)
            handler.postDelayed(scanTimeout, 15000)

        } catch (e: Exception) {
            scanning = false
            status = "Scan error: ${e.message}"
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = permissions().all { permission ->
            result[permission] == true ||
                ContextCompat.checkSelfPermission(context, permission) ==
                PackageManager.PERMISSION_GRANTED
        }

        if (granted) {
            startScan()
        } else {
            status = "Bluetooth permissions were not granted"
        }
    }

    fun connect(device: SmartDevice) {
        if (!hasPermissions()) {
            status = "Bluetooth permission required"
            return
        }

        if (adapter == null || !adapter.isEnabled) {
            status = "Please turn ON Bluetooth"
            return
        }

        stopScan()
        handler.removeCallbacks(scanTimeout)

        val previousGatt = activeGatt[0]
        activeGatt[0] = null

        try {
            previousGatt?.disconnect()
            previousGatt?.close()
        } catch (_: Exception) {
        }

        connected = false
        connecting = true
        connectedName = device.name
        serviceDetails = emptyList()
        characteristicDetails = emptyList()
        status = "Connecting to ${device.name}..."

        try {
            val remoteDevice = adapter.getRemoteDevice(device.address)

            val callback = object : BluetoothGattCallback() {

                override fun onConnectionStateChange(
                    gatt: BluetoothGatt,
                    statusCode: Int,
                    newState: Int
                ) {
                    handler.post {
                        if (activeGatt[0] !== gatt) {
                            try {
                                gatt.close()
                            } catch (_: Exception) {
                            }
                            return@post
                        }

                        if (
                            statusCode == BluetoothGatt.GATT_SUCCESS &&
                            newState == BluetoothProfile.STATE_CONNECTED
                        ) {
                            connected = true
                            connecting = false
                            status = "Connected. Discovering GATT services..."

                            val started = try {
                                gatt.discoverServices()
                            } catch (_: Exception) {
                                false
                            }

                            if (!started) {
                                status = "Connected, but service discovery could not start"
                            }

                        } else if (
                            newState == BluetoothProfile.STATE_DISCONNECTED ||
                            statusCode != BluetoothGatt.GATT_SUCCESS
                        ) {
                            activeGatt[0] = null

                            try {
                                gatt.close()
                            } catch (_: Exception) {
                            }

                            connected = false
                            connecting = false
                            serviceDetails = emptyList()
                            characteristicDetails = emptyList()

                            status =
                                "Connection ended. Android GATT status: $statusCode"
                        }
                    }
                }

                override fun onServicesDiscovered(
                    gatt: BluetoothGatt,
                    statusCode: Int
                ) {
                    handler.post {
                        if (activeGatt[0] !== gatt) return@post

                        if (statusCode != BluetoothGatt.GATT_SUCCESS) {
                            status = "Service discovery failed. Code: $statusCode"
                            return@post
                        }

                        val foundServices = gatt.services

                        serviceDetails = foundServices.map { service ->
                            val marker = if (service.uuid == tripperServiceUUID) {
                                "  <-- TRIPPER SERVICE MATCH"
                            } else {
                                ""
                            }

                            "Service UUID: ${service.uuid}$marker"
                        }

                        val details = mutableListOf<String>()

                        foundServices.forEach { service ->
                            service.characteristics.forEach { characteristic ->

                                val properties = characteristic.properties
                                val capabilities = mutableListOf<String>()

                                if (
                                    properties and
                                    android.bluetooth.BluetoothGattCharacteristic.PROPERTY_READ != 0
                                ) capabilities.add("READ")

                                if (
                                    properties and
                                    android.bluetooth.BluetoothGattCharacteristic.PROPERTY_WRITE != 0
                                ) capabilities.add("WRITE")

                                if (
                                    properties and
                                    android.bluetooth.BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0
                                ) capabilities.add("WRITE_NO_RESPONSE")

                                if (
                                    properties and
                                    android.bluetooth.BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0
                                ) capabilities.add("NOTIFY")

                                if (
                                    properties and
                                    android.bluetooth.BluetoothGattCharacteristic.PROPERTY_INDICATE != 0
                                ) capabilities.add("INDICATE")

                                val marker =
                                    if (characteristic.uuid == tripperCharacteristicUUID) {
                                        "  <-- TRIPPER CHARACTERISTIC MATCH"
                                    } else {
                                        ""
                                    }

                                details.add(
                                    "Characteristic UUID: ${characteristic.uuid}\n" +
                                        "Properties: ${
                                            if (capabilities.isEmpty()) {
                                                "No standard properties"
                                            } else {
                                                capabilities.joinToString(", ")
                                            }
                                        }$marker"
                                )
                            }
                        }

                        characteristicDetails = details

                        val tripperFound = foundServices.any { service ->
                            service.uuid == tripperServiceUUID
                        }

                        status = if (tripperFound) {
                            "Connected. Tripper service UUID found. Check characteristic details."
                        } else {
                            "Connected. GATT discovery completed. Tripper service UUID not found."
                        }
                    }
                }
            }

            val newGatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                remoteDevice.connectGatt(
                    context,
                    false,
                    callback,
                    BluetoothDevice.TRANSPORT_LE
                )
            } else {
                remoteDevice.connectGatt(
                    context,
                    false,
                    callback
                )
            }

            activeGatt[0] = newGatt

            if (newGatt == null) {
                connecting = false
                connected = false
                status = "Could not start BLE connection"
            }

        } catch (e: Exception) {
            activeGatt[0] = null
            connecting = false
            connected = false
            status = "Connection error: ${e.message}"
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            handler.removeCallbacks(scanTimeout)

            try {
                scanCallbackRef[0]?.let { callback ->
                    adapter?.bluetoothLeScanner?.stopScan(callback)
                }
            } catch (_: Exception) {
            }

            scanCallbackRef[0] = null

            try {
                activeGatt[0]?.disconnect()
                activeGatt[0]?.close()
            } catch (_: Exception) {
            }

            activeGatt[0] = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            "SMART BIKE CONNECT",
            color = gold,
            style = MaterialTheme.typography.headlineSmall
        )

        Spacer(Modifier.height(8.dp))

        Text("NAVIGATOR • BLUETOOTH LE", color = white)

        Spacer(Modifier.height(16.dp))

        Text(
            when {
                connected -> "CONNECTED: $connectedName"
                connecting -> "CONNECTING: $connectedName"
                else -> "NOT CONNECTED"
            },
            color = if (connected) Color.Green else gold
        )

        Spacer(Modifier.height(8.dp))

        Text(status, color = white)

        Spacer(Modifier.height(14.dp))

        Button(
            onClick = {
                if (!hasPermissions()) {
                    permissionLauncher.launch(permissions())
                } else {
                    startScan()
                }
            },
            enabled = !scanning && !connecting && !connected,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = gold
            )
        ) {
            Text(
                if (scanning) "SCANNING..." else "SCAN BLE DEVICES",
                color = Color.Black
            )
        }

        if (scanning) {
            OutlinedButton(
                onClick = {
                    stopScan()
                    handler.removeCallbacks(scanTimeout)
                    status = "Scan stopped"
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("STOP SCAN", color = gold)
            }
        }

        if (connected || connecting) {
            Spacer(Modifier.height(8.dp))

            OutlinedButton(
                onClick = { disconnect() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("DISCONNECT", color = gold)
            }
        }

        Spacer(Modifier.height(20.dp))

        Text(
            "AVAILABLE DEVICES (${devices.size})",
            color = gold,
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(Modifier.height(8.dp))

        if (devices.isEmpty()) {
            Text("No devices found. Press SCAN BLE DEVICES.", color = white)
        }

        devices.forEach { device ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF202126)
                )
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(device.name, color = gold)

                    Spacer(Modifier.height(4.dp))

                    Text(device.address, color = white)

                    Spacer(Modifier.height(8.dp))

                    Button(
                        onClick = { connect(device) },
                        enabled = !connected && !connecting && !scanning,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = gold
                        )
                    ) {
                        Text("CONNECT", color = Color.Black)
                    }
                }
            }
        }

        if (connected) {
            Spacer(Modifier.height(20.dp))

            Text(
                "GATT SERVICES",
                color = gold,
                style = MaterialTheme.typography.titleLarge
            )

            Spacer(Modifier.height(8.dp))

            if (serviceDetails.isEmpty()) {
                Text("Waiting for services...", color = white)
            }

            serviceDetails.forEach { detail ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF202126)
                    )
                ) {
                    Text(
                        detail,
                        modifier = Modifier.padding(10.dp),
                        color = white
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Text(
                "GATT CHARACTERISTICS",
                color = gold,
                style = MaterialTheme.typography.titleLarge
            )

            Spacer(Modifier.height(8.dp))

            if (characteristicDetails.isEmpty()) {
                Text("No characteristics discovered yet.", color = white)
            }

            characteristicDetails.forEach { detail ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF202126)
                    )
                ) {
                    Text(
                        detail,
                        modifier = Modifier.padding(10.dp),
                        color = white
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Text(
                "This screen only discovers BLE services and characteristic properties. " +
                    "Navigation commands are not sent yet.",
                color = gold
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}
