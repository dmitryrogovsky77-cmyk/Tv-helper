package com.example.tvhelper

import fi.iki.elonen.NanoHTTPD
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

class WebServer(
    port: Int,
    private val root: File,
    private val shareDir: File,
    private val client: OkHttpClient,
    private val proxyEnabled: () -> Boolean,
    private val localIp: () -> String
) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response {
        logTimeDrift(session)
        val uri = session.uri.trimStart('/')

        if (uri.startsWith("share")) {
            return serveShare(uri)
        }

        if (proxyEnabled()) {
            return proxy(session)
        }

        val file = File(root, if (uri.isEmpty()) "widgetlist.xml" else uri)
        if (!file.exists() || !file.canonicalPath.startsWith(root.canonicalPath)) {
            return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found")
        }

        return newChunkedResponse(Response.Status.OK, mimeOf(file.name), file.inputStream())
    }

    private fun serveShare(uri: String): Response {
        if (uri == "share" || uri == "share/") {
            val files = shareDir.listFiles()?.sortedBy { it.name } ?: emptyList()
            val html = buildString {
                append("<html><head><meta charset='utf-8'><title>TV Helper Share</title></head><body>")
                append("<h2>Файлы в обмене</h2><ul>")
                for (f in files) {
                    append("<li><a href='/share/${f.name}'>${f.name}</a></li>")
                }
                append("</ul></body></html>")
            }
            return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", html)
        }

        val name = uri.removePrefix("share/")
        val file = File(shareDir, name)
        if (!file.exists() || !file.canonicalPath.startsWith(shareDir.canonicalPath)) {
            return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found")
        }
        return newChunkedResponse(Response.Status.OK, mimeOf(file.name), file.inputStream())
    }

    private fun mimeOf(name: String): String = when {
        name.endsWith(".xml") -> "application/xml"
        name.endsWith(".zip") -> "application/zip"
        name.endsWith(".apk") -> "application/vnd.android.package-archive"
        name.endsWith(".m3u") || name.endsWith(".m3u8") -> "audio/x-mpegurl"
        name.endsWith(".json") -> "application/json"
        name.endsWith(".html") -> "text/html"
        name.endsWith(".js") -> "application/javascript"
        name.endsWith(".css") -> "text/css"
        name.endsWith(".svg") -> "image/svg+xml"
        name.endsWith(".png") -> "image/png"
        name.endsWith(".jpg") || name.endsWith(".jpeg") -> "image/jpeg"
        else -> "application/octet-stream"
    }

    private fun logTimeDrift(session: IHTTPSession) {
        val clientDate = session.headers["date"] ?: return
        try {
            val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", Locale.US)
            val clientTime = fmt.parse(clientDate)?.time ?: return
            val diffMin = (System.currentTimeMillis() - clientTime) / 60000
            if (kotlin.math.abs(diffMin) > 5) {
                println("⚠ Время ТВ отличается на $diffMin мин")
            }
        } catch (_: Exception) {}
    }

    private fun proxy(session: IHTTPSession): Response {
        return try {
            val path = session.uri.trimStart('/')
            val target = "https://teamplay.city/$path"

            val builder = Request.Builder()
                .url(target)
                .header("Connection", "close")
                .header("User-Agent", "MediaStationX")
                .header("Referer", "https://teamplay.city/")

            if (session.method == Method.POST) {
                val postData = HashMap<String, String>()
                session.parseBody(postData)
                val body = postData["postData"]?.toByteArray()?.toRequestBody()
                builder.post(body ?: ByteArray(0).toRequestBody())
            }

            client.newCall(builder.build()).execute().use { resp ->
                var respBody = resp.body?.string() ?: ""
                val base = "http://${localIp()}:8008"

                // 1) заменяем все ссылки на локальный HTTP
                respBody = respBody
                    .replace("https://teamplay.city", base)
                    .replace("http://teamplay.city", base)

                // 2) вырезаем проверку apiBaseUrl must use HTTPS
                respBody = respBody
                    .replace("apiBaseUrl must use HTTPS", "")
                    .replace("apiBaseUrl must use HTTPS", "")
                    .replace("must use HTTPS", "")

                val contentType = resp.header("Content-Type") ?: "application/octet-stream"
                newFixedLengthResponse(Response.Status.OK, contentType, respBody)
            }
        } catch (e: Exception) {
            newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, "Proxy ex: ${e.message}")
        }
    }
}
