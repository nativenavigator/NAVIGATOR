
package com.navigator.app

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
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

    var devices by remember { mutableStateOf<List<SmartDevice>>(emptyList()) }
    var status by remember { mutableStateOf("Ready to scan") }
    var scanning by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf(false) }
    var connecting by remember { mutableStateOf(false) }
    var connectedName by remember { mutableStateOf("") }

    var services by remember { mutableStateOf<List<String>>(emptyList()) }
    var readings by remember { mutableStateOf<List<String>>(emptyList()) }

    var readQueue by remember {
        mutableStateOf<List<BluetoothGattCharacteristic>>(emptyList())
    }

    val activeGatt = remember { arrayOfNulls<BluetoothGatt>(1) }
    val scanCallbackRef = remember { arrayOfNulls<ScanCallback>(1) }

    val scanTimeout = remember {
        Runnable {
            scanCallbackRef[0]?.let {
                try {
                    adapter?.bluetoothLeScanner?.stopScan(it)
                } catch (_: Exception) {
                }
            }
            scanCallbackRef[0] = null
            scanning = false
            status = "Scan completed"
        }
    }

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
        handler.removeCallbacks(scanTimeout)

        scanCallbackRef[0]?.let {
            try {
                adapter?.bluetoothLeScanner?.stopScan(it)
            } catch (_: Exception) {
            }
        }

        scanCallbackRef[0] = null
        scanning = false
    }

    fun disconnect() {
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
        services = emptyList()
        readings = emptyList()
        readQueue = emptyList()
        status = "Disconnected"
    }

    fun readNext(gatt: BluetoothGatt) {
        if (activeGatt[0] !== gatt) return

        if (readQueue.isEmpty()) {
            status = "Characteristic reading completed"
            return
        }

        val characteristic = readQueue.first()

        try {
            val started = gatt.readCharacteristic(characteristic)

            if (!started) {
                readQueue = readQueue.drop(1)
                readNext(gatt)
            }
        } catch (e: Exception) {
            readings = readings + "Read error: ${e.message}"
            readQueue = readQueue.drop(1)
            readNext(gatt)
        }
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
            status = "Please turn ON Bluetooth in phone settings"
            return
        }

        stopScan()
        devices = emptyList()
        status = "Starting scan..."

        try {
            val pairedDevices = adapter.bondedDevices.map {
                SmartDevice(
                    name = it.name ?: "Paired device",
                    address = it.address
                )
            }

            devices = pairedDevices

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

                override fun onBatchScanResults(results: MutableList<ScanResult>) {
                    results.forEach { result ->
                        onScanResult(
                            ScanSettings.CALLBACK_TYPE_ALL_MATCHES,
                            result
                        )
                    }
                }

                override fun onScanFailed(errorCode: Int) {
                    handler.post {
                        scanning = false
                        status = "Scan failed. Error: $errorCode"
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
        val granted = permissions().all {
            result[it] == true ||
                ContextCompat.checkSelfPermission(context, it) ==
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
        services = emptyList()
        readings = emptyList()
        readQueue = emptyList()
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
                            status = "Connected. Discovering services..."

                            val started = try {
                                gatt.discoverServices()
                            } catch (_: Exception) {
                                false
                            }

                            if (!started) {
                                status = "Could not discover GATT services"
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
                            services = emptyList()
                            readings = emptyList()
                            readQueue = emptyList()
                            status = "Connection ended. Code: $statusCode"
                        }
                    }
                }

                override fun onServicesDiscovered(
                    gatt: BluetoothGatt,
                    statusCode: Int
                ) {
                    handler.post {
                        if (activeGatt[0] !== gatt) return@post

                        if (statusCode == BluetoothGatt.GATT_SUCCESS) {
                            val allCharacteristics =
                                gatt.services.flatMap { service ->
                                    service.characteristics
                                }

                            services = gatt.services.map { service ->
                                "Service: ${service.uuid}"
                            }

                            val readable = allCharacteristics.filter {
                                (it.properties and
                                    BluetoothGattCharacteristic.PROPERTY_READ) != 0
                            }

                            if (readable.isEmpty()) {
                                readings = listOf(
                                    "No readable characteristics found"
                                )
                                status = "Connected. No readable data available."
                            } else {
                                readings = readable.map {
                                    "Waiting to read: ${it.uuid}"
                                }

                                readQueue = readable
                                status = "Reading ${readable.size} characteristics..."
                                readNext(gatt)
                            }
                        } else {
                            status = "Service discovery failed: $statusCode"
                        }
                    }
                }

                @Deprecated("Deprecated in Android API")
                override fun onCharacteristicRead(
                    gatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    statusCode: Int
                ) {
                    handler.post {
                        if (activeGatt[0] !== gatt) return@post

                        val value = characteristic.value

                        if (statusCode == BluetoothGatt.GATT_SUCCESS && value != null) {
                            val hexValue = value.joinToString(" ") {
                                "%02X".format(it.toInt() and 0xFF)
                            }

                            readings = readings.map { line ->
                                if (line.contains(characteristic.uuid.toString())) {
                                    "UUID: ${characteristic.uuid}\nRAW: $hexValue"
                                } else {
                                    line
                                }
                            }
                        } else {
                            readings = readings.map { line ->
                                if (line.contains(characteristic.uuid.toString())) {
                                    "UUID: ${characteristic.uuid}\nRead failed: $statusCode"
                                } else {
                                    line
                                }
                            }
                        }

                        readQueue = readQueue.drop(1)
                        readNext(gatt)
                    }
                }
            }

            val newGatt = remoteDevice.connectGatt(
                context,
                false,
                callback,
                BluetoothDevice.TRANSPORT_LE
            )

            activeGatt[0] = newGatt

            if (newGatt == null) {
                connecting = false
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
                scanCallbackRef[0]?.let {
                    adapter?.bluetoothLeScanner?.stopScan(it)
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

            services.forEach {
                Text(it, color = white)
            }

            Spacer(Modifier.height(16.dp))

            Text(
                "READABLE CHARACTERISTICS",
                color = gold,
                style = MaterialTheme.typography.titleLarge
            )

            readings.forEach {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF202126)
                    )
                ) {
                    Text(
                        it,
                        modifier = Modifier.padding(10.dp),
                        color = white
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Text(
                "RAW Bluetooth data only. RPM, fuel, speed and engine information " +
                    "require a compatible device and its supported data protocol.",
                color = gold
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}
