package com.dmc.stickersfaciles.feature.editor.audio.lab

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.dmc.stickersfaciles.feature.editor.audio.*
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Only debug until explicit recording UX is integrated in 6B. No foreground/background service. */
class AudioRecorder(private val context: Context) {
    private val stopped = AtomicBoolean(true)
    @Volatile private var device: AudioRecord? = null
    fun stop() { stopped.set(true); runCatching { device?.stop() } }
    suspend fun record(workspace: AudioWorkspace, duration: (Long) -> Unit): File = withContext(Dispatchers.IO) {
        if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            throw AudioFailure(AudioIssue.PERMISSION)
        check(stopped.compareAndSet(true,false))
        val file = workspace.fresh("wav")
        var success = false
        try {
            val minimum = AudioRecord.getMinBufferSize(AudioCapabilities.RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT)
            if(minimum <= 0) throw AudioFailure(AudioIssue.MICROPHONE)
            val recorder = AudioRecord(MediaRecorder.AudioSource.MIC,AudioCapabilities.RATE,AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,maxOf(minimum,16384)); device = recorder
            if(recorder.state != AudioRecord.STATE_INITIALIZED) throw AudioFailure(AudioIssue.MICROPHONE)
            recorder.startRecording()
            if(recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) throw AudioFailure(AudioIssue.MICROPHONE)
            var samples = 0L
            RandomAccessFile(file,"rw").use { output ->
                output.setLength(44); output.seek(44)
                val buffer = ShortArray(AudioCapabilities.BLOCK_SAMPLES)
                val bytes = ByteArray(buffer.size*2)
                val max = PcmAudio.sampleAt(AudioCapabilities.LOCAL_MAX_US,AudioCapabilities.RATE)
                while(!stopped.get() && samples < max) {
                    currentCoroutineContext().ensureActive()
                    val n = recorder.read(buffer,0,minOf(buffer.size.toLong(),max-samples).toInt(),AudioRecord.READ_BLOCKING)
                    if(n <= 0) { if(stopped.get()) break else throw AudioFailure(AudioIssue.MICROPHONE) }
                    repeat(n) { bytes[it*2] = buffer[it].toByte(); bytes[it*2+1] = (buffer[it].toInt() shr 8).toByte() }
                    output.write(bytes,0,n*2); samples += n; duration(samples*1_000_000/AudioCapabilities.RATE)
                }
            }
            if(samples == 0L) throw AudioFailure(AudioIssue.MICROPHONE)
            PcmAudio.finishWav(file,samples); success = true; file
        } finally {
            stop(); device?.release(); device = null
            if(!success) file.delete()
        }
    }
}
