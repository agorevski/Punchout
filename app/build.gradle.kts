import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.agorevski.haymaker"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.agorevski.haymaker"
        // MediaPipe tasks-vision requires API 24+; 26 gives us adaptive icons + modern VibrationEffect.
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // MediaPipe ships large native libs per ABI; phones (arm64) + emulators (x86_64) only.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            // Minification is intentionally off (MediaPipe/JNI reflection + small app).
            // Signing is NOT configured in the repo. To sign a release build, create a keystore
            // locally (never commit it) and add a signingConfig that reads keystore.properties, e.g.:
            //   signingConfigs { create("release") { storeFile = file(props["storeFile"]!!) ... } }
            //   release { signingConfig = signingConfigs.getByName("release") }
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // TEST-ONLY variant: release code/optimisations signed with the local *debug* keystore so it can be
        // installed side by side with the debug app (`./gradlew :app:assembleReleaseDebugSigned`).
        // NOT for distribution. Separate applicationId => separate (empty) profiles on the device.
        create("releaseDebugSigned") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            applicationIdSuffix = ".releasetest"
            versionNameSuffix = "-release-debugsigned"
            isDebuggable = false
            isMinifyEnabled = (project.findProperty("haymaker.minify") as String?)?.toBoolean() ?: false
            isShrinkResources = isMinifyEnabled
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

    androidResources {
        // MediaPipe memory-maps the .task model; it must be stored uncompressed in the APK.
        noCompress += listOf("task", "tflite")
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES")
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

// Mode screens render plain mutable controllers (ArcadeFlow, drill/recognition controllers) and refresh them
// by bumping a state counter. Strong skipping (default since Kotlin 2.0.20) would skip children that receive
// the same controller instance and show stale UI (device QA: arcade stage/score not updating), so keep the
// classic stability-based skipping.
composeCompiler {
    featureFlags = setOf(org.jetbrains.kotlin.compose.compiler.gradle.ComposeFeatureFlag.StrongSkipping.disabled())
}

// Privacy: MediaPipe Tasks pulls in Google datatransport (Clearcut usage-stats logging: app id/version, task
// name, latency stats) and its Firebase encoders. Uploads were already impossible (no INTERNET permission),
// but events were still queued in a local SQLite DB. Drop the artifacts; the no-op shim in
// src/main/java/com/google/android/datatransport satisfies MediaPipe's RemoteLoggingClient linkage.
configurations.configureEach {
    exclude(group = "com.google.android.datatransport")
    exclude(group = "com.google.firebase", module = "firebase-encoders")
    exclude(group = "com.google.firebase", module = "firebase-encoders-json")
    exclude(group = "com.google.firebase", module = "firebase-encoders-proto")
}

dependencies {
    implementation(project(":motion"))
    implementation(project(":game"))
    implementation(project(":pixelart"))
    implementation(project(":audio"))

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)

    implementation(libs.mediapipe.tasks.vision)

    testImplementation(libs.junit)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.espresso)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
