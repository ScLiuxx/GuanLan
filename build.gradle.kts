plugins {
    kotlin("multiplatform") version "2.5.0"
    id("org.jetbrains.compose") version "1.13.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
    kotlin("plugin.serialization") version "2.5.0"
}

group = "com.minglan"
version = "1.0.0"

kotlin {
    wasmJs {
        outputModuleName = "composeApp"
        browser {
            commonWebpackConfig {
                outputFileName = "composeApp.js"
            }
        }
        binaries.executable()
    }

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        commonMain.dependencies {
            implementation("org.jetbrains.compose.runtime:runtime:1.13.0")
            implementation("org.jetbrains.compose.foundation:foundation:1.13.0")
            implementation("org.jetbrains.compose.ui:ui:1.13.0")

            val miuixVersion = "0.9.5-rc07"
            implementation("top.yukonga.miuix.kmp:miuix-ui:$miuixVersion")
            implementation("top.yukonga.miuix.kmp:miuix-preference:$miuixVersion")
            implementation("top.yukonga.miuix.kmp:miuix-glass:$miuixVersion")
            implementation("top.yukonga.miuix.kmp:miuix-blur:$miuixVersion")
            implementation("top.yukonga.miuix.kmp:miuix-squircle:$miuixVersion")
            implementation("top.yukonga.miuix.kmp:miuix-icons-symbol:$miuixVersion")
            implementation("top.yukonga.miuix.kmp:miuix-material:$miuixVersion")

            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
        }
    }
}
