plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
    id("com.google.firebase.crashlytics")
}

android {
    namespace = "com.dava.mrzkit.example"
    compileSdk = 37

    defaultConfig {
        // Change this to the package name your serial was issued for.
        applicationId = "com.dava.mrzkit.example"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("com.dava:mrzkit:0.9.0")

    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")

    // Crash reporting of this example app, configured by app/google-services.json
    // for the package name com.dava.mrzkit.example. MRZKit does not contain or need
    // Firebase: if you change applicationId, replace that file with one from your
    // own Firebase project, or remove these lines and the two Firebase plugins.
    implementation(platform("com.google.firebase:firebase-bom:35.2.0"))
    implementation("com.google.firebase:firebase-crashlytics")

    // The camera screen of this example; MRZKit itself does not need CameraX.
    implementation("androidx.camera:camera-camera2:1.7.0")
    implementation("androidx.camera:camera-lifecycle:1.7.0")
    implementation("androidx.camera:camera-view:1.7.0")
}
