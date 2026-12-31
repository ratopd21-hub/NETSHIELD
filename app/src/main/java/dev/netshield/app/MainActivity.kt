package dev.netshield.app

import android.app.Activity
import android.graphics.Color
import android.net.wifi.WifiManager
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.net.InetAddress
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var signalText: TextView
    private lateinit var dnsText: TextView
    private lateinit var scoreText: TextView
    private lateinit var stateText: TextView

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
            setPadding(24, 34, 24, 24)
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
            text = "LOCAL NETWORK DIAGNOSTICS"
            textSize = 11f
            setTextColor(Color.rgb(91, 174, 255))
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 28)
        }
        root.addView(subtitle, matchWrap())

        stateText = infoText("Diagnostics ready")
        root.addView(stateText, matchWrap())
        signalText = infoText("Wi-Fi signal: checking…")
        root.addView(signalText, matchWrap())
        dnsText = infoText("DNS lookup: checking…")
        root.addView(dnsText, matchWrap())
        scoreText = infoText("Quality score: —")
        root.addView(scoreText, matchWrap())

        val refresh = Button(this).apply {
            text = "CHECK CONNECTION"
            setOnClickListener { refreshDiagnostics() }
        }
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 24 }
        root.addView(refresh, params)

        val note = TextView(this).apply {
            text = "Prototype mode: this app measures connection conditions. It is not a VPN and does not modify or accelerate network traffic."
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, 24, 0, 0)
        }
        root.addView(note, matchWrap())
        setContentView(root)
    }

    private fun infoText(value: String) = TextView(this).apply {
        text = value
        textSize = 16f
        setTextColor(Color.WHITE)
        setPadding(14, 16, 14, 16)
        setBackgroundColor(Color.rgb(19, 29, 49))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 10 }
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun refreshDiagnostics() {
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
            val dnsMs = if (dnsOk) ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L) else -1L
            val safeRssi = rssi ?: -127
            val score = try {
                nativeQualityScore(safeRssi, dnsMs, wifi)
            } catch (_: UnsatisfiedLinkError) {
                fallbackScore(safeRssi, dnsMs, wifi)
            } catch (_: RuntimeException) {
                fallbackScore(safeRssi, dnsMs, wifi)
            }
            runOnUiThread {
                signalText.text = "Wi-Fi signal: " + (rssi?.let { "${it} dBm" } ?: "unavailable")
                dnsText.text = if (dnsOk) "DNS lookup: ${dnsMs} ms" else "DNS lookup: failed"
                scoreText.text = "Diagnostic score: ${score} / 100"
                stateText.text = if (dnsOk) "Connection check complete" else "DNS check needs attention"
            }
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

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }
}
