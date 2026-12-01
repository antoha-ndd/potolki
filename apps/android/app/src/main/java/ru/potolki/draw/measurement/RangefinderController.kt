package ru.potolki.draw.measurement

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Owns the BLE session for the lifetime of the editor. All state is confined to the main thread. */
@SuppressLint("MissingPermission") // The dialog requests runtime permissions before starting a scan.
class RangefinderController internal constructor(
    private val context: Context,
    private val onDistanceCm: (Double) -> Unit,
) {
    internal enum class Status { Idle, Scanning, Connecting, Connected }

    internal data class Candidate(val address: String, val name: String, val device: BluetoothDevice)

    internal var status by mutableStateOf(Status.Idle)
        private set
    internal var devices by mutableStateOf(emptyList<Candidate>())
        private set
    internal var deviceName by mutableStateOf<String?>(null)
        private set
    internal var lastDistanceCm by mutableStateOf<Double?>(null)
        private set
    internal var error by mutableStateOf<String?>(null)
        private set

    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter
    private val handler = Handler(Looper.getMainLooper())
    private var scanner: BluetoothLeScanner? = null
    private var scanCallback: ScanCallback? = null
    private var gatt: BluetoothGatt? = null
    private var subscribedCharacteristic: java.util.UUID? = null
    private var awaitingAutoSync = false
    private var disposed = false
    private val scanTimeout = Runnable {
        stopScan()
        if (devices.isEmpty()) {
            error = "Дальномер не найден. Включите Bluetooth на дальномере и повторите поиск."
        }
    }
    private val connectionTimeout = Runnable { failConnection("Дальномер не ответил. Попробуйте подключиться ещё раз.") }

    internal val requiredPermissions: Array<String>
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    internal fun hasPermissions() = requiredPermissions.all {
        context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    internal fun supportsBluetooth() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
    internal fun isBluetoothEnabled() = runCatching { adapter?.isEnabled == true }.getOrDefault(false)

    internal fun showError(message: String) {
        error = message
    }

    internal fun startScan() {
        if (disposed || status == Status.Connecting || status == Status.Connected) return
        stopScan()
        devices = emptyList()
        error = null
        if (!hasPermissions()) {
            error = "Разрешите поиск Bluetooth-устройств."
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && !isLocationEnabled()) {
            error = "Для поиска дальномера включите геолокацию в настройках телефона."
            return
        }

        try {
            val currentScanner = adapter?.bluetoothLeScanner
            if (currentScanner == null) {
                error = "Включите Bluetooth на телефоне."
                return
            }
            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    handler.post {
                        if (scanCallback === this) addCandidate(result)
                    }
                }

                override fun onScanFailed(errorCode: Int) {
                    handler.post {
                        if (scanCallback !== this) return@post
                        stopScan()
                        error = "Не удалось начать поиск Bluetooth ($errorCode). Попробуйте ещё раз."
                    }
                }
            }
            scanner = currentScanner
            scanCallback = callback
            status = Status.Scanning
            // Some DISTO units omit the service UUID in advertisements and provide only their name.
            currentScanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback)
            handler.postDelayed(scanTimeout, 15_000L)
        } catch (_: SecurityException) {
            stopScan()
            error = "Разрешите поиск Bluetooth-устройств."
        } catch (_: IllegalStateException) {
            stopScan()
            error = "Включите Bluetooth на телефоне."
        }
    }

    private fun isLocationEnabled(): Boolean {
        val location = context.getSystemService(LocationManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            location.isLocationEnabled
        } else {
            location.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                location.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }

    private fun addCandidate(result: ScanResult) {
        val record = result.scanRecord ?: return
        val name = record.deviceName.orEmpty().trim()
        val compactName = name.filter(Char::isLetterOrDigit)
        val advertisesDistanceService = record.serviceUuids.orEmpty().any {
            it.uuid == LeicaDistoProtocol.SERVICE_UUID || it.uuid == BoschPlr30cProtocol.SERVICE_UUID
        }
        val modelName = compactName.uppercase(java.util.Locale.ROOT).removePrefix("LEICA")
        val knownName = modelName.startsWith("DISTOD2") || modelName.startsWith("DISTOX3") || modelName.contains("PLR30C")
        if (!advertisesDistanceService && !knownName) return

        val device = result.device
        val address = device.address
        if (devices.none { it.address == address }) {
            devices = devices + Candidate(address, name.ifBlank { "Bluetooth-дальномер" }, device)
        }
    }

    internal fun stopScan() {
        handler.removeCallbacks(scanTimeout)
        val callback = scanCallback
        val currentScanner = scanner
        scanCallback = null
        scanner = null
        if (callback != null) runCatching { currentScanner?.stopScan(callback) }
        if (status == Status.Scanning) status = Status.Idle
    }

    internal fun connect(candidate: Candidate) {
        if (disposed || status == Status.Connecting || status == Status.Connected) return
        stopScan()
        if (!hasPermissions()) {
            error = "Разрешите подключение Bluetooth."
            return
        }
        if (!isBluetoothEnabled()) {
            error = "Включите Bluetooth на телефоне."
            return
        }

        status = Status.Connecting
        deviceName = candidate.name
        lastDistanceCm = null
        error = null
        try {
            gatt = candidate.device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            if (gatt == null) {
                failConnection("Не удалось подключиться к дальномеру.")
                return
            }
            handler.postDelayed(connectionTimeout, 30_000L)
        } catch (_: SecurityException) {
            failConnection("Разрешите подключение Bluetooth.")
        } catch (_: IllegalStateException) {
            failConnection("Не удалось подключиться к дальномеру.")
        }
    }

    internal fun disconnect() {
        closeGatt()
        error = null
    }

    internal fun dispose() {
        disposed = true
        stopScan()
        closeGatt()
    }

    private fun failConnection(message: String) {
        closeGatt()
        error = message
    }

    private fun closeGatt() {
        handler.removeCallbacks(connectionTimeout)
        val connection = gatt
        gatt = null
        subscribedCharacteristic = null
        awaitingAutoSync = false
        if (connection != null) {
            runCatching { connection.disconnect() }
            runCatching { connection.close() }
        }
        status = Status.Idle
        deviceName = null
        lastDistanceCm = null
    }

    private fun withCurrentGatt(connection: BluetoothGatt, action: () -> Unit) {
        handler.post {
            if (gatt !== connection) return@post
            try {
                action()
            } catch (_: SecurityException) {
                failConnection("Разрешите подключение Bluetooth.")
            } catch (_: IllegalStateException) {
                failConnection("Не удалось получить данные дальномера.")
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(connection: BluetoothGatt, gattStatus: Int, newState: Int) {
            withCurrentGatt(connection) {
                when {
                    newState == BluetoothProfile.STATE_DISCONNECTED -> {
                        val message = if (status == Status.Connected) "Дальномер отключился."
                        else "Не удалось подключиться к дальномеру."
                        failConnection(message)
                    }
                    gattStatus != BluetoothGatt.GATT_SUCCESS -> failConnection("Не удалось подключиться к дальномеру.")
                    newState == BluetoothProfile.STATE_CONNECTED && !connection.discoverServices() ->
                        failConnection("Не удалось прочитать службы дальномера.")
                }
            }
        }

        override fun onServicesDiscovered(connection: BluetoothGatt, gattStatus: Int) {
            withCurrentGatt(connection) {
                if (gattStatus != BluetoothGatt.GATT_SUCCESS) {
                    failConnection("Не удалось прочитать службы дальномера.")
                    return@withCurrentGatt
                }
                val service = connection.getService(LeicaDistoProtocol.SERVICE_UUID)
                val bosch = connection.getService(BoschPlr30cProtocol.SERVICE_UUID)
                val characteristic = listOfNotNull(
                    service?.getCharacteristic(LeicaDistoProtocol.DISTANCE_CHARACTERISTIC_UUID),
                    service?.getCharacteristic(LeicaDistoProtocol.BASIC_MEASUREMENT_UUID),
                    bosch?.getCharacteristic(BoschPlr30cProtocol.NOTIFY_CHARACTERISTIC_UUID),
                )
                    .firstOrNull {
                        it.getDescriptor(LeicaDistoProtocol.CLIENT_CHARACTERISTIC_CONFIGURATION_UUID) != null &&
                            it.properties and (BluetoothGattCharacteristic.PROPERTY_INDICATE or BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
                    }
                val descriptor = characteristic?.getDescriptor(LeicaDistoProtocol.CLIENT_CHARACTERISTIC_CONFIGURATION_UUID)
                if (characteristic == null || descriptor == null) {
                    failConnection("Не найдена совместимая служба передачи расстояний.")
                    return@withCurrentGatt
                }
                val subscription = when {
                    characteristic.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0 ->
                        BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                    characteristic.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0 ->
                        BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    else -> null
                }
                subscribedCharacteristic = characteristic.uuid
                if (subscription == null || !connection.setCharacteristicNotification(characteristic, true) ||
                    !writeSubscription(connection, descriptor, subscription)
                ) {
                    failConnection("Не удалось включить приём измерений.")
                }
            }
        }

        override fun onDescriptorWrite(connection: BluetoothGatt, descriptor: BluetoothGattDescriptor, gattStatus: Int) {
            withCurrentGatt(connection) {
                if (descriptor.uuid != LeicaDistoProtocol.CLIENT_CHARACTERISTIC_CONFIGURATION_UUID ||
                    descriptor.characteristic.uuid != subscribedCharacteristic
                ) return@withCurrentGatt
                if (gattStatus != BluetoothGatt.GATT_SUCCESS) {
                    failConnection("Не удалось включить приём измерений.")
                } else if (subscribedCharacteristic == BoschPlr30cProtocol.NOTIFY_CHARACTERISTIC_UUID) {
                    val writer = connection.getService(BoschPlr30cProtocol.SERVICE_UUID)
                        ?.getCharacteristic(BoschPlr30cProtocol.WRITE_CHARACTERISTIC_UUID)
                    awaitingAutoSync = true
                    if (writer == null || !writeAutoSync(connection, writer)) {
                        failConnection("Не удалось включить передачу замеров Bosch.")
                    }
                } else {
                    markConnected()
                }
            }
        }

        override fun onCharacteristicWrite(connection: BluetoothGatt, characteristic: BluetoothGattCharacteristic, gattStatus: Int) {
            withCurrentGatt(connection) {
                if (awaitingAutoSync && characteristic.uuid == BoschPlr30cProtocol.WRITE_CHARACTERISTIC_UUID &&
                    gattStatus != BluetoothGatt.GATT_SUCCESS
                ) failConnection("Не удалось включить передачу замеров Bosch.")
            }
        }

        override fun onCharacteristicChanged(
            connection: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            receiveDistance(connection, characteristic.uuid, value)
        }

        @Deprecated("Used by Android 12 and earlier")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(connection: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                characteristic.value?.let { receiveDistance(connection, characteristic.uuid, it) }
            }
        }
    }

    private fun markConnected() {
        handler.removeCallbacks(connectionTimeout)
        status = Status.Connected
    }

    @Suppress("DEPRECATION")
    private fun writeAutoSync(connection: BluetoothGatt, characteristic: BluetoothGattCharacteristic): Boolean {
        val command = BoschPlr30cProtocol.enableAutoSyncCommand()
        val writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            connection.writeCharacteristic(characteristic, command, writeType) == BluetoothStatusCodes.SUCCESS
        } else {
            characteristic.writeType = writeType
            characteristic.setValue(command) && connection.writeCharacteristic(characteristic)
        }
    }

    @Suppress("DEPRECATION")
    private fun writeSubscription(
        connection: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        command: ByteArray,
    ): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            connection.writeDescriptor(descriptor, command) == BluetoothStatusCodes.SUCCESS
        } else {
            descriptor.setValue(command) && connection.writeDescriptor(descriptor)
        }
    }

    private fun receiveDistance(connection: BluetoothGatt, characteristic: java.util.UUID, value: ByteArray) {
        if (characteristic == BoschPlr30cProtocol.NOTIFY_CHARACTERISTIC_UUID) {
            BoschPlr30cProtocol.parseAutoSyncResponse(value)?.let { accepted ->
                withCurrentGatt(connection) {
                    if (subscribedCharacteristic == characteristic && awaitingAutoSync && status == Status.Connecting) {
                        awaitingAutoSync = false
                        if (accepted) markConnected() else failConnection("Дальномер отклонил передачу замеров.")
                    }
                }
                return
            }
        }
        val millimeters = when (characteristic) {
            LeicaDistoProtocol.DISTANCE_CHARACTERISTIC_UUID -> LeicaDistoProtocol.parseDistanceMillimeters(value)
            LeicaDistoProtocol.BASIC_MEASUREMENT_UUID -> LeicaDistoProtocol.parseBasicDistanceMillimeters(value)
            BoschPlr30cProtocol.NOTIFY_CHARACTERISTIC_UUID -> BoschPlr30cProtocol.parseDistanceMillimeters(value)
            else -> null
        } ?: return
        val centimeters = millimeters / 10.0
        handler.post {
            if (gatt === connection && status == Status.Connected && characteristic == subscribedCharacteristic) {
                lastDistanceCm = centimeters
                onDistanceCm(centimeters)
            }
        }
    }
}
