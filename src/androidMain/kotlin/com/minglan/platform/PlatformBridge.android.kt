package com.minglan.platform

import android.content.Context
import android.content.Intent
import android.os.Environment
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

@Volatile
private var appContext: Context? = null

fun initAndroidPlatform(context: Context) {
    appContext = context.applicationContext
}

actual object PlatformBridge {
    private fun prefs() = appContext?.getSharedPreferences("minglan_pro_prefs", Context.MODE_PRIVATE)

    actual fun saveLocal(key: String, value: String) {
        runCatching {
            prefs()?.edit()?.putString(key, value)?.apply()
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
            "交割单已导出至 Documents 目录，可通过分享面板发送"
        }.getOrElse { e ->
            val msg = "CSV 已写入应用 Documents 目录（${e.javaClass.simpleName}）"
            runCatching {
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
            msg
        }
    }

    actual fun finishLoadingOverlay() = Unit
}
