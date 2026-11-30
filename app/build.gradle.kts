plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Names the build outputs after the app rather than after the module, so the artefact that
// leaves this project is KnowYourNote-debug.apk and not app-debug.apk. Renaming it by hand
// after each build is how the wrong binary ends up attached to an email.
base {
    archivesName = "KnowYourNote"
}

android {
    namespace = "com.noteadjudicator"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.noteadjudicator.ml"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.2.0-ml"
    }

    // 23 MB of the 62 MB APK was x86 and x86_64 native libraries, which exist for emulators and
    // can never execute on a phone at a counter. Nearly all of that weight is the OCR engine's
    // native code, shipped four times over.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }

    buildTypes {
        release {
            // Shrinking was configured but never switched on: proguardFiles was set while
            // isMinifyEnabled stayed false, so a release build shipped every unused class. The
            // dex went from 43.5 MB to 3.1 MB when this was turned on, and the whole flow was
            // then exercised on a device — launch, camera, ML Kit text recognition, measurement,
            // the result screen, and writing a report through FileProvider — with no shrinker
            // failure. ML Kit is the part that would break first and it does not.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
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

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    debugImplementation(libs.androidx.ui.tooling)

    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    // On-device text recognition, bundled so it works offline. Used only to read the denomination
    // printed on the note and cross-check it against what the operator selected.
    implementation(libs.mlkit.text.recognition)


    // Optional: drop a trained model at app/src/main/assets/note_denomination.tflite and
    // uncomment to switch DenominationClassifier over to TensorFlow Lite. See README.
    // implementation("org.tensorflow:tensorflow-lite:2.16.1")
    // implementation("org.tensorflow:tensorflow-lite-support:0.4.4")
}
