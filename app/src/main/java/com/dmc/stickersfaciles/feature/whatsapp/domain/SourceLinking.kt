package com.dmc.stickersfaciles.feature.whatsapp.domain

/** Paths are navigation candidates, never evidence of permission or existence. */
object ClientSourceLocations {
    const val AUTHORITY = "com.android.externalstorage.documents"
    fun packageName(client: SourceClient) = if (client == SourceClient.CONSUMER) "com.whatsapp" else "com.whatsapp.w4b"
    fun paths(client: SourceClient): List<String> = if (client == SourceClient.CONSUMER) listOf(
        "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers",
        "WhatsApp/Media/WhatsApp Stickers"
    ) else listOf(
        "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Stickers",
        "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Stickers",
        "WhatsApp Business/Media/WhatsApp Business Stickers",
        "WhatsApp Business/Media/WhatsApp Stickers"
    )
    fun documentIds(client: SourceClient, volumes: List<String>): List<String> =
        volumes.filter { it.isNotBlank() && ':' !in it && '/' !in it }.distinct()
            .flatMap { volume -> paths(client).map { "$volume:$it" } }

    /** Only used with the standard external-storage provider, not opaque IDs of other providers. */
    fun relativeSegments(ancestorId: String, candidateId: String): List<String>? {
        val volume = ancestorId.substringBefore(':', "")
        if (volume.isEmpty() || volume != candidateId.substringBefore(':', "")) return null
        val parent = ancestorId.substringAfter(':').trimEnd('/')
        val child = candidateId.substringAfter(':')
        if (child == parent) return emptyList()
        if (parent.isNotEmpty() && !child.startsWith("$parent/")) return null
        val remainder = if (parent.isEmpty()) child else child.removePrefix("$parent/")
        return remainder.split('/').takeIf { parts -> parts.all { it.isNotEmpty() && it != "." && it != ".." } }
    }
}

enum class LinkStage {
    IDLE, LOCATING, CHECKING, NEEDS_AUTHORIZATION, SELECTOR_OPEN, RESULT_RECEIVED,
    URI_RECEIVED, FLAGS_RECEIVED, URI_VALIDATED, ROOT_READ, FOLDER_VALIDATED,
    ENUMERATING, TEMPORARY, PERSISTED, SOURCE_SAVED, SCAN_QUEUED, SCAN_STARTED,
    CANCELLED, ERROR, SCAN_BATCH, IMPORT_COMPLETED, ACCESS_REVOKED
}
enum class LinkIssue { CLIENT_MISSING, FOLDER_NOT_FOUND, INVALID_RESULT, DENIED, REVOKED, UNAVAILABLE, PICKER_UNAVAILABLE }
class SourceAccessFailure(val issue: LinkIssue) : java.io.IOException()
data class LinkLocation(val reusable: String? = null, val suggestions: List<String> = emptyList(), val indexed: IndexedResult = IndexedResult.NOT_CHECKED)
data class ClientLinkState(
    val stage: LinkStage = LinkStage.IDLE,
    val issue: LinkIssue? = null,
    val suggestions: List<String> = emptyList(),
    val suggestionIndex: Int = 0,
    val indexed: IndexedResult = IndexedResult.NOT_CHECKED
) {
    val initialUri: String? get() = suggestions.getOrNull(suggestionIndex)
}
enum class ScanState { IDLE, QUEUED, RUNNING, INTERRUPTED, FAILED }

interface SourceLinkAccess {
    suspend fun installed(client: SourceClient): Boolean? = null
    suspend fun suggestions(client: SourceClient): List<String> = emptyList()
    suspend fun locate(client: SourceClient, previous: Source?, report: (LinkStage) -> Unit): LinkLocation
    suspend fun selected(client: SourceClient, uri: String, report: (LinkStage) -> Unit): String
    fun diagnostic(client: SourceClient, stage: LinkStage, flags: Int? = null) {}
    fun failure(client: SourceClient, issue: LinkIssue) {}
}
