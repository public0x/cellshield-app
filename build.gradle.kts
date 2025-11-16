buildscript {
    repositories { google(); mavenCentral() }
    dependencies {
        classpath("com.google.gms:google-services:4.4.3") // 👈 here
    }
}

plugins {
    id("com.android.application") version "8.13.0" apply false
    id("com.android.library") version "8.13.0" apply false
    id("org.jetbrains.kotlin.android") version "2.0.10" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.10" apply false // 👈 add this
    id("com.google.gms.google-services") version "4.4.3" apply false
    id("com.google.dagger.hilt.android") version "2.48.1" apply false
    id("org.jetbrains.kotlin.kapt") version "2.0.0" apply false
}
