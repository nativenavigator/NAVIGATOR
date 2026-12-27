
package com.navigator.app

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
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
        context.getSystemService(
            Context.BLUETOOTH_SERVICE
        ) as BluetoothManager
    }

    val adapter = manager.adapter
    val handler = remember { Handler(Looper.getMainLooper()) }

    val gold = Color(0xFFD6A84F)
    val white = Color.White

    var devices by remember {
        mutableStateOf<List<SmartDevice>>(emptyList())
    }

    var status by remember {
        mutableStateOf("Ready to scan")
    }

    var scanning by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf(false) }
    var connecting by remember { mutableStateOf(false) }
    var connectedName by remember { mutableStateOf("") }

    var gatt by remember {
        mutableStateOf<BluetoothGatt?>(null)
    }

    var scanCallback by remember {
        mutableStateOf<ScanCallback?>(null)
    }

    var services by remember {
        mutableStateOf<List<String>>(emptyList())
    }

    var readings by remember {
        mutableStateOf<List<String>>(emptyList())
    }

    var readQueue by remember {
        mutableStateOf<List<BluetoothGattCharacteristic>>(emptyList())
    }

    val activeGatt = remember {
        arrayOfNulls<BluetoothGatt>(1)
    }

    val scanTimeout = remember {
        Runnable {
            scanCallback?.let {
                try {
                    adapter?.bluetoothLeScanner?.stopScan(it)
                } catch (_: Exception) { }
            }
            scanCallback = null
            scanning = false
            status = "Scan completed"
        }
    }

    fun permissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= 31) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION
            )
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
        scanCallback?.let {
            try {
                adapter?.bluetoothLeScanner?.stopScan(it)
            } catch (_: Exception) { }
        }
        scanCallback = null
        scanning = false
    }

    fun startScan() {
        if (!hasPermissions()) {
            status = "Bluetooth permission required"
            return
        }

        if (adapter == null) {
            status = "Bluetooth not supported"
            return
        }

        if (!adapter.isEnabled) {
            status = "Turn ON Bluetooth in phone settings"
            return
        }

        stopScan()

        devices = emptyList()

        try {
            val paired = adapter.bondedDevices.map {
                SmartDevice(
                    it.name ?: "Paired device",
                    it.address
                )
            }

            devices = paired

            val scanner = adapter.bluetoothLeScanner
            if (scanner == null) {
                status = "BLE scanner unavailable"
                return
            }

            val callback = object : ScanCallback() {
                override fun onScanResult(
                    callbackType: Int,
                    result: ScanResult
                ) {
                    val device = result.device
                    val item = SmartDevice(
                        result.scanRecord?.deviceName
                            ?: device.name
                            ?: "Unknown device",
                        device.address
                    )

                    handler.post {
                        if (scanning) {
                            devices = devices.filterNot {
                                it.address == item.address
                            } + item
                        }
                    }
                }

                override fun onScanFailed(errorCode: Int) {
                    handler.post {
                        scanning = false
                        status = "Scan failed: $errorCode"
                    }
                }
            }

            scanCallback = callback
            scanning = true
            status = "Scanning for 15 seconds..."

            scanner.startScan(callback)
            handler.postDelayed(scanTimeout, 15000)

        } catch (e: Exception) {
            stopScan()
            status = "Scan error: ${e.message}"
        }
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) {
            if (hasPermissions()) {
                startScan()
            } else {
                status = "Please allow Bluetooth permissions"
            }
        }

    fun disconnect() {
        val old = activeGatt[0]
        activeGatt[0] = null

        try {
            old?.disconnect()
            old?.close()
        } catch (_: Exception) { }

        gatt = null
        connected = false
        connecting = false
        services = emptyList()
        readings = emptyList()
        readQueue = emptyList()
        status = "Disconnected"
    }

    fun readNext(connection: BluetoothGatt) {
        if (activeGatt[0] !== connection) return

        val next = readQueue.firstOrNull() ?: return
        readQueue = readQueue.drop(1)

        try {
            if (!connection.readCharacteristic(next)) {
                readNext(connection)
            }
        } catch (_: Exception) {
            status = "Unable to read characteristic"
        }
    }

    fun connect(device: SmartDevice) {
        if (!hasPermissions() || adapter == null) return

        stopScan()
        disconnect()

        connectedName = device.name
        connecting = true
        status = "Connecting to ${device.name}..."

        try {
            val remote = adapter.getRemoteDevice(device.address)

            val callback = object : BluetoothGattCallback() {

                override fun onConnectionStateChange(
                    connection: BluetoothGatt,
                    result: Int,
                    newState: Int
                ) {
                    handler.post {
                        if (activeGatt[0] !== connection) {
                            connection.close()
                            return@post
                        }

                        if (result == BluetoothGatt.GATT_SUCCESS &&
                            newState == BluetoothProfile.STATE_CONNECTED
                        ) {
                            connected = true
                            connecting = false
                            status = "Connected. Discovering services..."

                            if (!connection.discoverServices()) {
                                status = "Service discovery failed"
                            }

                        } else if (
                            newState == BluetoothProfile.STATE_DISCONNECTED ||
                            result != BluetoothGatt.GATT_SUCCESS
                        ) {
                            disconnect()
                            status = "Connection ended (code $result)"
                        }
                    }
                }

                override fun onServicesDiscovered(
                    connection: BluetoothGatt,
                    result: Int
                ) {
                    handler.post {
                        if (activeGatt[0] !== connection) return@post

                        if (result != BluetoothGatt.GATT_SUCCESS) {
                            status = "Service discovery failed"
                            return@post
                        }

                        services = connection.services.map {
                            it.uuid.toString()
                        }

                        readQueue = connection.services.flatMap {
                            it.characteristics
                        }.filter {
                            it.properties and
                                BluetoothGattCharacteristic.PROPERTY_READ != 0
                        }

                        status = "Connected: ${services.size} services"
                        readNext(connection)
                    }
                }

                @Deprecated("Legacy Android callback")
                override fun onCharacteristicRead(
                    connection: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    result: Int
                ) {
                    if (Build.VERSION.SDK_INT >= 33) return

                    val value = characteristic.value?.clone()
                    handler.post {
                        if (activeGatt[0] !== connection) return@post

                        if (result == BluetoothGatt.GATT_SUCCESS &&
                            value != null
                        ) {
                            val hex = value.joinToString("") {
                                "%02X".format(it.toInt() and 255)
                            }
                            readings = readings +
                                "${characteristic.uuid}: $hex"
                        }
                        readNext(connection)
                    }
                }

                override fun onCharacteristicRead(
                    connection: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    value: ByteArray,
                    result: Int
                ) {
                    val copy = value.clone()
                    handler.post {
                        if (activeGatt[0] !== connection) return@post

                        if (result == BluetoothGatt.GATT_SUCCESS) {
                            val hex = copy.joinToString("") {
                                "%02X".format(it.toInt() and 255)
                            }
                            readings = readings +
                                "${characteristic.uuid}: $hex"
                        }
                        readNext(connection)
                    }
                }
            }

            val connection = remote.connectGatt(
                context,
                false,
                callback,
                BluetoothDevice.TRANSPORT_LE
            )

            activeGatt[0] = connection
            gatt = connection

        } catch (e: Exception) {
            disconnect()
            status = "Connection error: ${e.message}"
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopScan()
            disconnect()
            handler.removeCallbacksAndMessages(null)
        }
    }

    Column(
        Modifier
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

        Text(
            "Bluetooth LE • NAVIGATOR",
            color = white
        )

        Spacer(Modifier.height(16.dp))

        Text(
            if (connected) "CONNECTED: $connectedName"
            else "NOT CONNECTED",
            color = if (connected) Color.Green else gold
        )

        Text(status, color = white)

        Spacer(Modifier.height(12.dp))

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
                if (scanning) "SCANNING..." else "SCAN DEVICES",
                color = Color.Black
            )
        }

        if (scanning) {
            TextButton(onClick = { stopScan() }) {
                Text("STOP SCAN", color = gold)
            }
        }

        if (connected || connecting) {
            OutlinedButton(
                onClick = { disconnect() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("DISCONNECT", color = gold)
            }
        }

        Spacer(Modifier.height(18.dp))

        Text(
            "AVAILABLE DEVICES",
            color = gold,
            style = MaterialTheme.typography.titleLarge
        )

        devices.forEach { device ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF202126)
                )
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(device.name, color = gold)
                    Text(device.address, color = white)

                    Button(
                        onClick = { connect(device) },
                        enabled = !connected && !connecting && !scanning
                    ) {
                        Text("CONNECT BLE")
                    }
                }
            }
        }

        if (connected) {
            Spacer(Modifier.height(16.dp))

            Text("GATT SERVICES", color = gold)

            services.forEach {
                Text(it, color = white)
            }

            Spacer(Modifier.height(12.dp))

            Text("READABLE DATA", color = gold)

            if (readings.isEmpty()) {
                Text(
                    "No readable data received yet.",
                    color = white
                )
            }

            readings.forEach {
                Text(it, color = white)
            }

            Text(
                "Raw data requires a supported device protocol.",
                color = gold
            )
        }

        Spacer(Modifier.height(20.dp))

        Text(
            "Only compatible BLE devices can connect. " +
                "Pairing alone does not provide engine data.",
            color = white
        )
    }
}
