package com.dmc.stickersfaciles.feature.whatsapp.lab

import org.junit.Assert.*
import org.junit.Test

class PocLogicTest {
    private fun image(name: String = "poc_v1_1.webp") = TestImage(name, "image/webp", 512, 512, 102400, true)
    private val icon get() = TestImage(PocContract.icon(1), "image/png", 96, 96, 51200, true)
    private fun images(count: Int) = (1..count).map { image("poc_v1_$it.webp") }
    private fun invalid(block: () -> Unit) {
        try { block(); fail("Expected rejection") } catch (_: IllegalArgumentException) {}
    }
    @Test fun acceptsBoundariesAndRejectsInvalidCounts() {
        listOf(3, 30).forEach { PocContract.validate(images(it), icon, 1) }
        listOf(0, 2, 31).forEach { count -> invalid { PocContract.validate(images(count), icon, 1) } }
    }
    @Test fun rejectsDimensionsSizesFormatAnimationAndOpaqueArt() {
        val changes = listOf(image().copy(width = 511), image().copy(height = 513), image().copy(bytes = 102401),
            image().copy(bytes = 0), image().copy(mime = "image/png"), image().copy(animated = true),
            image().copy(transparent = false), image().copy(emojis = emptyList()), image().copy(emojis = List(4) { "🔷" }))
        changes.forEach { changed -> invalid { PocContract.validate(listOf(changed) + images(3).drop(1), icon, 1) } }
        invalid { PocContract.validate(images(3), icon.copy(width = 95), 1) }
        invalid { PocContract.validate(images(3), icon.copy(bytes = 51201), 1) }
        invalid { PocContract.validate(listOf(image(), image(), image()), icon, 1) }
    }
    @Test fun routesAreExactAndRejectTraversalAndUnknownIdentifiers() {
        listOf("/metadata", "/metadata/${PocContract.ID}", "/stickers/${PocContract.ID}").forEach { PocContract.route(it) }
        PocContract.allFiles.forEach { PocContract.route("/stickers_asset/${PocContract.ID}/$it") }
        listOf("/metadata/", "/metadata/other", "/stickers_asset/${PocContract.ID}/../library.db",
            "/stickers_asset/${PocContract.ID}/%2e%2e", "/stickers_asset/${PocContract.ID}/poc_v1_1.webp/extra",
            "//metadata", "/metadata%2f", "/stickers_asset/${PocContract.ID}/appearance.preferences_pb",
            "/stickers_asset/${PocContract.ID}/poc_v1_1.webp?x=1").forEach { path -> invalid { PocContract.route(path) } }
    }
    @Test fun versionsKeepIdentityAndNeverReuseFilenames() {
        assertEquals("sf_poc_static_01", PocContract.ID)
        assertTrue((PocContract.names(1) + PocContract.icon(1)).intersect((PocContract.names(2) + PocContract.icon(2)).toSet()).isEmpty())
        invalid { PocContract.names(3) }
        invalid { PocContract.validate(images(3), icon, 2) }
    }
    @Test fun whitelistValuesAreNeverGuessed() {
        assertEquals(PackState.ADDED, packState(true, 1))
        assertEquals(PackState.NOT_ADDED, packState(true, 0))
        listOf(null, -1, 2).forEach { assertEquals(PackState.UNKNOWN, packState(true, it)) }
        assertEquals(PackState.UNAVAILABLE, packState(false, 1))
    }
    @Test fun activityResultsDoNotImplySuccessfulExport() {
        assertEquals(ExportResult.RETURNED_UNCONFIRMED, exportResult(-1, false))
        assertEquals(ExportResult.CANCELLED_OR_UNKNOWN, exportResult(0, false))
        assertEquals(ExportResult.REJECTED, exportResult(0, true))
        assertEquals(ExportResult.REJECTED, exportResult(-1, true))
    }
    private val file get() = ScannedFile("content://test/file", "name.webp", 10, 20, ScanKind.COMPATIBLE, "hash")
    @Test fun scanComparisonUsesHashesEvenWhenMetadataIsUnchanged() {
        assertEquals(ScanChange.NEW, compareScan(null, file))
        assertEquals(ScanChange.UNCHANGED, compareScan(file, file))
        assertEquals(ScanChange.CHANGED, compareScan(file, file.copy(hash = "other")))
        assertEquals(ScanChange.METADATA_ONLY, compareScan(file, file.copy(modified = 30)))
        assertEquals(ScanChange.NEW, compareScan(file.copy(hash = null), file))
        assertEquals(ScanChange.RETRY, compareScan(file, file.copy(hash = null, kind = ScanKind.INACCESSIBLE)))
    }
    @Test fun duplicatesRequireContentEvidence() {
        assertTrue(duplicate("hash", setOf("hash"), emptySet()))
        assertTrue(duplicate("hash", emptySet(), setOf("hash")))
        assertFalse(duplicate("different", setOf("hash"), setOf("another")))
    }
}
