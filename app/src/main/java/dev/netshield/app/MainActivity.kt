package dev.netshield.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.wifi.WifiManager
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var stateText: TextView
    private lateinit var signalText: TextView
    private lateinit var dnsText: TextView
    private lateinit var latencyText: TextView
    private lateinit var speedText: TextView
    private lateinit var scoreText: TextView
    private lateinit var testButton: Button

    companion object {
        init {
            try { System.loadLibrary("netshield_core") }
            catch (_: UnsatisfiedLinkError) { /* Kotlin fallback remains available. */ }
        }
    }

    private external fun nativeQualityScore(rssi: Int, dnsMs: Long, wifi: Boolean): Int

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        runDiagnostics()
    }

    private fun buildUi() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(24))
            setBackgroundColor(Color.rgb(7, 12, 24))
        }
        page.addView(TextView(this).apply {
            text = "NETSHIELD"
            textSize = 29f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }, matchWrap())
        page.addView(TextView(this).apply {
            text = "NETWORK OPTIMIZATION • PRIVACY • DIAGNOSTICS"
            textSize = 10f
            gravity = Gravity.CENTER
            letterSpacing = 0.06f
            setTextColor(Color.rgb(75, 165, 255))
            setPadding(0, dp(7), 0, dp(24))
        }, matchWrap())

        stateText = infoCard("Состояние: подготовка…")
        page.addView(stateText, cardParams())
        signalText = infoCard("Wi-Fi сигнал: —")
        page.addView(signalText, cardParams())
        dnsText = infoCard("DNS lookup: —")
        page.addView(dnsText, cardParams())
        latencyText = infoCard("TCP-задержка: —")
        page.addView(latencyText, cardParams())
        speedText = infoCard("Скорость загрузки: —")
        page.addView(speedText, cardParams())
        scoreText = infoCard("Оценка сети: —")
        page.addView(scoreText, cardParams())

        testButton = Button(this).apply {
            text = "ПРОВЕРИТЬ ИНТЕРНЕТ"
            isAllCaps = false
            setOnClickListener { runDiagnostics() }
        }
        page.addView(testButton, buttonParams())

        page.addView(sectionTitle("ПРИВАТНОСТЬ И ОПТИМИЗАЦИЯ"), matchWrap())
        page.addView(settingsButton("Открыть настройки Private DNS") {
            openSettings("android.settings.PRIVATE_DNS_SETTINGS")
        }, buttonParams())
        page.addView(settingsButton("Открыть экономию трафика Android") {
            openSettings("android.settings.DATA_SAVER_SETTINGS")
        }, buttonParams())

        page.addView(TextView(this).apply {
            text = "NETSHIELD измеряет DNS, TCP-задержку и небольшую тестовую загрузку (до 512 КБ). Настройки Private DNS и экономии данных открываются в Android. Приложение не скрывает трафик от оператора, не меняет маршруты других приложений и не усиливает радиосигнал. Результаты теста зависят от сервера и текущей сети."
            textSize = 12f
            setTextColor(Color.rgb(145, 160, 183))
            setPadding(dp(4), dp(18), dp(4), 0)
        }, matchWrap())

        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(page)
        })
    }

    private fun runDiagnostics() {
        testButton.isEnabled = false
        stateText.text = "Состояние: выполняется проверка…"
        speedText.text = "Скорость загрузки: измеряется…"
        worker.execute {
            val rssi = readWifiRssi()
            val dnsStart = System.nanoTime()
            val dnsOk = try {
                InetAddress.getAllByName("example.com")
                true
            } catch (_: Exception) { false }
            val dnsMs = if (dnsOk) ((System.nanoTime() - dnsStart) / 1_000_000L).coerceAtLeast(1L) else -1L
            val tcpMs = measureTcpLatency()
            val downloadMbps = measureDownloadMbps()
            val wifi = rssi != null
            val score = try {
                nativeQualityScore(rssi ?: -127, dnsMs, wifi)
            } catch (_: UnsatisfiedLinkError) {
                fallbackScore(rssi, dnsMs, tcpMs)
            } catch (_: RuntimeException) {
                fallbackScore(rssi, dnsMs, tcpMs)
            }
            runOnUiThread {
                stateText.text = if (dnsOk) "Состояние: интернет доступен" else "Состояние: DNS-проверка не прошла"
                signalText.text = "Wi-Fi сигнал: " + (rssi?.let { "$it dBm" } ?: "недоступен / не Wi-Fi")
                dnsText.text = if (dnsOk) "DNS lookup: $dnsMs мс" else "DNS lookup: ошибка"
                latencyText.text = if (tcpMs >= 0L) "TCP connect: $tcpMs мс" else "TCP connect: недоступно"
                speedText.text = if (downloadMbps >= 0.0) "Тест загрузки: %.2f Мбит/с".format(downloadMbps)
                    else "Тест загрузки: не удалось измерить"
                scoreText.text = "Диагностическая оценка: $score / 100"
                testButton.isEnabled = true
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun readWifiRssi(): Int? {
        return try {
            val manager = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
            val info = manager.connectionInfo
            if (info == null || info.networkId == -1 || info.rssi <= -100) null else info.rssi
        } catch (_: Exception) {
            null
        }
    }

    private fun measureTcpLatency(): Long = try {
        val start = System.nanoTime()
        Socket().use { it.connect(InetSocketAddress("1.1.1.1", 443), 4500) }
        ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
    } catch (_: Exception) { -1L }

    private fun measureDownloadMbps(): Double {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL("https://speed.cloudflare.com/__down?bytes=524288").openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 9000
                requestMethod = "GET"
                useCaches = false
            }
            connection.inputStream.use { input ->
                val buffer = ByteArray(8192)
                var total = 0L
                val start = System.nanoTime()
                while (total < 524288L) {
                    val count = input.read(buffer, 0, minOf(buffer.size.toLong(), 524288L - total).toInt())
                    if (count <= 0) break
                    total += count
                }
                val seconds = (System.nanoTime() - start).toDouble() / 1_000_000_000.0
                if (total <= 0L || seconds <= 0.0) -1.0 else total * 8.0 / seconds / 1_000_000.0
            }
        } catch (_: Exception) { -1.0 }
        finally { connection?.disconnect() }
    }

    private fun fallbackScore(rssi: Int?, dnsMs: Long, tcpMs: Long): Int {
        var score = if (rssi != null) ((rssi + 100) * 2).coerceIn(0, 100) else 35
        if (dnsMs < 0L) score -= 30 else if (dnsMs > 700L) score -= 20 else if (dnsMs > 300L) score -= 10
        if (tcpMs > 500L) score -= 10
        return score.coerceIn(0, 100)
    }

    private fun openSettings(action: String) {
        try { startActivity(Intent(action)) }
        catch (_: ActivityNotFoundException) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }

    private fun infoCard(value: String) = TextView(this).apply {
        text = value
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE)
        setPadding(dp(15), dp(17), dp(15), dp(17))
        setBackgroundColor(Color.rgb(18, 30, 52))
    }

    private fun sectionTitle(value: String) = TextView(this).apply {
        text = value
        textSize = 12f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.rgb(75, 165, 255))
        setPadding(dp(2), dp(12), dp(2), dp(12))
    }

    private fun settingsButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { action() }
    }

    private fun cardParams() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = dp(9) }

    private fun buttonParams() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = dp(8) }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }
}
