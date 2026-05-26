package com.example.application.ml

import android.content.Context

class SensorFusionEngine(private val context: Context) {

    companion object {
        // From fusion_config.json
        const val CNN_WEIGHT          = 0.45f
        const val RNN_WEIGHT          = 0.55f
        const val EMERGENCY_THRESHOLD = 0.30f  // lower for testing
    }

    data class FusionResult(
        val fusedScore: Float,
        val audioScore: Float,
        val motionScore: Float,
        val isEmergency: Boolean,
        val detectionType: String   // AUDIO / MOTION / BOTH / BACK_TAP
    )

    fun fuse(audioScore: Float, motionScore: Float, isBackTap: Boolean): FusionResult {

        // Late fusion weighted average
        val fusedScore = (CNN_WEIGHT * audioScore) + (RNN_WEIGHT * motionScore)

        // Determine detection type
        val detectionType = when {
            isBackTap                          -> "BACK_TAP"
            audioScore > 0.5f && motionScore > 0.5f -> "BOTH"
            audioScore > motionScore           -> "AUDIO"
            else                               -> "MOTION"
        }

        val isEmergency = fusedScore >= EMERGENCY_THRESHOLD || isBackTap

        return FusionResult(
            fusedScore = fusedScore,
            audioScore = audioScore,
            motionScore = motionScore,
            isEmergency = isEmergency,
            detectionType = detectionType
        )
    }
}