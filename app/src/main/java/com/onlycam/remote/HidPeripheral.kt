package com.onlycam.remote

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import java.util.UUID

/**
 * Gives this phone the role of a Bluetooth LE shutter remote (HID over GATT).
 *
 * The caller must hold the Bluetooth permissions before [start].
 * Every [Listener] call arrives on the main thread.
 */
@SuppressLint("MissingPermission")
class HidPeripheral(private val context: Context, private val listener: Listener) {

    interface Listener {
        fun onAdvertising()
        fun onConnected(id: String, name: String?)
        fun onSubscribed(id: String, name: String?)
        fun onDisconnected(id: String)
        fun onError(message: String)

        /** Android dropped the remote service and sent no event. Presses do not arrive. */
        fun onLost()
    }

    private val main = Handler(Looper.getMainLooper())
    private val manager = context.getSystemService(BluetoothManager::class.java)
    private var server: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var report: BluetoothGattCharacteristic? = null

    // Touched on the main thread only.
    private val devices = HashMap<String, BluetoothDevice>()
    private val servicesToAdd = ArrayDeque<BluetoothGattService>()
    private val outbox = ArrayDeque<Pair<String, ByteArray>>()
    private var sending = false

    // Android sends one notification at a time. If the "sent" callback does not arrive, continue.
    // Two sends in a row with no callback mean that Android dropped the remote service.
    private var missedSends = 0
    private val sendTimeout = Runnable {
        sending = false
        missedSends += 1
        if (missedSends >= 2) lost() else pump()
    }

    private fun lost() {
        missedSends = 0
        outbox.clear()
        listener.onLost()
    }

    fun start() {
        val gatt = manager.openGattServer(context, gattCallback)
        if (gatt == null) {
            listener.onError("Bluetooth did not open the remote service.")
            return
        }
        server = gatt
        servicesToAdd.clear()
        servicesToAdd += hidService()
        servicesToAdd += deviceInformationService()
        servicesToAdd += batteryService()
        addNextService()
    }

    fun stop() {
        main.removeCallbacksAndMessages(null)
        advertiser?.stopAdvertising(advertiseCallback)
        advertiser = null
        server?.close()
        server = null
        devices.clear()
        outbox.clear()
        sending = false
        missedSends = 0
    }

    /** Sends one Volume Up press to each phone in [ids]. */
    fun press(ids: List<String>) {
        outbox += HidReport.pressSequence(ids)
        pump()
    }

    private fun pump() {
        if (sending) return
        while (true) {
            val (id, value) = outbox.removeFirstOrNull() ?: return
            val device = devices[id] ?: continue
            if (notify(device, value)) {
                sending = true
                main.postDelayed(sendTimeout, SEND_TIMEOUT_MS)
                return
            }
            // Android refused a press for a phone that the app shows as connected.
            lost()
            return
        }
    }

    @Suppress("DEPRECATION")
    private fun notify(device: BluetoothDevice, value: ByteArray): Boolean {
        val gatt = server ?: return false
        val characteristic = report ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.notifyCharacteristicChanged(device, characteristic, false, value) ==
                    BluetoothStatusCodes.SUCCESS
            } else {
                characteristic.value = value
                gatt.notifyCharacteristicChanged(device, characteristic, false)
            }
        } catch (e: RuntimeException) {
            false
        }
    }

    // ---- Services ----

    // addService is asynchronous. The next service can go in only after onServiceAdded.
    private fun addNextService() {
        val next = servicesToAdd.removeFirstOrNull()
        if (next == null) {
            advertise(withName = true)
            return
        }
        if (server?.addService(next) != true) listener.onError("Bluetooth refused a remote service.")
    }

    private fun hidService(): BluetoothGattService {
        val service = BluetoothGattService(HID_SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        val read = BluetoothGattCharacteristic.PROPERTY_READ
        val notify = BluetoothGattCharacteristic.PROPERTY_NOTIFY
        val writeNoResponse = BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE
        // The encrypted permissions make the camera phone start the pair procedure.
        val readEncrypted = BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED
        val writeEncrypted = BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED

        service.addCharacteristic(BluetoothGattCharacteristic(HID_INFORMATION, read, readEncrypted))
        service.addCharacteristic(BluetoothGattCharacteristic(REPORT_MAP, read, readEncrypted))
        service.addCharacteristic(
            BluetoothGattCharacteristic(PROTOCOL_MODE, read or writeNoResponse, readEncrypted or writeEncrypted)
        )
        service.addCharacteristic(
            BluetoothGattCharacteristic(HID_CONTROL_POINT, writeNoResponse, writeEncrypted)
        )

        val input = BluetoothGattCharacteristic(REPORT, read or notify, readEncrypted)
        input.addDescriptor(
            BluetoothGattDescriptor(
                CLIENT_CONFIG,
                BluetoothGattDescriptor.PERMISSION_READ_ENCRYPTED or BluetoothGattDescriptor.PERMISSION_WRITE_ENCRYPTED,
            )
        )
        input.addDescriptor(
            BluetoothGattDescriptor(REPORT_REFERENCE, BluetoothGattDescriptor.PERMISSION_READ_ENCRYPTED)
        )
        service.addCharacteristic(input)
        report = input
        return service
    }

    private fun deviceInformationService(): BluetoothGattService {
        val service = BluetoothGattService(DEVICE_INFORMATION_SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        val read = BluetoothGattCharacteristic.PROPERTY_READ
        val permission = BluetoothGattCharacteristic.PERMISSION_READ
        service.addCharacteristic(BluetoothGattCharacteristic(MANUFACTURER_NAME, read, permission))
        service.addCharacteristic(BluetoothGattCharacteristic(PNP_ID, read, permission))
        return service
    }

    private fun batteryService(): BluetoothGattService {
        val service = BluetoothGattService(BATTERY_SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        val level = BluetoothGattCharacteristic(
            BATTERY_LEVEL,
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ,
        )
        level.addDescriptor(
            BluetoothGattDescriptor(
                CLIENT_CONFIG,
                BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE,
            )
        )
        service.addCharacteristic(level)
        return service
    }

    private fun valueOf(uuid: UUID): ByteArray? = when (uuid) {
        HID_INFORMATION -> HidReport.HID_INFORMATION
        REPORT_MAP -> HidReport.REPORT_MAP
        PROTOCOL_MODE -> HidReport.PROTOCOL_MODE
        REPORT -> HidReport.KEY_UP
        MANUFACTURER_NAME -> "onlyCam".toByteArray()
        PNP_ID -> HidReport.PNP_ID
        BATTERY_LEVEL -> byteArrayOf(100)
        else -> null
    }

    // ---- Advertising ----

    private fun advertise(withName: Boolean) {
        val leAdvertiser = manager.adapter?.bluetoothLeAdvertiser
        if (leAdvertiser == null) {
            listener.onError("This phone does not support the remote role.")
            return
        }
        advertiser = leAdvertiser
        advertisedName = withName
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(true)
            .setTimeout(0)
            .build()
        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .addServiceUuid(ParcelUuid(HID_SERVICE))
            .build()
        // The name goes in the scan response, where it has the full 31 bytes.
        val scanResponse = AdvertiseData.Builder().setIncludeDeviceName(withName).build()
        leAdvertiser.startAdvertising(settings, data, scanResponse, advertiseCallback)
    }

    private var advertisedName = true

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
            main.post { listener.onAdvertising() }
        }

        override fun onStartFailure(errorCode: Int) {
            main.post {
                when {
                    errorCode == ADVERTISE_FAILED_ALREADY_STARTED -> listener.onAdvertising()
                    // A long Bluetooth name does not fit. Phones then show this remote without a name.
                    errorCode == ADVERTISE_FAILED_DATA_TOO_LARGE && advertisedName -> advertise(withName = false)
                    errorCode == ADVERTISE_FAILED_FEATURE_UNSUPPORTED ->
                        listener.onError("This phone does not support the remote role.")
                    else -> listener.onError("Bluetooth did not start the remote role (code $errorCode).")
                }
            }
        }
    }

    // ---- GATT server ----

    private val gattCallback = object : BluetoothGattServerCallback() {
        override fun onServiceAdded(status: Int, service: BluetoothGattService) {
            main.post {
                if (status == BluetoothGatt.GATT_SUCCESS) addNextService()
                else listener.onError("Bluetooth refused a remote service (code $status).")
            }
        }

        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            main.post {
                val id = device.address
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    devices[id] = device
                    // Without this call Android can drop a paired phone after some seconds.
                    if (device.bondState == BluetoothDevice.BOND_BONDED) server?.connect(device, false)
                    listener.onConnected(id, nameOf(device))
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    devices.remove(id)
                    listener.onDisconnected(id)
                }
            }
        }

        override fun onCharacteristicReadRequest(
            device: BluetoothDevice, requestId: Int, offset: Int, characteristic: BluetoothGattCharacteristic,
        ) {
            respond(device, requestId, offset, valueOf(characteristic.uuid))
        }

        override fun onDescriptorReadRequest(
            device: BluetoothDevice, requestId: Int, offset: Int, descriptor: BluetoothGattDescriptor,
        ) {
            val value = when (descriptor.uuid) {
                REPORT_REFERENCE -> HidReport.REPORT_REFERENCE
                CLIENT_CONFIG -> BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                else -> null
            }
            respond(device, requestId, offset, value)
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice, requestId: Int, characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray?,
        ) {
            // Protocol mode and control point writes change nothing in this remote.
            if (responseNeeded) server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice, requestId: Int, descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray?,
        ) {
            if (responseNeeded) server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
            val isReport = descriptor.uuid == CLIENT_CONFIG && descriptor.characteristic.uuid == REPORT
            val enabled = value != null && value.isNotEmpty() && value[0].toInt() and 0x01 != 0
            if (isReport && enabled) {
                main.post {
                    devices[device.address] = device
                    listener.onSubscribed(device.address, nameOf(device))
                }
            }
        }

        override fun onNotificationSent(device: BluetoothDevice, status: Int) {
            main.post {
                main.removeCallbacks(sendTimeout)
                sending = false
                missedSends = 0
                pump()
            }
        }
    }

    private fun respond(device: BluetoothDevice, requestId: Int, offset: Int, value: ByteArray?) {
        val part = value?.let { HidReport.slice(it, offset) }
        val status = when {
            value == null -> BluetoothGatt.GATT_READ_NOT_PERMITTED
            part == null -> BluetoothGatt.GATT_INVALID_OFFSET
            else -> BluetoothGatt.GATT_SUCCESS
        }
        server?.sendResponse(device, requestId, status, offset, part)
    }

    private fun nameOf(device: BluetoothDevice): String? = try {
        device.name
    } catch (e: SecurityException) {
        null
    }

    private companion object {
        const val SEND_TIMEOUT_MS = 300L

        fun sig(short: Int): UUID = UUID.fromString("%08x-0000-1000-8000-00805f9b34fb".format(short))

        val HID_SERVICE = sig(0x1812)
        val HID_INFORMATION = sig(0x2A4A)
        val REPORT_MAP = sig(0x2A4B)
        val HID_CONTROL_POINT = sig(0x2A4C)
        val REPORT = sig(0x2A4D)
        val PROTOCOL_MODE = sig(0x2A4E)
        val DEVICE_INFORMATION_SERVICE = sig(0x180A)
        val MANUFACTURER_NAME = sig(0x2A29)
        val PNP_ID = sig(0x2A50)
        val BATTERY_SERVICE = sig(0x180F)
        val BATTERY_LEVEL = sig(0x2A19)
        val CLIENT_CONFIG = sig(0x2902)
        val REPORT_REFERENCE = sig(0x2908)
    }
}
