package com.example.application.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.annotation.RequiresPermission
import com.example.application.R
import com.example.application.ml.AudioClassifier
import com.example.application.ml.MotionClassifier
import com.example.application.ml.SensorFusionEngine
import com.example.application.ui.alert.CancelAlertActivity
import com.example.application.utils.TestLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch


class MonitoringService : Service(), SensorEventListener {
    interface DebugCallback {
        fun onScoresUpdated(audio: Float, motion: Float, fused: Float, status: String)
    }
    companion object {
        var debugCallback: DebugCallback? = null
        const val TAG = "MonitoringService"
        const val CHANNEL_ID = "silentguardian_channel"
        const val NOTIFICATION_ID = 1
        const val AUDIO_INTERVAL_MS = 1000L  // classify every 1 second
        const val ALERT_COOLDOWN_MS = 30000L // 30 seconds between alerts
    }

    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null


    private lateinit var audioClassifier: AudioClassifier
    private lateinit var motionClassifier: MotionClassifier
    private lateinit var fusionEngine: SensorFusionEngine

    private val serviceScope = CoroutineScope(Dispatchers.Default)
    private var audioJob: Job? = null

    private var lastAlertTime = 0L
    private var isAlertShowing = false

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())

        // STEP 1 — Init ML models first
        audioClassifier  = AudioClassifier(this)
        motionClassifier = MotionClassifier(this)
        fusionEngine     = SensorFusionEngine(this)

        // STEP 2 — Init sensor manager
        sensorManager  = getSystemService(SENSOR_SERVICE) as SensorManager
        accelerometer  = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        // STEP 3 — Register listener with fallback
        if (accelerometer != null) {
            val registered = sensorManager.registerListener(
                this,
                accelerometer!!,
                SensorManager.SENSOR_DELAY_GAME  // 50Hz — no permission needed
            )
            Log.d(TAG, "Accelerometer registered: $registered")
        } else {
            Log.e(TAG, "Accelerometer sensor NOT FOUND on this device")
        }

        // STEP 4 — Start audio loop
        startAudioLoop()

        Log.d(TAG, "MonitoringService started")
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    private fun startAudioLoop() {
        // Check sensor status immediately
        val sensorList = sensorManager.getSensorList(Sensor.TYPE_ACCELEROMETER)
        Log.d(TAG, "Available accelerometers: ${sensorList.size}")
        if (sensorList.isEmpty()) {
            Log.e(TAG, "NO ACCELEROMETER FOUND")
        } else {
            Log.d(TAG, "Accelerometer: ${sensorList[0].name}")
        }
        try {
            audioClassifier.startRecording()
            Log.d(TAG, "Audio loop starting")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start recording: ${e.message}")
            return
        }

        audioJob = serviceScope.launch {
            // Wait for motion buffer to fill (2 seconds)
            delay(2000)
            Log.d(TAG, "Audio loop active")

            while (isActive) {
                try {
                    // Run audio classification
                    val audioScore = audioClassifier.classifyCurrentFrame()

                    // Run motion classification
                    val motionScore = if (motionClassifier.isWindowReady()) {
                        motionClassifier.classifyCurrentWindow()
                    } else {
                        Log.d("SG_MOTION", "Window not ready yet")
                        0f
                    }

                    val isBackTap = motionClassifier.isBackTap()

                    // Fuse scores
                    val result = fusionEngine.fuse(audioScore, motionScore, isBackTap)

                    // Log everything
                    TestLogger.audio("Score: ${"%.3f".format(audioScore)}")
                    TestLogger.motion(
                        "Score: ${"%.3f".format(motionScore)} | " +
                                "WindowReady: ${motionClassifier.isWindowReady()}"
                    )
                    TestLogger.fusion(
                        "Fused: ${"%.3f".format(result.fusedScore)} | " +
                                "Threshold: ${SensorFusionEngine.EMERGENCY_THRESHOLD} | " +
                                "Emergency: ${result.isEmergency} | " +
                                "Type: ${result.detectionType}"
                    )

                    // Update debug panel
                    val status = if (result.isEmergency) "EMERGENCY" else "Normal"
                    Handler(Looper.getMainLooper()).post {
                        debugCallback?.onScoresUpdated(
                            audioScore, motionScore, result.fusedScore, status
                        )
                    }

                    // Trigger alert
                    if (result.isEmergency) {
                        TestLogger.alert(
                            "TRIGGERED — ${result.detectionType} | " +
                                    "Audio: ${"%.2f".format(result.audioScore)} | " +
                                    "Motion: ${"%.2f".format(result.motionScore)}"
                        )
                        triggerAlert(result)
                    }

                } catch (e: Exception) {
                    Log.e(TAG, "Loop error: ${e.message}")
                }

                // Wait 1 second before next frame
                delay(AUDIO_INTERVAL_MS)
            }
        }
    }

    private fun triggerAlert(result: SensorFusionEngine.FusionResult) {
        val now = System.currentTimeMillis()

        // Cooldown to prevent repeated alerts
        if (isAlertShowing || (now - lastAlertTime) < ALERT_COOLDOWN_MS) {
            Log.d(TAG, "Alert suppressed — cooldown active")
            return
        }

        isAlertShowing = true
        lastAlertTime = now

        Log.d(TAG, "EMERGENCY TRIGGERED — type: ${result.detectionType}")

        // Launch Cancel Alert popup
        CancelAlertActivity.start(
            context = this,
            audioScore = result.audioScore,
            motionScore = result.motionScore,
            detectionType = result.detectionType
        )

        // Reset after 15 seconds
        serviceScope.launch {
            delay(15000)
            isAlertShowing = false
        }
    }

    // Accelerometer at ~100Hz
    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            motionClassifier.addSample(
                event.values[0],
                event.values[1],
                event.values[2]
            )
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        audioJob?.cancel()
        audioClassifier.release()
        motionClassifier.release()
        sensorManager.unregisterListener(this)
        Log.d(TAG, "MonitoringService stopped")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(): Notification {
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("SilentGuardian")
            .setContentText("Monitoring active — listening silently")
            .setSmallIcon(R.drawable.ic_shield_dark)
            .setOngoing(true)
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "SilentGuardian Monitoring",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps SilentGuardian running in background"
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }
}