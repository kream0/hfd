import java.time.Duration

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Waraqa (HFD until 3.0.0). The code is app.waraqa; the application id stays app.hfd, for ever: another
// id is another app to Android, without the learner's progress nor updates (smoke.yml's "upgrade").
// Release builds get their version from the tag (v1.2.3 -> versionCode 1002003); test builds
// from branch pushes are "0.dev.<run>" with a small versionCode, so any release updates them.
val runNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
val releaseVersionName = System.getenv("WARAQA_VERSION_NAME")?.takeIf { it.isNotBlank() }
val releaseVersionCode = System.getenv("WARAQA_VERSION_CODE")?.toIntOrNull()

// Where the in-app updater looks for new builds (the latest published release).
val updateRepo = System.getenv("GITHUB_REPOSITORY") ?: "kream0/waraqa"

// A private keystore can be supplied through env vars (see README / the CI workflow).
// Without one, builds are signed with the public dev key in /keystore so updates still
// install over each other.
val releaseKeystore = System.getenv("WARAQA_KEYSTORE")?.takeIf { it.isNotBlank() && file(it).exists() }

android {
    namespace = "app.waraqa"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.hfd"
        minSdk = 26
        targetSdk = 36
        versionCode = releaseVersionCode ?: runNumber
        versionName = releaseVersionName ?: "0.dev.$runNumber"
        buildConfigField("String", "UPDATE_REPO", "\"$updateRepo\"")

        // ARM phones, 64-bit and 32-bit: many cheaper ones (Redmi 9A, 9C, A3…) run a 32-bit Android
        // and refused an arm64-only APK ("App not installed"). There Recite reads with the CTC
        // model or Tilawa; whisper.cpp is built for 64 bits only (CMakeLists.txt).
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        externalNativeBuild {
            cmake {
                // Always optimised: a debug build of whisper.cpp is far too slow to use.
                // Shared C++ runtime: ggml is several libraries (its CPU builds are loaded at start).
                arguments += listOf("-DCMAKE_BUILD_TYPE=Release", "-DANDROID_STL=c++_shared")
                // QNN's headers for the NPU (build.yml fetches them; without them it is left out).
                System.getenv("QNN_INCLUDE")?.let { arguments += "-DWARAQA_QNN_INCLUDE=$it" }
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    signingConfigs {
        create("sideload") {
            if (releaseKeystore != null) {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("WARAQA_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("WARAQA_KEY_ALIAS")
                keyPassword = System.getenv("WARAQA_KEY_PASSWORD")
            } else {
                storeFile = rootProject.file("keystore/waraqa-dev.jks")
                storePassword = "hfd-dev"
                keyAlias = "hfd"
                keyPassword = "hfd-dev"
            }
        }
    }

    buildTypes {
        release {
            // R8 (shrinking and optimising, names kept: proguard-rules.pro), since 2.2.0: the APK
            // loses 7 MB and 22 of its 27 MB of code. smoke.yml runs it on an emulator next to a
            // build without (-Pwaraqa.minify=false): every screen, playing, both recognisers, the
            // updater. A release goes out only after that run passed on its code.
            isMinifyEnabled = providers.gradleProperty("waraqa.minify").orNull != "false"
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("sideload")
        }
        debug {
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.getByName("sideload")
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            // Unpacked on install: the NPU's own part of QNN (libQnnHtpV73Skel.so) is read from a
            // file by the DSP (npu.c, ADSP_LIBRARY_PATH).
            useLegacyPackaging = true
            // QNN for the Snapdragon 7 Gen 4's Hexagon (v73) only: not its on-phone compiler (the
            // encoder is compiled ahead of time), nor its GPU, DSP and other Hexagons' parts.
            excludes += setOf(
                "**/libQnnHtpPrepare.so", "**/libQnnGpu.so", "**/libQnnDsp*.so",
                "**/libQnnHtpV68*.so", "**/libQnnHtpV69*.so", "**/libQnnHtpV75*.so", "**/libQnnHtpV79*.so", "**/libQnnHtpV81*.so",
            )
        }
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
            )
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    testOptions {
        unitTests {
            // Robolectric screenshot tests (src/testDebug, run by .github/workflows/screenshots.yml)
            // need the app's resources and assets, and write their PNGs to build/screenshots (the
            // workflow makes the website's WebPs from them: tools/screenshots/normalise.py).
            isIncludeAndroidResources = true
            all {
                it.systemProperty("waraqa.screenshots", rootProject.file("build/screenshots").absolutePath)
                // Drawn as a GPU does (the glass is a blur): a software canvas has none.
                it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
                // A stalled test fails instead of holding the runner (the shots so far are kept).
                it.timeout.set(Duration.ofMinutes(8))
            }
        }
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.database)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.work.runtime)
    implementation(libs.profileinstaller)
    // QNN's runtime (Qualcomm, Maven Central): the encoder on the NPU. The same version as the
    // SDK that compiles it (npu.yml) and whose headers build.yml fetches.
    implementation(libs.qnn.runtime)
    // ONNX Runtime: the CTC recogniser's model (core/ctc). The version is pinned for a reason
    // (libs.versions.toml: newer ones phone home).
    implementation(libs.onnxruntime.android)
    // Tilawa (yazinsai/tilawa, MIT), a recogniser the reciter may choose (ReciteEngine.TILAWA). It
    // asks for ONNX Runtime 1.32, which phones home: ours (1.28) is kept, and every ONNX Runtime
    // call in its classes exists in 1.28 (checked with javap on both, 19 Dec).
    implementation(libs.tilawa.android) { exclude(group = "com.microsoft.onnxruntime") }

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.work.testing)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
