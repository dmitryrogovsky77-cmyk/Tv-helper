package com.example.tvhelper

import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.NetworkInterface
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

enum class Platform { ANDROID_TV, SAMSUNG_ORSAY, SAMSUNG_TIZEN, LG_WEBOS, UNIVERSAL }

class MainActivity : AppCompatActivity() {

    private var server: WebServer? = null
    private val client = OkHttpClient.Builder()
        .retryOnConnectionFailure(true)
        .connectionPool(ConnectionPool(0, 1, TimeUnit.MINUTES))
        .build()
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var proxyEnabled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val status = findViewById<TextView>(R.id.status)
        val spinner = findViewById<Spinner>(R.id.spinner)
        val startBtn = findViewById<Button>(R.id.startBtn)
        val proxyBtn = findViewById<Button>(R.id.proxyBtn)
        val stopBtn = findViewById<Button>(R.id.stopBtn)

        spinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            Platform.values().map { it.name }
        )

        startBtn.setOnClickListener {
            val platform = Platform.valueOf(spinner.selectedItem.toString())
            status.text = "Подготовка ${platform.name}..."
            executor.execute { prepare(platform, status) }
        }

        proxyBtn.setOnClickListener {
            proxyEnabled = !proxyEnabled
            proxyBtn.text = "Прокси: ${if (proxyEnabled) "ВКЛ" else "ВЫКЛ"}"
            status.text = "Прокси ${if (proxyEnabled) "включён" else "выключен"}"
        }

        stopBtn.setOnClickListener {
            server?.stop()
            server = null
            status.text = "Сервер остановлен"
        }
    }

    private fun prepare(platform: Platform, status: TextView) {
        val workDir = File(filesDir, "server").apply { mkdirs() }
        val ip = getLocalIpAddress()

        try {
            when (platform) {
                Platform.SAMSUNG_ORSAY -> {
                    val zip = File(workDir, "msx_orsay.zip")
                    if (!zip.exists() || zip.length() == 0L) {
                        download("https://msx.benzac.de/dist/samsung.zip", zip)
                    }
                    val xml = """
                        <?xml version="1.0" encoding="UTF-8"?>
                        <widgetlist>
                          <widget id="msx">
                            <title>Media Station X</title>
                            <compression size="${zip.length()}" type="zip"/>
                            <description>MSX for Orsay</description>
                            <download>http://$ip:8008/msx_orsay.zip</download>
                          </widget>
                        </widgetlist>
                    """.trimIndent()
                    File(workDir, "widgetlist.xml").writeText(xml)
                    startServer(workDir)
                    runOnUiThread {
                        status.text = "Orsay готово.\nНа ТВ: develop → IP $ip\nПосле синхронизации запустите MSX.\nВ MSX Start Parameter: http://$ip:8008/teamplay/menu.json\nПрокси ВКЛ обязателен."
                    }
                }

                Platform.ANDROID_TV -> {
                    val apk = File(workDir, "televizo.apk")
                    if (!apk.exists()) {
                        runOnUiThread {
                            status.text = "Положите televizo.apk в:\n${workDir.absolutePath}\nи нажмите снова."
                        }
                        return
                    }
                    startServer(workDir)
                    runOnUiThread {
                        status.text = "Android TV: на ТВ откройте\nhttp://$ip:8008/televizo.apk"
                    }
                }

                Platform.SAMSUNG_TIZEN -> {
                    startServer(workDir)
                    runOnUiThread {
                        status.text = "Tizen: установка через Tizen Studio. Сервер: IP $ip:8008"
                    }
                }

                Platform.LG_WEBOS -> {
                    startServer(workDir)
                    runOnUiThread {
                        status.text = "LG webOS: Developer Mode, IP $ip. Сервер: порт 8008."
                    }
                }

                Platform.UNIVERSAL -> {
                    val m3u = File(workDir, "playlist.m3u")
                    if (!m3u.exists() || m3u.length() == 0L) {
                        download("https://teamplay.city/msx/menu.json", m3u)
                    }
                    startServer(workDir)
                    runOnUiThread {
                        status.text = "Универсально: http://$ip:8008/playlist.m3u"
                    }
                }
            }
        } catch (e: Exception) {
            runOnUiThread { status.text = "Ошибка: ${e.message}" }
        }
    }

    private fun startServer(workDir: File) {
        server?.stop()
        server = WebServer(8008, workDir, client, { proxyEnabled }, { getLocalIpAddress() }).also { it.start() }
    }

    private fun download(url: String, dest: File) {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw RuntimeException("HTTP ${resp.code}")
            resp.body?.byteStream()?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }

    private fun getLocalIpAddress(): String {
        val interfaces = NetworkInterface.getNetworkInterfaces()
        while (interfaces.hasMoreElements()) {
            val intf = interfaces.nextElement()
            val addrs = intf.inetAddresses
            while (addrs.hasMoreElements()) {
                val addr = addrs.nextElement()
                val host = addr.hostAddress ?: continue
                if (!addr.isLoopbackAddress && !host.contains(":")) {
                    return host
                }
            }
        }
        return "127.0.0.1"
    }
}
