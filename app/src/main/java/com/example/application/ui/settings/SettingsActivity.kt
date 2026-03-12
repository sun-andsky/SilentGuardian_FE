package com.example.application.ui.settings

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.example.application.R
import com.example.application.ui.history.AlertHistoryActivity
import com.google.android.material.bottomsheet.BottomSheetDialog

class SettingsActivity : AppCompatActivity() {

    private val viewModel: SettingsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val switchMonitoring = findViewById<Switch>(R.id.switchMonitoring)
        val seekSensitivity = findViewById<SeekBar>(R.id.seekSensitivity)
        val btnClearData = findViewById<androidx.cardview.widget.CardView>(R.id.cardClearData)

        // Load saved values
        switchMonitoring.isChecked = viewModel.getMonitoringEnabled()
        seekSensitivity.progress = viewModel.getSensitivity()

        // Save monitoring toggle
        switchMonitoring.setOnCheckedChangeListener { _, isChecked ->
            viewModel.saveMonitoringEnabled(isChecked)
            Toast.makeText(
                this,
                if (isChecked) "Monitoring enabled" else "Monitoring disabled",
                Toast.LENGTH_SHORT
            ).show()
        }

        // Save sensitivity
        seekSensitivity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) viewModel.saveSensitivity(progress)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // Clear data button
        btnClearData.setOnClickListener {
            showClearDataBottomSheet()
        }

        // Back
        findViewById<ImageView>(R.id.btnBack).setOnClickListener { finish() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { finish() }
        })
    }

    private fun showClearDataBottomSheet() {
        val dialog = BottomSheetDialog(this, R.style.BottomSheetTheme)
        val view = LayoutInflater.from(this)
            .inflate(R.layout.bottom_sheet_clear_data, null)

        view.findViewById<com.google.android.material.button.MaterialButton>(
            R.id.btnConfirmClear
        ).setOnClickListener {
            viewModel.clearAllData {
                runOnUiThread {
                    Toast.makeText(
                        this,
                        "All data cleared successfully",
                        Toast.LENGTH_SHORT
                    ).show()
                    dialog.dismiss()
                }
            }
        }

        view.findViewById<com.google.android.material.button.MaterialButton>(
            R.id.btnCancelClear
        ).setOnClickListener {
            dialog.dismiss()
        }
        findViewById<androidx.cardview.widget.CardView>(R.id.cardAlertHistory)
            .setOnClickListener {
                startActivity(
                    Intent(
                        this,
                        AlertHistoryActivity::class.java
                    )
                )
            }

        dialog.setContentView(view)
        dialog.show()
    }
}