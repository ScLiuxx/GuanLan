package com.minglan.platform

import android.content.Context
import android.content.Intent
import android.os.Environment
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Volatile
private var appContext: Context? = null

fun initAndroidPlatform(context: Context) {
    appContext = context.applicationContext
}

actual object PlatformBridge {
    private fun prefs() = appContext?.getSharedPreferences("minglan_pro_prefs", Context.MODE_PRIVATE)

    actual fun saveLocal(key: String, value: String) {
        try {
            prefs()?.edit()?.putString(key, value)?.apply()
        } catch (_: Throwable) {
        }
    }

    actual fun loadLocal(key: String): String? = runCatching {
        prefs()?.getString(key, null)
    }.getOrNull()

    actual fun downloadTextFile(fileName: String, content: String): String {
        val context = appContext
            ?: return "导出失败：应用上下文未初始化"
        return runCatching {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
            val file = File(dir, fileName)
            file.writeText("﻿" + content, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_SUBJECT, fileName)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(share, "分享交割单 CSV").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            "交割单已生成至应用文档目录，可通过分享面板发送"
        }.getOrElse { e ->
            val msg = "交割单已生成，但调起分享面板失败（${e.javaClass.simpleName}）"
            try {
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            } catch (_: Throwable) {
            }
            msg
        }
    }

    actual fun finishLoadingOverlay() = Unit

    actual suspend fun httpGetString(url: String, gbk: Boolean, timeoutMs: Int): String? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL(url).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "GET"
                conn.connectTimeout = timeoutMs
                conn.readTimeout = timeoutMs
                conn.instanceFollowRedirects = true
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                conn.setRequestProperty("Accept", "*/*")
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                val bytes = conn.inputStream.use { it.readBytes() }
                String(bytes, if (gbk) Charset.forName("GBK") else Charsets.UTF_8)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    actual fun currentTimeLabel(): String = runCatching {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
    }.getOrDefault("--:--:--")
}
