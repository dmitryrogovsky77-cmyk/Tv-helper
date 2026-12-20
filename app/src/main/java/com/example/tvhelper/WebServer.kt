package com.example.tvhelper

import fi.iki.elonen.NanoHTTPD
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

class WebServer(
    port: Int,
    private val root: File,
    private val client: OkHttpClient,
    private val proxyEnabled: () -> Boolean
) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response {
        logTimeDrift(session)
        val uri = session.uri.trimStart('/')

        if (proxyEnabled() && (uri.contains("menu.json") || uri.contains("teamplay"))) {
            return proxy("https://teamplay.xyz/msx/menu.json")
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

    private fun proxy(url: String): Response {
        return try {
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return newFixedLengthResponse(
                        Response.Status.INTERNAL_ERROR,
                        MIME_PLAINTEXT,
                        "Proxy error ${resp.code}"
                    )
                }
                newFixedLengthResponse(
                    Response.Status.OK,
                    "application/json",
                    resp.body?.string() ?: ""
                )
            }
        } catch (e: Exception) {
            newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, "Proxy ex: ${e.message}")
        }
    }
}
