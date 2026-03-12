package com.example.application.ui.home

import android.content.Intent
import android.os.Bundle
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import com.example.application.R
import com.example.application.ui.alert.CancelAlertActivity
import com.example.application.ui.contacts.ContactsActivity
import com.example.application.ui.history.AlertHistoryActivity
import com.example.application.ui.settings.SettingsActivity
import com.example.application.ui.sos.TestSosActivity

class HomeActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        // Settings icon in header
        findViewById<ImageView>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        // Bottom nav — Contacts
        findViewById<android.widget.LinearLayout>(R.id.btnNavContacts).setOnClickListener {
            startActivity(Intent(this, ContactsActivity::class.java))
        }

        // Bottom nav — Settings
        findViewById<android.widget.LinearLayout>(R.id.btnNavSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        // + Add contact shortcut on home
        findViewById<TextView>(R.id.btnAddContact).setOnClickListener {
            startActivity(Intent(this, ContactsActivity::class.java))
        }

        // Last Event card → Alert History
        findViewById<CardView>(R.id.cardLastEvent).setOnClickListener {
            startActivity(Intent(this, AlertHistoryActivity::class.java))
        }

        // Test SOS banner
        findViewById<CardView>(R.id.cardSosBanner).setOnClickListener {
            startActivity(Intent(this, TestSosActivity::class.java))
        }

        // TEMPORARY TEST — remove after Module 5 is built
        // Add this inside onCreate in HomeActivity.kt
        findViewById<androidx.cardview.widget.CardView>(R.id.cardSosBanner)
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
}