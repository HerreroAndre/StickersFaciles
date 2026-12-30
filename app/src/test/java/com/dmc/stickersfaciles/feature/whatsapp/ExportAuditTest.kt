package com.dmc.stickersfaciles.feature.whatsapp

import com.dmc.stickersfaciles.core.library.*
import com.dmc.stickersfaciles.feature.editor.animation.*
import com.dmc.stickersfaciles.feature.editor.audio.*
import com.dmc.stickersfaciles.feature.whatsapp.export.domain.*
import org.junit.Assert.*
import org.junit.Test

class ExportAuditTest {
    private fun sticker(index:Int,animated:Boolean=true,audio:Asset?=null)=Sticker("s$index","Prueba",if(animated) StickerType.ANIMATED else StickerType.STATIC,
        Asset("v$index","hash$index","private","image/webp",100,512,512,animated,400),false,0,0,audio)
    @Test fun exactlyThreeAnimatedAreAcceptedInOrder() {
        val members=List(3) { sticker(it) }
        assertEquals("ANIMATED",ExportProfile.selection(members))
        assertEquals(members,ExportProfile.split(members).single())
    }
    @Test fun oneAndTwoCanBePreparedWithoutPaddingOrChangingVisualKind() {
        for(n in 1..2) for(animated in listOf(false,true)) {
            val members=List(n) { sticker(it,animated) }
            assertEquals(if(animated) "ANIMATED" else "STATIC",ExportProfile.selection(members))
            assertEquals(members,ExportProfile.split(members).single())
        }
    }
    @Test fun fourAndThirtyRemainSinglePacks() {
        for(n in listOf(4,30)) assertEquals(n,ExportProfile.split(List(n) { sticker(it) }).single().size)
    }
    @Test fun thirtyOneAndThirtyTwoPreserveAllMembersAndOrder() {
        for(n in listOf(31,32)) {
            val members=List(n) { sticker(it) };assertEquals("ANIMATED",ExportProfile.selection(members))
            val parts=ExportProfile.split(members)
            assertTrue(parts.all { it.size in 3..30 });assertEquals(members,parts.flatten())
        }
    }
    @Test fun staticAndAnimatedCannotShareOneExternalPack() {
        assertEquals(ExportIssue.TYPE,assertThrows(ExportFailure::class.java) { ExportProfile.selection(listOf(sticker(0),sticker(1),sticker(2,false))) }.issue)
    }
    @Test fun wrongAssetFlagCannotMasqueradeAsAnimated() {
        val bad=sticker(2).let { it.copy(asset=it.asset.copy(animated=false)) }
        val failure=assertThrows(ExportFailure::class.java) { ExportProfile.selection(listOf(sticker(0),sticker(1),bad)) }
        assertEquals(ExportIssue.TYPE,failure.issue);assertEquals(3,failure.position)
    }
    @Test fun repeatedIdentityReportsItsExactPosition() {
        val first=sticker(0)
        val failure=assertThrows(ExportFailure::class.java) { ExportProfile.selection(listOf(first,sticker(1),first)) }
        assertEquals(ExportIssue.DUPLICATE,failure.issue);assertEquals(3,failure.position)
    }
    @Test fun soundIsOptionalAndDoesNotChangeVisualKind() {
        val audio=Asset("a","a".repeat(64),"private","audio/wav",20,0,0,false,100)
        for(animated in listOf(false,true)) {
            val members=listOf(sticker(0,animated),sticker(1,animated,audio),sticker(2,animated,audio.copy(hash="b".repeat(64))))
            assertEquals(if(animated) "ANIMATED" else "STATIC",ExportProfile.selection(members))
        }
    }
    @Test fun sameVisualWithDifferentSoundsIsNotSilentlyRemoved() {
        val visual=sticker(0)
        val members=List(3) { i -> visual.copy(id="s$i",audio=Asset("a$i","audio$i","private","audio/wav",20,0,0,false)) }
        assertEquals("ANIMATED",ExportProfile.selection(members));assertEquals(3,ExportProfile.split(members).single().size)
    }
    @Test fun publicationLimitHasDocumentedTenPackBoundary() {
        assertTrue(ExportManagement.canPublish(9,false));assertFalse(ExportManagement.canPublish(10,false));assertTrue(ExportManagement.canPublish(10,true))
    }
    @Test fun emptySelectionStillFailsBeforeReadingFirstMember() {
        assertEquals(ExportIssue.COUNT,assertThrows(ExportFailure::class.java) { ExportProfile.selection(emptyList()) }.issue)
    }
    @Test fun singleMemberRetainsOptionalAudio() {
        val member=sticker(0,audio=Asset("a","sound","private","audio/wav",40,0,0,false))
        assertEquals(member,ExportProfile.split(listOf(member)).single().single())
        assertEquals("ANIMATED",ExportProfile.selection(listOf(member)))
    }
    @Test fun packCandidatesExcludeUnrelatedStickersAndFollowMembershipOrder() {
        val library=Library(stickers=List(3) { sticker(it) },memberships=listOf(Membership("p","s2",1),Membership("q","s0",0),Membership("p","s1",0)))
        assertEquals(listOf("s1","s2"),ExportProfile.candidates(library,"p").map { it.id })
    }
    @Test fun sharedStickerAppearsOnlyOnceInChosenPack() {
        val library=Library(stickers=List(2) { sticker(it) },memberships=listOf(Membership("p","s0",0),Membership("q","s0",0),Membership("p","s0",1)))
        assertEquals(listOf("s0"),ExportProfile.candidates(library,"p").map { it.id })
    }
    @Test fun missingOrEmptyPackNeverFallsBackToWholeLibrary() {
        val library=Library(stickers=listOf(sticker(0)))
        assertTrue(ExportProfile.candidates(library,"missing").isEmpty())
    }
    @Test fun deletedMemberIsIgnoredWithoutIncludingAnotherPack() {
        val library=Library(stickers=listOf(sticker(0)),memberships=listOf(Membership("p","deleted",0),Membership("q","s0",0)))
        assertTrue(ExportProfile.candidates(library,"p").isEmpty())
    }
    @Test fun independentLibraryExportKeepsItsExistingCandidates() {
        val library=Library(stickers=List(3) { sticker(it) })
        assertEquals(library.stickers,ExportProfile.candidates(library,null))
    }
    @Test fun retriesPreserveTimingBeforeGroupingAndAreBounded() {
        val attempts=AnimationEncodingPolicy.attempts(30,AnimationTarget.WHATSAPP)
        assertEquals(listOf(-1,90,80,70,60,50),attempts.map { it.quality })
        assertEquals(listOf(8,8,8,8),attempts.take(4).map { it.minimumFrameMs })
        val frames=List(100) { PlannedFrame(it,it*10_000L,10) }
        attempts.forEach { a ->
            val reduced=AnimationTimeline.reduce(frames,a.minimumFrameMs,600)
            assertEquals(1000,reduced.sumOf { it.durationMs })
            assertTrue(reduced.zipWithNext().all { (x,y)->x.sourceIndex<y.sourceIndex })
        }
    }
    @Test fun api29NeverRequestsUnavailableLosslessEnum() {
        assertEquals(listOf(90,80,70,60,50),AnimationEncodingPolicy.attempts(29,AnimationTarget.WHATSAPP).map { it.quality })
        assertEquals(listOf(AnimationEncodingAttempt(95,1)),AnimationEncodingPolicy.attempts(29,AnimationTarget.LOCAL))
    }
    @Test fun actualAnimatedByteBoundaryIs512000() {
        assertEquals(512000L,AnimationCapabilities.WHATSAPP_MAX_BYTES)
        assertEquals(8,AnimationCapabilities.WHATSAPP_MIN_FRAME_MS);assertEquals(10000L,AnimationCapabilities.WHATSAPP_MAX_DURATION_MS)
    }
    @Test fun currentSoundLimitMatchesOfficial256KiBAndLocalIsUnchanged() {
        assertEquals(262144L,AudioCapabilities.WHATSAPP_MAX_BYTES)
        assertEquals(8L*1024*1024,AudioCapabilities.LOCAL_MAX_BYTES)
        SoundProfile.validate("sound.opus",262144,10_000_000)
        assertEquals(AudioIssue.TOO_LARGE,assertThrows(AudioFailure::class.java) { SoundProfile.validate("sound.opus",262145,10_000_000) }.issue)
    }
    @Test fun historicalSoundMetadataRemainsBoundedAndReadableWithoutReauthorizingPublication() {
        val name="s_"+"a".repeat(32)+"_000.opus";val hash="b".repeat(64)
        assertFalse(SoundExportPolicy.metadata(name,"audio/ogg",300000,1_000_000,hash))
        assertTrue(SoundExportPolicy.metadata(name,"audio/ogg",300000,1_000_000,hash,historical=true))
        assertFalse(SoundExportPolicy.metadata(name,"audio/ogg",1000001,1_000_000,hash,historical=true))
    }
    @Test fun returnIsNotAutomaticallyAnAddedState() {
        assertEquals(AttemptResult.RETURNED,ExportResultPolicy.returned(false,false))
        assertEquals(AttemptResult.CANCELLED,ExportResultPolicy.returned(true,false))
        assertEquals(AttemptResult.REJECTED,ExportResultPolicy.returned(true,true))
        assertEquals(AttemptResult.LAUNCH_ERROR,ExportResultPolicy.returned(false,false,true))
        assertEquals(OwnPackState.UNKNOWN,ExportProfile.observed(true,null))
    }
    @Test fun diagnosticOnlyContainsWhitelistedFieldsAndNoContent() {
        val message=ExportDiagnostic(ExportStage.MEMBER,animated=true,sound=true,selected=3,valid=3,member=2,width=512,height=512,
            frames=100,durationMs=4000,inputBytes=2000000,outputBytes=400000,attempt=3,issue=ExportIssue.SIZE,client=ExportClient.BUSINESS).message()
        assertTrue(message.contains("member=2"));assertTrue(message.contains("visual=ANIMATED"));assertTrue(message.contains("issue=SIZE"))
        assertFalse(message.contains("private"));assertFalse(message.contains("content://"));assertFalse(message.contains("Prueba"))
        assertEquals("stage=SELECTION",ExportDiagnostic(ExportStage.SELECTION).message())
    }
    @Test fun explicitSilentCopyPreservesSourceAndVisualOrder() {
        val audio=Asset("a","a".repeat(64),"private","audio/wav",20,0,0,false)
        val original=List(3) { sticker(it,audio=audio).copy(audioOffsetMs=42) }
        val copy=SoundExportPolicy.members(original,SoundExportMode.WITHOUT_SOUND_CONFIRMED)
        assertTrue(original.all { it.hasSound && it.audioOffsetMs==42L })
        assertTrue(copy.all { !it.hasSound && it.audioOffsetMs==0L });assertEquals(original.map { it.asset },copy.map { it.asset })
    }
}
