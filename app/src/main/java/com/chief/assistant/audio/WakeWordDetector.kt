package com.chief.assistant.audio

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import kotlinx.coroutines.*
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

/**
 * WakeWordDetector — fully offline wake word detection via Vosk.
 *
 * Battery optimizations:
 *   - Grammar-restricted recognizer: only ["hey chief", "[unk]"]
 *     → ~60% less CPU vs full-vocabulary mode
 *   - 16 kHz mono PCM — minimum quality sufficient for keyword detection
 *   - VOICE_RECOGNITION audio source: hardware VAD on Qualcomm/MTK chips
 *   - Blocking read() loop — no polling or busy-wait
 *   - AudioRecord released immediately on stop()
 *   - PARTIAL_WAKE_LOCK held by the calling service (not here)
 *
 * The [onWakeWordDetected] callback is var so ChiefVoiceService can wire
 * it post-injection (avoids a circular dependency in the DI graph).
 */
class WakeWordDetector(
    private val context: Context,
    var onWakeWordDetected: () -> Unit,     // var: wired by service after inject
    private val onError: (String) -> Unit
) {
    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private var audioRecord: AudioRecord? = null
    private var listenJob: Job? = null
    private val internalScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        private const val TAG         = "WakeWordDetector"
        private const val SAMPLE_RATE = 16_000
        private val WAKE_VARIANTS     = setOf("hey chief", "hey chiefs", "chief")
        private val BUFFER_SIZE = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
    }

    fun initialize(modelAssetName: String): Boolean {
        return try {
            val dest = File(context.filesDir, "vosk-model")
            if (!dest.exists()) copyAssets(modelAssetName, dest.absolutePath)
            model      = Model(dest.absolutePath)
            recognizer = Recognizer(model, SAMPLE_RATE.toFloat()).apply {
                // Grammar mode = Vosk only scores these words → far lower CPU
                setGrammar("""["hey chief", "[unk]"]""")
                setMaxAlternatives(0)
            }
            Log.d(TAG, "Vosk model loaded OK")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Model load failed", e)
            onError("Voice model failed: ${e.message}")
            false
        }
    }

    fun startListening() {
        if (listenJob?.isActive == true) return
        val rec = recognizer ?: run { onError("Not initialized"); return }

        listenJob = internalScope.launch {
            val ar = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                BUFFER_SIZE
            ).also { it.startRecording() }
            audioRecord = ar

            Log.d(TAG, "Listening (buf=$BUFFER_SIZE, grammar=limited)")
            val buf = ShortArray(BUFFER_SIZE / 2)

            while (isActive && ar.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                val read = ar.read(buf, 0, buf.size)
                if (read <= 0) continue

                val bytes = toBytes(buf, read)
                val isEnd = rec.acceptWaveForm(bytes, bytes.size)
                val text  = if (isEnd) jsonText(rec.result, "text")
                            else       jsonText(rec.partialResult, "partial")

                if (text.isNotEmpty() && isWake(text)) {
                    Log.d(TAG, "WAKE: \"$text\"")
                    rec.reset()
                    withContext(Dispatchers.Main) { onWakeWordDetected() }
                }
            }
            Log.d(TAG, "Listen loop exited")
        }
    }

    fun stopListening() {
        listenJob?.cancel()
        listenJob = null
        try { audioRecord?.stop() } catch (_: Exception) {}
        audioRecord?.release()
        audioRecord = null
    }

    fun release() {
        stopListening()
        internalScope.cancel()
        recognizer?.close(); recognizer = null
        model?.close();      model      = null
    }

    private fun isWake(text: String) = WAKE_VARIANTS.any { text.lowercase().contains(it) }

    private fun jsonText(json: String, key: String): String = try {
        JSONObject(json).optString(key, "")
    } catch (_: Exception) { "" }

    private fun toBytes(shorts: ShortArray, len: Int): ByteArray {
        val b = ByteArray(len * 2)
        for (i in 0 until len) {
            b[i * 2]     = (shorts[i].toInt() and 0xFF).toByte()
            b[i * 2 + 1] = (shorts[i].toInt() shr 8 and 0xFF).toByte()
        }
        return b
    }

    private fun copyAssets(src: String, dst: String) {
        val files = context.assets.list(src) ?: return
        File(dst).mkdirs()
        files.forEach { name ->
            val s = "$src/$name"; val d = "$dst/$name"
            if ((context.assets.list(s)?.size ?: 0) > 0) copyAssets(s, d)
            else context.assets.open(s).use { i -> File(d).outputStream().use { i.copyTo(it) } }
        }
    }
}
