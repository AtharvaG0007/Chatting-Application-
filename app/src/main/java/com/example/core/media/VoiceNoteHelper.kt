package com.example.core.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class VoiceNoteRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L

    fun start(): Boolean {
        return try {
            stopAndDiscard()
            val dir = File(context.cacheDir, "voice_notes").apply { mkdirs() }
            val file = File(dir, "vn_${UUID.randomUUID()}.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(16000)
            mr.setAudioEncodingBitRate(16000)
            mr.setMaxDuration(30_000)
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            outputFile = file
            startedAtMs = System.currentTimeMillis()
            true
        } catch (_: Exception) {
            stopAndDiscard()
            false
        }
    }

    suspend fun stopAndEncode(): Pair<String, Long>? = withContext(Dispatchers.IO) {
        val file = outputFile ?: return@withContext null
        val durationSec = ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceAtLeast(1L)
        try {
            recorder?.stop()
        } catch (_: Exception) {
            // Short tap recording may throw on stop
        } finally {
            runCatching { recorder?.release() }
            recorder = null
            outputFile = null
        }
        return@withContext try {
            if (!file.exists() || file.length() <= 0L) {
                null
            } else {
                val bytes = file.readBytes()
                file.delete()
                val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                if (encoded.length <= 82_000) {
                    "data:audio/mp4;base64,$encoded" to durationSec
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun stopAndDiscard() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        outputFile?.delete()
        outputFile = null
    }
}

class VoiceNotePlayer(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null
    private var tempFile: File? = null

    fun play(dataUri: String, onCompleted: () -> Unit, onError: () -> Unit) {
        stop()
        try {
            val base64 = dataUri.substringAfter("base64,", dataUri)
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val dir = File(context.cacheDir, "voice_play").apply { mkdirs() }
            val file = File(dir, "play_${UUID.randomUUID()}.m4a")
            file.writeBytes(bytes)
            tempFile = file

            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stop()
                    onCompleted()
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    onError()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = mp
        } catch (_: Exception) {
            stop()
            onError()
        }
    }

    fun stop() {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        tempFile?.delete()
        tempFile = null
    }
}
