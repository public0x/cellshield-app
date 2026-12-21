package com.cellshield.app

import android.app.Application
import com.cellshield.app.data.AppDatabase

class MainApplication : Application() {

    val database: AppDatabase by lazy {
        AppDatabase.getDatabase(this)
    }

    override fun onCreate() {
        super.onCreate()
        NotificationHelper(this).createNotificationChannel()
    }
}
