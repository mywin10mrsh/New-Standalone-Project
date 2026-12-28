package com.studyflow.rewards

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.regex.Pattern

class UsbTetherRewardServerService : Service() {
    @Volatile private var running = false
    @Volatile private var serverSocket: ServerSocket? = null
    private val clients = Executors.newCachedThreadPool()

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, makeNotification("منتظر اتصال لپ‌تاپ از طریق USB tethering"))
        startServer()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!running) startServer()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startServer() {
        if (running) return
        running = true
        Thread({
            try {
                val socket = ServerSocket(PORT, 20, InetAddress.getByName("0.0.0.0"))
                serverSocket = socket
                while (running) {
                    val client = try { socket.accept() } catch (_: IOException) { break }
                    clients.execute { handleClient(client) }
                }
            } catch (_: Exception) {
                updateNotification("سرور USB اجرا نشد؛ برنامه را دوباره باز کن")
            } finally {
                running = false
            }
        }, "StudyFlowUsbRewardServer").apply { isDaemon = true; start() }
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            client.soTimeout = 5000
            val input = BufferedInputStream(client.getInputStream())
            val requestLine = readLine(input) ?: return
            val pieces = requestLine.split(" ")
            if (pieces.size < 2) {
                respond(client, 400, JSONObject().put("ok", false).put("error", "Bad request"))
                return
            }
            val method = pieces[0].uppercase()
            val path = pieces[1].substringBefore('?')
            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
            }
            val length = (headers["content-length"] ?: "0").toIntOrNull()?.coerceIn(0, 8192) ?: 0
            val bodyBytes = ByteArray(length)
            var offset = 0
            while (offset < length) {
                val count = input.read(bodyBytes, offset, length - offset)
                if (count <= 0) throw IOException("Incomplete request body")
                offset += count
            }
            val bodyText = String(bodyBytes, Charsets.UTF_8)

            when {
                method == "GET" && path == "/api/health" -> {
                    respond(client, 200, JSONObject()
                        .put("ok", true)
                        .put("service", "StudyFlowRewards")
                        .put("transport", "usb-tether")
                        .put("walletMinutes", Prefs.walletBalanceMinutes(this)))
                }
                method == "GET" && path == "/api/bootstrap" -> {
                    respond(client, 200, JSONObject().put("ok", true).put("token", Prefs.bridgeToken(this)))
                }
                method == "GET" && path == "/api/wallet" -> {
                    val rows = org.json.JSONArray()
                    Prefs.walletHistory(this).forEach { rows.put(it) }
                    respond(client, 200, JSONObject()
                        .put("ok", true)
                        .put("walletMinutes", Prefs.walletBalanceMinutes(this))
                        .put("history", rows))
                }
                method == "POST" && path == "/api/part-complete" -> handlePartComplete(client, headers, bodyText)
                else -> respond(client, 404, JSONObject().put("ok", false).put("error", "Endpoint not found"))
            }
        }
    }

    private fun handlePartComplete(client: Socket, headers: Map<String, String>, bodyText: String) {
        if (headers["x-studyflow-key"] != Prefs.bridgeToken(this)) {
            respond(client, 403, JSONObject().put("ok", false).put("error", "کلید اتصال معتبر نیست."))
            return
        }
        val payload = try { JSONObject(bodyText) } catch (_: Exception) {
            respond(client, 400, JSONObject().put("ok", false).put("error", "پیام لپ‌تاپ معتبر نیست."))
            return
        }
        val eventId = payload.optString("eventId", "")
        val date = payload.optString("date", "")
        val part = payload.optInt("part", 0)
        val minutes = payload.optInt("minutes", 0)
        val validDate = Pattern.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}", date)
        if (eventId.length !in 8..80 || !validDate || part !in 1..2 || minutes !in setOf(15, 30, 45, 60)) {
            respond(client, 400, JSONObject().put("ok", false).put("error", "شمارهٔ پارت یا اعتبار جایزه معتبر نیست."))
            return
        }
        val result = Prefs.depositReward(this, eventId, date, part, minutes)
        val wallet = result.optInt("walletMinutes", 0)
        if (result.optBoolean("ok")) {
            if (!result.optBoolean("duplicate")) {
                updateNotification("جایزهٔ پارت " + part + " ذخیره شد؛ کیف پول: " + wallet + " دقیقه")
            }
        } else if (result.optBoolean("expired")) {
            updateNotification("جایزهٔ روز قبل منقضی شد و به کیف پول امروز اضافه نشد.")
        }
        respond(client, 200, result.put("part", part).put("date", date))
    }

    private fun readLine(input: BufferedInputStream): String? {
        val out = ByteArrayOutputStream()
        while (out.size() < 8192) {
            val value = input.read()
            if (value < 0) return if (out.size() == 0) null else String(out.toByteArray(), Charsets.US_ASCII)
            if (value == 10) break
            if (value != 13) out.write(value)
        }
        return String(out.toByteArray(), Charsets.US_ASCII)
    }

    private fun respond(socket: Socket, status: Int, payload: JSONObject) {
        val body = payload.toString().toByteArray(Charsets.UTF_8)
        val phrase = when (status) { 200 -> "OK"; 400 -> "Bad Request"; 403 -> "Forbidden"; 404 -> "Not Found"; else -> "Error" }
        val header = "HTTP/1.1 " + status + " " + phrase + "\r\n" +
            "Content-Type: application/json; charset=utf-8\r\n" +
            "Content-Length: " + body.size + "\r\n" +
            "Cache-Control: no-store\r\n" +
            "Connection: close\r\n\r\n"
        val out = socket.getOutputStream()
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.write(body)
        out.flush()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Study Flow USB connection", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun makeNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setContentTitle("Study Flow Rewards")
            .setContentText(text)
            .setOngoing(true)
            .build()

    private fun updateNotification(text: String) {
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIFICATION_ID, makeNotification(text))
    }

    override fun onDestroy() {
        running = false
        try { serverSocket?.close() } catch (_: Exception) { }
        clients.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private const val PORT = 8766
        private const val CHANNEL_ID = "studyflow_usb_reward_server"
        private const val NOTIFICATION_ID = 43
    }
}
