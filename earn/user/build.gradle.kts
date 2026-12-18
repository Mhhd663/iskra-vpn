import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val cfg = Properties().apply { rootProject.file("config.properties").inputStream().use { load(it) } }
fun p(k: String) = cfg.getProperty(k, "").trim()

android {
    namespace = "com.iskra.earn"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.iskra.earn"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        buildConfigField("String", "FB_PROJECT", "\"${p("firebase.projectId")}\"")
        buildConfigField("String", "FB_API_KEY", "\"${p("firebase.apiKey")}\"")
        buildConfigField("String", "FB_APP_ID", "\"${p("firebase.appId.user")}\"")
        buildConfigField("String", "STARTIO_ID", "\"${p("startio.appId")}\"")
        buildConfigField("boolean", "TEST_ADS", if (p("startio.testAds") == "false") "false" else "true")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation(platform("com.google.firebase:firebase-bom:34.14.1"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    implementation("com.startapp:inapp-sdk:5.+")
}
