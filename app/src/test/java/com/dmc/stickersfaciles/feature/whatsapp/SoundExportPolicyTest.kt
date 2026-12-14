package com.dmc.stickersfaciles.feature.whatsapp

import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.feature.editor.audio.*
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Tests orchestration and policy; no claim of native encoding or external playback. */
class SoundExportPolicyTest {
    private val name = "s_" + "a".repeat(32) + "_000.opus"
    private val hash = "b".repeat(64)
    private fun sticker(animated: Boolean, sound: Boolean): Sticker {
        val visual = Asset("v", "vhash", "originals/vhash", "image/webp", 1, 512, 512, animated)
        return Sticker("id", "Nombre", if (animated) StickerType.ANIMATED else StickerType.STATIC, visual, true, 1, 1,
            if (sound) visual.copy(id = "a", hash = "audio", path = "originals/audio", mime = "audio/wav", animated = false) else null, if (sound) 25 else 0)
    }
    @Test fun staticSoundAndSilentMembersRemainStatic() {
        val members = listOf(sticker(false, true), sticker(false, false))
        assertEquals("STATIC", ExportProfile.kind(members));assertTrue(ExportProfile.member("STATIC", members.first()))
    }
    @Test fun animatedSoundAndSilentMembersRemainAnimated() {
        val members = listOf(sticker(true, true), sticker(true, false))
        assertEquals("ANIMATED", ExportProfile.kind(members));assertFalse(ExportProfile.member("STATIC", members.first()))
    }
    @Test fun mixedVisualPackagesRemainForbidden() { assertNull(ExportProfile.kind(listOf(sticker(false, true), sticker(true, true)))) }
    @Test fun normalExportPreservesAllAudioByDefault() {
        val source = listOf(sticker(false, true))
        assertEquals(source, SoundExportPolicy.members(source, SoundExportMode.INCLUDE))
    }
    @Test fun confirmedVisualCopyPreservesLibraryAndVisualMetadata() {
        val original = sticker(true, true)
        val copy = SoundExportPolicy.members(listOf(original), SoundExportMode.WITHOUT_SOUND_CONFIRMED).single()
        assertNotNull(original.audio);assertNull(copy.audio);assertEquals(0L, copy.audioOffsetMs)
        assertEquals(original.asset, copy.asset);assertEquals(original.favorite, copy.favorite);assertEquals(original.type, copy.type)
    }
    @Test fun officialSoundBoundaryAccepted() { assertTrue(SoundExportPolicy.metadata(name, "audio/ogg", 1_000_000, 10_000_000, hash)) }
    @Test fun excessBytesRejected() { assertFalse(SoundExportPolicy.metadata(name, "audio/ogg", 1_000_001, 10_000_000, hash)) }
    @Test fun excessDurationRejected() { assertFalse(SoundExportPolicy.metadata(name, "audio/ogg", 1, 10_000_001, hash)) }
    @Test fun m4aRequiresMp4Mime() {
        assertTrue(SoundExportPolicy.metadata(name.removeSuffix("opus") + "m4a", "audio/mp4", 1, 1, hash))
        assertFalse(SoundExportPolicy.metadata(name, "audio/mp4", 1, 1, hash))
    }
    @Test fun privateNamesAndHashesRejected() {
        listOf("../tone.opus", "drafts/tone.opus", name + "%2f", "tone.wav").forEach {
            assertFalse(SoundExportPolicy.metadata(it, "audio/ogg", 1, 1, hash))
        }
        assertFalse(SoundExportPolicy.metadata(name, "audio/ogg", 1, 1, "bad"))
    }
    @Test fun zeroLengthResourcesRejected() { assertFalse(SoundExportPolicy.metadata(name, "audio/ogg", 0, 1, hash)) }
    @Test fun opusAttemptIsFirstAndAacIsNotUnnecessarilyRun() = runBlocking {
        val attempts = mutableListOf<SoundEncoding>()
        assertEquals(SoundEncoding.OPUS, SoundExportPolicy.encode { attempts += it; it })
        assertEquals(listOf(SoundEncoding.OPUS), attempts)
    }
    @Test fun missingOpusEncoderFallsBackToValidatedAacAttempt() = runBlocking {
        val attempts = mutableListOf<SoundEncoding>()
        val result = SoundExportPolicy.encode { attempts += it; if (it == SoundEncoding.OPUS) throw AudioFailure(AudioIssue.CODEC); it }
        assertEquals(SoundEncoding.AAC, result);assertEquals(listOf(SoundEncoding.OPUS, SoundEncoding.AAC), attempts)
    }
    @Test fun bothMissingEncodersGiveSpecificError() = runBlocking {
        try { SoundExportPolicy.encode<Unit> { throw AudioFailure(AudioIssue.CODEC) };fail() }
        catch (e: ExportFailure) { assertEquals(ExportIssue.SOUND_ENCODER, e.issue) }
    }
    @Test fun invalidAlternativeIsNeverReportedSuccessful() = runBlocking {
        try { SoundExportPolicy.encode<Unit> { if (it == SoundEncoding.OPUS) throw AudioFailure(AudioIssue.CODEC);throw AudioFailure(AudioIssue.CORRUPT) };fail() }
        catch (e: ExportFailure) { assertEquals(ExportIssue.SOUND_FORMAT, e.issue) }
    }
    @Test fun durationFailureCannotTriggerSilentCropping() = runBlocking {
        try { SoundExportPolicy.encode<Unit> { throw AudioFailure(AudioIssue.DURATION) };fail() }
        catch (e: ExportFailure) { assertEquals(ExportIssue.SOUND_DURATION, e.issue) }
    }
    @Test fun cancellationStopsBeforeFallback() = runBlocking {
        var attempts = 0
        try { SoundExportPolicy.encode<Unit> { attempts++;throw CancellationException() };fail() }
        catch (_: CancellationException) { assertEquals(1, attempts) }
    }
    @Test fun resourceFailureStopsBeforeFallback() = runBlocking {
        var attempts = 0
        try { SoundExportPolicy.encode<Unit> { attempts++;throw AudioFailure(AudioIssue.RESOURCES) };fail() }
        catch (e: ExportFailure) { assertEquals(ExportIssue.STORAGE, e.issue);assertEquals(1, attempts) }
    }
    @Test fun oldClientComparisonIsNumeric() {
        assertEquals(SoundClientStatus.OLDER_VERSION, SoundClientCompatibility.status("2.26.48.9"))
        assertEquals(SoundClientStatus.OLDER_VERSION, SoundClientCompatibility.status("2.26.47.999"))
    }
    @Test fun supportedVersionDoesNotProvePlayback() {
        listOf("2.26.48.10", "2.26.48.77", "2.27.1.1", null, "unknown", "2.26.48.10-beta", "2.26.48.999999999999").forEach {
            assertEquals(SoundClientStatus.UNVERIFIED, SoundClientCompatibility.status(it))
        }
        assertFalse(SoundExportAvailability.physicalCompatibilityVerified);assertTrue(SoundExportAvailability.canPublish(true))
    }
    @Test fun consumerAndBusinessRemainIndependent() {
        assertNotEquals(ExportClient.CONSUMER.packageName, ExportClient.BUSINESS.packageName)
        assertEquals(OwnPackState.ADDED, ExportProfile.observed(true, 1))
        assertEquals(OwnPackState.UNKNOWN, ExportProfile.observed(true, null))
        assertFalse(SoundExportAvailability.physicalCompatibilityVerified)
    }
}
