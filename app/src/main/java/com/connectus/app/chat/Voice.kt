package com.connectus.app.chat

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/** Records voice notes as AAC (m4a), 96 kbps mono. */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    val isRecording get() = recorder != null

    fun start(out: File): Boolean {
        cancel()
        return try {
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else {
                @Suppress("DEPRECATION") MediaRecorder()
            }
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(44_100)
            r.setAudioEncodingBitRate(96_000)
            r.setAudioChannels(1)
            r.setOutputFile(out.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            file = out
            startedAt = System.currentTimeMillis()
            true
        } catch (e: Exception) {
            recorder = null
            out.delete()
            false
        }
    }

    /** Returns the recorded file and its duration, or null if it was too short / failed. */
    fun stop(): Pair<File, Long>? {
        val r = recorder ?: return null
        val f = file
        val dur = System.currentTimeMillis() - startedAt
        recorder = null
        file = null
        val ok = runCatching { r.stop() }.isSuccess
        runCatching { r.release() }
        if (!ok || f == null || dur < 700) {
            f?.delete()
            return null
        }
        return f to dur
    }

    fun cancel() {
        val r = recorder ?: return
        recorder = null
        runCatching { r.stop() }
        runCatching { r.release() }
        file?.delete()
        file = null
    }
}

/** Plays one voice note / audio message at a time and exposes progress for the bubbles. */
object VoicePlayer {
    data class State(val id: String? = null, val playing: Boolean = false, val positionMs: Int = 0, val durationMs: Int = 0)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private var player: MediaPlayer? = null
    private var ticker: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun toggle(id: String, path: String) {
        val s = _state.value
        val p = player
        if (s.id == id && p != null) {
            if (p.isPlaying) {
                p.pause()
                _state.value = s.copy(playing = false)
            } else {
                p.start()
                _state.value = s.copy(playing = true)
                tick()
            }
            return
        }
        stop()
        runCatching {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            mp.setDataSource(path)
            mp.prepare()
            mp.setOnCompletionListener { stop() }
            mp.start()
            player = mp
            _state.value = State(id, true, 0, mp.duration)
            tick()
        }.onFailure { stop() }
    }

    fun seek(id: String, fraction: Float) {
        val p = player ?: return
        if (_state.value.id != id) return
        val pos = (p.duration * fraction).toInt()
        p.seekTo(pos)
        _state.value = _state.value.copy(positionMs = pos)
    }

    fun stop() {
        ticker?.cancel()
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        _state.value = State()
    }

    private fun tick() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                val p = player ?: break
                runCatching { _state.value = _state.value.copy(positionMs = p.currentPosition) }
                delay(200)
            }
        }
    }
}
