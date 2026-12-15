import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Set by the GitHub workflow (.github/workflows/release.yml) for each release:
// the version number goes up with every push, and the APK is signed with the
// key stored in the repository's secrets. On your laptop neither is set.
val ciVersionCode: Int? = System.getenv("VERSION_CODE")?.toIntOrNull()
val ciStoreFile: String? = System.getenv("SIGNING_STORE_FILE")

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.example.smartvehicledashboard"
    compileSdk = 35

    defaultConfig {
        // Same id as before, so it installs over the old Drive Pulse app
        applicationId = "com.example.smartvehicledashboard"
        minSdk = 24
        targetSdk = 35
        versionCode = ciVersionCode ?: 2
        versionName = if (ciVersionCode != null) "2.0.$ciVersionCode" else "2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (ciStoreFile != null) {
            create("release") {
                storeFile = file(ciStoreFile)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            if (ciStoreFile != null) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true  // BuildConfig.VERSION_CODE, for the update check
    }

    testOptions {
        // android.* calls in plain unit tests return defaults instead of failing
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // AndroidX and Jetpack Compose
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.kotlinx.coroutines.android)

    // Network: the vehicle server, place search (Photon) and routing (OSRM)
    implementation(libs.okhttp)

    // Navigation: OpenStreetMap map view and the phone's GPS
    implementation(libs.osmdroid)
    implementation(libs.play.services.location)

    // Unit tests on the computer (org.json: Android's copy only works on a phone)
    testImplementation(libs.junit)
    testImplementation(libs.org.json)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
