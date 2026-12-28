package com.studyflow.rewards

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.os.ParcelUuid
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID

class BluetoothRewardGattService : Service() {
    private var bluetoothManager: BluetoothManager? = null
    private var bluetoothAdapter: BluetoothAdapter? = null
    private var gattServer: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var rxCharacteristic: BluetoothGattCharacteristic? = null
    private var statusCharacteristic: BluetoothGattCharacteristic? = null
    private val incoming = ByteArrayOutputStream()
    private val mtuByDevice = mutableMapOf<String, Int>()
    @Volatile private var connected = false

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
            updateNotification("بلوتوث آمادهٔ اتصال لپ‌تاپ است")
        }

        override fun onStartFailure(errorCode: Int) {
            updateNotification("شروع بلوتوث ناموفق بود؛ بلوتوث گوشی را بررسی کن")
        }
    }

    private val gattCallback = object : BluetoothGattServerCallback() {
        override fun onServiceAdded(status: Int, service: BluetoothGattService) {
            if (service.uuid == SERVICE_UUID && status == BluetoothGatt.GATT_SUCCESS) startAdvertising()
            else updateNotification("ثبت سرویس بلوتوث ناموفق بود")
        }

        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            connected = newState == BluetoothProfile.STATE_CONNECTED
            if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                incoming.reset()
                mtuByDevice.remove(device.address)
                updateNotification("منتظر اتصال لپ‌تاپ از طریق بلوتوث")
            } else if (connected) {
                updateNotification("لپ‌تاپ از طریق بلوتوث متصل شد")
            }
        }

        override fun onMtuChanged(device: BluetoothDevice, mtu: Int) {
            mtuByDevice[device.address] = mtu.coerceAtLeast(23)
        }

        override fun onCharacteristicReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (characteristic.uuid != STATUS_UUID) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED, offset, null)
                return
            }
            val value = statusCharacteristic?.value ?: statusValue(Prefs.walletBalanceMinutes(this@BluetoothRewardGattService))
            if (offset > value.size) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_INVALID_OFFSET, offset, null)
                return
            }
            val maxBytes = (mtuByDevice[device.address] ?: 23) - 1
            val end = (offset + maxBytes).coerceAtMost(value.size)
            val chunk = value.copyOfRange(offset, end)
            gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, chunk)
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray
        ) {
            if (characteristic.uuid != RX_UUID || preparedWrite || offset != 0) {
                if (responseNeeded) {
                    gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED, offset, null)
                }
                return
            }

            if (value.firstOrNull() == '{'.code.toByte()) incoming.reset()
            if (incoming.size() + value.size > 4096) {
                incoming.reset()
                setStatus(JSONObject().put("ok", 0).put("e", 3).put("w", Prefs.walletBalanceMinutes(this@BluetoothRewardGattService)))
            } else {
                incoming.write(value)
                val bytes = incoming.toByteArray()
                if (bytes.isNotEmpty() && bytes.last() == '}'.code.toByte()) {
                    val raw = String(bytes, Charsets.UTF_8)
                    incoming.reset()
                    processMessage(raw)
                }
            }

            if (responseNeeded) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, null)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, makeNotification("در حال آماده‌سازی بلوتوث"))
        startGattServer()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (gattServer == null) startGattServer()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission")
    private fun startGattServer() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val connectGranted = checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
            val advertiseGranted = checkSelfPermission(android.Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED
            if (!connectGranted || !advertiseGranted) {
                updateNotification("مجوز بلوتوث در برنامه فعال نشده است")
                stopSelf()
                return
            }
        }

        bluetoothManager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothAdapter = bluetoothManager?.adapter
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            updateNotification("بلوتوث گوشی خاموش است")
            return
        }
        if (!adapter.isMultipleAdvertisementSupported || adapter.bluetoothLeAdvertiser == null) {
            updateNotification("این گوشی از ارسال BLE پشتیبانی نمی‌کند")
            return
        }

        val server = bluetoothManager?.openGattServer(this, gattCallback)
        if (server == null) {
            updateNotification("راه‌اندازی سرویس بلوتوث ناموفق بود")
            return
        }
        gattServer = server

        val service = BluetoothGattService(SERVICE_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        val rx = BluetoothGattCharacteristic(
            RX_UUID,
            BluetoothGattCharacteristic.PROPERTY_WRITE,
            BluetoothGattCharacteristic.PERMISSION_WRITE
        )
        val status = BluetoothGattCharacteristic(
            STATUS_UUID,
            BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ
        )
        status.value = statusValue(Prefs.walletBalanceMinutes(this))
        rxCharacteristic = rx
        statusCharacteristic = status
        service.addCharacteristic(rx)
        service.addCharacteristic(status)
        if (!server.addService(service)) {
            updateNotification("ثبت سرویس بلوتوث ناموفق بود")
        }
    }

    @SuppressLint("MissingPermission")
    private fun startAdvertising() {
        val adapter = bluetoothAdapter ?: return
        val leAdvertiser = adapter.bluetoothLeAdvertiser ?: run {
            updateNotification("فرستندهٔ بلوتوث BLE در دسترس نیست")
            return
        }
        advertiser = leAdvertiser
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .setConnectable(true)
            .setTimeout(0)
            .build()
        val primary = AdvertiseData.Builder()
            .addServiceUuid(ParcelUuid(SERVICE_UUID))
            .setIncludeDeviceName(false)
            .build()
        val scanResponse = AdvertiseData.Builder()
            .setIncludeDeviceName(true)
            .build()
        leAdvertiser.startAdvertising(settings, primary, scanResponse, advertiseCallback)
    }

    private fun processMessage(raw: String) {
        val payload = try { JSONObject(raw) } catch (_: Exception) {
            setStatus(JSONObject().put("ok", 0).put("e", 3).put("w", Prefs.walletBalanceMinutes(this)))
            return
        }
        val suppliedKey = payload.optString("key", "")
        if (suppliedKey != Prefs.bluetoothPairCode(this)) {
            setStatus(JSONObject().put("ok", 0).put("e", 2).put("w", Prefs.walletBalanceMinutes(this)))
            return
        }

        when (payload.optString("action")) {
            "ping" -> setStatus(JSONObject().put("ok", 1).put("w", Prefs.walletBalanceMinutes(this)))
            "partComplete" -> {
                val eventId = payload.optString("eventId", "")
                val date = payload.optString("date", "")
                val part = payload.optInt("part", 0)
                val minutes = payload.optInt("minutes", 0)
                if (eventId.length !in 8..80 || part !in 1..2 || minutes !in setOf(15, 30, 45, 60)) {
                    setStatus(JSONObject().put("ok", 0).put("e", 3).put("w", Prefs.walletBalanceMinutes(this)))
                    return
                }
                val result = Prefs.depositReward(this, eventId, date, part, minutes)
                if (result.optBoolean("ok")) {
                    updateNotification("جایزهٔ پارت $part به کیف پول اضافه شد")
                    setStatus(JSONObject().put("ok", 1).put("w", result.optInt("walletMinutes", 0)))
                } else if (result.optBoolean("expired")) {
                    setStatus(JSONObject().put("ok", 0).put("e", 1).put("w", result.optInt("walletMinutes", 0)))
                } else {
                    setStatus(JSONObject().put("ok", 0).put("e", 3).put("w", Prefs.walletBalanceMinutes(this)))
                }
            }
            else -> setStatus(JSONObject().put("ok", 0).put("e", 3).put("w", Prefs.walletBalanceMinutes(this)))
        }
    }

    private fun statusValue(wallet: Int): ByteArray =
        JSONObject().put("ok", 1).put("w", wallet).toString().toByteArray(Charsets.UTF_8)

    private fun setStatus(value: JSONObject) {
        statusCharacteristic?.value = value.toString().toByteArray(Charsets.UTF_8)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Study Flow Bluetooth", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun makeNotification(message: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("Study Flow Rewards")
            .setContentText(message)
            .setOngoing(true)
            .build()

    private fun updateNotification(message: String) {
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIFICATION_ID, makeNotification(message))
    }

    @SuppressLint("MissingPermission")
    override fun onDestroy() {
        try { advertiser?.stopAdvertising(advertiseCallback) } catch (_: Exception) { }
        try { gattServer?.close() } catch (_: Exception) { }
        advertiser = null
        gattServer = null
        super.onDestroy()
    }

    companion object {
        val SERVICE_UUID: UUID = UUID.fromString("8d7a0001-4f3b-4c12-9a9e-6f5c2a8b1000")
        val RX_UUID: UUID = UUID.fromString("8d7a0002-4f3b-4c12-9a9e-6f5c2a8b1000")
        val STATUS_UUID: UUID = UUID.fromString("8d7a0003-4f3b-4c12-9a9e-6f5c2a8b1000")
        private const val CHANNEL_ID = "studyflow_bluetooth_reward_server"
        private const val NOTIFICATION_ID = 44
    }
}
