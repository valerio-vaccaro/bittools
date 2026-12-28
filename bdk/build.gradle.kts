plugins { id("com.android.library") }

// BDK 3.2.1 built for API 21. src/main holds the official Kotlin bindings of that release and
// native libraries made by scripts/build-bdk.sh, which explains why the official AAR is not used.
android {
    namespace = "org.bitcoindevkit"
    compileSdk = 36
    defaultConfig {
        minSdk = 21
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    // The bindings use java.lang.ref.Cleaner only after checking that it exists.
    lint { disable += "NewApi" }
}

kotlin { compilerOptions { suppressWarnings = true } }

dependencies {
    api("net.java.dev.jna:jna:5.19.1@aar")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.1")
}
