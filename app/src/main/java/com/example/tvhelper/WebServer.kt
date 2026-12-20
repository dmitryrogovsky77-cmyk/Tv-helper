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
    private val client: OkHttpClient,
    private val proxyEnabled: () -> Boolean,
    private val localIp: () -> String
) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response {
        logTimeDrift(session)
        val uri = session.uri.trimStart('/')

        if (proxyEnabled() && (
                uri.contains("menu.json") ||
                uri.contains("teamplay") ||
                uri.contains("msx") ||
                uri.contains("start.json") ||
                uri.contains("auth") ||
                uri.contains("code") ||
                uri.contains("player.json") ||
                uri.contains("menu-localized")
            )
        ) {
            return proxy(session)
        }

        val file = File(root, if (uri.isEmpty()) "widgetlist.xml" else uri)
        if (!file.exists() || !file.canonicalPath.startsWith(root.canonicalPath)) {
            return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found")
        }

        val mime = when {
            file.name.endsWith(".xml") -> "application/xml"
            file.name.endsWith(".zip") -> "application/zip"
            file.name.endsWith(".apk") -> "application/vnd.android.package-archive"
            file.name.endsWith(".m3u") || file.name.endsWith(".m3u8") -> "audio/x-mpegurl"
            else -> "application/octet-stream"
        }

        return newChunkedResponse(Response.Status.OK, mime, file.inputStream())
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
            val cleanPath = path
                .substringAfter("teamplay/")
                .substringAfter("msx/")
                .substringAfter("city/")
            val target = "https://teamplay.city/msx/$cleanPath"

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
                respBody = respBody.replace(
                    "https://teamplay.city",
                    "http://${localIp()}:8008"
                )
                val contentType = resp.header("Content-Type") ?: "application/json"
                newFixedLengthResponse(
                    Response.Status.OK,
                    contentType,
                    respBody
                )
            }
        } catch (e: Exception) {
            newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, "Proxy ex: ${e.message}")
        }
    }
}
