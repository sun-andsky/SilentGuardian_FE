package com.example.application.ml

import android.content.Context
import android.util.Log

class SensorFusionEngine(private val context: Context) {

    companion object {
        const val TAG = "SG_FUSION"

        const val CNN_WEIGHT = 0.45f
        const val RNN_WEIGHT = 0.55f

        // FIX: Restored to 0.65 — the 0.30 value was for early testing and
        //      causes constant false positives. At 0.30, nearly any ambient
        //      audio or gentle movement triggers an alert.
        const val EMERGENCY_THRESHOLD = 0.65f
    }

    data class FusionResult(
        val fusedScore: Float,
        val audioScore: Float,
        val motionScore: Float,
        val isEmergency: Boolean,
        val detectionType: String   // AUDIO / MOTION / BOTH / BACK_TAP / NONE
    )

    fun fuse(audioScore: Float, motionScore: Float, isBackTap: Boolean): FusionResult {

        val fusedScore = (CNN_WEIGHT * audioScore) + (RNN_WEIGHT * motionScore)

        val detectionType = when {
            isBackTap                                   -> "BACK_TAP"
            audioScore > 0.5f && motionScore > 0.5f    -> "BOTH"
            fusedScore >= EMERGENCY_THRESHOLD
                    && audioScore > motionScore         -> "AUDIO"
            fusedScore >= EMERGENCY_THRESHOLD           -> "MOTION"
            else                                        -> "NONE"
        }

        val isEmergency = fusedScore >= EMERGENCY_THRESHOLD || isBackTap

        Log.d(TAG, "audio=${"%.3f".format(audioScore)} " +
                "motion=${"%.3f".format(motionScore)} " +
                "fused=${"%.3f".format(fusedScore)} " +
                "emergency=$isEmergency type=$detectionType")

        return FusionResult(
            fusedScore    = fusedScore,
            audioScore    = audioScore,
            motionScore   = motionScore,
            isEmergency   = isEmergency,
            detectionType = detectionType
        )
    }
}