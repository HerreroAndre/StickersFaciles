package com.dmc.stickersfaciles.feature.whatsapp

import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import org.junit.Assert.*
import org.junit.Test

class ExportProfileTest {
    private val valid = ResourceFacts("image/webp", 512, 512, 102400, false, true)
    @Test fun countBoundariesAreIndependentOfLibrary() {
        for (n in listOf(0,1,2,3,30,31)) assertEquals(n !in 1..30, ExportIssue.COUNT in ExportProfile.metadata("sf_abc", "Nombre", "Editor", n))
    }
    @Test fun splittingPreservesEveryElementAndOrder() {
        for (n in listOf(3,30,31,32,33,60,61,62,1000,10001)) {
            val original = (0 until n).toList()
            val parts = ExportProfile.split(original)
            assertTrue(parts.all { it.size in 3..30 })
            assertEquals(original, parts.flatten())
            assertEquals(n, parts.flatten().distinct().size)
        }
        assertEquals(listOf(28,3), ExportProfile.split((0 until 31).toList()).map { it.size })
        assertEquals(listOf(29,3), ExportProfile.split((0 until 32).toList()).map { it.size })
        assertEquals(listOf(30,28,3), ExportProfile.split((0 until 61).toList()).map { it.size })
    }
    @Test fun emptyCannotBePaddedAndSmallPacksKeepExactMembers() {
        assertThrows(IllegalArgumentException::class.java) { ExportProfile.split(emptyList<Int>()) }
        for (n in 1..2) assertEquals(listOf((0 until n).toList()),ExportProfile.split((0 until n).toList()))
    }
    @Test fun byteBoundariesAndIconProfile() {
        assertEquals(Compatibility.VALID, ExportProfile.assess(valid).compatibility)
        assertEquals(listOf(ExportIssue.SIZE), ExportProfile.assess(valid.copy(bytes=102401)).issues)
        val icon = ResourceFacts("image/png",96,96,51200,false,false)
        assertEquals(Compatibility.VALID,ExportProfile.assess(icon,true).compatibility)
        assertEquals(listOf(ExportIssue.SIZE),ExportProfile.assess(icon.copy(bytes=51201),true).issues)
    }
    @Test fun formatDimensionsAndRealTransparency() {
        assertTrue(ExportIssue.FORMAT in ExportProfile.assess(valid.copy(mime="image/png")).issues)
        assertTrue(ExportIssue.DIMENSIONS in ExportProfile.assess(valid.copy(width=511)).issues)
        assertTrue(ExportIssue.TRANSPARENCY in ExportProfile.assess(valid.copy(transparent=false)).issues)
        assertEquals(Compatibility.UNSUPPORTED,ExportProfile.assess(valid.copy(animated=true)).compatibility)
        assertEquals(Compatibility.UNSUPPORTED,ExportProfile.assess(valid.copy(mime="audio/ogg")).compatibility)
        assertEquals(Compatibility.MISSING_OR_CORRUPT,ExportProfile.assess(valid.copy(intact=false)).compatibility)
        assertEquals(Compatibility.MISSING_OR_CORRUPT,ExportProfile.assess(valid.copy(bytes=0)).compatibility)
    }
    @Test fun metadataAndSafeGeneratedNames() {
        assertTrue(ExportProfile.metadata("sf_valid-01","Árbol 🌳","Stickers Faciles",3).isEmpty())
        for (id in listOf("", "../x", "a%2fb", "a.b", "x".repeat(128), "a/b", "a\\b", "ñ")) assertFalse(ExportProfile.identifier(id))
        assertFalse(ExportProfile.text("a".repeat(129)))
        assertFalse(ExportProfile.text("a\nb"))
        assertFalse(ExportProfile.text(" "))
        val name = "s_" + "a".repeat(32) + "_001.webp"
        assertTrue(ExportProfile.filename(name))
        for (bad in listOf("../$name","$name/extra",name.uppercase(),"originals/hash", "a.webp")) assertFalse(ExportProfile.filename(bad))
    }
    @Test fun editableEmojiSequences() {
        for (emojis in listOf(listOf("😀"),listOf("❤️","👍🏽","👩‍💻"),listOf("🇦🇷"),listOf("1️⃣"))) assertTrue(ExportProfile.emojis(emojis))
        for (emojis in listOf(emptyList(),listOf(""),listOf("hola"),listOf("😀,😀"),listOf("😀😀😀😀"),listOf("👩‍"),listOf("😀","😀","😀","😀"))) assertFalse(ExportProfile.emojis(emojis))
        assertEquals(listOf("😀","❤️"),ExportProfile.parseEmojis("😀, ❤️"))
    }
    @Test fun configurationDistinguishesRequiredIntervention() {
        assertEquals(Compatibility.INTERVENTION,ExportProfile.configuration("sf_a","","Editor",2,listOf(listOf("bad"))).compatibility)
        assertEquals(Compatibility.VALID,ExportProfile.configuration("sf_a","Nombre","Editor",3,listOf(listOf("😀"))).compatibility)
    }
    @Test fun strictRoutesRejectEncodedTraversalAndUnknownPaths() {
        val name = "s_"+"a".repeat(32)+"_icon.png"
        for (path in listOf("/metadata","/metadata/sf_a","/stickers/sf_a","/stickers_asset/sf_a/$name")) assertNotNull(ExportProfile.route(path))
        for (path in listOf("/metadata/","//metadata","/metadata/sf_a/extra","/metadata/..","/stickers/%2e%2e","/stickers_asset/sf_a/%252e%252e","/originals/x","/stickers_asset/sf_a/../$name","/metadata/sf_a?x=y")) {
            assertThrows(IllegalArgumentException::class.java) { ExportProfile.route(path) }
        }
    }
    @Test fun launchOrReturnNeverImpliesAdded() {
        assertEquals(OwnPackState.UNKNOWN,ExportProfile.observed(true,null))
        assertEquals(OwnPackState.UNKNOWN,ExportProfile.observed(true,2))
        assertEquals(OwnPackState.NOT_ADDED,ExportProfile.observed(true,0))
        assertEquals(OwnPackState.ADDED,ExportProfile.observed(true,1))
        assertEquals(OwnPackState.UNAVAILABLE,ExportProfile.observed(false,1))
        val clients = mutableMapOf(ExportClient.CONSUMER to OwnPackState.ADDED, ExportClient.BUSINESS to OwnPackState.UNKNOWN)
        clients[ExportClient.BUSINESS] = ExportProfile.observed(true,0)
        assertEquals(OwnPackState.ADDED,clients[ExportClient.CONSUMER])
    }
}
