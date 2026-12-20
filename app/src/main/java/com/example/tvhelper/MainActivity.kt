package com.example.tvhelper

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.NetworkInterface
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

    private val PICK_TEAMPLAY = 1001
    private val PICK_TELEVIZO = 1002
    private val PICK_SHARE_FILE = 1003

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val status = findViewById<TextView>(R.id.status)
        val instructions = findViewById<TextView>(R.id.instructions)
        val spinner = findViewById<Spinner>(R.id.spinner)
        val startBtn = findViewById<Button>(R.id.startBtn)
        val pickTeamplayBtn = findViewById<Button>(R.id.pickTeamplayBtn)
        val pickTelevizoBtn = findViewById<Button>(R.id.pickTelevizoBtn)
        val shareFolderBtn = findViewById<Button>(R.id.shareFolderBtn)
        val addShareFileBtn = findViewById<Button>(R.id.addShareFileBtn)
        val proxyBtn = findViewById<Button>(R.id.proxyBtn)
        val stopBtn = findViewById<Button>(R.id.stopBtn)

        spinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            Platform.values().map { it.name }
        )

        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: android.view.View?, position: Int, id: Long) {
                val platform = Platform.valueOf(spinner.selectedItem.toString())
                instructions.text = getInstructions(platform, getLocalIpAddress())
                updateQr(getLocalIpAddress())
            }
            override fun onNothingSelected(parent: AdapterView<*>) {}
        }

        startBtn.setOnClickListener {
            val platform = Platform.valueOf(spinner.selectedItem.toString())
            status.text = "Подготовка ${platform.name}..."
            executor.execute { prepare(platform, status, instructions) }
        }

        pickTeamplayBtn.setOnClickListener {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/vnd.android.package-archive"
            }
            startActivityForResult(intent, PICK_TEAMPLAY)
        }

        pickTelevizoBtn.setOnClickListener {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/vnd.android.package-archive"
            }
            startActivityForResult(intent, PICK_TELEVIZO)
        }

        shareFolderBtn.setOnClickListener {
            val dir = File(filesDir, "share").apply { mkdirs() }
            status.text = "Папка обмена:\n${dir.absolutePath}\nАдрес: http://${getLocalIpAddress()}:8008/share/"
        }

        addShareFileBtn.setOnClickListener {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            startActivityForResult(intent, PICK_SHARE_FILE)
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

        updateQr(getLocalIpAddress())
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        val srcUri = data.data!!

        val destName = when (requestCode) {
            PICK_TEAMPLAY -> "teamplay.apk"
            PICK_TELEVIZO -> "televizo.apk"
            PICK_SHARE_FILE -> null
            else -> return
        }

        executor.execute {
            try {
                val workDir = File(filesDir, "server").apply { mkdirs() }
                val shareDir = File(filesDir, "share").apply { mkdirs() }
                val dest = if (destName != null) {
                    File(workDir, destName)
                } else {
                    val displayName = queryDisplayName(srcUri) ?: "file_${System.currentTimeMillis()}"
                    File(shareDir, displayName)
                }
                contentResolver.openInputStream(srcUri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                runOnUiThread {
                    if (destName != null) {
                        findViewById<TextView>(R.id.status).text =
                            "$destName сохранён.\nhttp://${getLocalIpAddress()}:8008/$destName"
                    } else {
                        findViewById<TextView>(R.id.status).text =
                            "Файл добавлен в обмен: ${dest.name}\nhttp://${getLocalIpAddress()}:8008/share/${dest.name}"
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    findViewById<TextView>(R.id.status).text = "Ошибка: ${e.message}"
                }
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        val projection = arrayOf(MediaStore.MediaColumns.DISPLAY_NAME)
        contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx)
            }
        }
        return null
    }

    private fun updateQr(ip: String) {
        val url = "http://$ip:8008/"
        findViewById<TextView>(R.id.qrUrl).text = url
        try {
            val bitmap = createQr(url)
            findViewById<ImageView>(R.id.qrImage).setImageBitmap(bitmap)
        } catch (_: Exception) {}
    }

    private fun createQr(text: String): Bitmap {
        val size = 512
        val matrix = MultiFormatWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (x in 0 until size) {
            for (y in 0 until size) {
                bitmap.setPixel(x, y, if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
            }
        }
        return bitmap
    }

    private fun getInstructions(platform: Platform, ip: String): String {
        return when (platform) {
            Platform.ANDROID_TV ->
                "Android TV:\n1) Выберите APK кнопками выше.\n2) На ТВ откройте:\nhttp://$ip:8008/teamplay.apk\nhttp://$ip:8008/televizo.apk\n3) Установите APK (разрешите неизвестные источники)."
            Platform.SAMSUNG_ORSAY ->
                "Samsung Orsay (2011–2014):\n1) Smart Hub → develop (000000) → IP Setting → $ip\n2) Синхронизация приложений → запустите MSX.\n3) На телефоне: Прокси ВКЛ.\n4) В MSX Start Parameter: http://$ip:8008/teamplay/menu.json\n5) Open TeamPlay → введите код.\nЗапасной путь: OTTPlayer → http://$ip:8008/playlist.m3u"
            Platform.SAMSUNG_TIZEN ->
                "Samsung Tizen:\n1) Установите MSX из магазина.\n2) Start Parameter: teamplay.city:8888 (или teamplay.city).\n3) При ошибке HTTPS: прокси ВКЛ и локальный адрес http://$ip:8008/teamplay/menu.json"
            Platform.LG_WEBOS ->
                "LG webOS:\n1) MSX из LG Content Store.\n2) Start Parameter: teamplay.city:8888.\n3) При ошибке HTTPS: прокси ВКЛ и http://$ip:8008/teamplay/menu.json"
            Platform.UNIVERSAL ->
                "Универсально (OTTPlayer / SS IPTV):\n1) Добавьте плейлист по URL:\nhttp://$ip:8008/playlist.m3u\nили прямую ссылку TV.Team с токеном.\nПрокси не нужен."
        }
    }

    private fun prepare(platform: Platform, status: TextView, instructions: TextView) {
        val workDir = File(filesDir, "server").apply { mkdirs() }
        File(filesDir, "share").mkdirs()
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
                        status.text = "Orsay готово. IP: $ip"
                        instructions.text = getInstructions(platform, ip)
                    }
                }
                Platform.ANDROID_TV -> {
                    val apkTeam = File(workDir, "teamplay.apk")
                    val apkTele = File(workDir, "televizo.apk")
                    startServer(workDir)
                    runOnUiThread {
                        status.text = "Android TV:\nhttp://$ip:8008/teamplay.apk\nhttp://$ip:8008/televizo.apk\n(если APK нет — выберите кнопками)"
                        instructions.text = getInstructions(platform, ip)
                    }
                }
                Platform.SAMSUNG_TIZEN, Platform.LG_WEBOS -> {
                    startServer(workDir)
                    runOnUiThread {
                        status.text = "${platform.name}: сервер IP $ip:8008"
                        instructions.text = getInstructions(platform, ip)
                    }
                }
                Platform.UNIVERSAL -> {
                    val m3u = File(workDir, "playlist.m3u")
                    if (!m3u.exists() || m3u.length() == 0L) {
                        try {
                            download("https://teamplay.city/msx/menu.json", m3u)
                        } catch (_: Exception) {}
                    }
                    startServer(workDir)
                    runOnUiThread {
                        status.text = "Универсально: http://$ip:8008/playlist.m3u"
                        instructions.text = getInstructions(platform, ip)
                    }
                }
            }
        } catch (e: Exception) {
            runOnUiThread { status.text = "Ошибка: ${e.message}" }
        }
    }

    private fun startServer(workDir: File) {
        server?.stop()
        server = WebServer(
            8008,
            workDir,
            File(filesDir, "share").apply { mkdirs() },
            client,
            { proxyEnabled },
            { getLocalIpAddress() }
        ).also { it.start() }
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
                if (!addr.isLoopbackAddress && !host.contains(":")) return host
            }
        }
        return "127.0.0.1"
    }
}
