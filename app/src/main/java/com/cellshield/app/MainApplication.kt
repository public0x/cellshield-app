package com.cellshield.app

import android.app.Application
import com.cellshield.app.data.AppDatabase
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import dagger.hilt.android.HiltAndroidApp // 👈 ADD THIS IMPORT

@HiltAndroidApp // 👈 ADD THIS ANNOTATION
class MainApplication : Application() {

    val database: AppDatabase by lazy { AppDatabase.getDatabase(this) }

    override fun onCreate() {
        super.onCreate()

        // Initialize Firebase
        FirebaseApp.initializeApp(this)

        // Initialize App Check
        val firebaseAppCheck = FirebaseAppCheck.getInstance()

        // This will now work because BuildConfig will be found
        if (BuildConfig.DEBUG) {
            // Use the Debug Provider for debug builds
            firebaseAppCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
        } else {
            // Use Play Integrity for release builds
            firebaseAppCheck.installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance()
            )
        }

        // Create the notification channels when the app starts
        val notificationHelper = NotificationHelper(this)
        notificationHelper.createNotificationChannel()
    }
}