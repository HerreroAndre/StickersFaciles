package com.dmc.stickersfaciles.feature.whatsapp.domain

import java.net.URI

object SharedImportPolicy {
    const val MAX_FILES = 30
    const val MAX_FILE_BYTES = 256L * 1024 * 1024
    const val MAX_BATCH_BYTES = 512L * 1024 * 1024
    fun acceptsAction(action: String?) = action == "android.intent.action.SEND" || action == "android.intent.action.SEND_MULTIPLE"
    fun acceptsUri(value: String, ownPackage: String): Boolean = try {
        val uri = URI(value)
        val authority = uri.authority?.lowercase(java.util.Locale.ROOT)
        val privatePrefix = ownPackage.lowercase(java.util.Locale.ROOT)
        uri.scheme == "content" && authority != null && authority.matches(Regex("[a-z0-9_.-]+")) &&
            uri.rawUserInfo == null && uri.rawFragment == null &&
            authority != privatePrefix && !authority.startsWith("$privatePrefix.")
    } catch (_: Exception) { false }
    fun selection(values: List<String>, ownPackage: String): List<String> {
        require(values.size in 1..MAX_FILES)
        require(values.all { acceptsUri(it, ownPackage) })
        return values.distinct()
    }
    fun fits(bytes: Long, total: Long) = bytes in 1..MAX_FILE_BYTES && total >= 0 && total <= MAX_BATCH_BYTES - bytes
}
enum class SharedKind { IMAGE, VIDEO, AUDIO, INVALID }
fun sharedPair(kinds: List<SharedKind>): Boolean =
    kinds.size == 2 && kinds.count { it == SharedKind.AUDIO } == 1 && kinds.count { it == SharedKind.IMAGE || it == SharedKind.VIDEO } == 1
