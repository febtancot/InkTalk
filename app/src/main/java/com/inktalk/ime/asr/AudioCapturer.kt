package com.inktalk.ime.asr

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.util.concurrent.atomic.AtomicBoolean

/** Device boundary permits deterministic failure and stop/drain tests without a microphone. */
internal interface AudioCaptureDevice {
    fun start()
    fun read(buffer: ByteArray, offset: Int, count: Int): Int
    fun stop()
    fun release()
}

/** 16 kHz mono PCM16, normally delivered in 200 ms chunks. */
class AudioCapturer internal constructor(
    private val createDevice: () -> AudioCaptureDevice,
    val chunkBytes: Int,
) {
    constructor(sampleRate: Int = 16000, chunkMs: Int = 200) : this(
        { AndroidCaptureDevice(sampleRate, sampleRate * 2 * chunkMs / 1000) },
        sampleRate * 2 * chunkMs / 1000,
    )

    interface Listener {
        fun onChunk(pcm: ByteArray)
        fun onLevel(level: Int)
        fun onError(message: String)
    }

    private class CaptureRun(val device: AudioCaptureDevice) {
        val running = AtomicBoolean(true)
        lateinit var worker: Thread
    }

    @Volatile private var active: CaptureRun? = null

    @Synchronized
    fun start(listener: Listener) {
        if (active != null) return
        val device = try {
            createDevice()
        } catch (error: Exception) {
            listener.onError("无法初始化录音：${error.message}")
            return
        }
        val run = CaptureRun(device)
        run.worker = Thread({ capture(run, listener) }, "inktalk-audio").apply { isDaemon = true }
        active = run
        run.worker.start()
    }

    private fun capture(run: CaptureRun, listener: Listener) {
        var failure: Exception? = null
        try {
            run.device.start()
            val buffer = ByteArray(chunkBytes)
            var emptyReads = 0
            while (run.running.get()) {
                var offset = 0
                while (offset < buffer.size && run.running.get()) {
                    val count = run.device.read(buffer, offset, buffer.size - offset)
                    if (count < 0) {
                        if (run.running.get()) error("录音读取失败（code=$count）")
                        break
                    }
                    if (count == 0) {
                        if (++emptyReads >= 20) error("录音未返回音频数据")
                        Thread.sleep(5)
                        continue
                    }
                    emptyReads = 0
                    offset += count
                }
                // A stop requested during read must still deliver the bytes already captured.
                if (offset > 0) {
                    listener.onChunk(buffer.copyOf(offset))
                    listener.onLevel(computeLevel(buffer, offset))
                }
            }
        } catch (error: Exception) {
            failure = error
        } finally {
            run.running.set(false)
            runCatching { run.device.stop() }
            runCatching { run.device.release() }
            synchronized(this) { if (active === run) active = null }
        }
        failure?.let { listener.onError("录音失败：${it.message}") }
    }

    /** Returns true only after the final captured chunk has been delivered and resources released. */
    fun stop(): Boolean {
        val run = active ?: return true
        run.running.set(false)
        if (Thread.currentThread() === run.worker) return false
        run.worker.join(1500)
        if (run.worker.isAlive) {
            // A broken device must not be allowed to send audio after the protocol's final frame.
            runCatching { run.device.stop() }
            run.worker.join(200)
        }
        return !run.worker.isAlive
    }

    private fun computeLevel(buffer: ByteArray, length: Int): Int {
        if (length < 2) return 0
        var sum = 0.0
        var index = 0
        while (index + 1 < length) {
            val sample = (buffer[index + 1].toInt() shl 8) or (buffer[index].toInt() and 0xff)
            sum += sample * sample
            index += 2
        }
        return (kotlin.math.sqrt(sum / (length / 2)) / 32768.0 * 300).toInt().coerceIn(0, 100)
    }
}

@SuppressLint("MissingPermission")
private class AndroidCaptureDevice(sampleRate: Int, chunkBytes: Int) : AudioCaptureDevice {
    private val recorder: AudioRecord

    init {
        val minimum = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        check(minimum > 0) { "不支持的录音格式（code=$minimum）" }
        recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, sampleRate,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minimum, chunkBytes * 4),
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            error("录音初始化失败")
        }
    }

    override fun start() = recorder.startRecording()
    override fun read(buffer: ByteArray, offset: Int, count: Int): Int = recorder.read(buffer, offset, count)
    override fun stop() = recorder.stop()
    override fun release() = recorder.release()
}
