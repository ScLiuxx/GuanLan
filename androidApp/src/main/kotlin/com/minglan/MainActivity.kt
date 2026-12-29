package com.minglan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.minglan.platform.initAndroidPlatform

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initAndroidPlatform(applicationContext)
        enableEdgeToEdge()
        setContent {
            MingLanApp()
        }
    }
}
