import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "io.github.mattstaib.kartenscanner"
    compileSdk = 36

    defaultConfig {
        // The Google Play ID. It can never change once the app is published.
        applicationId = "ch.cardscan.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.1"
        // The camera-free self-test (intent extra "testImage") loads a picture from any URL,
        // so it stays out of the store build.
        buildConfigField("boolean", "TEST_HOOKS", "true")
    }

    signingConfigs {
        // Upload key for Google Play, kept outside the repository. Google re-signs the app
        // with its own app signing key ("Play App Signing").
        val uploadStore = localProperties.getProperty("karten.upload.storeFile")
        if (uploadStore != null) {
            create("upload") {
                storeFile = file(uploadStore)
                storePassword = localProperties.getProperty("karten.upload.password")
                keyAlias = "upload"
                keyPassword = localProperties.getProperty("karten.upload.password")
            }
        }
    }

    buildTypes {
        release {
            // The store build (./gradlew bundleRelease). No shrinking: keeps ML Kit and
            // serialization simple. Without the upload key the bundle stays unsigned.
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("upload")
            buildConfigField("boolean", "TEST_HOOKS", "false")
        }
        create("home") {
            // Sideloaded onto our own phones (./gradlew assembleHome): same code as the store
            // build, signed with the local debug key.
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            buildConfigField("boolean", "TEST_HOOKS", "true")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

androidComponents {
    // A home build can keep its own app ID (and so the data already installed under it) by
    // setting karten.applicationId in the untracked local.properties. The store build never does.
    onVariants(selector().withBuildType("home")) { variant ->
        localProperties.getProperty("karten.applicationId")?.let { variant.applicationId.set(it) }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.05.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")

    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    implementation("com.google.mlkit:text-recognition:16.0.1")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation("junit:junit:4.13.2")
}
