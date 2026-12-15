package com.example.smartvehicledashboard.gatt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import com.example.smartvehicledashboard.AppConfig

// What the Bluetooth link is doing, for the dashboard
enum class BleState(val label: String) {
    NoPermission("Permission needed"),
    Unsupported("Not supported"),
    BluetoothOff("Bluetooth off"),
    Scanning("Searching"),
    Connecting("Connecting"),
    Connected("Live"),
    Stopped("Stopped")
}

// Finds the health unit over Bluetooth Low Energy, connects, switches on
// notifications for its Vehicle Status characteristic, and hands each
// decoded reading to onReading (about once a second). If the connection
// drops, it searches again by itself.
//
// Callbacks arrive on the main thread.
@SuppressLint("MissingPermission") // the dashboard asks for the permissions before start()
class BleHealthClient(
    context: Context,
    private val onState: (BleState) -> Unit,
    private val onReading: (HealthReading) -> Unit
) {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val adapter: BluetoothAdapter? =
        (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager?)?.adapter

    private var gatt: BluetoothGatt? = null
    private var scanning = false
    private var running = false

    var state: BleState = BleState.Stopped
        private set

    private fun setState(s: BleState) {
        state = s
        main.post { onState(s) }
    }

    fun start() {
        if (running && gatt != null) return  // already connected
        running = true
        val a = adapter
        when {
            a == null -> setState(BleState.Unsupported)
            !a.isEnabled -> {
                setState(BleState.BluetoothOff)
                retryLater()
            }
            else -> startScan()
        }
    }

    fun stop() {
        running = false
        main.removeCallbacksAndMessages(null)
        stopScan()
        gatt?.disconnect()
        gatt?.close()
        gatt = null
        setState(BleState.Stopped)
    }

    private fun retryLater() {
        main.removeCallbacksAndMessages(null)
        main.postDelayed({ if (running && gatt == null) start() }, RETRY_MS)
    }

    // ── Scanning ────────────────────────────────────────────────────────────

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            if (!scanning) return
            stopScan()
            connect(result.device)
        }

        override fun onScanFailed(errorCode: Int) {
            scanning = false
            retryLater()
        }
    }

    private fun startScan() {
        val scanner = adapter?.bluetoothLeScanner ?: run {
            setState(BleState.BluetoothOff)
            retryLater()
            return
        }
        if (scanning) return
        // Only the health unit: it advertises the Vehicle Health service
        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(AppConfig.VEHICLE_SERVICE_UUID))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        try {
            scanner.startScan(listOf(filter), settings, scanCallback)
            scanning = true
            setState(BleState.Scanning)
        } catch (e: SecurityException) {
            setState(BleState.NoPermission)
        }
    }

    private fun stopScan() {
        if (!scanning) return
        scanning = false
        try {
            adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (e: SecurityException) {
            // already stopped or permission withdrawn
        }
    }

    // ── Connection ──────────────────────────────────────────────────────────

    private fun connect(device: BluetoothDevice) {
        setState(BleState.Connecting)
        try {
            gatt = device.connectGatt(appContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (e: SecurityException) {
            setState(BleState.NoPermission)
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                g.close()
                if (gatt == g) gatt = null
                if (running) {
                    setState(BleState.Scanning)
                    main.postDelayed({ if (running && gatt == null) startScan() }, RETRY_MS)
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val characteristic = g.getService(AppConfig.VEHICLE_SERVICE_UUID)
                ?.getCharacteristic(AppConfig.STATUS_CHARACTERISTIC_UUID)
            if (status != BluetoothGatt.GATT_SUCCESS || characteristic == null) {
                g.disconnect()  // not the health unit, or it's running other code
                return
            }
            enableNotifications(g, characteristic)
            setState(BleState.Connected)
        }

        // Android 13 and newer
        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handle(characteristic, value)
        }

        // Android 12 and older
        @Deprecated("Used only before Android 13")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            handle(characteristic, characteristic.value ?: return)
        }
    }

    private fun handle(characteristic: BluetoothGattCharacteristic, value: ByteArray) {
        if (characteristic.uuid != AppConfig.STATUS_CHARACTERISTIC_UUID) return
        val reading = HealthPacket.parse(value) ?: return
        main.post { onReading(reading) }
    }

    @Suppress("DEPRECATION")
    private fun enableNotifications(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
        g.setCharacteristicNotification(characteristic, true)
        val descriptor = characteristic.getDescriptor(AppConfig.CLIENT_CONFIG_DESCRIPTOR_UUID) ?: return
        val enable = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            g.writeDescriptor(descriptor, enable)
        } else {
            descriptor.value = enable
            g.writeDescriptor(descriptor)
        }
    }

    companion object {
        private const val RETRY_MS = 3_000L
    }
}
