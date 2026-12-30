package com.dmc.stickersfaciles.feature.editor

import java.io.*
import com.dmc.stickersfaciles.feature.editor.animation.*

object BackgroundLimits {
    const val MAX_FRAMES = 120
    const val MAX_MASK_BYTES = 16L * 1024 * 1024
}
data class TemporalMaskRef(val hash:String, val startUs:Long, val endUs:Long, val frames:Int) {
    fun validate() {
        require(hash.matches(Regex("[a-f0-9]{64}")) && startUs>=0 && endUs>startUs && frames in 1..BackgroundLimits.MAX_FRAMES)
    }
    fun covers(start:Long,end:Long)=start>=startUs && end<=endUs && end>start
}
data class TimedMask(val index:Int,val startUs:Long,val endUs:Long,val mask:EditMaskRef)
data class TemporalMasks(val sourceHash:String,val frames:List<TimedMask>) {
    fun validate() {
        require(sourceHash.matches(Regex("[a-f0-9]{64}")) && frames.size in 1..BackgroundLimits.MAX_FRAMES)
        var end=-1L;var index=-1;var bytes=0L
        frames.forEach {
            it.mask.validate()
            require(it.index>index && it.startUs>=0 && it.endUs>it.startUs && (end<0 || it.startUs==end))
            index=it.index;end=it.endUs;bytes+=it.mask.width.toLong()*it.mask.height+16
        }
        require(bytes<=BackgroundLimits.MAX_MASK_BYTES)
    }
    fun at(sourceUs:Long):EditMaskRef {
        validate()
        return frames.firstOrNull { sourceUs>=it.startUs && sourceUs<it.endUs }?.mask
            ?: throw IllegalArgumentException("No mask for source time")
    }
    fun encode():ByteArray {
        validate()
        return ByteArrayOutputStream().also { b -> DataOutputStream(b).use { o ->
            o.writeInt(0x5346544d);o.writeInt(1);o.writeUTF(sourceHash);o.writeInt(frames.size)
            frames.forEach { o.writeInt(it.index);o.writeLong(it.startUs);o.writeLong(it.endUs);o.writeUTF(it.mask.hash);o.writeInt(it.mask.width);o.writeInt(it.mask.height) }
        } }.toByteArray()
    }
    companion object {
        fun decode(bytes:ByteArray):TemporalMasks {
            require(bytes.size in 1..32768)
            return DataInputStream(ByteArrayInputStream(bytes)).use { i ->
                require(i.readInt()==0x5346544d && i.readInt()==1)
                val source=i.readUTF();val count=i.readInt();require(count in 1..BackgroundLimits.MAX_FRAMES)
                val result=TemporalMasks(source,List(count) { TimedMask(i.readInt(),i.readLong(),i.readLong(),EditMaskRef(i.readUTF(),i.readInt(),i.readInt())) })
                require(i.available()==0);result.validate();result
            }
        }
        fun selected(info:AnimationInfo,selection:AnimationSelection):List<SourceFrame> {
            require(selection.startUs>=0 && selection.endUs>selection.startUs && selection.endUs<=info.durationUs)
            require(info.frames.size in 1..AnimationCapabilities.MAX_TIMESTAMPS)
            val frames=mutableListOf<SourceFrame>()
            var lastEnd=0L
            info.frames.forEach { frame ->
                require(frame.index>=0 && frame.timestampUs>=lastEnd && frame.durationUs>0 && frame.timestampUs<=info.durationUs-frame.durationUs)
                lastEnd=frame.timestampUs+frame.durationUs
                if(frame.timestampUs<selection.endUs && lastEnd>selection.startUs) {
                    if(frames.size==BackgroundLimits.MAX_FRAMES) throw BackgroundFailure(BackgroundIssue.BUDGET)
                    frames+=frame
                }
            }
            if(frames.isEmpty()) throw BackgroundFailure(BackgroundIssue.BUDGET)
            return frames
        }
    }
}
enum class BackgroundIssue { UNAVAILABLE, MODEL, INFERENCE, RESOURCES, STORAGE, BUDGET, STALE }
class BackgroundFailure(val issue:BackgroundIssue,cause:Throwable?=null):Exception(issue.name,cause)
data class BackgroundProgress(val completed:Int,val total:Int)
