plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing comes from the environment; without it build.sh uses the debug key.
val keystorePath: String? = System.getenv("BITTOOLS_KEYSTORE")

android {
    namespace = "io.github.valerio_vaccaro.bittools"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.valerio_vaccaro.bittools"
        minSdk = 21         // Android 5.0
        targetSdk = 36
        versionCode = 1
        versionName = "0.0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (keystorePath != null) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("BITTOOLS_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("BITTOOLS_KEY_ALIAS")
                keyPassword = System.getenv("BITTOOLS_KEY_PASSWORD") ?: System.getenv("BITTOOLS_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystorePath != null) signingConfig = signingConfigs.getByName("release")
            else if (System.getenv("BITTOOLS_DEBUG_SIGN") != null) signingConfig = signingConfigs.getByName("debug")
        }
    }

    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true // JNA and hummingbird use Java 8 classes that Android 5 lacks
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    packaging.resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/LICENSE*", "META-INF/NOTICE*")
    dependenciesInfo { includeInApk = false; includeInBundle = false }

    lint {
        // These are what keep the app working on Android 5.
        error += setOf("NewApi", "InlinedApi")
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
}

dependencies {
    implementation(project(":bdk"))

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    // The last versions that run on API 21; newer ones need API 23.
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.compose.ui:ui:1.9.4")
    implementation("androidx.compose.foundation:foundation:1.9.4")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Camera scanner. ZXing 3.3.3 is the last release that runs on Android older than 7.
    implementation("com.journeyapps:zxing-android-embedded:4.3.0") { isTransitive = false }
    implementation("com.google.zxing:core") { version { strictly("3.3.3") } }
    // Animated QR codes (UR) for PSBTs.
    implementation("com.sparrowwallet:hummingbird:1.8.0")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
