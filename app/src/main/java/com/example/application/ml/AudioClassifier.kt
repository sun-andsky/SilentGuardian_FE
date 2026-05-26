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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class AudioClassifier(private val context: Context) {

    companion object {
        const val TAG = "SG_AUDIO"

        const val SAMPLE_RATE = 22050
        const val N_SAMPLES   = 22050
        const val N_MELS      = 128
        const val TIME_FRAMES = 44
        const val N_FFT       = 2048
        const val HOP_LENGTH  = 512
        const val FMIN        = 50f
        const val FMAX        = 8000f

        val CLASS_NAMES = arrayOf(
            "scream",         // 0
            "glass_breaking", // 1
            "heavy_thud",     // 2
            "background",     // 3
            "speech_normal",  // 4
            "music_tv"        // 5
        )

        // FIX: Only genuine emergency classes. 3 classes are still in here,
        //      but the per-class threshold below prevents weak detections from
        //      contributing. Previously summing 3/6 classes with no threshold
        //      meant background audio alone could push scores to ~0.5+.
        val EMERGENCY_INDICES = intArrayOf(0, 1, 2) // scream, glass_breaking, heavy_thud

        // FIX: Each emergency class must clear its own confidence threshold
        //      before contributing to the score. This stops background noise
        //      from bleeding probability into emergency classes.
        const val PER_CLASS_MIN_CONFIDENCE = 0.20f

        const val MODEL_FILE = "silentguardian_cnn_f32.tflite"
    }

    private var interpreter: Interpreter? = null
    private var audioRecord: AudioRecord? = null
    private var isRecording = false

    private val minBufferSize = max(
        AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ),
        N_SAMPLES * 2
    )

    private val melFilterbank: Array<FloatArray> by lazy { buildMelFilterbank() }

    private val hannWindow: FloatArray by lazy {
        FloatArray(N_FFT) { i ->
            (0.5 * (1.0 - cos(2.0 * PI * i / (N_FFT - 1)))).toFloat()
        }
    }

    init { loadModel() }

    // ── Model Loading ────────────────────────────────────────────────────────────

    private fun loadModel() {
        try {
            val allFiles = context.assets.list("")
            Log.d(TAG, "Assets: ${allFiles?.toList()}")

            val cnnFile = allFiles?.firstOrNull {
                it.lowercase().contains("cnn")
            } ?: MODEL_FILE

            Log.d(TAG, "Loading: $cnnFile")

            val fd  = context.assets.openFd(cnnFile)
            val buf = FileInputStream(fd.fileDescriptor).channel.map(
                FileChannel.MapMode.READ_ONLY,
                fd.startOffset,
                fd.declaredLength
            )

            interpreter = Interpreter(buf, Interpreter.Options().apply {
                numThreads = 2
            })

            Log.d(TAG, "CNN loaded — " +
                    "input: ${interpreter!!.getInputTensor(0).shape().toList()} " +
                    "output: ${interpreter!!.getOutputTensor(0).shape().toList()}"
            )

        } catch (e: Exception) {
            Log.e(TAG, "loadModel failed: ${e.message}")
            e.printStackTrace()
        }
    }

    // ── Recording ────────────────────────────────────────────────────────────────

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun startRecording() {
        try {
            if (isRecording) return
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBufferSize
            )
            if (audioRecord?.state == AudioRecord.STATE_INITIALIZED) {
                audioRecord!!.startRecording()
                isRecording = true
                Log.d(TAG, "Recording started — bufferSize=$minBufferSize")
            } else {
                Log.e(TAG, "AudioRecord init failed")
            }
        } catch (e: Exception) {
            Log.e(TAG, "startRecording: ${e.message}")
        }
    }

    fun stopRecording() {
        try {
            isRecording = false
            audioRecord?.stop()
            audioRecord?.release()
            audioRecord = null
        } catch (e: Exception) {
            Log.e(TAG, "stopRecording: ${e.message}")
        }
    }

    // ── Main Classification ──────────────────────────────────────────────────────

    fun classifyCurrentFrame(): Float {
        if (!isRecording || audioRecord == null || interpreter == null) {
            Log.w(TAG, "Not ready")
            return 0f
        }

        return try {
            // 1 — Read audio
            val raw = ShortArray(N_SAMPLES)
            var totalRead = 0
            val deadline = System.currentTimeMillis() + 1500L
            while (totalRead < N_SAMPLES &&
                System.currentTimeMillis() < deadline) {
                val n = audioRecord!!.read(raw, totalRead, N_SAMPLES - totalRead)
                if (n > 0) totalRead += n else break
            }

            if (totalRead < N_SAMPLES / 2) {
                Log.w(TAG, "Too few samples: $totalRead")
                return 0f
            }

            // 2 — Convert to float [-1, 1]
            val pcm = FloatArray(N_SAMPLES) { i ->
                if (i < totalRead) raw[i] / 32768f else 0f
            }

            val rms = sqrt(pcm.map { it.toDouble() * it }.average()).toFloat()
            Log.d(TAG, "RMS: ${"%.5f".format(rms)}")

            // 3 — Compute log mel spectrogram
            val melSpec = computeLogMelSpectrogram(pcm)

            // 4 — Delta and delta2, then MinMax normalize each channel
            val delta  = computeDelta(melSpec, order = 1)
            val delta2 = computeDelta(melSpec, order = 2)

            minMaxNormalize(melSpec)
            minMaxNormalize(delta)
            minMaxNormalize(delta2)

            // 5 — Stack into (128, 44, 3)
            val input3ch = Array(N_MELS) { m ->
                Array(TIME_FRAMES) { t ->
                    floatArrayOf(melSpec[m][t], delta[m][t], delta2[m][t])
                }
            }

            // Sanity check
            var vMin = Float.MAX_VALUE
            var vMax = Float.MIN_VALUE
            for (m in input3ch) for (t in m) for (v in t) {
                if (v < vMin) vMin = v
                if (v > vMax) vMax = v
            }
            Log.d(TAG, "Input range: [${"%.3f".format(vMin)}, ${"%.3f".format(vMax)}] — should be [0, 1]")

            // 6 — Run inference
            val modelInput  = Array(1) { input3ch }
            val modelOutput = Array(1) { FloatArray(CLASS_NAMES.size) }
            interpreter!!.run(modelInput, modelOutput)

            val probs = modelOutput[0]
            Log.d(TAG, "Probs: ${probs.mapIndexed { i, v ->
                "${CLASS_NAMES[i]}=${"%.3f".format(v)}"
            }.joinToString(" | ")}")

            // FIX: Only count an emergency class if it clears the per-class
            //      threshold. This stops softmax probability "leaking" from
            //      background into emergency classes during quiet moments.
            var score = 0f
            for (idx in EMERGENCY_INDICES) {
                if (probs[idx] >= PER_CLASS_MIN_CONFIDENCE) {
                    score += probs[idx]
                }
            }
            score = score.coerceIn(0f, 1f)

            val predicted = CLASS_NAMES[probs.indices.maxByOrNull { probs[it] }!!]
            Log.d(TAG, "Score: ${"%.3f".format(score)} | Predicted: $predicted")

            score

        } catch (e: Exception) {
            Log.e(TAG, "classifyCurrentFrame: ${e.message}")
            e.printStackTrace()
            0f
        }
    }

    // ── Log Mel Spectrogram ──────────────────────────────────────────────────────

    private fun computeLogMelSpectrogram(pcm: FloatArray): Array<FloatArray> {
        val spec = Array(N_MELS) { FloatArray(TIME_FRAMES) }

        for (t in 0 until TIME_FRAMES) {
            val start = t * HOP_LENGTH

            val frame = FloatArray(N_FFT)
            for (i in 0 until N_FFT) {
                val idx = start + i
                frame[i] = if (idx < pcm.size) pcm[idx] * hannWindow[i] else 0f
            }

            val power = rfftPower(frame)

            for (m in 0 until N_MELS) {
                var energy = 0f
                for (k in power.indices) {
                    energy += melFilterbank[m][k] * power[k]
                }
                spec[m][t] = log10(max(energy, 1e-10f))
            }
        }

        return spec
    }

    // ── Real FFT Power Spectrum ──────────────────────────────────────────────────

    private fun rfftPower(frame: FloatArray): FloatArray {
        val n    = frame.size
        val real = frame.copyOf(n)
        val imag = FloatArray(n)

        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tmp = real[i]; real[i] = real[j]; real[j] = tmp
            }
        }

        var len = 2
        while (len <= n) {
            val halfLen = len / 2
            val wReal = cos(-2.0 * PI / len).toFloat()
            val wImag = sin2(-2.0 * PI / len)
            var i = 0
            while (i < n) {
                var curReal = 1f
                var curImag = 0f
                for (k in 0 until halfLen) {
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val vR = real[i + k + halfLen] * curReal - imag[i + k + halfLen] * curImag
                    val vI = real[i + k + halfLen] * curImag + imag[i + k + halfLen] * curReal
                    real[i + k]           = uR + vR
                    imag[i + k]           = uI + vI
                    real[i + k + halfLen] = uR - vR
                    imag[i + k + halfLen] = uI - vI
                    val newCurReal = curReal * wReal - curImag * wImag
                    curImag = curReal * wImag + curImag * wReal
                    curReal = newCurReal
                }
                i += len
            }
            len = len shl 1
        }

        val numBins = n / 2 + 1
        return FloatArray(numBins) { i -> real[i] * real[i] + imag[i] * imag[i] }
    }

    // ── Mel Filterbank ───────────────────────────────────────────────────────────

    private fun buildMelFilterbank(): Array<FloatArray> {
        val numBins = N_FFT / 2 + 1
        val filters = Array(N_MELS) { FloatArray(numBins) }

        fun hzToMel(hz: Double) = 2595.0 * log10(1.0 + hz / 700.0)
        fun melToHz(mel: Double) = 700.0 * (Math.pow(10.0, mel / 2595.0) - 1.0)

        val melMin = hzToMel(FMIN.toDouble())
        val melMax = hzToMel(FMAX.toDouble())

        val melPoints = DoubleArray(N_MELS + 2) { i ->
            melMin + i * (melMax - melMin) / (N_MELS + 1)
        }

        val bins = IntArray(N_MELS + 2) { i ->
            val hz = melToHz(melPoints[i])
            ((N_FFT + 1) * hz / SAMPLE_RATE).toInt().coerceIn(0, numBins - 1)
        }

        for (m in 0 until N_MELS) {
            val left   = bins[m]
            val center = bins[m + 1]
            val right  = bins[m + 2]

            for (k in left until center) {
                if (center > left) {
                    filters[m][k] = (k - left).toFloat() / (center - left)
                }
            }
            for (k in center..right) {
                if (right > center && k < numBins) {
                    filters[m][k] = (right - k).toFloat() / (right - center)
                }
            }
        }

        Log.d(TAG, "Mel filterbank built — ${N_MELS} filters")
        return filters
    }

    // ── Delta Features ───────────────────────────────────────────────────────────

    private fun computeDelta(
        spec: Array<FloatArray>,
        order: Int = 1
    ): Array<FloatArray> {
        var result = spec.map { it.copyOf() }.toTypedArray()

        repeat(order) {
            val delta = Array(N_MELS) { FloatArray(TIME_FRAMES) }
            for (m in 0 until N_MELS) {
                for (t in 0 until TIME_FRAMES) {
                    val prev = result[m][max(0, t - 1)]
                    val next = result[m][min(TIME_FRAMES - 1, t + 1)]
                    delta[m][t] = (next - prev) / 2f
                }
            }
            result = delta
        }

        return result
    }

    // ── MinMax Normalization ─────────────────────────────────────────────────────

    private fun minMaxNormalize(spec: Array<FloatArray>) {
        var minVal = Float.MAX_VALUE
        var maxVal = -Float.MAX_VALUE

        for (row in spec) for (v in row) {
            if (v < minVal) minVal = v
            if (v > maxVal) maxVal = v
        }

        val range = maxVal - minVal + 1e-8f

        for (m in spec.indices) {
            for (t in spec[m].indices) {
                spec[m][t] = (spec[m][t] - minVal) / range
            }
        }

        Log.d(TAG, "MinMax normalized — min=${"%.4f".format(minVal)} " +
                "max=${"%.4f".format(maxVal)} range=${"%.4f".format(range)}")
    }

    // ── Helpers ──────────────────────────────────────────────────────────────────

    private fun sin2(x: Double) = kotlin.math.sin(x).toFloat()

    fun release() {
        stopRecording()
        interpreter?.close()
        interpreter = null
    }
}