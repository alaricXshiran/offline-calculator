// Build settings for the app module
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Where the signing key is. The "Release APK" GitHub workflow sets this from the repo's secrets.
// On your computer it's empty, so release builds there stay unsigned (debug builds are unaffected).
val releaseKeystore: String? = System.getenv("SIGNING_KEYSTORE_PATH")

android {
    namespace = "com.alaricshiran.calculator"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.alaricshiran.calculator" // can't change after publishing
        minSdk = 24        // Android 7.0 and newer
        targetSdk = 36     // Android 16, the newest version
        versionCode = 2
        versionName = "0.2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // The release signing key — only set up when the workflow provides it
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Sign with the release key when there is one, so phones can install the APK
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
            // R8 removes unused code and resources, so the app people install is small
            isMinifyEnabled = true
            isShrinkResources = true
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
        buildConfig = true // lets the About screen show the version number
    }
}

dependencies {
    // Core Android + Compose
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)

    // Saves settings and the unfinished calculation on the phone
    implementation(libs.androidx.datastore.preferences)

    // Unit tests for the math engine (run on your computer, no phone needed)
    testImplementation(libs.junit)

    // UI tests that run on a phone (none written yet)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)

    // Debug-only tools for Compose previews
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)

    // LeakCanary: watches the debug app and shows a notification if anything leaks memory.
    // Debug builds only — it is never included in the release app people install.
    debugImplementation(libs.leakcanary)
}
