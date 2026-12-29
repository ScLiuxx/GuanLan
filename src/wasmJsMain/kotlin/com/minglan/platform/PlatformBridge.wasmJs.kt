package com.minglan.platform

import kotlinx.browser.localStorage

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """
    (fileName, content) => {
        const blob = new Blob(['﻿' + content], { type: 'text/csv;charset=utf-8;' });
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = fileName;
        document.body.appendChild(link);
        link.click();
        document.body.removeChild(link);
        setTimeout(() => URL.revokeObjectURL(url), 1500);
    }
    """
)
private external fun downloadTextJs(fileName: String, content: String)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """
    () => {
        if (window.__minglanLoading) window.__minglanLoading.finish();
    }
    """
)
private external fun finishLoadingJs()

actual object PlatformBridge {
    actual fun saveLocal(key: String, value: String) {
        runCatching { localStorage.setItem(key, value) }
    }

    actual fun loadLocal(key: String): String? = runCatching {
        localStorage.getItem(key)
    }.getOrNull()

    actual fun downloadTextFile(fileName: String, content: String): String {
        runCatching { downloadTextJs(fileName, content) }
        return "交割单 CSV 已生成，请在浏览器下载记录中查看"
    }

    actual fun finishLoadingOverlay() {
        runCatching { finishLoadingJs() }
    }
}
