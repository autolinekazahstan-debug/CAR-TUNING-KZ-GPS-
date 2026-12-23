package kz.cartuning.gps

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class RemoteSettingsActivity : Activity() {
    private lateinit var brokerField: EditText
    private lateinit var vehicleField: EditText
    private lateinit var usernameField: EditText
    private lateinit var passwordField: EditText
    private lateinit var statusView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        loadSavedSettings()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(24), dp(22), dp(24))
            setBackgroundColor(0xFF101216.toInt())
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val title = TextView(this).apply {
            text = "УДАЛЁННЫЙ ДОСТУП"
            textSize = 23f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        }
        content.addView(title, matchWrap())

        val description = TextView(this).apply {
            text = "Настройте защищённое подключение к MQTT-серверу. Пока удалённый доступ включён, приложение показывает постоянное уведомление. GPS включается только после команды владельца."
            textSize = 13f
            setTextColor(0xFFADB5C1.toInt())
            setPadding(0, dp(12), 0, dp(18))
        }
        content.addView(description, matchWrap())

        brokerField = addField(content, "Адрес MQTT TLS", "ssl://gps.example.kz:8883", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        vehicleField = addField(content, "ID автомобиля", "demo-car-001", InputType.TYPE_CLASS_TEXT)
        usernameField = addField(content, "Логин устройства", "demo-car-001-agent", InputType.TYPE_CLASS_TEXT)
        passwordField = addField(content, "Пароль устройства", "Пароль MQTT", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)

        val pairingButton = Button(this).apply {\n            text = "ПРИВЯЗАТЬ ТЕЛЕФОН ПО QR"\n            isAllCaps = false\n            setOnClickListener { startActivity(Intent(this@RemoteSettingsActivity, PairingActivity::class.java)) }\n        }\n        content.addView(pairingButton, matchWrap().apply { topMargin = dp(10); height = dp(52) })\n\n        val enableButton = Button(this).apply {
            text = "СОХРАНИТЬ И ВКЛЮЧИТЬ СВЯЗЬ"
            isAllCaps = false
            setOnClickListener { requestPermissionsAndStart() }
        }
        content.addView(enableButton, matchWrap().apply { topMargin = dp(18); height = dp(56) })

        val stopButton = Button(this).apply {
            text = "ОСТАНОВИТЬ УДАЛЁННЫЙ ДОСТУП"
            isAllCaps = false
            setOnClickListener {
                startService(Intent(this@RemoteSettingsActivity, RemoteMqttService::class.java).setAction(RemoteMqttService.ACTION_STOP))
                statusView.text = "Команда остановки отправлена."
            }
        }
        content.addView(stopButton, matchWrap().apply { topMargin = dp(10); height = dp(52) })

        statusView = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFFFF7777.toInt())
            setPadding(0, dp(16), 0, dp(8))
        }
        content.addView(statusView, matchWrap())

        val note = TextView(this).apply {
            text = "Используйте ssl:// и действительный TLS-сертификат. Не вводите реальные пароли на публичном тестовом брокере. Пароль шифруется через Android Keystore. Для клиентов нужны индивидуальные логины и ACL."
            textSize = 11f
            setTextColor(0xFF8993A1.toInt())
            setPadding(0, dp(12), 0, 0)
        }
        content.addView(note, matchWrap())

        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.MATCH_PARENT
        ))
        setContentView(root)
    }

    private fun addField(parent: LinearLayout, labelText: String, hint: String, inputType: Int): EditText {
        val label = TextView(this).apply {
            text = labelText
            textSize = 12f
            setTextColor(0xFFD1D5DB.toInt())
            setPadding(0, dp(10), 0, dp(5))
        }
        parent.addView(label, matchWrap())
        val field = EditText(this).apply {
            this.hint = hint
            this.inputType = inputType
            isSingleLine = true
            textSize = 14f
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF77808D.toInt())
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(0xFF20242B.toInt())
        }
        parent.addView(field, matchWrap().apply { bottomMargin = dp(5); height = dp(50) })
        return field
    }

    private fun loadSavedSettings() {
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        brokerField.setText(prefs.getString(KEY_BROKER, ""))
        vehicleField.setText(prefs.getString(KEY_VEHICLE, ""))
        usernameField.setText(prefs.getString(KEY_USERNAME, ""))
        passwordField.setText(MqttSecretStore.readPassword(this) ?: "")
    }

    private fun requestPermissionsAndStart() {
        val missing = mutableListOf<String>()
        val fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            missing += Manifest.permission.ACCESS_FINE_LOCATION
            missing += Manifest.permission.ACCESS_COARSE_LOCATION
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) missing += Manifest.permission.POST_NOTIFICATIONS

        if (missing.isNotEmpty()) requestPermissions(missing.distinct().toTypedArray(), REQUEST_ENABLE)
        else saveAndStart()
    }

    private fun saveAndStart() {
        val broker = brokerField.text.toString().trim()
        val vehicle = vehicleField.text.toString().trim()
        val username = usernameField.text.toString().trim()
        val password = passwordField.text.toString()

        if (!broker.startsWith("ssl://")) {
            statusView.text = "Адрес должен начинаться с ssl:// и вести на MQTT TLS-порт."
            return
        }
        if (!vehicle.matches(Regex("[A-Za-z0-9_-]{3,64}"))) {
            statusView.text = "ID автомобиля: 3–64 символа, латиница, цифры, дефис или подчёркивание."
            return
        }
        if (username.isBlank() || password.isBlank()) {
            statusView.text = "Введите логин и пароль MQTT."
            return
        }

        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_BROKER, broker)
            .putString(KEY_VEHICLE, vehicle)
            .putString(KEY_USERNAME, username)
            .apply()
        MqttSecretStore.savePassword(this, password)

        val serviceIntent = Intent(this, RemoteMqttService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent) else startService(serviceIntent)
        statusView.text = "Запрос на запуск отправлен. Проверьте уведомление о состоянии связи."
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_ENABLE) return
        val fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) saveAndStart()
        else statusView.text = "Без разрешения Android на геолокацию удалённый поиск не запустится."
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    companion object {
        private const val PREFS = "remote_mqtt_config"
        private const val KEY_BROKER = "broker_uri"
        private const val KEY_VEHICLE = "vehicle_id"
        private const val KEY_USERNAME = "username"
        private const val REQUEST_ENABLE = 2001
    }
}
