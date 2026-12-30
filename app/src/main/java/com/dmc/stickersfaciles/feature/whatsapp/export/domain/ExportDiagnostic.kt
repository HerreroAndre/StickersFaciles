package com.dmc.stickersfaciles.feature.whatsapp.export.domain

/** Fixed enums/numbers only: no filenames, names, URIs, media or exception messages. */
enum class ExportStage { SELECTION, PREPARE, MEMBER, INSPECT, CONVERT, VALIDATE, ICON, PREPARED, SOUND_REUSE, SOUND_ATTEMPT, SOUND_ATTEMPT_FAILED, SOUND_READY, ADD_CONFIRMATION, ADD_REQUEST, PUBLISH, PUBLISHED, CLIENT_CHECK, PROVIDER_QUERY, PROVIDER_METADATA, PROVIDER_STICKERS, PROVIDER_TYPE, PROVIDER_OPEN, PROVIDER_OPENED, INTENT, INTENT_LAUNCHED, RETURN, QUERY, CANCEL, FAILURE }
enum class ExportAssetKind { ICON, VISUAL, SOUND }
enum class ExportSoundFormat { OGG_OPUS, AAC_MP4 }
data class ExportDiagnostic(val stage:ExportStage,val animated:Boolean?=null,val sound:Boolean?=null,
    val selected:Int?=null,val valid:Int?=null,val member:Int?=null,val width:Int?=null,val height:Int?=null,
    val frames:Int?=null,val durationMs:Long?=null,val inputBytes:Long?=null,val outputBytes:Long?=null,
    val attempt:Int?=null,val issue:ExportIssue?=null,val client:ExportClient?=null,
    val result:AttemptResult?=null,val observed:OwnPackState?=null,val resource:ExportAssetKind?=null,
    val clientError:ExportClientError?=null,val returnCode:Int?=null,val soundFormat:ExportSoundFormat?=null,val audioIssue:com.dmc.stickersfaciles.feature.editor.audio.AudioIssue?=null) {
    fun message():String=buildList {
        add("stage="+stage.name)
        animated?.let { add("visual="+if(it) "ANIMATED" else "STATIC") }
        sound?.let { add("sound=$it") };selected?.let { add("selected=$it") };valid?.let { add("valid=$it") }
        member?.let { add("member=$it") };width?.let { add("width=$it") };height?.let { add("height=$it") }
        frames?.let { add("frames=$it") };durationMs?.let { add("durationMs=$it") }
        inputBytes?.let { add("inputBytes=$it") };outputBytes?.let { add("outputBytes=$it") }
        attempt?.let { add("attempt=$it") };issue?.let { add("issue="+it.name) }
        resource?.let { add("resource="+it.name) };audioIssue?.let { add("audioIssue="+it.name) }
        clientError?.let { add("clientError="+it.name) };returnCode?.let { add("returnCode=$it") };soundFormat?.let { add("soundFormat="+it.name) }
        client?.let { add("client="+it.name) };result?.let { add("result="+it.name) };observed?.let { add("observed="+it.name) }
    }.joinToString(" ")
}
object ExportResultPolicy {
    fun returned(cancelled:Boolean,rejected:Boolean,launchError:Boolean=false)=when {
        launchError->AttemptResult.LAUNCH_ERROR
        rejected->AttemptResult.REJECTED
        cancelled->AttemptResult.CANCELLED
        else->AttemptResult.RETURNED
    }
}
