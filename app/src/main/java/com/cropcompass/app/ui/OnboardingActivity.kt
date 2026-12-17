package com.cropcompass.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.cropcompass.app.databinding.ActivityIntroBinding

/** The welcome screen has one clear action into the four market tabs. */
class OnboardingActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityIntroBinding.inflate(layoutInflater)
        setContentView(android.widget.ScrollView(this).apply { fitsSystemWindows = true; isFillViewport = true; addView(binding.root) })
        binding.startButton.setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java))
        }
    }
}
