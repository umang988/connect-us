import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// Optional: build a second copy that can sit next to the first on one phone (for testing):
//   gradlew assembleDebug -PappIdSuffix=.two
val appIdSuffix = (findProperty("appIdSuffix") as String?) ?: ""

android {
    namespace = "com.connectus.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.connectus.app$appIdSuffix"
        minSdk = 26
        targetSdk = 36
        versionCode = 4
        versionName = "1.3.0"
        resValue("string", "app_name", if (appIdSuffix.isEmpty()) "Connect Us" else "Connect Us $appIdSuffix")
        // Settings › About › updates installs the published com.connectus.app APK. A side-by-side test copy must
        // not offer it: the installer would replace the real app instead of updating the copy.
        buildConfigField("boolean", "SELF_UPDATE", appIdSuffix.isEmpty().toString())
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Personal sideloaded app: sign release with the local debug key so it installs directly.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.12.2")
    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-process:2.10.0")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.biometric:biometric:1.1.0")
    // Full emoji picker for reactions (categories, recents, skin tones)
    implementation("androidx.emoji2:emoji2-emojipicker:1.7.0")

    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("io.coil-kt.coil3:coil-compose:3.3.0")

    // WebRTC (peer-to-peer audio, video and data channels)
    implementation("io.getstream:stream-webrtc-android:1.3.10")
    // MQTT client: only used as an encrypted "doorbell" to find the other phone
    implementation("org.eclipse.paho:org.eclipse.paho.client.mqttv3:1.2.5")
    // QR code pairing
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")

    testImplementation("junit:junit:4.13.2")
    // The real org.json for unit tests (android.jar only has stubs): reading GitHub's release JSON.
    testImplementation("org.json:json:20250517")
}
