package dev.netshield.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var signalText: TextView
    private lateinit var dnsText: TextView
    private lateinit var dohText: TextView
    private lateinit var scoreText: TextView
    private lateinit var stateText: TextView
    private lateinit var checkButton: Button

    companion object {
        init {
            try {
                System.loadLibrary("netshield_core")
            } catch (_: UnsatisfiedLinkError) {
                // Diagnostics remain usable with the Kotlin fallback.
            }
        }
    }

    private external fun nativeQualityScore(rssi: Int, dnsMs: Long, wifi: Boolean): Int

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        refreshDiagnostics()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP
            setPadding(dp(22), dp(30), dp(22), dp(22))
            setBackgroundColor(Color.rgb(8, 13, 25))
        }

        val title = TextView(this).apply {
            text = "NETSHIELD"
            textSize = 28f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        root.addView(title, matchWrap())

        val subtitle = TextView(this).apply {
            text = "NETWORK OPTIMIZATION & PRIVACY"
            textSize = 11f
            setTextColor(Color.rgb(91, 174, 255))
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(24))
        }
        root.addView(subtitle, matchWrap())

        stateText = infoText("Diagnostics ready")
        root.addView(stateText, matchWrap())
        signalText = infoText("Wi-Fi signal: checking…")
        root.addView(signalText, matchWrap())
        dnsText = infoText("System DNS: checking…")
        root.addView(dnsText, matchWrap())
        dohText = infoText("Encrypted DNS test: not run")
        root.addView(dohText, matchWrap())
        scoreText = infoText("Connection estimate: —")
        root.addView(scoreText, matchWrap())

        checkButton = Button(this).apply {
            text = "CHECK CONNECTION"
            isAllCaps = false
            setOnClickListener { refreshDiagnostics() }
        }
        root.addView(checkButton, matchWrap().apply { topMargin = dp(14) })

        val privateDnsButton = Button(this).apply {
            text = "OPEN ANDROID PRIVATE DNS"
            isAllCaps = false
            setOnClickListener { openPrivateDnsSettings() }
        }
        root.addView(privateDnsButton, matchWrap().apply { topMargin = dp(8) })

        val note = TextView(this).apply {
            text = "Privacy note: the encrypted-DNS test sends only a test lookup to Cloudflare. It does not change DNS for other apps. Android Private DNS is configured in system settings. No app can make all traffic invisible: your network provider can still see connection metadata and destination IP addresses."
            textSize = 12f
            setTextColor(Color.rgb(160, 174, 195))
            setPadding(0, dp(20), 0, 0)
        }
        root.addView(note, matchWrap())

        val optimizationNote = TextView(this).apply {
            text = "Optimization: NETSHIELD uses bounded network timeouts and runs checks off the UI thread. It cannot boost radio signal or promise faster internet."
            textSize = 12f
            setTextColor(Color.rgb(125, 145, 174))
            setPadding(0, dp(12), 0, 0)
        }
        root.addView(optimizationNote, matchWrap())
        setContentView(root)
    }

    private fun infoText(value: String) = TextView(this).apply {
        text = value
        textSize = 15f
        setTextColor(Color.WHITE)
        setPadding(dp(14), dp(15), dp(14), dp(15))
        setBackgroundColor(Color.rgb(19, 29, 49))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(9) }
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun refreshDiagnostics() {
        checkButton.isEnabled = false
        stateText.text = "Checking connection…"
        worker.execute {
            val rssi = readWifiRssi()
            val wifi = rssi != null
            val start = System.nanoTime()
            val dnsOk = try {
                InetAddress.getByName("example.com")
                true
            } catch (_: Exception) {
                false
            }
            val dnsMs = if (dnsOk) {
                ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            } else {
                -1L
            }

            val dohResult = testEncryptedDns()
            val safeRssi = rssi ?: -127
            val score = try {
                nativeQualityScore(safeRssi, dnsMs, wifi)
            } catch (_: UnsatisfiedLinkError) {
                fallbackScore(safeRssi, dnsMs, wifi)
            } catch (_: RuntimeException) {
                fallbackScore(safeRssi, dnsMs, wifi)
            }

            runOnUiThread {
                signalText.text = "Wi-Fi signal: " + (rssi?.let { "$it dBm" } ?: "unavailable")
                dnsText.text = if (dnsOk) "System DNS lookup: $dnsMs ms" else "System DNS lookup: failed"
                dohText.text = dohResult
                scoreText.text = "Diagnostic estimate: $score / 100"
                stateText.text = if (dnsOk) "Connection check complete" else "DNS check needs attention"
                checkButton.isEnabled = true
            }
        }
    }

    private fun testEncryptedDns(): String {
        var connection: HttpURLConnection? = null
        return try {
            val start = System.nanoTime()
            connection = (URL(
                "https://cloudflare-dns.com/dns-query?name=example.com&type=A"
            ).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4500
                readTimeout = 4500
                useCaches = false
                setRequestProperty("Accept", "application/dns-json")
                setRequestProperty("User-Agent", "NETSHIELD-Android")
            }
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_OK) {
                connection.inputStream.use { stream ->
                    val buffer = ByteArray(1024)
                    while (stream.read(buffer) != -1) {
                        // Read the small DNS JSON response to complete the request.
                    }
                }
                val elapsed = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
                "Encrypted DNS (Cloudflare DoH): working, $elapsed ms"
            } else {
                "Encrypted DNS test: HTTP $code"
            }
        } catch (_: Exception) {
            "Encrypted DNS test: unavailable (network or resolver error)"
        } finally {
            connection?.disconnect()
        }
    }

    private fun openPrivateDnsSettings() {
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                Intent(Settings.ACTION_PRIVATE_DNS_SETTINGS)
            } else {
                Intent(Settings.ACTION_WIRELESS_SETTINGS)
            }
            startActivity(intent)
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    @Suppress("DEPRECATION")
    private fun readWifiRssi(): Int? {
        return try {
            val manager = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
            val info = manager.connectionInfo ?: return null
            if (info.networkId == -1 || info.rssi <= -100) null else info.rssi
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun fallbackScore(rssi: Int, dnsMs: Long, wifi: Boolean): Int {
        var score = if (wifi) ((rssi + 100) * 2).coerceIn(0, 100) else 35
        if (dnsMs < 0) score -= 35
        else if (dnsMs > 800) score -= 25
        else if (dnsMs > 300) score -= 12
        return score.coerceIn(0, 100)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }
}
