import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("kotlin-parcelize")
    id("kotlin-kapt")
}

// Load environment variables from local.properties (gitignored), then system env, then .env (gitignored).
val envProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
    rootProject.file(".env").takeIf { it.exists() }?.forEachLine { line ->
        val trimmed = line.trim()
        if (trimmed.isNotEmpty() && !trimmed.startsWith("#") && trimmed.contains("=")) {
            val (k, v) = trimmed.split("=", limit = 2)
            if (getProperty(k.trim()) == null) setProperty(k.trim(), v.trim().trim('"'))
        }
    }
}

fun env(key: String, default: String = ""): String =
    System.getenv(key) ?: envProps.getProperty(key) ?: default

android {
    namespace = "com.example.safeline"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.safeline"
        minSdk = 28
        targetSdk = 33
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "AUTH_BASE_URL", "\"${env("AUTH_BASE_URL")}\"")
        buildConfigField("String", "WEBSOCKET_URL", "\"${env("WEBSOCKET_URL")}\"")
        buildConfigField("String", "WEBSOCKET_PRIVATE_CHANNEL", "\"${env("WEBSOCKET_PRIVATE_CHANNEL")}\"")
        buildConfigField("String", "WEBSOCKET_EVENT_NAME", "\"${env("WEBSOCKET_EVENT_NAME")}\"")
        buildConfigField("String", "ENCRYPTION_KEY", "\"${env("ENCRYPTION_KEY")}\"")

    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
}

dependencies {

    implementation("androidx.core:core-ktx:1.9.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.annotation:annotation:1.6.0")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.6.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.6.2")
    implementation("androidx.legacy:legacy-support-v4:1.0.0")
    implementation("androidx.recyclerview:recyclerview:1.3.0")
    implementation("com.google.android.material:material:1.0.0")
    implementation("de.hdodenhof:circleimageview:3.1.0")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.6.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.6.0")
    kapt("androidx.room:room-compiler:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    implementation("androidx.work:work-runtime-ktx:2.9.0")

    implementation("com.squareup.okhttp3:okhttp:4.9.0")
    implementation("com.squareup.okhttp3:okhttp-urlconnection:4.9.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.9.0")

    // API
    implementation("com.squareup.retrofit2:retrofit:2.9.0")
    implementation("com.squareup.retrofit2:converter-gson:2.9.0")

    // WebSocket
    implementation("com.github.MrBin99:LaravelEchoAndroid:1.0.4")
    implementation("com.google.code.gson:gson:2.8.6")

    implementation("org.jetbrains.kotlin:kotlin-reflect:1.5.31")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}
