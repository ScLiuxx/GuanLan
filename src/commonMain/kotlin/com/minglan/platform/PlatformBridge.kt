package com.minglan.platform

expect object PlatformBridge {
    fun saveLocal(key: String, value: String)
    fun loadLocal(key: String): String?
    fun downloadTextFile(fileName: String, content: String): String
    fun finishLoadingOverlay()
}
