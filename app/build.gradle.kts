plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.michaelconaway.sideline"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        // The app's permanent ID on Google Play (it can never change after the first upload).
        applicationId = "com.michaelconaway.sideline"
        minSdk = 35
        targetSdk = 37
        // Raise versionCode by 1 for every upload to Google Play (it must always go up); versionName is what users see.
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // The Google Play upload key. Its location and password live in ~/.gradle/gradle.properties (outside the project), so they
    // never travel with the code. On a computer without them, release builds come out unsigned instead of failing.
    val uploadStoreFile = providers.gradleProperty("SIDELINE_UPLOAD_STORE_FILE").orNull
    if (uploadStoreFile != null) {
        signingConfigs {
            create("upload") {
                storeFile = file(uploadStoreFile)
                storePassword = providers.gradleProperty("SIDELINE_UPLOAD_STORE_PASSWORD").get()
                keyAlias = providers.gradleProperty("SIDELINE_UPLOAD_KEY_ALIAS").get()
                keyPassword = providers.gradleProperty("SIDELINE_UPLOAD_KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        debug {
            // The test build (with the simulated games) installs next to the Play Store version instead of replacing it.
            applicationIdSuffix = ".debug"
        }
        release {
            if (uploadStoreFile != null) signingConfig = signingConfigs.getByName("upload")
            // Shrink and optimize the whole app. (Limiting it to androidx/kotlin packages with packageScope crashed the
            // release build on launch: IllegalAccessError on a Kotlin class used from outside the optimized scope.)
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    // On-device Gemini Nano (ML Kit GenAI Prompt API) for announcer commentary; falls back to plain text-to-speech.
    implementation(libs.mlkit.genai.prompt)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}