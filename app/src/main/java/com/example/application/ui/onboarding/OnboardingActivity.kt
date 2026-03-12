package com.example.application.ui.onboarding

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.core.content.ContextCompat
import com.example.application.R
import com.example.application.ui.home.HomeActivity

class OnboardingActivity : AppCompatActivity() {

    private lateinit var tvMicStatus: TextView
    private lateinit var tvLocationStatus: TextView
    private lateinit var tvMotionStatus: TextView
    private lateinit var tvSmsStatus: TextView
    private lateinit var btnGetStarted: Button

    // Modern permission launcher for Microphone
    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            tvMicStatus.text = "Granted"
            tvMicStatus.setTextColor(ContextCompat.getColor(this, R.color.green))
        } else {
            tvMicStatus.text = "Denied"
            tvMicStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_red))
        }
        checkAllGranted()
    }

    // Modern permission launcher for Location
    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            tvLocationStatus.text = "Granted"
            tvLocationStatus.setTextColor(ContextCompat.getColor(this, R.color.green))
        } else {
            tvLocationStatus.text = "Denied"
            tvLocationStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_red))
        }
        checkAllGranted()
    }

    // Modern permission launcher for SMS
    private val smsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            tvSmsStatus.text = "Granted"
            tvSmsStatus.setTextColor(ContextCompat.getColor(this, R.color.green))
        } else {
            tvSmsStatus.text = "Denied"
            tvSmsStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_red))
        }
        checkAllGranted()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_onboarding)

        // Skip onboarding if already granted
        if (allPermissionsGranted()) {
            goToHome()
            return
        }

        // Initialize UI
        tvMicStatus = findViewById(R.id.tvMicStatus)
        tvLocationStatus = findViewById(R.id.tvLocationStatus)
        tvMotionStatus = findViewById(R.id.tvMotionStatus)
        tvSmsStatus = findViewById(R.id.tvSmsStatus)
        btnGetStarted = findViewById(R.id.btnGetStarted)

        // Set initial statuses
        updatePermissionStatuses()

        // Microphone card click
        findViewById<CardView>(R.id.cardMic).setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }

        // Location card click
        findViewById<CardView>(R.id.cardLocation).setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
                locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }

        // Motion card — no runtime permission needed
        findViewById<CardView>(R.id.cardMotion).setOnClickListener {
            tvMotionStatus.text = "Granted"
            tvMotionStatus.setTextColor(ContextCompat.getColor(this, R.color.green))
            checkAllGranted()
        }

        // SMS card click
        findViewById<CardView>(R.id.cardSms).setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS)
                != PackageManager.PERMISSION_GRANTED) {
                smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
            }
        }

        // Get Started button
        btnGetStarted.setOnClickListener {
            goToHome()
        }
    }

    private fun updatePermissionStatuses() {
        // Microphone
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED) {
            tvMicStatus.text = "Granted"
            tvMicStatus.setTextColor(ContextCompat.getColor(this, R.color.green))
        } else {
            tvMicStatus.text = "Allow"
            tvMicStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_red))
        }

        // Location
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED) {
            tvLocationStatus.text = "Granted"
            tvLocationStatus.setTextColor(ContextCompat.getColor(this, R.color.green))
        } else {
            tvLocationStatus.text = "Allow"
            tvLocationStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_red))
        }

        // Motion — no permission needed
        tvMotionStatus.text = "Granted"
        tvMotionStatus.setTextColor(ContextCompat.getColor(this, R.color.green))

        // SMS
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS)
            == PackageManager.PERMISSION_GRANTED) {
            tvSmsStatus.text = "Granted"
            tvSmsStatus.setTextColor(ContextCompat.getColor(this, R.color.green))
        } else {
            tvSmsStatus.text = "Allow"
            tvSmsStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_red))
        }

        checkAllGranted()
    }

    private fun checkAllGranted() {
        val micGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val locationGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val smsGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED

        if (micGranted && locationGranted && smsGranted) {
            btnGetStarted.isEnabled = true
            btnGetStarted.backgroundTintList =
                ContextCompat.getColorStateList(this, R.color.navy)
            btnGetStarted.alpha = 1.0f
        } else {
            btnGetStarted.isEnabled = false
            btnGetStarted.alpha = 0.5f
        }
    }

    private fun allPermissionsGranted(): Boolean {
        return ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(
                    this, Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(
                    this, Manifest.permission.SEND_SMS
                ) == PackageManager.PERMISSION_GRANTED
    }

    private fun goToHome() {
        startActivity(Intent(this, HomeActivity::class.java))
        finish()
    }
}