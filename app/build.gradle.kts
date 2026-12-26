plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.gitlab.arturbosch.detekt") version "1.23.8"
    id("org.jlleitschuh.gradle.ktlint") version "12.2.0"
    id("app.cash.paparazzi") version "1.3.5"
}

// Quality gates start report-only: existing code gets a baseline pass
// before these are allowed to fail CI.
detekt {
    ignoreFailures = true
    buildUponDefaultConfig = true
}
ktlint {
    ignoreFailures.set(true)
    android.set(true)
}

android {
    namespace = "com.markas.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.markas.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 47
        versionName = "0.5.41"

        // Team backend (Supabase). The publishable key is public client
        // configuration designed to ship in the app, with row level security
        // protecting every table. Env vars override both values at build time.
        // Never put a service_role or secret key here.
        val supabaseUrl = System.getenv("SUPABASE_URL")?.takeIf { it.isNotBlank() }
            ?: "https://wwsrdagtqiqqwfbyhyxp.supabase.co"
        val supabasePublishableKey = System.getenv("SUPABASE_PUBLISHABLE_KEY")
            ?.takeIf { it.isNotBlank() }
            ?: "sb_publishable_COjI4s5FwXFcMtscow6cSQ_PATjqxiJ"
        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField(
            "String",
            "SUPABASE_PUBLISHABLE_KEY",
            "\"$supabasePublishableKey\""
        )
    }

    // 32-bit (armeabi-v7a) and 64-bit (arm64-v8a) split APKs, plus universal.
    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a")
            isUniversalApk = true
        }
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("MARKAS_KEYSTORE_PATH")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("MARKAS_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("MARKAS_KEY_ALIAS") ?: "markas"
                keyPassword = System.getenv("MARKAS_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            if (!System.getenv("MARKAS_KEYSTORE_PATH").isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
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
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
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

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    // Explicit: Flow/suspend APIs used by the DataStore layer.
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    // WebSocket transport for Supabase Realtime chat.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    // Debug-only memory leak detection; never ships in release.
    debugImplementation("com.squareup.leakcanary:leakcanary-android:2.14")
    testImplementation("junit:junit:4.13.2")
}
