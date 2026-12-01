package ru.prorabprime.assistantprototype

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class VoiceCapture {
    @Volatile
    private var stop = false

    @Volatile
    var discarded = false
        private set

    fun discard() {
        discarded = true
        stop()
    }

    fun stop() {
        stop = true
    }

    @SuppressLint("MissingPermission")
    fun record(): ByteArray {
        val minimum = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        check(minimum > 0) { "Микрофон недоступен." }
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minimum,
        )
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(minimum)
        try {
            check(recorder.state == AudioRecord.STATE_INITIALIZED) { "Микрофон недоступен." }
            recorder.startRecording()
            while (!stop && output.size() < MAX_BYTES) {
                val count = recorder.read(buffer, 0, minOf(buffer.size, MAX_BYTES - output.size()))
                check(count >= 0) { "Запись не удалась." }
                output.write(buffer, 0, count)
            }
        } finally {
            if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop()
            recorder.release()
        }
        check(output.size() > 0) { "Запись пустая." }
        return waveHeader(output.size()) + output.toByteArray()
    }

    private fun waveHeader(bytes: Int): ByteArray = ByteBuffer.allocate(HEADER_SIZE)
        .order(ByteOrder.LITTLE_ENDIAN)
        .put("RIFF".encodeToByteArray()).putInt(bytes + HEADER_SIZE - RIFF_PREFIX_SIZE)
        .put("WAVEfmt ".encodeToByteArray()).putInt(PCM_HEADER_SIZE)
        .putShort(1).putShort(1).putInt(RATE).putInt(RATE * SAMPLE_BYTES)
        .putShort(SAMPLE_BYTES.toShort()).putShort(PCM_BITS)
        .put("data".encodeToByteArray()).putInt(bytes)
        .array()

    private companion object {
        const val RATE = 16_000
        const val SAMPLE_BYTES = 2
        const val PCM_BITS: Short = 16
        const val MAX_SECONDS = 60
        const val MAX_BYTES = RATE * SAMPLE_BYTES * MAX_SECONDS
        const val HEADER_SIZE = 44
        const val RIFF_PREFIX_SIZE = 8
        const val PCM_HEADER_SIZE = 16
    }
}
