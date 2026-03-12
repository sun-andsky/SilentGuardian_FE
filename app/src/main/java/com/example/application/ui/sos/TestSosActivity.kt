package com.example.application.ui.sos

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.example.application.R
import com.google.android.material.button.MaterialButton
import kotlin.math.sqrt

class TestSosActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null

    private lateinit var tvTapCount: TextView
    private lateinit var tvTapStatus: TextView
    private lateinit var btnStartTest: MaterialButton
    private lateinit var dots: List<View>

    private var isListening = false
    private var tapCount = 0
    private val TAP_THRESHOLD = 15f       // acceleration threshold
    private val TAP_TIMEOUT = 2000L       // reset after 2 seconds of no taps
    private var lastTapTime = 0L
    private var lastShakeTime = 0L
    private val SHAKE_SLOP = 500L         // min ms between taps

    private val handler = Handler(Looper.getMainLooper())
    private val resetRunnable = Runnable { resetCounter() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_test_sos)

        tvTapCount = findViewById(R.id.tvTapCount)
        tvTapStatus = findViewById(R.id.tvTapStatus)
        btnStartTest = findViewById(R.id.btnStartTest)

        dots = listOf(
            findViewById(R.id.dot1),
            findViewById(R.id.dot2),
            findViewById(R.id.dot3),
            findViewById(R.id.dot4),
            findViewById(R.id.dot5)
        )

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        btnStartTest.setOnClickListener {
            if (!isListening) startListening() else stopListening()
        }

        findViewById<ImageView>(R.id.btnBack).setOnClickListener { finish() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                stopListening()
                finish()
            }
        })
    }

    private fun startListening() {
        isListening = true
        tapCount = 0
        updateUI()
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        btnStartTest.text = "Stop Test"
        btnStartTest.backgroundTintList =
            android.content.res.ColorStateList.valueOf(
                android.graphics.Color.parseColor("#2A0000")
            )
        btnStartTest.setTextColor(android.graphics.Color.parseColor("#FF4444"))
        tvTapStatus.text = "Listening... tap the back of your phone"
    }

    private fun stopListening() {
        isListening = false
        sensorManager.unregisterListener(this)
        handler.removeCallbacks(resetRunnable)
        btnStartTest.text = "Start Listening for Taps"
        btnStartTest.backgroundTintList =
            android.content.res.ColorStateList.valueOf(
                android.graphics.Color.WHITE
            )
        btnStartTest.setTextColor(android.graphics.Color.BLACK)
        if (tapCount == 0) {
            tvTapStatus.text = "Tap the back of your phone now"
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!isListening || event == null) return

        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]

        val acceleration = sqrt(x * x + y * y + z * z) - SensorManager.GRAVITY_EARTH

        val now = System.currentTimeMillis()

        if (acceleration > TAP_THRESHOLD) {
            if (now - lastShakeTime > SHAKE_SLOP) {
                lastShakeTime = now
                lastTapTime = now

                handler.removeCallbacks(resetRunnable)
                handler.postDelayed(resetRunnable, TAP_TIMEOUT)

                tapCount++
                if (tapCount > 5) tapCount = 5

                runOnUiThread { updateUI() }
                vibrateShort()

                if (tapCount >= 3) {
                    runOnUiThread { onSosTriggered() }
                }
            }
        }
    }

    private fun updateUI() {
        tvTapCount.text = tapCount.toString()

        dots.forEachIndexed { index, dot ->
            dot.background = if (index < tapCount) {
                getDrawable(R.drawable.dot_active)
            } else {
                getDrawable(R.drawable.dot_inactive)
            }
        }

        tvTapStatus.text = when (tapCount) {
            0 -> "Listening... tap the back of your phone"
            1 -> "Good! Keep tapping..."
            2 -> "Almost there! One more tap..."
            3 -> "SOS triggered! Great job!"
            4 -> "4 taps detected"
            5 -> "5 taps detected — maximum"
            else -> ""
        }

        // Change count color based on progress
        tvTapCount.setTextColor(
            when {
                tapCount >= 3 -> android.graphics.Color.parseColor("#4ADE80")
                tapCount > 0 -> android.graphics.Color.WHITE
                else -> android.graphics.Color.parseColor("#606060")
            }
        )
    }

    private fun onSosTriggered() {
        stopListening()
        tvTapStatus.text = "✓  SOS gesture detected successfully!"
        tvTapStatus.setTextColor(android.graphics.Color.parseColor("#4ADE80"))
        vibrateLong()
    }

    private fun resetCounter() {
        if (isListening && tapCount > 0 && tapCount < 3) {
            tapCount = 0
            runOnUiThread {
                updateUI()
                tvTapStatus.text = "Reset — try again, tap faster"
            }
        }
    }

    private fun vibrateShort() {
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        vibrator.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun vibrateLong() {
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 100, 50, 100), -1))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onDestroy() {
        super.onDestroy()
        stopListening()
    }
}