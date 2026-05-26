package com.example.application.ui.home

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import com.example.application.R
import com.example.application.service.MonitoringService
import com.example.application.ui.alert.CancelAlertActivity
import com.example.application.ui.contacts.ContactsActivity
import com.example.application.ui.history.AlertHistoryActivity
import com.example.application.ui.settings.SettingsActivity
import com.example.application.ui.sos.TestSosActivity

class HomeActivity : AppCompatActivity() {

    // Debug TextViews
    private lateinit var tvDebugAudio: TextView
    private lateinit var tvDebugMotion: TextView
    private lateinit var tvDebugFused: TextView
    private lateinit var tvDebugStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        // Debug UI references
        tvDebugAudio = findViewById(R.id.tvDebugAudio)
        tvDebugMotion = findViewById(R.id.tvDebugMotion)
        tvDebugFused = findViewById(R.id.tvDebugFused)
        tvDebugStatus = findViewById(R.id.tvDebugStatus)

        // Connect debug callback
        MonitoringService.debugCallback =
            object : MonitoringService.DebugCallback {

                override fun onScoresUpdated(
                    audio: Float,
                    motion: Float,
                    fused: Float,
                    status: String
                ) {

                    tvDebugAudio.text =
                        "${"%.3f".format(audio)}"

                    tvDebugMotion.text =
                        "${"%.3f".format(motion)}"

                    tvDebugFused.text =
                        "${"%.3f".format(fused)}"

                    tvDebugStatus.text = status

                    // Color fused score based on threshold
                    tvDebugFused.setTextColor(
                        when {
                            fused >= 0.65f ->
                                Color.parseColor("#FF4444")

                            fused >= 0.40f ->
                                Color.parseColor("#FFD60A")

                            else ->
                                Color.WHITE
                        }
                    )

                    // Status color
                    tvDebugStatus.setTextColor(
                        if (status == "EMERGENCY")
                            Color.parseColor("#FF4444")
                        else
                            Color.parseColor("#4ADE80")
                    )
                }
            }

        // Start monitoring immediately
        startMonitoringService()

        // Settings icon in header
        findViewById<ImageView>(R.id.btnSettings)
            .setOnClickListener {
                startActivity(
                    Intent(this, SettingsActivity::class.java)
                )
            }

        // Bottom nav — Contacts
        findViewById<LinearLayout>(R.id.btnNavContacts)
            .setOnClickListener {
                startActivity(
                    Intent(this, ContactsActivity::class.java)
                )
            }

        // Bottom nav — Settings
        findViewById<LinearLayout>(R.id.btnNavSettings)
            .setOnClickListener {
                startActivity(
                    Intent(this, SettingsActivity::class.java)
                )
            }

        // + Add contact shortcut on home
        findViewById<TextView>(R.id.btnAddContact)
            .setOnClickListener {
                startActivity(
                    Intent(this, ContactsActivity::class.java)
                )
            }

        // Last Event card → Alert History
        findViewById<CardView>(R.id.cardLastEvent)
            .setOnClickListener {
                startActivity(
                    Intent(this, AlertHistoryActivity::class.java)
                )
            }

        // Test SOS banner
        findViewById<CardView>(R.id.cardSosBanner)
            .setOnClickListener {
                startActivity(
                    Intent(this, TestSosActivity::class.java)
                )
            }

        // TEMPORARY TEST — remove after Module 5 is built
        findViewById<CardView>(R.id.cardSosBanner)
            .setOnLongClickListener {

                CancelAlertActivity.start(
                    this,
                    audioScore = 0.92f,
                    motionScore = 0.87f,
                    detectionType = "BOTH"
                )

                true
            }
    }

    // Start monitoring service when home screen opens
    private fun startMonitoringService() {
        val serviceIntent =
            Intent(this, MonitoringService::class.java)

        startForegroundService(serviceIntent)
    }

    override fun onDestroy() {
        super.onDestroy()

        // Remove callback to avoid memory leak
        MonitoringService.debugCallback = null
    }
}