plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.luma.music"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.binnyrose.shirplayer"
        minSdk = 26
        targetSdk = 37
        // Version: change appVersion by hand for a new batch of features. Every GitHub build adds its own build
        // number (the workflow run number), so each build is a newer version and the app's updater offers it.
        val appVersion = "0.6.2"
        val buildNumber = System.getenv("BUILD_NUMBER")?.toIntOrNull()
        versionCode = buildNumber ?: 9
        versionName = if (buildNumber != null) "$appVersion.$buildNumber" else appVersion
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Native code: the music-quality speed/pitch processor (app/src/main/cpp)
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    // The permanent release key: signing/release.p12, unlocked by the SIGNING_PASSWORD secret (see .github/workflows/build.yml). Every release must be
    // signed with the same key, or Android refuses to install it over the old version (in-app updates need this).
    val releaseKeystore = System.getenv("SIGNING_KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.exists() }
    signingConfigs {
        if (releaseKeystore != null) create("release") {
            storeFile = releaseKeystore
            storePassword = System.getenv("SIGNING_STORE_PASSWORD")
            keyAlias = System.getenv("SIGNING_KEY_ALIAS")
            keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
        }
    }

    buildTypes {
        // Test builds use the same permanent key too, so any build installs over any other without uninstalling
        debug { if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release") }
        release {
            // R8 makes Compose much faster than the debug build (no debug checks, optimised library code).
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // The permanent release key when it's available; otherwise the debug key (test builds only)
            signingConfig = if (releaseKeystore != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    packaging {
        resources { excludes += setOf("META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/*.kotlin_module") }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.activity.compose)
    // Installs the Compose libraries' startup/scroll profiles on sideloaded APKs, so code is pre-compiled
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.common)
    // FFmpeg audio decoders (WMA, APE, ALAC, DSF, ...) as fallback when the phone has no decoder
    implementation(libs.media3.ffmpeg)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.palette.ktx)
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.work.runtime.ktx)
    // Tag reading/writing (LGPL-2.1, used unmodified as a library)
    implementation(libs.jaudiotagger)

    testImplementation(libs.junit)
}
