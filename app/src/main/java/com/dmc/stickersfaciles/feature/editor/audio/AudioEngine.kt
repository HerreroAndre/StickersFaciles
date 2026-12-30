package com.dmc.stickersfaciles.feature.editor.audio

import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class AudioWorkspace(val directory: File) {
    init { check(directory.isDirectory || directory.mkdirs()) }
    fun fresh(extension: String): File { require(extension.matches(Regex("[a-z0-9]+"))); return File(directory, UUID.randomUUID().toString()+"."+extension) }
    suspend fun import(open: () -> java.io.InputStream?): Pair<File,String> = withContext(Dispatchers.IO) {
        val file = fresh("source")
        var complete = false
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            (open() ?: throw AudioFailure(AudioIssue.ACCESS)).use { input ->
                file.outputStream().use { output ->
                    val block = ByteArray(32768); var total = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(block); if (count < 0) break
                        total += count
                        if (total > AudioCapabilities.MAX_INPUT_BYTES) throw AudioFailure(AudioIssue.TOO_LARGE)
                        digest.update(block,0,count); output.write(block,0,count)
                    }
                    if (total == 0L) throw AudioFailure(AudioIssue.CORRUPT)
                    output.fd.sync()
                }
            }
            complete = true
            file to digest.digest().joinToString("") { "%02x".format(it) }
        } finally { if(!complete) file.delete() }
    }
}

/** No Room, navigation, Compose or WhatsApp client dependencies. Owns only its per-operation temporary files. */
class AudioEngine(private val inspector: AudioInspector = AudioInspector(),
    private val decoder: AudioDecoder = AudioDecoder(), private val encoder: AudioEncoder = AudioEncoder(),
    private val diagnostic: (String) -> Unit = {}) {
    private val mutex = Mutex()
    suspend fun process(source: File, trackIndex: Int, selection: AudioSelection, target: AudioTarget,
        workspace: AudioWorkspace, encoding: SoundEncoding? = null, waveformRequired: Boolean = true, progress: (AudioProgress) -> Unit = {}): AudioResult =
        withContext(Dispatchers.IO) { mutex.withLock {
            val wav = workspace.fresh("wav"); val temporary = mutableListOf(wav)
            var published: File? = null
            var stage = "inspect"
            try {
                val info = inspector.inspect(source)
                val track = info.tracks.singleOrNull { it.index == trackIndex } ?: throw AudioFailure(AudioIssue.NO_AUDIO)
                stage = "plan"
                val plan = selection.plan(track.durationUs,target)
                diagnostic("process fromUs=${plan.fromUs} toUs=${plan.toUs} durationUs=${plan.durationUs} trackStartUs=${track.startUs} leadUs=${plan.leadUs}")
                if (workspace.directory.usableSpace < AudioCapabilities.LOCAL_MAX_BYTES * 3) throw AudioFailure(AudioIssue.RESOURCES)
                val count = PcmAudio.sampleAt(plan.durationUs,AudioCapabilities.RATE)
                val lead = PcmAudio.sampleAt(plan.leadUs,AudioCapabilities.RATE)
                val content = PcmAudio.sampleAt(plan.toUs-plan.fromUs,AudioCapabilities.RATE)
                if (count < 1 || content < 1) throw AudioFailure(AudioIssue.DURATION)
                var peak = 0; var decodedSamples = 0L
                RandomAccessFile(wav,"rw").use { out ->
                    out.setLength(44+count*2) // Sparse/zero initialized silence, bounded to 2.88MB.
                    var next = 0L
                    stage = "decode"
                    decoder.decode(source,track,plan.fromUs,plan.toUs,diagnostic=diagnostic) { samples,time,rate ->
                        currentCoroutineContext().ensureActive()
                        if(samples.isNotEmpty()) {
                            val blockEnd = time + samples.size * 1_000_000L / rate
                            // Timestamp gaps use the already-zero file, not an unbounded in-memory silence block.
                            if(plan.fromUs + next * 1_000_000 / AudioCapabilities.RATE < time)
                                next = minOf(content,PcmAudio.sampleAt(maxOf(0,time-plan.fromUs),AudioCapabilities.RATE))
                            val writeFrom = next
                            val converted = java.io.ByteArrayOutputStream()
                            while (next < content) {
                                val sourceTime = plan.fromUs + next*1_000_000/AudioCapabilities.RATE
                                if (sourceTime >= blockEnd) break
                                if (sourceTime < time) {
                                    // A real timestamp gap remains silence; never shift subsequent samples.
                                    converted.write(0); converted.write(0); next++; continue
                                }
                                val offset = (sourceTime-time)*rate/1_000_000.0
                                val first = offset.toInt().coerceIn(0,samples.lastIndex)
                                val second = minOf(first+1,samples.lastIndex)
                                val value = (samples[first]+(samples[second]-samples[first])*(offset-first)).toInt().coerceIn(-32768,32767).toShort()
                                converted.write(value.toInt() and 255); converted.write((value.toInt() shr 8) and 255)
                                peak = maxOf(peak,kotlin.math.abs(value.toInt())); next++; decodedSamples++
                            }
                            out.seek(44+(lead+writeFrom)*2); out.write(converted.toByteArray())
                            progress(AudioProgress(minOf(plan.durationUs,(lead+next)*1_000_000/AudioCapabilities.RATE),plan.durationUs))
                        }
                    }
                    stage = "decode_coverage"
                    diagnostic("process expectedSamples=$content endSample=$next decodedSamples=$decodedSamples")
                    if(decodedSamples == 0L || next < content- minOf(2400L,content/10)) throw AudioFailure(AudioIssue.CORRUPT)
                    val gain = PcmAudio.normalizedGain(peak,selection.gain,selection.normalize)
                    val bytes = ByteArray(AudioCapabilities.BLOCK_SAMPLES*2)
                    var position = 0L
                    // Identity gain leaves every PCM16 sample unchanged; avoid a redundant read/write pass.
                    while(gain != 1f && position < count) {
                        currentCoroutineContext().ensureActive()
                        val size = minOf(bytes.size.toLong(),(count-position)*2).toInt()
                        out.seek(44+position*2); out.readFully(bytes,0,size)
                        for(i in 0 until size step 2) {
                            val sample = ((bytes[i].toInt() and 255) or (bytes[i+1].toInt() shl 8)).toShort()
                            val adjusted = PcmAudio.gain(sample,gain).toInt()
                            bytes[i] = adjusted.toByte(); bytes[i+1] = (adjusted shr 8).toByte()
                        }
                        out.seek(44+position*2); out.write(bytes,0,size); position += size/2
                    }
                }
                stage = "waveform"
                PcmAudio.finishWav(wav,count)
                progress(AudioProgress(0,0)) // Remaining waveform/encoding/validation work has no reliable sample percentage.
                val waveform = if(waveformRequired) waveform(wav,count) else emptyList()
                var result = wav
                var actualDuration = count * 1_000_000 / AudioCapabilities.RATE
                if (encoding != null) {
                    stage = "encoder_availability"
                    if(!encoder.available(encoding)) throw AudioFailure(AudioIssue.CODEC)
                    val rates = if(encoding == SoundEncoding.OPUS) listOf(32000,24000) else listOf(64000,48000)
                    var accepted: File? = null
                    for(rate in rates) {
                        val file = workspace.fresh(encoding.extension); temporary += file
                        stage = "encode"
                        encoder.encode(wav,file,encoding,rate,diagnostic)
                        if(target == AudioTarget.WHATSAPP && file.length() > AudioCapabilities.WHATSAPP_MAX_BYTES) continue
                        stage = "encoded_validation"
                        actualDuration = validate(file,encoding,target,plan.durationUs)
                        accepted = file; break
                    }
                    result = accepted ?: throw AudioFailure(AudioIssue.TOO_LARGE)
                }
                currentCoroutineContext().ensureActive()
                val final = workspace.fresh(result.extension)
                try { Files.move(result.toPath(),final.toPath(),StandardCopyOption.ATOMIC_MOVE) }
                catch(_:java.nio.file.AtomicMoveNotSupportedException) { Files.move(result.toPath(),final.toPath()) }
                published = final
                progress(AudioProgress(plan.durationUs,plan.durationUs))
                AudioResult(final,actualDuration,hash(final),waveform,encoding)
            } catch(e: CancellationException) { published?.delete(); throw e }
            catch(e: AudioFailure) { diagnostic("process failure stage=$stage issue=${e.issue} cause=${e.cause?.javaClass?.simpleName ?: "none"}"); published?.delete(); throw e }
            catch(e: android.media.MediaCodec.CodecException) { diagnostic("process failure stage=$stage codecError=${e.errorCode} recoverable=${e.isRecoverable} transient=${e.isTransient}"); published?.delete(); throw AudioFailure(AudioIssue.CODEC,e) }
            catch(e: OutOfMemoryError) { published?.delete(); throw AudioFailure(AudioIssue.RESOURCES,e) }
            catch(e: java.io.IOException) { published?.delete(); throw AudioFailure(AudioIssue.RESOURCES,e) }
            catch(e: Exception) { diagnostic("process failure stage=$stage exception=${e.javaClass.simpleName}"); published?.delete(); throw AudioFailure(AudioIssue.PROCESSING,e) }
            finally { temporary.forEach { it.delete() } }
        } }

    suspend fun validate(file: File, encoding: SoundEncoding, target: AudioTarget, expectedUs: Long? = null): Long {
        currentCoroutineContext().ensureActive()
        var validationStage = "extension"
        try {
        if(file.extension != encoding.extension) throw AudioFailure(AudioIssue.FORMAT)
        validationStage = "container"
        val structuralUs = if(encoding == SoundEncoding.OPUS) SoundContainer.opus(file).durationUs else { SoundContainer.m4a(file); null }
        validationStage = "inspect"
        val info = inspector.inspect(file)
        validationStage = "track"
        require(!info.hasVideo && info.tracks.size == 1 && info.tracks.single().mime == encoding.mime)
        val track = info.tracks.single()
        val duration = structuralUs ?: track.durationUs
        validationStage = "duration"
        diagnostic("validate facts encoding=${encoding.name} structuralUs=${structuralUs ?: -1} trackUs=${track.durationUs} expectedUs=${expectedUs ?: -1} bytes=${file.length()}")
        val limit = if(target == AudioTarget.WHATSAPP) AudioCapabilities.WHATSAPP_MAX_US else AudioCapabilities.LOCAL_MAX_US
        if(duration !in 1..limit) throw AudioFailure(AudioIssue.DURATION)
        if(expectedUs != null && kotlin.math.abs(duration-expectedUs) > 80_000) throw AudioFailure(AudioIssue.DURATION)
        // Bound the full-decode pass even when an Ogg granule disagrees with extractor metadata.
        if(kotlin.math.abs(track.durationUs-duration) > 80_000) throw AudioFailure(AudioIssue.CORRUPT)
        if(file.length() > (if(target == AudioTarget.WHATSAPP) AudioCapabilities.WHATSAPP_MAX_BYTES else AudioCapabilities.LOCAL_MAX_BYTES)) throw AudioFailure(AudioIssue.TOO_LARGE)
        if(target == AudioTarget.WHATSAPP) {
            SoundProfile.validate(file.name,file.length(),duration)
            if(encoding==SoundEncoding.AAC) {
                // The official importer reads M4A duration with this API, not MediaExtractor alone.
                val metadataMs=withContext(Dispatchers.IO) {
                    val reader=android.media.MediaMetadataRetriever()
                    try {
                        reader.setDataSource(file.absolutePath)
                        reader.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    } catch(_:Exception) { null }
                    finally { reader.release() }
                }
                diagnostic("validate AAC metadataDurationMs="+(metadataMs ?: -1))
                SoundProfile.aacMetadataDurationMs(metadataMs)
            }
        }
        validationStage = "decode"
        var samples = 0L; var decodedTo = 0L
        decoder.decode(file,track,0,track.durationUs) { block,time,rate ->
            samples += block.size
            decodedTo = maxOf(decodedTo,time + block.size * 1_000_000L / rate)
        }
        if(samples == 0L || decodedTo < duration - 80_000) throw AudioFailure(AudioIssue.CORRUPT)
        return duration
        } catch (e: SoundContainer.OpusFailure) {
            diagnostic("validate rejected encoding=${encoding.name} stage=$validationStage check=${e.check} page=${e.page}")
            throw AudioFailure(AudioIssue.CORRUPT, e)
        } catch (e: AudioFailure) {
            diagnostic("validate rejected encoding=${encoding.name} stage=$validationStage issue=${e.issue}")
            throw e
        } catch (e: IllegalArgumentException) {
            diagnostic("validate rejected encoding=${encoding.name} stage=$validationStage exception=IllegalArgumentException")
            throw AudioFailure(AudioIssue.FORMAT, e)
        }
    }
    private suspend fun waveform(wav: File,count: Long): List<Float> {
        val wave = AudioWaveform(count)
        RandomAccessFile(wav,"r").use { input ->
            input.seek(44); val bytes = ByteArray(AudioCapabilities.BLOCK_SAMPLES*2)
            while(input.filePointer < input.length()) {
                currentCoroutineContext().ensureActive()
                val n = input.read(bytes)
                wave.append(ShortArray(n/2) { i -> ((bytes[i*2].toInt() and 255) or (bytes[i*2+1].toInt() shl 8)).toShort() })
            }
        }
        return wave.values()
    }
    companion object {
        fun hash(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { stream -> val bytes = ByteArray(32768); while(true) { val n=stream.read(bytes); if(n<0) break; digest.update(bytes,0,n) } }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
