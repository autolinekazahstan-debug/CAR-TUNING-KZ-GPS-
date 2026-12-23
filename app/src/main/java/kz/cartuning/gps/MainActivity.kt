package kz.cartuning.gps

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var locationManager: LocationManager
    private lateinit var statusView: TextView
    private lateinit var resultView: TextView
    private lateinit var gpsButton: Button
    private lateinit var providerView: TextView

    private val handler = Handler(Looper.getMainLooper())
    private var activeListener: LocationListener? = null

    private val timeoutRunnable = Runnable {
        stopLocationRequest()
        statusView.text = "Время ожидания истекло"
        resultView.text = "Не удалось получить координаты за 25 секунд. Проверьте обзор неба и настройки геолокации."
        gpsButton.isEnabled = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        buildScreen()
        refreshProviderStatus()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(28), dp(22), dp(22))
            setBackgroundColor(0xFF101216.toInt())
        }

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val brand = TextView(this).apply {
            text = "CAR TUNING KZ"
            textSize = 13f
            letterSpacing = 0.22f
            setTextColor(0xFFFF4545.toInt())
            gravity = Gravity.CENTER
        }
        content.addView(brand, matchWrap())

        val title = TextView(this).apply {
            text = "GPS ДИАГНОСТИКА"
            textSize = 25f
            letterSpacing = 0.04f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(8))
        }
        content.addView(title, matchWrap())

        val subtitle = TextView(this).apply {
            text = "Проверка GPS-модуля магнитолы"
            textSize = 14f
            setTextColor(0xFF9CA3AF.toInt())
            gravity = Gravity.CENTER
        }
        content.addView(subtitle, matchWrap())

        providerView = TextView(this).apply {
            textSize = 15f
            setTextColor(0xFFE5E7EB.toInt())
            setPadding(dp(14), dp(16), dp(14), dp(16))
            setBackgroundColor(0xFF20242B.toInt())
        }
        val providerParams = matchWrap().apply { topMargin = dp(24) }
        content.addView(providerView, providerParams)

        gpsButton = Button(this).apply {
            text = "ПОЛУЧИТЬ КООРДИНАТЫ"
            isAllCaps = false
            textSize = 16f
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFFCF3038.toInt())
            setOnClickListener { beginOneShotLocationRequest() }
        }
        val buttonParams = matchWrap().apply {
            topMargin = dp(18)
            height = dp(58)
        }
        content.addView(gpsButton, buttonParams)

        statusView = TextView(this).apply {
            text = "Ожидание команды"
            textSize = 17f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, dp(8))
        }
        content.addView(statusView, matchWrap())

        resultView = TextView(this).apply {
            text = "GPS пока не запрашивался. Нажмите кнопку, чтобы получить одну точку."
            textSize = 15f
            setTextColor(0xFFD1D5DB.toInt())
            setPadding(dp(16), dp(16), dp(16), dp(16))
            setBackgroundColor(0xFF20242B.toInt())
        }
        val resultParams = matchWrap().apply { topMargin = dp(8) }
        content.addView(resultView, resultParams)

        val note = TextView(this).apply {
            text = "Локальная диагностика получает одну точку по нажатию. Для удалённого поиска настройте защищённую связь ниже; GPS будет включаться только по команде."
            textSize = 12f
            setTextColor(0xFF9CA3AF.toInt())
            setPadding(dp(4), dp(18), dp(4), 0)
        }
        content.addView(note, matchWrap())

        val remoteButton = Button(this).apply {
            text = "НАСТРОИТЬ УДАЛЁННЫЙ ДОСТУП"
            isAllCaps = false
            textSize = 14f
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFF303A48.toInt())
            setOnClickListener {
                startActivity(Intent(this@MainActivity, RemoteSettingsActivity::class.java))
            }
        }
        val remoteParams = matchWrap().apply {
            topMargin = dp(18)
            height = dp(54)
        }
        content.addView(remoteButton, remoteParams)

        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.MATCH_PARENT
        ))
        setContentView(root)
    }

    private fun beginOneShotLocationRequest() {
        if (!hasLocationPermission()) {
            requestPermissions(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                REQUEST_LOCATION
            )
            return
        }

        val provider = chooseProvider()
        if (provider == null) {
            refreshProviderStatus()
            statusView.text = "Геолокация недоступна"
            resultView.text = "На устройстве не найден включённый GPS или сетевой провайдер местоположения."
            return
        }

        stopLocationRequest()
        gpsButton.isEnabled = false
        statusView.text = "Получаем координаты…"
        resultView.text = "Ожидание первого GPS-фикса. На улице обычно быстрее."
        providerView.text = "Активный источник: $provider"

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                stopLocationRequest()
                statusView.text = "Координаты получены"
                resultView.text = formatLocation(location)
                gpsButton.isEnabled = true
                refreshProviderStatus()
            }

            @Deprecated("Deprecated by Android")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

            override fun onProviderEnabled(provider: String) = refreshProviderStatus()

            override fun onProviderDisabled(provider: String) = refreshProviderStatus()
        }

        activeListener = listener
        handler.postDelayed(timeoutRunnable, REQUEST_TIMEOUT_MS)

        try {
            @Suppress("MissingPermission")
            locationManager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
        } catch (securityException: SecurityException) {
            stopLocationRequest()
            statusView.text = "Нет разрешения на геолокацию"
            resultView.text = "Разрешите доступ к местоположению в настройках Android."
            gpsButton.isEnabled = true
        } catch (exception: Exception) {
            stopLocationRequest()
            statusView.text = "Ошибка GPS"
            resultView.text = exception.message ?: "Не удалось запустить получение координат."
            gpsButton.isEnabled = true
        }
    }

    private fun chooseProvider(): String? {
        return try {
            when {
                locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun refreshProviderStatus() {
        val gpsEnabled = runCatching { locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        val networkEnabled = runCatching { locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
        providerView.text = buildString {
            append("GPS: ")
            append(if (gpsEnabled) "включён" else "выключен")
            append("\nСетевой источник: ")
            append(if (networkEnabled) "доступен" else "недоступен")
        }
    }

    private fun formatLocation(location: Location): String {
        val date = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault()).format(Date(location.time))
        return buildString {
            append("Широта: ")
            append(String.format(Locale.US, "%.6f", location.latitude))
            append("\nДолгота: ")
            append(String.format(Locale.US, "%.6f", location.longitude))
            append("\nТочность: ")
            append(String.format(Locale.getDefault(), "%.1f м", location.accuracy))
            append("\nИсточник: ")
            append(location.provider ?: "неизвестен")
            append("\nВремя: ")
            append(date)
        }
    }

    private fun stopLocationRequest() {
        handler.removeCallbacks(timeoutRunnable)
        activeListener?.let { listener ->
            runCatching { locationManager.removeUpdates(listener) }
        }
        activeListener = null
    }

    private fun hasLocationPermission(): Boolean {
        val fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_LOCATION) {
            if (grantResults.any { it == PackageManager.PERMISSION_GRANTED }) {
                beginOneShotLocationRequest()
            } else {
                statusView.text = "Доступ запрещён"
                resultView.text = "Без разрешения Android приложение не может получить координаты."
            }
        }
    }

    override fun onDestroy() {
        stopLocationRequest()
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    companion object {
        private const val REQUEST_LOCATION = 1001
        private const val REQUEST_TIMEOUT_MS = 25_000L
    }
}
