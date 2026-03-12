package com.example.application.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "alert_history")
data class AlertHistory(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val detectionType: String,      // "AUDIO", "MOTION", "BOTH"
    val audioConfidence: Float = 0f,
    val motionConfidence: Float = 0f,
    val gpsLocation: String = "",   // "lat,lng" format
    val reportSummary: String = "", // Gemini Nano report
    val smsSent: Boolean = false,
    val wasCancelled: Boolean = false
)