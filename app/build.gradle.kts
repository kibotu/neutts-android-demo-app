plugins {
    id("com.android.application")
    // Compose compiler plugin; brings Kotlin (built-in Kotlin, no kotlin-android plugin).
    id("org.jetbrains.kotlin.plugin.compose")
    // Bundle size analysis: ./gradlew :app:analyzeReleaseBundle
    id("net.kibotu.ruler") version "4.9.0"
}

android {
    namespace = "com.example.neuttsdemo"
    compileSdk = 37
    // Compose 1.13 (BOM 2026.12.00) requires compiling against API 37.1 or later.
    // Must follow compileSdk: assigning compileSdk resets compileSdkMinor.
    compileSdkMinor = 1
    ndkVersion = "28.2.13676358"

    defaultConfig {
        applicationId = "com.example.neuttsdemo"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        ndk { abiFilters += "arm64-v8a" }
    }

    buildFeatures {
        prefab = true       // consume the NeuTTS AAR's native library
        compose = true
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.31.1"
        }
    }

    compileOptions {
        // Built-in Kotlin defaults jvmTarget to targetCompatibility.
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    signingConfigs {
        create("demo") {
            // Demo identity checked into the repo: this app is for sideloading, not a store.
            storeFile = rootProject.file("keystore/neutts-demo.jks")
            storePassword = "neuttsdemo"
            keyAlias = "neutts-demo"
            keyPassword = "neuttsdemo"
        }
    }

    buildTypes {
        release {
            isShrinkResources = true
            isMinifyEnabled = true
            signingConfig = signingConfigs.getByName("demo")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    bundle {
        density {
            enableSplit = true
        }
        abi {
            enableSplit = true
        }
        language {
            enableSplit = false
        }
    }
}

// Ruler splits the bundle for the device we actually ship to (Pixel 10).
ruler {
    abi.set("arm64-v8a")
    locale.set("en")
    screenDensity.set(480)
    sdkVersion.set(37)
}

tasks.configureEach {
    if (name == "bundleRelease") {
        finalizedBy("analyzeReleaseBundle")
    }

    if (name == "analyzeReleaseBundle") {
        dependsOn("bundleRelease")
    }
}

dependencies {
    // The NeuTTS Android library, built from source into app/libs.
    implementation(files("libs/neutts.aar"))

    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.core:core-ktx:1.20.0")
}