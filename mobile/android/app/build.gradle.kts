import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Lokale, NICHT eingecheckte Einstellungen (siehe docs/mobile/SETUP.md):
//   local.properties    -> sa.apiBaseUrl, sa.firebase.* (Push)
//   keystore.properties -> Signatur für Google Play (Upload-Key)
fun loadProps(name: String): Properties = Properties().apply {
    val f = rootProject.file(name)
    if (f.exists()) f.inputStream().use { load(it) }
}
val local = loadProps("local.properties")
val keystore = loadProps("keystore.properties")
fun cfg(key: String, default: String = ""): String =
    (local.getProperty(key) ?: System.getenv(key.uppercase().replace('.', '_')) ?: default).trim()
fun quoted(v: String) = "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "de.salonapp.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "de.salonapp.app"
        minSdk = 26          // Android 8.0 – deckt praktisch alle aktiven Geräte ab
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Sprachen: Deutsch (Standard). Weitere (z.B. "en", "ar") hier und als values-xx/strings.xml ergänzen.
        resourceConfigurations += listOf("de")

        buildConfigField("String", "API_BASE_URL", quoted(cfg("sa.apiBaseUrl", "https://example.com/app-api.php")))
        // Firebase (nur für Push). Leer = App funktioniert ohne Push.
        buildConfigField("String", "FIREBASE_PROJECT_ID", quoted(cfg("sa.firebase.projectId")))
        buildConfigField("String", "FIREBASE_APP_ID", quoted(cfg("sa.firebase.appId")))
        buildConfigField("String", "FIREBASE_API_KEY", quoted(cfg("sa.firebase.apiKey")))
        buildConfigField("String", "FIREBASE_SENDER_ID", quoted(cfg("sa.firebase.senderId")))
    }

    signingConfigs {
        if (keystore.getProperty("storeFile") != null) {
            create("upload") {
                storeFile = rootProject.file(keystore.getProperty("storeFile"))
                storePassword = keystore.getProperty("storePassword")
                keyAlias = keystore.getProperty("keyAlias")
                keyPassword = keystore.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("upload")?.let { signingConfig = it }
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-messaging")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}
