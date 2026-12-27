import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// Phones by default. -Pabi=armeabi-v7a for older car units, -Pabi=x86_64 for emulators, -Pabi=any for one that runs everywhere.
val abis = providers.gradleProperty("abi").getOrElse("arm64-v8a").let { if (it == "any") listOf("arm64-v8a", "armeabi-v7a", "x86_64") else listOf(it) }

android {
    namespace = "app.tubenest"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "app.tubenest"
        minSdk = 26
        targetSdk = 36
        versionCode = 30
        versionName = "1.27.0"
        ndk { abiFilters += abis }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val key = rootProject.file("keystore/keystore.properties")
    if (key.exists()) signingConfigs.create("release") {
        val p = Properties().apply { key.inputStream().use { load(it) } }
        storeFile = rootProject.file(p.getProperty("storeFile"))
        storePassword = p.getProperty("storePassword")
        keyAlias = p.getProperty("keyAlias")
        keyPassword = p.getProperty("keyPassword")
    }

    buildTypes {
        debug { applicationIdSuffix = ".debug" } // installs beside the real app, which tests would otherwise remove
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") // unsigned without the keystore folder
        }
        // As fast as the real one, but in the place of the test app. For trying things on a phone that has the real one.
        create("trial") {
            initWith(getByName("release"))
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    // Each APK carries only its own CPU's engine (assets can't be split by CPU, so each is a build of its own).
    sourceSets.getByName("main").assets.directories += abis.map { "engine/$it" }
    androidResources { noCompress += "xz" }

    // The engine runs its bundled binaries from the native library folder.
    packaging {
        resources.excludes += "/META-INF/**/LICENSE*"
        jniLibs {
            useLegacyPackaging = true
            // Replaced by the much smaller packs in app/engine, see tools/pack-engine.py.
            excludes += listOf("**/libffmpeg.zip.so", "**/libpython.zip.so")
        }
    }

    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.window:window:1.5.0")
    implementation("androidx.webkit:webkit:1.18.0")
    implementation("androidx.datastore:datastore-preferences:1.3.0")
    implementation("androidx.room:room-runtime:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("androidx.media3:media3-common:1.11.2")
    implementation("androidx.media3:media3-exoplayer:1.11.2")
    implementation("androidx.media3:media3-session:1.11.2")
    implementation("androidx.media3:media3-ui:1.11.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.10.2")
    implementation("io.coil-kt.coil3:coil-compose:3.7.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.7.0")
    implementation("io.github.junkfood02.youtubedl-android:library:0.18.1")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:0.18.1")
    implementation("io.github.junkfood02.youtubedl-android:common:0.18.1")

    implementation("org.tukaani:xz:1.10")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}

// ReleaseTest reads them, and Gradle would not run it again when only they changed.
tasks.withType<Test>().configureEach { inputs.files(rootProject.file("README.md"), rootProject.file("CHANGELOG.md")).withPathSensitivity(PathSensitivity.RELATIVE) }
