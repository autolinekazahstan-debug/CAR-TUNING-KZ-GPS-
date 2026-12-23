package kz.cartuning.gps

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

class RemoteMqttService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var mqttClient: MqttAsyncClient? = null
    private var telemetryTopic: String? = null
    private var statusTopic: String? = null
    private var commandsTopic: String? = null
    private var activeListener: LocationListener? = null
    private var activeRequestId: String? = null

    private val locationTimeout = Runnable {
        val requestId = activeRequestId
        stopLocationRequest()
        if (requestId != null) publishError(requestId, "location_timeout", "Не удалось получить GPS-фикс за 25 секунд.")
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        startAsForeground()
        if (!hasLocationPermission()) {
            Log.w(TAG, "Location permission is missing; stopping remote agent")
            stopSelf()
            return START_NOT_STICKY
        }

        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val broker = prefs.getString(KEY_BROKER, null)
        val vehicle = prefs.getString(KEY_VEHICLE, null)
        val username = prefs.getString(KEY_USERNAME, null)
        val password = MqttSecretStore.readPassword(this)
        if (broker.isNullOrBlank() || vehicle.isNullOrBlank() || username.isNullOrBlank() || password.isNullOrBlank()) {
            Log.w(TAG, "Remote MQTT settings are incomplete")
            stopSelf()
            return START_NOT_STICKY
        }

        commandsTopic = "vehicles/$vehicle/commands"
        telemetryTopic = "vehicles/$vehicle/telemetry"
        statusTopic = "vehicles/$vehicle/status"
        connect(broker, username, password)
        return START_STICKY
    }

    private fun startAsForeground() {
        val stopIntent = Intent(this, RemoteMqttService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this, 42, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        val notification = builder
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("CAR TUNING KZ GPS")
            .setContentText("Удалённая связь активна. GPS включается только по запросу.")
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Остановить", stopPendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= 29) {
            val types = ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            startForeground(NOTIFICATION_ID, notification, types)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Удалённый поиск автомобиля",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Показывает, что магнитола доступна для запроса координат."
        }
        manager.createNotificationChannel(channel)
    }

    private fun connect(broker: String, username: String, password: String) {
        try {
            val status = statusTopic ?: return
            val clientId = "ctkz-" + UUID.randomUUID().toString().replace("-", "").take(18)
            val client = MqttAsyncClient(broker, clientId, MemoryPersistence())
            mqttClient = client
            client.setCallback(object : MqttCallbackExtended {
                override fun connectComplete(reconnect: Boolean, serverURI: String) {
                    val topic = commandsTopic ?: return
                    runCatching {
                        client.subscribe(topic, 1)
                        publishStatus(true)
                    }.onFailure { Log.e(TAG, "MQTT subscribe failed", it) }
                }

                override fun connectionLost(cause: Throwable?) {
                    Log.w(TAG, "MQTT connection lost", cause)
                }

                override fun messageArrived(topic: String, message: MqttMessage) {
                    if (topic != commandsTopic) return
                    val payload = message.payload.toString(Charsets.UTF_8)
                    mainHandler.post { handleCommand(payload) }
                }

                override fun deliveryComplete(token: IMqttDeliveryToken?) = Unit
            })

            val will = JSONObject().put("online", false).put("reason", "connection_lost").toString()
            val options = MqttConnectOptions().apply {
                setUserName(username)
                setPassword(password.toCharArray())
                setAutomaticReconnect(true)
                setCleanSession(true)
                setConnectionTimeout(15)
                setKeepAliveInterval(30)
                setWill(status, will.toByteArray(Charsets.UTF_8), 1, true)
            }

            client.connect(options, null, object : IMqttActionListener {
                override fun onSuccess(asyncActionToken: IMqttToken?) {
                    Log.i(TAG, "MQTT connection established")
                }
                override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                    Log.e(TAG, "MQTT connection failed", exception)
                }
            })
        } catch (error: Exception) {
            Log.e(TAG, "Unable to initialize MQTT", error)
        }
    }

    private fun handleCommand(raw: String) {
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return
        if (json.optString("type") != "locate") return
        val requestId = json.optString("requestId")
        val issuedAt = json.optLong("issuedAt", 0L)
        val expiresAt = json.optLong("expiresAt", 0L)
        val now = System.currentTimeMillis() / 1000L

        if (requestId.isBlank() || requestId.length > 80 ||
            issuedAt <= 0L || issuedAt > now + 30L ||
            expiresAt < now || expiresAt <= issuedAt || expiresAt - issuedAt > 60L
        ) {
            Log.w(TAG, "Rejected malformed or expired locate command")
            return
        }
        if (!rememberRequest(requestId)) {
            Log.w(TAG, "Rejected duplicate locate request")
            return
        }
        requestOneLocationFix(requestId)
    }

    private fun rememberRequest(requestId: String): Boolean {
        val prefs = getSharedPreferences(REPLAY_PREFS, Context.MODE_PRIVATE)
        val old = runCatching { JSONArray(prefs.getString(REPLAY_KEY, "[]")) }.getOrDefault(JSONArray())
        for (index in 0 until old.length()) {
            if (old.optString(index) == requestId) return false
        }
        val next = JSONArray()
        val start = (old.length() - MAX_REPLAY_IDS + 1).coerceAtLeast(0)
        for (index in start until old.length()) next.put(old.optString(index))
        next.put(requestId)
        prefs.edit().putString(REPLAY_KEY, next.toString()).apply()
        return true
    }

    private fun requestOneLocationFix(requestId: String) {
        if (!hasLocationPermission()) {
            publishError(requestId, "permission_missing", "Нет разрешения Android на геолокацию.")
            return
        }

        val manager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val fineGranted = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val provider = runCatching {
            when {
                fineGranted && manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> null
            }
        }.getOrNull()

        if (provider == null) {
            publishError(requestId, "provider_disabled", "На магнитоле выключена геолокация.")
            return
        }

        stopLocationRequest()
        activeRequestId = requestId
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (activeRequestId != requestId) return
                stopLocationRequest()
                publishLocation(requestId, location)
            }
            @Deprecated("Deprecated by Android")
            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }
        activeListener = listener
        mainHandler.postDelayed(locationTimeout, LOCATION_TIMEOUT_MS)

        try {
            @Suppress("MissingPermission")
            manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
        } catch (error: SecurityException) {
            stopLocationRequest()
            publishError(requestId, "permission_missing", "Android не разрешил доступ к местоположению.")
        } catch (error: Exception) {
            stopLocationRequest()
            publishError(requestId, "location_error", error.message ?: "Ошибка получения координат.")
        }
    }

    private fun publishLocation(requestId: String, location: Location) {
        val fixTime = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(location.time))
        val payload = JSONObject()
            .put("type", "location")
            .put("requestId", requestId)
            .put("latitude", location.latitude)
            .put("longitude", location.longitude)
            .put("accuracyMeters", location.accuracy.toDouble())
            .put("provider", location.provider ?: "unknown")
            .put("fixTime", fixTime)
            .toString()
        publishTelemetry(payload)
    }

    private fun publishError(requestId: String, code: String, message: String) {
        val payload = JSONObject()
            .put("type", "error")
            .put("requestId", requestId)
            .put("code", code)
            .put("message", message)
            .toString()
        publishTelemetry(payload)
    }

    private fun publishTelemetry(payload: String) {
        val client = mqttClient ?: return
        val topic = telemetryTopic ?: return
        if (!client.isConnected) return
        runCatching {
            val message = MqttMessage(payload.toByteArray(Charsets.UTF_8)).apply {
                qos = 1
                setRetained(false)
            }
            client.publish(topic, message)
        }.onFailure { Log.e(TAG, "Telemetry publish failed", it) }
    }

    private fun publishStatus(online: Boolean) {
        val client = mqttClient ?: return
        val topic = statusTopic ?: return
        if (!client.isConnected) return
        val payload = JSONObject()
            .put("online", online)
            .put("lastContact", System.currentTimeMillis())
            .put("agentVersion", "0.1.0")
            .toString()
        runCatching {
            val message = MqttMessage(payload.toByteArray(Charsets.UTF_8)).apply {
                qos = 1
                setRetained(true)
            }
            client.publish(topic, message)
        }.onFailure { Log.e(TAG, "Status publish failed", it) }
    }

    private fun stopLocationRequest() {
        mainHandler.removeCallbacks(locationTimeout)
        activeListener?.let { listener ->
            val manager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            runCatching { manager.removeUpdates(listener) }
        }
        activeListener = null
        activeRequestId = null
    }

    private fun hasLocationPermission(): Boolean {
        val fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    override fun onDestroy() {
        stopLocationRequest()
        val client = mqttClient
        mqttClient = null
        val status = statusTopic
        if (client != null) {
            runCatching {
                if (client.isConnected && status != null) {
                    val offline = MqttMessage(
                        JSONObject().put("online", false).put("lastContact", System.currentTimeMillis()).toString().toByteArray(Charsets.UTF_8)
                    ).apply { qos = 1; setRetained(true) }
                    client.publish(status, offline, null, object : IMqttActionListener {
                        override fun onSuccess(asyncActionToken: IMqttToken?) {
                            runCatching { client.disconnect() }
                            runCatching { client.close() }
                        }
                        override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                            runCatching { client.disconnect() }
                            runCatching { client.close() }
                        }
                    })
                } else {
                    client.close()
                }
            }.onFailure { Log.w(TAG, "MQTT shutdown issue", it) }
        }
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else stopForeground(true)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "kz.cartuning.gps.action.STOP_REMOTE"
        private const val TAG = "CtkzRemoteMqtt"
        private const val PREFS = "remote_mqtt_config"
        private const val KEY_BROKER = "broker_uri"
        private const val KEY_VEHICLE = "vehicle_id"
        private const val KEY_USERNAME = "username"
        private const val REPLAY_PREFS = "remote_replay_cache"
        private const val REPLAY_KEY = "request_ids"
        private const val MAX_REPLAY_IDS = 64
        private const val CHANNEL_ID = "ctkz_remote_location"
        private const val NOTIFICATION_ID = 7314
        private const val LOCATION_TIMEOUT_MS = 25_000L
    }
}
