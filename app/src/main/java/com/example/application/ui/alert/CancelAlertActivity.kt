package com.example.application.ui.alert

import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.CountDownTimer
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.application.R
import com.example.application.data.AlertHistory
import com.example.application.data.AppDatabase
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch

class CancelAlertActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_AUDIO_SCORE = "audio_score"
        const val EXTRA_MOTION_SCORE = "motion_score"
        const val EXTRA_DETECTION_TYPE = "detection_type"
        const val COUNTDOWN_SECONDS = 10

        // Call this from anywhere to trigger the alert popup
        fun start(
            context: Context,
            audioScore: Float = 0f,
            motionScore: Float = 0f,
            detectionType: String = "BOTH"
        ) {
            val intent = Intent(context, CancelAlertActivity::class.java).apply {
                putExtra(EXTRA_AUDIO_SCORE, audioScore)
                putExtra(EXTRA_MOTION_SCORE, motionScore)
                putExtra(EXTRA_DETECTION_TYPE, detectionType)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            context.startActivity(intent)
        }
    }

    private lateinit var tvCountdown: TextView
    private lateinit var progressCountdown: ProgressBar
    private lateinit var tvAudioScore: TextView
    private lateinit var tvMotionScore: TextView
    private lateinit var tvGpsStatus: TextView
    private lateinit var btnCancelAlert: MaterialButton
    private lateinit var btnSendNow: MaterialButton

    private var countDownTimer: CountDownTimer? = null
    private var gpsLocation: String = ""
    private var isCancelled = false
    private var audioScore: Float = 0f
    private var motionScore: Float = 0f
    private var detectionType: String = "BOTH"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_cancel_alert)

        // Get passed data
        audioScore = intent.getFloatExtra(EXTRA_AUDIO_SCORE, 0f)
        motionScore = intent.getFloatExtra(EXTRA_MOTION_SCORE, 0f)
        detectionType = intent.getStringExtra(EXTRA_DETECTION_TYPE) ?: "BOTH"

        // Init views
        tvCountdown = findViewById(R.id.tvCountdown)
        progressCountdown = findViewById(R.id.progressCountdown)
        tvAudioScore = findViewById(R.id.tvAudioScore)
        tvMotionScore = findViewById(R.id.tvMotionScore)
        tvGpsStatus = findViewById(R.id.tvGpsStatus)
        btnCancelAlert = findViewById(R.id.btnCancelAlert)
        btnSendNow = findViewById(R.id.btnSendNow)

        // Show scores
        tvAudioScore.text = "${(audioScore * 100).toInt()}%"
        tvMotionScore.text = "${(motionScore * 100).toInt()}%"

        // Start GPS
        startGpsCapture()

        // Start countdown
        startCountdown()

        // Vibrate alert pattern
        vibrateAlert()

        // Cancel button
        btnCancelAlert.setOnClickListener {
            isCancelled = true
            countDownTimer?.cancel()
            saveAlertHistory(smsSent = false, wasCancelled = true)
            Toast.makeText(this, "Alert cancelled", Toast.LENGTH_SHORT).show()
            finish()
        }

        // Send Now button
        btnSendNow.setOnClickListener {
            countDownTimer?.cancel()
            triggerAlert()
        }
    }

    private fun startCountdown() {
        countDownTimer = object : CountDownTimer(
            (COUNTDOWN_SECONDS * 1000).toLong(), 1000
        ) {
            override fun onTick(millisUntilFinished: Long) {
                val secondsLeft = (millisUntilFinished / 1000).toInt() + 1
                tvCountdown.text = secondsLeft.toString()

                // Update progress bar
                val progress = (secondsLeft * 100) / COUNTDOWN_SECONDS
                progressCountdown.progress = progress

                // Change color as time runs out
                when {
                    secondsLeft <= 3 -> {
                        tvCountdown.setTextColor(
                            android.graphics.Color.parseColor("#FF4444")
                        )
                        vibrateShort()
                    }
                    secondsLeft <= 5 -> {
                        tvCountdown.setTextColor(
                            android.graphics.Color.parseColor("#FFD60A")
                        )
                    }
                    else -> {
                        tvCountdown.setTextColor(
                            android.graphics.Color.WHITE
                        )
                    }
                }
            }

            override fun onFinish() {
                tvCountdown.text = "0"
                progressCountdown.progress = 0
                if (!isCancelled) triggerAlert()
            }
        }.start()
    }

    private fun triggerAlert() {
        // Update UI to sending state
        btnCancelAlert.isEnabled = false
        btnSendNow.isEnabled = false
        btnSendNow.text = "Sending..."
        tvCountdown.text = "✓"
        tvCountdown.setTextColor(android.graphics.Color.parseColor("#4ADE80"))

        // Save to history
        saveAlertHistory(smsSent = true, wasCancelled = false)

        // TODO Module 7 — Twilio SMS will be called here
        // SMSDispatcher.sendAlert(this, gpsLocation, audioScore, motionScore)

        Toast.makeText(
            this,
            "Alert sent to all contacts",
            Toast.LENGTH_LONG
        ).show()

        // Close after short delay
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            finish()
        }, 2000)
    }

    private fun saveAlertHistory(smsSent: Boolean, wasCancelled: Boolean) {
        lifecycleScope.launch {
            val db = AppDatabase.getDatabase(applicationContext)
            db.alertHistoryDao().insertAlert(
                AlertHistory(
                    detectionType = detectionType,
                    audioConfidence = audioScore,
                    motionConfidence = motionScore,
                    gpsLocation = gpsLocation,
                    smsSent = smsSent,
                    wasCancelled = wasCancelled
                )
            )
        }
    }

    private fun startGpsCapture() {
        try {
            val locationManager = getSystemService(
                Context.LOCATION_SERVICE
            ) as LocationManager

            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    gpsLocation = "${location.latitude}, ${location.longitude}"
                    tvGpsStatus.text = "Got"
                    tvGpsStatus.setTextColor(
                        android.graphics.Color.parseColor("#4ADE80")
                    )
                    locationManager.removeUpdates(this)
                }
            }

            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                0L, 0f, listener
            )

            // Try last known location immediately
            val lastKnown = locationManager.getLastKnownLocation(
                LocationManager.GPS_PROVIDER
            )
            if (lastKnown != null) {
                gpsLocation = "${lastKnown.latitude}, ${lastKnown.longitude}"
                tvGpsStatus.text = "Got"
                tvGpsStatus.setTextColor(
                    android.graphics.Color.parseColor("#4ADE80")
                )
            }

        } catch (e: SecurityException) {
            tvGpsStatus.text = "N/A"
            tvGpsStatus.setTextColor(
                android.graphics.Color.parseColor("#606060")
            )
        }
    }

    private fun vibrateAlert() {
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        vibrator.vibrate(
            VibrationEffect.createWaveform(
                longArrayOf(0, 300, 200, 300, 200, 300),
                -1
            )
        )
    }

    private fun vibrateShort() {
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        vibrator.vibrate(
            VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE)
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        countDownTimer?.cancel()
    }

    // Prevent back button from dismissing the alert accidentally
    override fun onBackPressed() {
        // Do nothing — user must tap Cancel or Send
    }
}