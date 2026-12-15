import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.karol.blackoverlay"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.karol.blackoverlay"
        minSdk = 34
        targetSdk = 36
        versionCode = 5
        versionName = "1.5"
    }

    // Release signing: keystore.properties (git-ignored) or environment variables
    // KEYSTORE_PATH, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD. Without them the release
    // build is signed with the debug key (fine for local testing, rejected by Google Play).
    val keys = Properties().apply {
        rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
    }
    fun key(name: String): String? = keys.getProperty(name) ?: System.getenv(name)

    signingConfigs {
        create("release") {
            key("KEYSTORE_PATH")?.let { storeFile = file(it) }
            storePassword = key("KEYSTORE_PASSWORD")
            keyAlias = key("KEY_ALIAS")
            keyPassword = key("KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName(if (key("KEYSTORE_PATH") != null) "release" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
