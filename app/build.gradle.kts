import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    id("com.google.gms.google-services")
    id("com.google.firebase.crashlytics")
}

android {
    namespace = "com.ai.kiss.videomz.generator"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.ai.kiss.videomz.generator"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // AdMob application id (Google test id). Put the real one before release.
        manifestPlaceholders["app_id"] = "ca-app-pub-3940256099942544~3347511713"
        buildConfigField("String", "ERAIN_STUDIO_VERSION", "\"2.1\"")
        buildConfigField("String", "PLAY_SERVICES_ADS_VERSION", "\"24.7.0\"")
        buildConfigField("String", "GDPR_MODULE_VERSION", "\"2.0.2\"")
    }


    flavorDimensions += "env"
    productFlavors {
        create("prod") {
            dimension = "env"
        }
        create("qa") {
            dimension = "env"
            versionNameSuffix = "-qa"
            // The ads profile is read from the Remote Config parameter "Authenticator_<versionCode>": QA reads Authenticator_0
            versionCode = 0
        }
    }

    val keystoreFile = rootProject.file("keystore.properties")
    val keystoreProps = Properties()
    if (keystoreFile.exists()) keystoreFile.inputStream().use { keystoreProps.load(it) }

    signingConfigs {
        if (keystoreFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            if (keystoreFile.exists()) signingConfig = signingConfigs.getByName("release")
            // R8 for the WHOLE app (code shrinking + obfuscation + optimization) and unused resources removed.
            // Rules: app/proguard-rules.pro. Keep app/build/outputs/mapping/release/mapping.txt for every release (Crashlytics de-obfuscation).
            optimization {
                enable = true
                keepRules {
                    files.add(getDefaultProguardFile("proguard-android-optimize.txt"))
                    files.add(file("proguard-rules.pro"))
                }
            }
            isShrinkResources = true
            isDebuggable = false
            isJniDebuggable = false
            isPseudoLocalesEnabled = false

            // Size: ship only the CPU types real phones use (ad-SDK native libs are the bulk of the APK).
            // The AAB is split per ABI by Play anyway; this mainly shrinks the release APK.
            ndk {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            }
            // Size: keep only the languages the app ships (values-* folders); drops ad-SDK strings for other languages.
            androidResources {
                localeFilters += listOf(
                    "en", "en-rGB", "af", "de", "el", "es", "fil", "fr", "hi", "id",
                    "it", "ja", "ko", "nl", "pt-rBR", "pt-rPT", "ru", "th", "tr", "zh"
                )
            }
        }
    }

    buildFeatures{
        viewBinding = true
        buildConfig = true
    }

    packaging {
        // native libs of the ad SDKs stay compressed inside the APK (smaller file)
        jniLibs { useLegacyPackaging = true }
        resources {
            excludes += setOf("META-INF/*.version", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/DEPENDENCIES", "META-INF/AL2.0", "META-INF/LGPL2.1", "DebugProbesKt.bin")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xskip-metadata-version-check")
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    implementation(libs.androidx.billing)
    implementation(libs.mlkit.face.detection)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)

    //firbase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)

    // Ads (same stack as the Authenticator app)
    implementation("com.github.trongluan99:ERain-Studio:2.1")
    implementation("com.github.Infinity-Technologies-Global:DevConfig:1.0.7-partner")
    implementation("com.github.Infinity-Technologies-Global:Module-Update-GDPR:2.0.2")
    implementation("com.google.android.gms:play-services-ads:25.5.0")
    implementation("com.android.installreferrer:installreferrer:2.2")
    implementation("com.facebook.shimmer:shimmer:0.5.0")
    // Ad mediation adapters
    implementation("com.google.ads.mediation:facebook:6.22.1.0")
    implementation("com.google.ads.mediation:vungle:7.8.1.0") // Liftoff Monetize (Vungle)
    implementation("com.google.ads.mediation:pangle:8.5.0.2.0") // Pangle
    implementation("com.google.ads.mediation:inmobi:11.6.0.0") // InMobi
    implementation("com.google.ads.mediation:unity:4.19.0.1")
    implementation("com.facebook.android:facebook-android-sdk:18.2.3")
    implementation("androidx.multidex:multidex:2.0.1")
    implementation("com.google.firebase:firebase-config")
    implementation("com.google.firebase:firebase-messaging")
    implementation("androidx.lifecycle:lifecycle-process:2.9.0")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.9.0")
    // WorkManager 2.7.0 (pulled in by the ad SDKs) uses Room 2.2.5, which crashes on the newer SQLite that other libraries bring in
    // (Unable to get provider InitializationProvider -> Failed to create WorkDatabase). Pin a WorkManager that uses a matching Room.
    implementation("androidx.work:work-runtime-ktx:2.10.0")
}

