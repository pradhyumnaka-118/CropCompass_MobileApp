package com.cropcompass.app.ui

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate

class CropCompassApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val settings = getSharedPreferences("crop-compass-profile", MODE_PRIVATE)
        AppCompatDelegate.setDefaultNightMode(
            settings.getInt("theme-mode", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        )
    }
}
