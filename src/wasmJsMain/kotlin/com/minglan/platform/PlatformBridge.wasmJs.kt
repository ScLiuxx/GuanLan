package com.minglan.platform

import kotlinx.browser.localStorage
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """
    function httpGetTextBridge(url, gbk, timeoutMs, onOk, onErr) {
        try {
            var sig = (typeof AbortSignal !== 'undefined' && AbortSignal.timeout) ? AbortSignal.timeout(timeoutMs) : undefined;
            fetch(url, { credentials: 'omit', signal: sig })
                .then(function(r) {
                    if (!r.ok) { onErr('http ' + r.status); return null; }
                    return r.arrayBuffer();
                })
                .then(function(buf) {
                    if (buf === null) return;
                    try {
                        var dec = new TextDecoder(gbk ? 'gbk' : 'utf-8');
                        onOk(dec.decode(new Uint8Array(buf)));
                    } catch (e) { onErr(String(e)); }
                })
                .catch(function(e) { onErr(String(e)); });
        } catch (e) { onErr(String(e)); }
    }
    """
)
private external fun httpGetTextBridge(
    url: String,
    gbk: Boolean,
    timeoutMs: Int,
    onOk: (String) -> Unit,
    onErr: (String) -> Unit,
)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """
    function localClockLabelBridge() {
        var d = new Date();
        var p = function(n) { return (n < 10 ? '0' : '') + n; };
        return p(d.getHours()) + ':' + p(d.getMinutes()) + ':' + p(d.getSeconds());
    }
    """
)
private external fun localClockLabelBridge(): String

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
        try {
            localStorage.setItem(key, value)
        } catch (_: Throwable) {
        }
    }

    actual fun loadLocal(key: String): String? = runCatching {
        localStorage.getItem(key)
    }.getOrNull()

    actual fun downloadTextFile(fileName: String, content: String): String {
        try {
            downloadTextJs(fileName, content)
        } catch (_: Throwable) {
        }
        return "交割单 CSV 已生成，请在浏览器下载记录中查看"
    }

    actual fun finishLoadingOverlay() {
        try {
            finishLoadingJs()
        } catch (_: Throwable) {
        }
    }

    @OptIn(ExperimentalWasmJsInterop::class)
    actual suspend fun httpGetString(url: String, gbk: Boolean, timeoutMs: Int): String? = suspendCancellableCoroutine { cont ->
        try {
            httpGetTextBridge(
                url,
                gbk,
                timeoutMs,
                { ok -> if (cont.isActive) cont.resume(ok) },
                { _ -> if (cont.isActive) cont.resume(null) },
            )
        } catch (_: Throwable) {
            if (cont.isActive) cont.resume(null)
        }
    }

    actual fun currentTimeLabel(): String = runCatching { localClockLabelBridge() }.getOrDefault("--:--:--")
}
