rootProject.name = "MingLanPro"

include(":androidApp")

pluginManagement {
    repositories {
        maven("https://repo1.maven.org/maven2")
        mavenCentral()
        gradlePluginPortal()
        maven("https://dl.google.com/dl/android/maven2")
    }
}

dependencyResolutionManagement {
    repositories {
        maven("https://repo1.maven.org/maven2")
        mavenCentral()
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        maven("https://dl.google.com/dl/android/maven2")
    }
}
