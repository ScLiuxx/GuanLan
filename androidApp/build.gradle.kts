plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.minglan"
    compileSdk = 37
    compileSdkMinor = 2
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.minglan"
        minSdk = 33
        targetSdk = 37
        versionCode = 8
        versionName = "1.6.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/AL2.0",
                "META-INF/LGPL2.1",
                "META-INF/DEPENDENCIES",
            )
        }
    }
}

dependencies {
    implementation(project(":"))
    implementation("top.yukonga.miuix.kmp:miuix-ui:0.9.5-rc07")
    implementation("org.jetbrains.compose.ui:ui-android:1.13.0")
    implementation("org.jetbrains.compose.runtime:runtime-android:1.13.0")
    implementation("org.jetbrains.compose.foundation:foundation-android:1.13.0")
    implementation("androidx.activity:activity-compose:1.13.1")
}
