package com.example.application.ml

import android.Manifest
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import androidx.annotation.RequiresPermission
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.channels.FileChannel

class AudioClassifier(private val context: Context) {

    companion object {
        const val TAG = "SG_AUDIO"
        const val SAMPLE_RATE = 22050
        const val DURATION_SEC = 1.0f
        const val N_SAMPLES = (SAMPLE_RATE * DURATION_SEC).toInt()
        const val N_MELS = 128
        const val TIME_FRAMES = 44
        const val N_FFT = 2048
        const val HOP_LENGTH = 512

        val EMERGENCY_INDICES = intArrayOf(2, 1, 4)
        val CLASS_NAMES = arrayOf(
            "background", "glass_breaking", "heavy_thud",
            "music_tv", "scream", "speech_normal"
        )
    }

    private var interpreter: Interpreter? = null
    private var audioRecord: AudioRecord? = null
    private var isRecording = false

    private val bufferSize = maxOf(
        AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ),
        N_SAMPLES * 2
    )

    init {
        loadModel()
    }

    private fun loadModel() {
        try {
            val assetFd = context.assets.openFd("silentguardian_cnn_f32.tflite")
            val inputStream = FileInputStream(assetFd.fileDescriptor)
            val fileChannel = inputStream.channel
            val mappedBuffer = fileChannel.map(
                FileChannel.MapMode.READ_ONLY,
                assetFd.startOffset,
                assetFd.declaredLength
            )
            val options = Interpreter.Options().apply {
                numThreads = 2
            }
            interpreter = Interpreter(mappedBuffer, options)
            Log.d(TAG, "CNN model loaded successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load CNN model: ${e.message}")
        }
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun startRecording() {
        try {
            if (isRecording) return

            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )

            if (audioRecord?.state == AudioRecord.STATE_INITIALIZED) {
                audioRecord?.startRecording()
                isRecording = true
                Log.d(TAG, "Recording started — bufferSize=$bufferSize")
            } else {
                Log.e(TAG, "AudioRecord failed to initialize")
            }
        } catch (e: Exception) {
            Log.e(TAG, "startRecording error: ${e.message}")
        }
    }

    fun stopRecording() {
        try {
            isRecording = false
            audioRecord?.stop()
            audioRecord?.release()
            audioRecord = null
            Log.d(TAG, "Recording stopped")
        } catch (e: Exception) {
            Log.e(TAG, "stopRecording error: ${e.message}")
        }
    }

    fun classifyCurrentFrame(): Float {
        if (!isRecording || audioRecord == null) {
            Log.w(TAG, "Not recording — score=0")
            return 0f
        }

        return try {
            // Read audio samples
            val audioBuffer = ShortArray(N_SAMPLES)
            var totalRead = 0
            while (totalRead < N_SAMPLES) {
                val read = audioRecord!!.read(
                    audioBuffer, totalRead, N_SAMPLES - totalRead
                )
                if (read <= 0) break
                totalRead += read
            }

            if (totalRead < N_SAMPLES / 2) {
                Log.w(TAG, "Not enough audio read: $totalRead samples")
                return 0f
            }

            // Convert to float
            val floatSamples = FloatArray(N_SAMPLES) { i ->
                if (i < totalRead) audioBuffer[i] / 32768.0f else 0f
            }

            // Check if audio has any signal
            val rms = Math.sqrt(
                floatSamples.map { it * it }.average()
            ).toFloat()
            Log.d(TAG, "RMS level: ${"%.4f".format(rms)}")

            // Build spectrogram input
            val spectrogram = buildSpectrogram(floatSamples)

            // Run inference
            val input = Array(1) { spectrogram }
            val output = Array(1) { FloatArray(CLASS_NAMES.size) }
            interpreter?.run(input, output)

            val probs = output[0]
            Log.d(TAG, "Probs: ${probs.mapIndexed { i, v ->
                "${CLASS_NAMES[i]}=${"%.3f".format(v)}"
            }.joinToString(", ")}")

            // Sum emergency class probabilities
            var score = 0f
            for (idx in EMERGENCY_INDICES) {
                score += probs[idx]
            }

            Log.d(TAG, "Score: ${"%.3f".format(score)}")
            score.coerceIn(0f, 1f)

        } catch (e: Exception) {
            Log.e(TAG, "classifyCurrentFrame error: ${e.message}")
            0f
        }
    }

    private fun buildSpectrogram(samples: FloatArray): Array<Array<FloatArray>> {
        // Build (128, 44, 3) — mel + delta + delta2
        val mel   = computeMel(samples)
        val delta = computeDelta(mel)
        val delta2 = computeDelta(delta)

        return Array(N_MELS) { m ->
            Array(TIME_FRAMES) { t ->
                floatArrayOf(
                    mel[m][t],
                    delta[m][t],
                    delta2[m][t]
                )
            }
        }
    }

    private fun computeMel(samples: FloatArray): Array<FloatArray> {
        val mel = Array(N_MELS) { FloatArray(TIME_FRAMES) }
        val actualFrames = minOf(
            TIME_FRAMES,
            1 + (samples.size - N_FFT) / HOP_LENGTH
        )

        for (t in 0 until actualFrames) {
            val start = t * HOP_LENGTH

            // Apply Hann window and compute power
            var power = 0f
            for (i in 0 until minOf(N_FFT, samples.size - start)) {
                val w = 0.5f * (1f - Math.cos(
                    2.0 * Math.PI * i / (N_FFT - 1)
                ).toFloat())
                power += (samples[start + i] * w) * (samples[start + i] * w)
            }
            power /= N_FFT

            // Distribute across mel bins
            for (m in 0 until N_MELS) {
                val freq = 700f * (Math.pow(
                    10.0, (m.toDouble() / N_MELS) *
                            Math.log10(8000.0 / 700.0 + 1.0)
                ) - 1).toFloat()
                val logPower = Math.log10(
                    (power * (1f + freq / 1000f) + 1e-10).toDouble()
                ).toFloat()
                mel[m][t] = logPower
            }
        }

        // Normalize
        normalize(mel)
        return mel
    }

    private fun computeDelta(spec: Array<FloatArray>): Array<FloatArray> {
        val delta = Array(N_MELS) { FloatArray(TIME_FRAMES) }
        for (m in 0 until N_MELS) {
            for (t in 1 until TIME_FRAMES - 1) {
                delta[m][t] = (spec[m][t + 1] - spec[m][t - 1]) / 2f
            }
            delta[m][0] = delta[m][1]
            delta[m][TIME_FRAMES - 1] = delta[m][TIME_FRAMES - 2]
        }
        return delta
    }

    private fun normalize(spec: Array<FloatArray>) {
        var sum = 0.0
        var count = 0
        for (m in spec) for (v in m) { sum += v; count++ }
        val mean = (sum / count).toFloat()

        var variance = 0.0
        for (m in spec) for (v in m) {
            variance += (v - mean) * (v - mean)
        }
        val std = Math.sqrt(variance / count).toFloat()

        for (m in spec.indices) {
            for (t in spec[m].indices) {
                spec[m][t] = (spec[m][t] - mean) / (std + 1e-8f)
            }
        }
    }

    fun release() {
        stopRecording()
        interpreter?.close()
        interpreter = null
    }
}