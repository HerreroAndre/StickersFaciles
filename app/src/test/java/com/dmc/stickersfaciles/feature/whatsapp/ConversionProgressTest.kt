package com.dmc.stickersfaciles.feature.whatsapp

import com.dmc.stickersfaciles.core.media.*
import com.dmc.stickersfaciles.feature.editor.animation.*
import com.dmc.stickersfaciles.feature.editor.audio.AudioProgress
import com.dmc.stickersfaciles.feature.whatsapp.export.data.ExportProgress
import org.junit.Assert.*
import org.junit.Test

class ConversionProgressTest {
    @Test fun unknownWorkNeverFabricatesPercentage() {
        assertNull(MediaProgress(completed=100,total=0).fraction)
        assertNull(MediaProgress(total=-1).fraction)
    }
    @Test fun measuredFractionIsClampedAndDoesNotOverflow() {
        assertEquals(0.5f,MediaProgress(completed=5,total=10).fraction!!,0f)
        assertEquals(0f,MediaProgress(completed=-1,total=10).fraction!!,0f)
        assertEquals(1f,MediaProgress(completed=Long.MAX_VALUE,total=1).fraction!!,0f)
    }
    @Test fun commitHasNoExplicitCancellationWhileProcessingKeepsIt() {
        assertFalse(MediaProgress(MediaStage.SAVING).canCancel)
        MediaStage.entries.filter { it!=MediaStage.SAVING }.forEach { assertTrue(MediaProgress(it).canCancel) }
    }
    @Test fun frameProgressKeepsMemberIdentityAndDoesNotPretendOverallTime() {
        val item=ExportProgress(2,4,3)
        val visual=item.visual(AnimationProgress(20,100,2))
        assertEquals(2,visual.completed);assertEquals(4,visual.total);assertEquals(3,visual.position)
        assertEquals(0.2f,visual.media.fraction!!,0f);assertEquals(2,visual.media.attempt)
    }
    @Test fun audioReplacesFramePercentageAndUnknownEncodeIsIndeterminate() {
        val item=ExportProgress(1,4,2).visual(AnimationProgress(90,100,1))
        val audio=item.audio(AudioProgress(25_000,100_000))
        assertEquals(MediaStage.AUDIO,audio.media.stage)
        assertEquals(0.25f,audio.media.fraction!!,0f)
        assertNull(audio.audio(AudioProgress(0,0)).media.fraction)
        assertEquals(2,audio.position)
    }
    @Test fun validatingAndSavingNeverKeepOldHundredPercent() {
        val item=ExportProgress(2,4,3).visual(AnimationProgress(100,100,1))
        assertNull(item.stage(MediaStage.VALIDATING).media.fraction)
        assertNull(item.stage(MediaStage.SAVING).media.fraction)
    }
    @Test fun exportWithoutCustomRenderingDecodesOnlyRequiredResolution() {
        assertEquals(512,AnimationEncodingPolicy.decodeSide(AnimationTarget.WHATSAPP,false))
        assertEquals(1024,AnimationEncodingPolicy.decodeSide(AnimationTarget.WHATSAPP,true))
        assertEquals(1024,AnimationEncodingPolicy.decodeSide(AnimationTarget.LOCAL,false))
        assertEquals(1024,AnimationEncodingPolicy.decodeSide(AnimationTarget.LOCAL,true))
    }
    @Test fun conversionOptimizationKeepsTimingAttemptPolicyUnchanged() {
        val attempts=AnimationEncodingPolicy.attempts(30,AnimationTarget.WHATSAPP)
        assertEquals(listOf(8,8,8,8,50,84),attempts.map { it.minimumFrameMs })
        assertEquals(listOf(-1,90,80,70,60,50),attempts.map { it.quality })
    }
}
