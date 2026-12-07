package com.dmc.stickersfaciles.feature.whatsapp.domain

data class FolderInfo(val name: String, val persisted: Boolean)
data class DocumentInfo(val id: String, val uri: String, val name: String, val bytes: Long?, val modified: Long?)
data class DocumentPage(val documents: List<DocumentInfo>, val more: Boolean)
data class DocumentInspection(val hash: String, val mime: String, val animated: Boolean, val bytes: Long)
fun selectDocumentPage(entries: Sequence<DocumentInfo>, after: String?, limit: Int): DocumentPage {
    require(limit > 0)
    val next = java.util.TreeMap<String, DocumentInfo>()
    var more = false
    entries.forEach { document ->
        if (after == null || document.id > after) {
            next[document.id] = document
            if (next.size > limit) { next.pollLastEntry(); more = true }
        }
    }
    return DocumentPage(next.values.toList(), more)
}
fun shouldAnnounce(state: CandidateState, decision: String, notified: Boolean): Boolean =
    state == CandidateState.PENDING && decision == "PENDING" && !notified

class ChangingDocument : java.io.IOException()
class UnsupportedDocument : java.io.IOException()
interface DocumentSource {
    suspend fun recoverTemporaries() {}
    suspend fun access(tree: String): FolderInfo
    suspend fun page(tree: String, after: String?, limit: Int): DocumentPage
    suspend fun inspect(document: DocumentInfo): DocumentInspection
}
