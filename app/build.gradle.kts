import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val appVersionName = providers.gradleProperty("itqan.versionName").get()
val updateRepo = providers.gradleProperty("itqan.updateRepo").get()

/** 1.2.3 -> 10203. Every release must have a higher versionCode than the last, or Android refuses the update. */
fun versionCodeOf(name: String): Int {
    val parts = name.split('.').map { it.toInt() }
    require(parts.size == 3) { "itqan.versionName must look like 1.2.3, got $name" }
    return parts[0] * 10_000 + parts[1] * 100 + parts[2]
}

/**
 * Release signing. CI passes the keystore through environment variables (from repository secrets); a developer machine
 * can use a git-ignored keystore.properties at the project root instead. Without either, the release APK is unsigned.
 */
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(env: String, prop: String): String? = System.getenv(env)?.takeIf { it.isNotBlank() } ?: keystoreProps.getProperty(prop)

val releaseStoreFile = signingValue("ITQAN_KEYSTORE_FILE", "storeFile")

android {
    namespace = "com.hazem.itqan"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.hazem.itqan"
        minSdk = 26
        targetSdk = 35
        versionCode = versionCodeOf(appVersionName)
        versionName = appVersionName
        buildConfigField("String", "UPDATE_REPO", "\"$updateRepo\"")
        // Where a test build reads its release, its catalogue and its data from (-Pitqan.testFeed=https://...), in place of
        // the public channel. Empty, and so unused, in every build that is released: see the debug type below.
        buildConfigField("String", "TEST_FEED", "\"\"")
        // Phones only: the ONNX Runtime and Tilawa native libraries are large, and x86 is emulators. The speed test on an
        // emulator (-Pitqan.x86=true) adds x86_64; released builds never do.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            if (providers.gradleProperty("itqan.x86").orNull == "true") abiFilters += "x86_64"
        }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // Preview builds use this throwaway test key (public on purpose, password "android"), so each preview installs over
        // the previous one. It is not the release key and never signs a release.
        getByName("debug") {
            val preview = file("preview-debug.keystore")
            if (preview.exists()) {
                storeFile = preview
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = signingValue("ITQAN_KEYSTORE_PASSWORD", "storePassword")
                keyAlias = signingValue("ITQAN_KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("ITQAN_KEY_PASSWORD", "keyPassword")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            buildConfigField("String", "TEST_FEED", "\"${providers.gradleProperty("itqan.testFeed").orNull.orEmpty()}\"")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/LICENSE*", "/META-INF/NOTICE*")
        jniLibs.useLegacyPackaging = false
    }

    androidResources {
        // The Quran text is read as a stream; keep it uncompressed-friendly but allow compression of everything else.
        noCompress += listOf("onnx")
        // The riwayat Mushafs are out of the app for now (RiwayatData.IN_APP): their assets stay in the repository but not
        // in the APK. The first part is aapt's own default list; take the last three out when the riwayat come back.
        ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:.*:!CVS:!thumbs.db:!picasa.ini:!*~" +
            ":!riwayat_colours.tsv:!riwayat_unwritten.tsv:!shatibiyya_links.tsv"
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
        warningsAsErrors = false
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    // Tilawa: on-device Quran recitation tracking and mistake detection (MIT; models CC BY 4.0).
    implementation("dev.tilawa:tilawa-android:2.4.0")
    // Tilawa brings ONNX Runtime only at runtime; the harakat check calls it directly (same version).
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")

    implementation(platform("androidx.compose:compose-bom:2025.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("androidx.work:work-runtime-ktx:2.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // Prayer times (MIT, Batoul Apps): worked out on the phone, offline.
    implementation("com.batoulapps.adhan:adhan:1.2.1")

    // The permission for the reader's own Itqan folder in Google Drive (Google's Identity services); the calls to Drive are ours.
    implementation("com.google.android.gms:play-services-auth:21.3.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")

    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
