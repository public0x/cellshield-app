plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
    id("com.google.dagger.hilt.android")
    id("org.jetbrains.kotlin.kapt")
}
android {
    namespace = "com.cellshield.app"
    compileSdk = 36 // <-- UPDATED
    defaultConfig {
        applicationId = "com.cellshield.app"
        minSdk = 29 // Changed from 26 to 28 for all libraries
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // --- THIS BLOCK IS UNCHANGED ---
    buildFeatures  {
        compose = true
        buildConfig = true
    }
    // --- END OF BLOCK ---
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.17" // Updated to match Kotlin 2.0.0
    }}
dependencies {
    // Core Android & Jetpack
    implementation (libs.androidx.core.ktx)
    implementation (libs.androidx.lifecycle.runtime.ktx)
    implementation (libs.androidx.activity.compose)
    implementation ("androidx.core:core-splashscreen:1.0.1")
    // Compose UI
    implementation (platform(libs.androidx.compose.bom))
    implementation (libs.androidx.ui)
    implementation (libs.androidx.ui.graphics)
    implementation (libs.androidx.ui.tooling.preview)
    implementation ("androidx.compose.material3:material3:1.2.1")
    implementation ("androidx.compose.material:material-icons-extended")
    implementation ("com.google.android.material:material:1.12.0")
    // Firebase
    implementation (platform("com.google.firebase:firebase-bom:34.2.0"))
    implementation ("com.google.firebase:firebase-auth")
    implementation ("com.google.firebase:firebase-firestore")
    implementation ("com.google.firebase:firebase-messaging")
    implementation ("com.google.firebase:firebase-storage")
    // --- App Check (Required for Phone Auth) ---
    implementation ("com.google.firebase:firebase-appcheck-playintegrity")
    implementation ("com.google.firebase:firebase-appcheck-debug")
    // Google Sign-In & Credentials
    implementation ("com.google.android.gms:play-services-auth:20.7.0")
    implementation ("androidx.credentials:credentials:1.2.2")
    implementation ("androidx.credentials:credentials-play-services-auth:1.2.2")
    implementation ("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    // Room Database
    implementation ("androidx.room:room-runtime:2.6.0")
    implementation ("androidx.room:room-ktx:2.6.0")
    kapt ("androidx.room:room-compiler:2.6.0")
    // Coroutines
    implementation ("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    // Navigation
    implementation ("androidx.navigation:navigation-compose:2.7.7")
    // For SwipeRefreshLayout (if using manual refresh)
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    // ViewModel & Lifecycle for Compose
    implementation ("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.0")
    implementation ("androidx.lifecycle:lifecycle-runtime-compose:2.8.0")
    // Dependency Injection - Hilt
    implementation ("com.google.dagger:hilt-android:2.48.1")
    kapt ("com.google.dagger:hilt-compiler:2.48.1")
    implementation ("androidx.hilt:hilt-navigation-compose:1.2.0")
    // Accompanist (for Permissions)
    implementation ("com.google.accompanist:accompanist-permissions:0.32.0")
    // UI Libraries
    implementation ("com.patrykandpatrick.vico:compose-m3:1.12.0") // Charts
    implementation ("io.coil-kt:coil-compose:2.4.0") // Image Loading
    implementation ("com.airbnb.android:lottie-compose:6.1.0") // Lottie Animations
    // Google Maps
    implementation ("com.google.maps.android:maps-compose:4.3.3")
    implementation ("com.google.android.gms:play-services-maps:19.0.0")
    implementation ("com.google.android.gms:play-services-location:21.0.1")
    implementation ("com.google.maps.android:android-maps-utils:3.8.2")
    // Testing
    testImplementation (libs.junit)
    androidTestImplementation (libs.androidx.junit)
    androidTestImplementation (libs.androidx.espresso.core)
    androidTestImplementation (platform(libs.androidx.compose.bom))
    androidTestImplementation (libs.androidx.ui.test.junit4)
    debugImplementation (libs.androidx.ui.tooling)
    debugImplementation (libs.androidx.ui.test.manifest)
}