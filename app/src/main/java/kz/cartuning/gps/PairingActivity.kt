package kz.cartuning.gps

import android.app.Activity
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class PairingActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var apiField: EditText
    private lateinit var deviceField: EditText
    private lateinit var secretField: EditText
    private lateinit var statusView: TextView
    private lateinit var qrView: ImageView
    private lateinit var approveButton: Button
    private lateinit var rejectButton: Button
    private var sessionId: String? = null
    private var deviceId: String? = null
    private var bootstrapSecret: String? = null
    private var polling = false

    private val pollRunnable = object : Runnable {
        override fun run() {
            if (!polling) return
            val id = sessionId ?: return
            val unit = deviceId ?: return
            val secret = bootstrapSecret ?: return
            val base = apiField.text.toString().trim().trimEnd('/')
            executor.execute {
                val result = runCatching {
                    requestJson(
                        "$base/v1/device/pairing-sessions/$id?device_id=$unit",
                        "GET", null, secret
                    )
                }
                runOnUiThread {
                    result.onSuccess { json ->
                        when (json.optString("status")) {
                            "claimed" -> {
                                statusView.text = "Телефон найден: «${json.optString("ownerLabel")}». Подтвердите привязку на магнитоле."
                                approveButton.isEnabled = true
                                rejectButton.isEnabled = true
                            }
                            "approved" -> {
                                statusView.text = "Привязка подтверждена. Следующий этап: получение учётных данных на телефоне."
                                polling = false
                            }
                            "cancelled" -> {
                                statusView.text = "Запрос привязки отклонён или отменён."
                                polling = false
                                approveButton.isEnabled = false
                                rejectButton.isEnabled = false
                            }
                            "expired" -> {
                                statusView.text = "QR-код истёк. Создайте новую сессию."
                                polling = false
                            }
                            else -> statusView.text = "Ожидаем подтверждение с телефона…"
                        }
                    }.onFailure {
                        statusView.text = "Связь с сервером временно недоступна. Повторяем проверку…"
                    }
                }
                if (polling) handler.postDelayed(this, POLL_INTERVAL_MS)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        deviceField.setText(getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_DEVICE, ""))
        apiField.setText(getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_API, ""))
        secretField.setText(DeviceBootstrapSecretStore.read(this) ?: "")
    }

    private fun buildScreen() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(22), dp(20), dp(24))
            setBackgroundColor(0xFF101216.toInt())
        }
        content.addView(TextView(this).apply {
            text = "ПРИВЯЗКА ТЕЛЕФОНА"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
        }, matchWrap())
        content.addView(TextView(this).apply {
            text = "Введите HTTPS-адрес сервера, ID этой магнитолы и индивидуальный bootstrap-секрет, выданный при настройке устройства."
            textSize = 13f
            setTextColor(0xFFADB5C1.toInt())
            setPadding(0, dp(12), 0, dp(12))
        }, matchWrap())
        apiField = field(content, "HTTPS API, например https://gps.example.kz")
        deviceField = field(content, "ID устройства")
        secretField = field(content, "Bootstrap-секрет", true)
        val create = Button(this).apply {
            text = "СОЗДАТЬ QR-КОД"
            isAllCaps = false
            setOnClickListener { createSession() }
        }
        content.addView(create, matchWrap().apply { topMargin = dp(14); height = dp(54) })
        qrView = ImageView(this).apply { adjustViewBounds = true; setPadding(dp(8), dp(14), dp(8), dp(8)) }
        content.addView(qrView, LinearLayout.LayoutParams(dp(260), dp(260)))
        statusView = TextView(this).apply {
            text = "Сессия ещё не создана."
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(0xFFE5E7EB.toInt())
            setPadding(0, dp(8), 0, dp(12))
        }
        content.addView(statusView, matchWrap())
        approveButton = Button(this).apply {
            text = "ПОДТВЕРДИТЬ ВЛАДЕЛЬЦА"
            isAllCaps = false
            isEnabled = false
            setOnClickListener { approveClaim() }
        }
        content.addView(approveButton, matchWrap().apply { height = dp(54) })
        rejectButton = Button(this).apply {
            text = "ОТКЛОНИТЬ ЗАПРОС"
            isAllCaps = false
            isEnabled = false
            setOnClickListener { rejectClaim() }
        }
        content.addView(rejectButton, matchWrap().apply { topMargin = dp(8); height = dp(48) })
        val scroll = ScrollView(this).apply { addView(content) }
        setContentView(scroll)
    }

    private fun field(parent: LinearLayout, hintText: String, password: Boolean = false): EditText {
        val view = EditText(this).apply {
            hint = hintText
            isSingleLine = true
            textSize = 14f
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF77808D.toInt())
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(0xFF20242B.toInt())
            if (password) inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        parent.addView(view, matchWrap().apply { topMargin = dp(7); height = dp(50) })
        return view
    }

    private fun createSession() {
        val base = apiField.text.toString().trim().trimEnd('/')
        val unit = deviceField.text.toString().trim()
        val secret = secretField.text.toString()
        if (!base.startsWith("https://") || unit.length !in 3..64 ||
            !unit.matches(Regex("[A-Za-z0-9_-]+")) || secret.length < 24) {
            statusView.text = "Проверьте HTTPS URL, ID устройства и bootstrap-секрет."
            return
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_API, base).putString(KEY_DEVICE, unit).apply()
        DeviceBootstrapSecretStore.save(this, secret)
        deviceId = unit
        bootstrapSecret = secret
        statusView.text = "Создаём защищённую сессию…"
        approveButton.isEnabled = false
        executor.execute {
            val result = runCatching {
                requestJson("$base/v1/pairing-sessions", "POST", JSONObject().put("device_id", unit), secret)
            }
            runOnUiThread {
                result.onSuccess { json ->
                    val id = json.getString("sessionId")
                    sessionId = id
                    val qrPayload = JSONObject()
                        .put("protocol", json.getString("protocol"))
                        .put("sessionId", id)
                        .put("token", json.getString("token"))
                        .put("expiresAt", json.getLong("expiresAt"))
                        .put("enrollmentUrl", json.getString("enrollmentUrl"))
                    try {
                        val matrix = QRCodeWriter().encode(qrPayload.toString(), BarcodeFormat.QR_CODE, 720, 720)
                        val bitmap = Bitmap.createBitmap(720, 720, Bitmap.Config.ARGB_8888)
                        for (x in 0 until 720) for (y in 0 until 720) {
                            bitmap.setPixel(x, y, if (matrix[x, y]) 0xFF101216.toInt() else 0xFFFFFFFF.toInt())
                        }
                        qrView.setImageBitmap(bitmap)
                        statusView.text = "Покажите QR владельцу. Код действует 5 минут. Подтверждение выполняется только здесь, на магнитоле."
                        polling = true
                        handler.removeCallbacks(pollRunnable)
                        handler.post(pollRunnable)
                    } catch (_: Exception) {
                        statusView.text = "Не удалось построить QR-код."
                    }
                }.onFailure {
                    statusView.text = "Не удалось создать сессию. Проверьте сервер, TLS и bootstrap-секрет."
                }
            }
        }
    }

    private fun approveClaim() {
        val base = apiField.text.toString().trim().trimEnd('/')
        val id = sessionId ?: return
        val unit = deviceId ?: return
        val secret = bootstrapSecret ?: return
        approveButton.isEnabled = false
        statusView.text = "Подтверждаем владельца и создаём отдельные MQTT-учётные данные…"
        executor.execute {
            val result = runCatching {
                requestJson("$base/v1/device/pairing-sessions/$id/approve", "POST", JSONObject().put("device_id", unit), secret)
            }
            runOnUiThread {
                result.onSuccess {
                    polling = false
                    statusView.text = "Владелец подтверждён. Сервер подготовил отдельные MQTT-учётные данные. Получение их на телефоне будет следующим этапом."
                }.onFailure {
                    statusView.text = "Подтверждение не прошло. Проверьте сервер и повторите проверку статуса."
                    approveButton.isEnabled = true
                }
            }
        }
    }


    private fun rejectClaim() {
        val base = apiField.text.toString().trim().trimEnd('/')
        val id = sessionId ?: return
        val unit = deviceId ?: return
        val secret = bootstrapSecret ?: return
        approveButton.isEnabled = false
        rejectButton.isEnabled = false
        statusView.text = "Отклоняем запрос привязки…"
        executor.execute {
            val result = runCatching {
                requestJson("$base/v1/device/pairing-sessions/$id/reject", "POST", JSONObject().put("device_id", unit), secret)
            }
            runOnUiThread {
                result.onSuccess {
                    polling = false
                    statusView.text = "Запрос отклонён. Этот QR больше нельзя использовать."
                }.onFailure {
                    statusView.text = "Не удалось отклонить запрос. Проверьте соединение."
                    approveButton.isEnabled = true
                    rejectButton.isEnabled = true
                }
            }
        }
    }

    private fun requestJson(url: String, method: String, body: JSONObject?, bearer: String? = null): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("Accept", "application/json")
            if (bearer != null) connection.setRequestProperty("Authorization", "Bearer $bearer")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return JSONObject(response)
        } finally {
            connection.disconnect()
        }
    }

    override fun onDestroy() {
        polling = false
        handler.removeCallbacks(pollRunnable)
        executor.shutdownNow()
        super.onDestroy()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun matchWrap() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)

    companion object {
        private const val PREFS = "remote_mqtt_config"
        private const val KEY_API = "enrollment_api"
        private const val KEY_DEVICE = "device_id"
        private const val POLL_INTERVAL_MS = 2_000L
    }
}
