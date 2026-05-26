package com.example.application.ml

import android.content.Context
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.channels.FileChannel

class MotionClassifier(private val context: Context) {

    companion object {
        const val TAG = "SG_MOTION"

        // Match your fusion_config.json exactly
        const val WINDOW_SIZE  = 200   // 2 seconds at 100Hz
        const val N_FEATURES   = 3     // x, y, z

        // From fusion_config.json emergency_motion_indices
        val EMERGENCY_INDICES = intArrayOf(3, 1, 0) // VIOLENT_MOTION, FALL, BACK_TAP

        // From fusion_config.json motion_classes
        val CLASS_NAMES = arrayOf("BACK_TAP", "FALL", "NORMAL", "VIOLENT_MOTION")

        // From fusion_config.json scaler values
        val SCALER_MEAN = floatArrayOf(0.095f,  0.0099f, 0.6687f)
        val SCALER_STD  = floatArrayOf(5.9847f, 5.9982f, 6.3456f)

        // SimpleRNN model filename
        const val MODEL_FILE = "silentguardian_simplernn_f32.tflite"
    }

    private var interpreter: Interpreter? = null

    // Ring buffer
    private val windowBuffer = Array(WINDOW_SIZE) { FloatArray(N_FEATURES) }
    private var bufferIndex  = 0
    private var sampleCount  = 0

    // Computed property — always reads live sampleCount
    val windowReady get() = sampleCount >= WINDOW_SIZE

    init { loadModel() }

    private fun loadModel() {
        try {
            val fd = context.assets.openFd(MODEL_FILE)
            val buf = FileInputStream(fd.fileDescriptor).channel.map(
                FileChannel.MapMode.READ_ONLY,
                fd.startOffset,
                fd.declaredLength
            )

            // Simple options — no FlexDelegate needed for SimpleRNN
            val options = Interpreter.Options().apply {
                numThreads = 2
            }

            interpreter = Interpreter(buf, options)

            // Verify shapes match expected
            val inputShape  = interpreter!!.getInputTensor(0).shape()
            val outputShape = interpreter!!.getOutputTensor(0).shape()

            Log.d(TAG, "SimpleRNN model loaded successfully")
            Log.d(TAG, "Input shape  : ${inputShape.toList()}")
            Log.d(TAG, "Output shape : ${outputShape.toList()}")

            // Warn if shape mismatch
            if (inputShape[1] != WINDOW_SIZE || inputShape[2] != N_FEATURES) {
                Log.e(TAG, "SHAPE MISMATCH — expected [1,$WINDOW_SIZE,$N_FEATURES] " +
                        "got ${inputShape.toList()}")
            }

        } catch (e: Exception) {
            Log.e(TAG, "Failed to load SimpleRNN model: ${e.message}")
            e.printStackTrace()
        }
    }

    fun addSample(x: Float, y: Float, z: Float) {
        // Normalize using StandardScaler values from fusion_config.json
        windowBuffer[bufferIndex][0] = (x - SCALER_MEAN[0]) / SCALER_STD[0]
        windowBuffer[bufferIndex][1] = (y - SCALER_MEAN[1]) / SCALER_STD[1]
        windowBuffer[bufferIndex][2] = (z - SCALER_MEAN[2]) / SCALER_STD[2]

        bufferIndex = (bufferIndex + 1) % WINDOW_SIZE
        sampleCount++

        // Log every 50 samples to confirm data flowing
        if (sampleCount % 50 == 0) {
            Log.d(TAG, "Buffer: $sampleCount samples | " +
                    "x=${"%.2f".format(x)} " +
                    "y=${"%.2f".format(y)} " +
                    "z=${"%.2f".format(z)} | " +
                    "WindowReady: $windowReady")
        }
    }

    fun isWindowReady(): Boolean = windowReady

    fun classifyCurrentWindow(): Float {
        if (!windowReady) {
            Log.w(TAG, "Window not ready: $sampleCount / $WINDOW_SIZE")
            return 0f
        }

        if (interpreter == null) {
            Log.e(TAG, "Interpreter is null — model not loaded")
            return 0f
        }

        return try {
            // Build ordered window from ring buffer oldest to newest
            val ordered = Array(WINDOW_SIZE) { i ->
                windowBuffer[(bufferIndex + i) % WINDOW_SIZE].copyOf()
            }

            val input  = Array(1) { ordered }
            val output = Array(1) { FloatArray(CLASS_NAMES.size) }

            interpreter!!.run(input, output)

            val probs = output[0]

            Log.d(TAG, "Probs: ${probs.mapIndexed { i, v ->
                "${CLASS_NAMES[i]}=${"%.3f".format(v)}"
            }.joinToString(" | ")}")

            // Sum emergency class probabilities
            var score = 0f
            for (idx in EMERGENCY_INDICES) {
                score += probs[idx]
            }
            score = score.coerceIn(0f, 1f)

            Log.d(TAG, "Motion score: ${"%.3f".format(score)} | " +
                    "Predicted: ${CLASS_NAMES[probs.indices.maxByOrNull { probs[it] }!!]}")

            score

        } catch (e: Exception) {
            Log.e(TAG, "classifyCurrentWindow error: ${e.message}")
            e.printStackTrace()
            0f
        }
    }

    fun isBackTap(): Boolean {
        if (!windowReady || interpreter == null) return false

        return try {
            val ordered = Array(WINDOW_SIZE) { i ->
                windowBuffer[(bufferIndex + i) % WINDOW_SIZE].copyOf()
            }
            val input  = Array(1) { ordered }
            val output = Array(1) { FloatArray(CLASS_NAMES.size) }

            interpreter!!.run(input, output)

            val probs     = output[0]
            val predicted = probs.indices.maxByOrNull { probs[it] } ?: -1
            val isBackTap = predicted == 0 // BACK_TAP is index 0

            if (isBackTap) {
                Log.d(TAG, "BACK_TAP detected! confidence: ${"%.3f".format(probs[0])}")
            }

            isBackTap

        } catch (e: Exception) {
            Log.e(TAG, "isBackTap error: ${e.message}")
            false
        }
    }

    fun release() {
        interpreter?.close()
        interpreter = null
        Log.d(TAG, "MotionClassifier released")
    }
}