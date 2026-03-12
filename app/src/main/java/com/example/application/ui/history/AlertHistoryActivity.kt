package com.example.application.ui.history

import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.application.R

class AlertHistoryActivity : AppCompatActivity() {

    private val viewModel: AlertHistoryViewModel by viewModels()
    private lateinit var adapter: AlertHistoryAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_alert_history)

        val rvAlertHistory = findViewById<RecyclerView>(R.id.rvAlertHistory)
        val layoutEmpty = findViewById<LinearLayout>(R.id.layoutEmpty)
        val tvClearAll = findViewById<TextView>(R.id.tvClearAll)

        // Setup RecyclerView
        adapter = AlertHistoryAdapter()
        rvAlertHistory.layoutManager = LinearLayoutManager(this)
        rvAlertHistory.adapter = adapter

        // Observe alerts
        viewModel.allAlerts.observe(this) { alerts ->
            if (alerts.isEmpty()) {
                layoutEmpty.visibility = View.VISIBLE
                rvAlertHistory.visibility = View.GONE
                tvClearAll.visibility = View.GONE
            } else {
                layoutEmpty.visibility = View.GONE
                rvAlertHistory.visibility = View.VISIBLE
                tvClearAll.visibility = View.VISIBLE
                adapter.submitList(alerts)
            }
        }

        // Clear all
        tvClearAll.setOnClickListener {
            viewModel.clearAll()
            Toast.makeText(this, "Alert history cleared", Toast.LENGTH_SHORT).show()
        }

        // Back
        findViewById<ImageView>(R.id.btnBack).setOnClickListener { finish() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { finish() }
        })
    }
}