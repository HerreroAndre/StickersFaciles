package com.dmc.stickersfaciles.feature.editor.animation

import java.io.File
import java.nio.file.Files
import java.util.Base64
import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Test

/** Real encoded synthetic fixtures were independently decoded in the explicit libwebp host evaluation.
 * JVM tests validate timing/container metadata, not Android bitmap/codec execution. */
class AnimationLogicTest {
    private val gif = Base64.getDecoder().decode("R0lGODlhQABAAPAAAAAAAP8UFCH5BAkEAAAALAAAAABAAEAAQAj/AAEIHEiwoMGDCBMqXGgwgMMAAB5ClBjxYUWHDDNqjHhxokWKICFuHInwo0mMITGSXNnwpEeUJ1nKrNixZsqJM1netOkyp8+fQIMKzbmzqMqhCmEqfcmUI9KkPY0efXqwqVSPVBNG3To1a8ulPJV6HUu2rNmzOq1yxYl2bViRbd3uRPu2rsW2drfSBXvV6Vm5PfcCBiuYL9e9eQ0LTmy1MOOadCNLnky5suXLmIcOboq4b8jCag13JSs6NNu4pcM69nwXL2uYoB9TjCv7Y+TXL1dvvl0bNmrTdWnj9vt3d2uzxo8j7431N/PFw+EWT51SN3XlZYEbjT1cuPHM4MOLBB/vNSAAIfkECQwAAAAsAAAAAEAAQADAAAAAFP8UCP8AAQgcSLCgwYMIEypcyFBgAAABIj6UOFEiRIsRG2psiLFjRooXM24cqRCkSY8VH5JcSfAjypApJ7KcCbPmSZciaZKMafNlTp1AgwodSnQlTp43ZRZdmLTn0aVMnSLtCLXk06Ygq1q96vOn1pZTuX78Sras2bNoWWLt6tXsWrFpIUqd25as2LBK0bLFG5fu3r5vw8blu3YwYZ+GDz9NrJgnY784+0qeTLmy5cuYM88M7DQxZMdpG/d8zDmrXtEmAf+96bm0xcGfR4de/XJ27NSkaas8jfp16NtUZ9+da9v12NzDfZ/VDVovcJfIRRdnLjc65NbUYRuvaJ2z5u/gw4sDZxkQACH5BAkYAAAALAAAAABAAEAAwAAAABQU/wj/AAEIHEiwoMGDCBMqXMhQYYCHAB5ClBggokSLEBtq1EgRY8WOIDNuHHlw4sWQJieSXFkQ5ceTMEWyXPkyZc2bFmfOjInTpc6fQIMKHUrUo1GfHYsu7MnzaEWlDm06lQp1aVOkMqu2ZCoVpFaEWLte/Eq2rNmzaGlO5foybc6wPd1enZvVLNy1bvGGlat3rly2ev8C9il4cNPCfVPyvRvyb+K4eSNLnky5suXLmGka7pqXcUzBj40upssUsee6ZMWq/tiZ9FTQp5+m3Vx6tmvCaFcHNn0b9dfeVGeHbmxbN+6zxq+2Tq64+PCxwmPnLE5bdO7qXnkzhw1cdu7nJjOLBh9PvjzDgAA7")
    private val stillAnimation = Base64.getDecoder().decode("UklGRj4BAABXRUJQVlA4WAoAAAASAAAAPwAAPwAAQU5JTQYAAAAAAAAAAABBTk1GVgAAAAAAAAAAAD8AAD8AACgAAAJWUDhMPQAAAC8/wA8QFzAU8z8UAoKi50wP+AiKIkmN0IskBJw6t/YJJK+I/pNN2tiMvUQGWJebNqMQYxDjEFPQh71MMQEAQU5NRlYAAAAAAAAAAAA/AAA/AAB4AAACVlA4TD0AAAAvP8APEBcw/0MxFAKCoudMD/gIiiJJjdCLJAScOrf2CSSviP6TTdrYjL1ERpibdjlTENMQoxBj0Ie9zDABAEFOTUZWAAAAAAAAAAAAPwAAPwAA8AAAAlZQOEw9AAAALz/ADxAXMBRDMf8CgqLnTA/4CIoiSY3QiyQEnDq39gkkr4j+k03a2Iy9RIaYdrkpYxDjEFMQ09CHvUwwAQA=")
    private fun <T> file(bytes: ByteArray, block: (File) -> T): T {
        val file = Files.createTempFile("animation", ".input").toFile()
        try { file.writeBytes(bytes); return block(file) } finally { file.delete() }
    }
    private fun info(delays: List<Long> = listOf(40_000, 120_000, 240_000)): AnimationInfo {
        var t = 0L
        val frames = delays.mapIndexed { i, d -> SourceFrame(i, t, d).also { t += d } }
        return AnimationInfo(AnimationKind.GIF, gif.size.toLong(), 64, 64, t, frames, alpha = true)
    }
    @Test fun rawGifTimingsAndFramesMatchIndependentFixture() = file(gif) {
        val info = GifMetadata.inspect(it)
        assertEquals(3, info.frames.size); assertEquals(400_000, info.durationUs)
        assertEquals(listOf(40_000L, 120_000L, 240_000L), info.frames.map { f -> f.durationUs })
        assertEquals(64, info.width); assertTrue(info.alpha == true)
    }
    @Test(expected = Exception::class) fun truncatedGifRejected() { file(gif.copyOf(gif.size - 1)) { GifMetadata.inspect(it) } }
    @Test(expected = CancellationException::class) fun gifMetadataCanBeCancelled() { file(gif) { GifMetadata.inspect(it) { throw CancellationException() } } }
    @Test fun webpHasRealMultipleFramesAndAlpha() = file(stillAnimation) {
        val info = AnimatedWebp.inspect(it)
        assertEquals(3, info.frames.size); assertEquals(400, info.durationMs())
        assertTrue(info.alpha); assertEquals(0, info.loopCount)
    }
    @Test(expected = Exception::class) fun truncatedWebpRejected() { file(stillAnimation.copyOf(stillAnimation.size - 1)) { AnimatedWebp.inspect(it) } }
    @Test(expected = Exception::class) fun trailingWebpBytesRejected() { file(stillAnimation + byteArrayOf(0)) { AnimatedWebp.inspect(it) } }
    @Test(expected = Exception::class) fun outOfCanvasFrameRejected() {
        val bytes = stillAnimation.copyOf(); bytes[50] = 127
        file(bytes) { AnimatedWebp.inspect(it) }
    }
    @Test fun extractAndRemuxActualPayloads() = file(stillAnimation) { original ->
        val info = AnimatedWebp.inspect(original)
        file(byteArrayOf()) { output ->
            AnimatedWebp.Writer(output, 64, 64, 2, 1024 * 1024).use { writer ->
                info.frames.forEach { writer.add(AnimatedWebp.standalone(original, it), it.durationMs) }; writer.finish()
            }
            val result = AnimatedWebp.inspect(output)
            assertEquals(2, result.loopCount); assertEquals(400, result.durationMs()); assertEquals(3, result.frames.size)
        }
    }
    @Test(expected = Exception::class) fun writerRejectsSingleFrameAsAnimation() = file(stillAnimation) { source ->
        val info = AnimatedWebp.inspect(source)
        file(byteArrayOf()) { output ->
            AnimatedWebp.Writer(output, 64, 64, 0, 1024 * 1024).use { it.add(AnimatedWebp.standalone(source, info.frames.first()), 8); it.finish() }
        }
    }
    @Test(expected = Exception::class) fun writerRespectsOutputBudget() = file(stillAnimation) { source ->
        val info = AnimatedWebp.inspect(source)
        file(byteArrayOf()) { output -> AnimatedWebp.Writer(output, 64, 64, 0, 64).use { it.add(AnimatedWebp.standalone(source, info.frames.first()), 8) } }
    }
    @Test fun temporalCropIncludesPartialFirstAndLastFrames() {
        val plan = AnimationTimeline.plan(info(), AnimationSelection(20_000, 280_000), AnimationTarget.LOCAL)
        assertEquals(listOf(20,120,120), plan.map { it.durationMs }); assertEquals(listOf(0,1,2), plan.map { it.sourceIndex })
    }
    @Test fun speedPreservesVariableDurations() {
        val plan = AnimationTimeline.plan(info(), AnimationSelection(0, 400_000, 2000), AnimationTarget.LOCAL)
        assertEquals(listOf(20,60,120), plan.map { it.durationMs }); assertEquals(200, plan.sumOf { it.durationMs })
    }
    @Test fun cumulativeRoundingDoesNotDrift() {
        val source = info(List(300) { if (it % 3 == 2) 33_334L else 33_333L })
        val plan = AnimationTimeline.plan(source, AnimationSelection(0, source.durationUs), AnimationTarget.LOCAL)
        assertEquals(10_000, plan.sumOf { it.durationMs }); assertEquals(setOf(33,34), plan.map { it.durationMs }.toSet())
    }
    @Test fun frameReductionConservesDurationAndOrder() {
        val frames = List(1000) { PlannedFrame(it, it * 1_000L, 1) }
        val reduced = AnimationTimeline.reduce(frames, 8, 100)
        assertTrue(reduced.size <= 100); assertEquals(1000, reduced.sumOf { it.durationMs })
        assertTrue(reduced.all { it.durationMs >= 8 })
        assertEquals(reduced.sortedBy { it.sourceIndex }, reduced)
    }
    @Test fun shortTailIsMergedWithoutLosingTime() {
        val frames = listOf(PlannedFrame(0,0,8), PlannedFrame(1,8000,8), PlannedFrame(2,16000,1))
        assertEquals(listOf(8,9), AnimationTimeline.reduce(frames,8,600).map { it.durationMs })
    }
    @Test fun longAndLargeInputCanBeTrimmedForWhatsApp() {
        val source = info(List(100) { 1_000_000 }).copy(bytes = 100 * 1024 * 1024)
        val plan = AnimationTimeline.plan(source, AnimationSelection(50_000_000, 55_000_000), AnimationTarget.WHATSAPP)
        assertEquals(5000, plan.sumOf { it.durationMs }); assertEquals(5, plan.size)
    }
    @Test(expected = AnimationFailure::class) fun longSelectedIntervalRequiresExplicitTrim() {
        val source = info(List(11) { 1_000_000 })
        AnimationTimeline.plan(source, AnimationSelection(0,source.durationUs), AnimationTarget.WHATSAPP)
    }
    @Test(expected = IllegalArgumentException::class) fun emptyTrimRejected() { AnimationTimeline.plan(info(), AnimationSelection(1,1), AnimationTarget.LOCAL) }
    @Test(expected = IllegalArgumentException::class) fun trimOutsideSourceRejected() { AnimationTimeline.plan(info(), AnimationSelection(0,500_000), AnimationTarget.LOCAL) }
    @Test(expected = IllegalArgumentException::class) fun zeroSpeedRejected() { AnimationTimeline.plan(info(), AnimationSelection(0,400_000,0), AnimationTarget.LOCAL) }
    @Test(expected = IllegalArgumentException::class) fun overlappingTimestampsRejected() {
        val source = info().copy(frames=listOf(SourceFrame(0,0,100_000), SourceFrame(1,50_000,100_000)))
        AnimationTimeline.plan(source, AnimationSelection(0,150_000), AnimationTarget.LOCAL)
    }
    private fun facts(first: Int = 8, last: Int = 9992, loops: Int = 0, width: Int = 512) =
        AnimatedWebp.Info(width,512,loops,0,true,listOf(
            AnimatedWebp.Frame(0,0,width,512,first,2,0,0), AnimatedWebp.Frame(0,0,width,512,last,2,0,0)))
    @Test fun officialBoundaryFactsAreAccepted() { assertTrue(AnimatedWhatsAppProfile.validate(facts(),512000).isEmpty()) }
    @Test fun sevenMillisecondFrameRejectedButEightAccepted() {
        assertTrue(AnimationIssue.DURATION in AnimatedWhatsAppProfile.validate(facts(first=7),100))
        assertTrue(AnimatedWhatsAppProfile.validate(facts(),100).isEmpty())
    }
    @Test fun durationAndBytesOneBeyondLimitRejected() {
        assertTrue(AnimationIssue.DURATION in AnimatedWhatsAppProfile.validate(facts(last=9993),100))
        assertTrue(AnimationIssue.TOO_LARGE in AnimatedWhatsAppProfile.validate(facts(),512001))
    }
    @Test fun wrongDimensionsAndFiniteLoopsRejectedByConservativeProfile() {
        assertTrue(AnimationIssue.FORMAT in AnimatedWhatsAppProfile.validate(facts(width=511),100))
        assertTrue(AnimationIssue.DURATION in AnimatedWhatsAppProfile.validate(facts(loops=1),100))
    }
    @Test fun missingAlphaAndEmptyOutputAreRejected() {
        val opaque = AnimatedWebp.Info(512,512,0,0,false,facts().frames)
        assertTrue(AnimationIssue.FORMAT in AnimatedWhatsAppProfile.validate(opaque,100))
        assertTrue(AnimationIssue.FORMAT in AnimatedWhatsAppProfile.validate(facts(),0))
    }
    @Test fun localSelectionMayExceedWhatsAppDurationWithoutRejectingInput() {
        val source = info(List(20) { 1_000_000 })
        val plan = AnimationTimeline.plan(source,AnimationSelection(0,source.durationUs),AnimationTarget.LOCAL)
        assertEquals(20_000,plan.sumOf { it.durationMs })
    }
    @Test fun manyVariableFramesRemainBoundedWithoutDroppingDuration() {
        val source = info(List(5000) { if (it % 2 == 0) 1000L else 3000L })
        val plan = AnimationTimeline.plan(source,AnimationSelection(0,source.durationUs),AnimationTarget.WHATSAPP)
        assertTrue(plan.size <= AnimationCapabilities.MAX_OUTPUT_FRAMES)
        assertEquals(10_000,plan.sumOf { it.durationMs })
        assertTrue(plan.zipWithNext().all { (a,b) -> a.sourceIndex < b.sourceIndex })
    }
    @Test(expected = IllegalArgumentException::class) fun invalidTransformRejectedBeforeRendering() {
        FrameTransform(angle=Float.NaN).validate()
    }
    @Test fun localLimitsAreSeparateFromWhatsAppAndInput() {
        assertTrue(AnimationCapabilities.LOCAL_MAX_BYTES > AnimationCapabilities.WHATSAPP_MAX_BYTES)
        assertTrue(AnimationCapabilities.LOCAL_MAX_DURATION_MS > AnimationCapabilities.WHATSAPP_MAX_DURATION_MS)
        assertTrue(AnimationCapabilities.MAX_INPUT_BYTES > AnimationCapabilities.LOCAL_MAX_BYTES)
        assertEquals(listOf("video/mp4","image/gif","image/webp"), AnimationCapabilities.inputMimes)
    }
}
