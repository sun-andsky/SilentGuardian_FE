package com.example.application.ml

import android.content.Context
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.channels.FileChannel

class MotionClassifier(private val context: Context) {

    companion object {
        const val TAG = "SG_MOTION"

        const val WINDOW_SIZE = 200   // 2 seconds at 100Hz
        const val N_FEATURES  = 3     // x, y, z

        // FIX 1: BACK_TAP (index 0) removed from emergency indices.
        //        It is a deliberate user gesture, not a distress signal.
        //        Emergency = FALL (1) + VIOLENT_MOTION (3) only.
        //        Summing 2 of 4 classes keeps the score honest.
        val EMERGENCY_INDICES = intArrayOf(1, 3) // FALL, VIOLENT_MOTION

        val CLASS_NAMES = arrayOf("BACK_TAP", "FALL", "NORMAL", "VIOLENT_MOTION")

        val SCALER_MEAN = floatArrayOf(0.095f,  0.0099f, 0.6687f)
        val SCALER_STD  = floatArrayOf(5.9847f, 5.9982f, 6.3456f)

        const val MODEL_FILE = "silentguardian_simplernn_f32.tflite"

        // FIX 2: Minimum BACK_TAP confidence to avoid false positives
        const val BACK_TAP_THRESHOLD = 0.70f
    }

    private var interpreter: Interpreter? = null

    private val windowBuffer = Array(WINDOW_SIZE) { FloatArray(N_FEATURES) }
    private var bufferIndex  = 0
    private var sampleCount  = 0

    val windowReady get() = sampleCount >= WINDOW_SIZE

    // FIX 3: Cache last inference result so classifyCurrentWindow() and
    //        isBackTap() share one inference call per monitoring cycle.
    private var lastProbs: FloatArray? = null

    init { loadModel() }

    private fun loadModel() {
        try {
            val fd  = context.assets.openFd(MODEL_FILE)
            val buf = FileInputStream(fd.fileDescriptor).channel.map(
                FileChannel.MapMode.READ_ONLY,
                fd.startOffset,
                fd.declaredLength
            )

            interpreter = Interpreter(buf, Interpreter.Options().apply {
                numThreads = 2
            })

            val inputShape  = interpreter!!.getInputTensor(0).shape()
            val outputShape = interpreter!!.getOutputTensor(0).shape()

            Log.d(TAG, "SimpleRNN model loaded successfully")
            Log.d(TAG, "Input shape  : ${inputShape.toList()}")
            Log.d(TAG, "Output shape : ${outputShape.toList()}")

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
        windowBuffer[bufferIndex][0] = (x - SCALER_MEAN[0]) / SCALER_STD[0]
        windowBuffer[bufferIndex][1] = (y - SCALER_MEAN[1]) / SCALER_STD[1]
        windowBuffer[bufferIndex][2] = (z - SCALER_MEAN[2]) / SCALER_STD[2]

        bufferIndex = (bufferIndex + 1) % WINDOW_SIZE
        sampleCount++

        // FIX 4: Invalidate cached probs whenever new data arrives
        lastProbs = null

        if (sampleCount % 50 == 0) {
            Log.d(TAG, "Buffer: $sampleCount samples | " +
                    "x=${"%.2f".format(x)} " +
                    "y=${"%.2f".format(y)} " +
                    "z=${"%.2f".format(z)} | " +
                    "WindowReady: $windowReady")
        }
    }

    fun isWindowReady(): Boolean = windowReady

    /**
     * Runs inference (or uses cached result) and returns the emergency score.
     * Call this once per monitoring cycle. isBackTap() reuses the same result.
     */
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
            val probs = runInference()

            Log.d(TAG, "Probs: ${probs.mapIndexed { i, v ->
                "${CLASS_NAMES[i]}=${"%.3f".format(v)}"
            }.joinToString(" | ")}")

            // FIX 1 applied: only FALL + VIOLENT_MOTION contribute to score
            var score = 0f
            for (idx in EMERGENCY_INDICES) score += probs[idx]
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

    /**
     * Reuses cached inference from classifyCurrentWindow() — no extra model run.
     * Always call classifyCurrentWindow() before isBackTap() in the same cycle.
     */
    fun isBackTap(): Boolean {
        if (!windowReady || interpreter == null) return false

        return try {
            // Uses cached result; only re-runs if cache was invalidated (new samples added)
            val probs     = lastProbs ?: runInference()
            val predicted = probs.indices.maxByOrNull { probs[it] } ?: return false

            // FIX 2: Require high confidence to avoid false positives
            val isBackTap = predicted == 0 && probs[0] >= BACK_TAP_THRESHOLD

            if (isBackTap) {
                Log.d(TAG, "BACK_TAP detected! confidence: ${"%.3f".format(probs[0])}")
            }

            isBackTap

        } catch (e: Exception) {
            Log.e(TAG, "isBackTap error: ${e.message}")
            false
        }
    }

    /**
     * Runs the TFLite model and caches the result in lastProbs.
     */
    private fun runInference(): FloatArray {
        val ordered = Array(WINDOW_SIZE) { i ->
            windowBuffer[(bufferIndex + i) % WINDOW_SIZE].copyOf()
        }
        val input  = Array(1) { ordered }
        val output = Array(1) { FloatArray(CLASS_NAMES.size) }

        interpreter!!.run(input, output)

        return output[0].also { lastProbs = it }
    }

    fun release() {
        interpreter?.close()
        interpreter = null
        Log.d(TAG, "MotionClassifier released")
    }
}