package com.dmc.stickersfaciles.feature.whatsapp.export.domain

enum class ExportIssue { COUNT, METADATA, IDENTIFIER, FILENAME, EMOJI, TYPE, FORMAT, DIMENSIONS, SIZE, TRANSPARENCY, INTEGRITY, COMPRESSION, SPACE, PUBLICATION_LIMIT, STORAGE, CONFLICT, DUPLICATE, DURATION, SOUND_PENDING, SOUND_DURATION, SOUND_SIZE, SOUND_ENCODER, SOUND_FORMAT, ICON, CLIENT_REJECTED, CLIENT_UNAVAILABLE, CLIENT_INTENT }
enum class Compatibility { VALID, CONVERSION, INTERVENTION, UNSUPPORTED, MISSING_OR_CORRUPT }
data class ResourceFacts(val mime: String, val width: Int, val height: Int, val bytes: Long, val animated: Boolean, val transparent: Boolean, val intact: Boolean = true)
data class Assessment(val compatibility: Compatibility, val issues: List<ExportIssue>)
class ExportFailure(val issue: ExportIssue, val position: Int? = null) : Exception(issue.name)
enum class ExportClient(val packageName: String) { CONSUMER("com.whatsapp"), BUSINESS("com.whatsapp.w4b") }
enum class OwnPackState { ADDED, NOT_ADDED, UNKNOWN, UNAVAILABLE }
enum class AttemptResult { PENDING, RETURNED, CANCELLED, REJECTED, LAUNCH_ERROR, INTENT_UNAVAILABLE, ALREADY_ADDED, QUERIED }

object ExportProfile {
    const val AUTHORITY = "com.dmc.stickersfaciles.stickers"
    const val MAX_BYTES = 102400L
    const val ICON_BYTES = 51200L
    const val MAX_PUBLISHED = 10
    // Explicit app policy: allow attempts below the documented official minimum of three.
    const val MIN_MEMBERS = 1
    fun candidates(library: com.dmc.stickersfaciles.core.library.Library, sourcePack: String?): List<com.dmc.stickersfaciles.core.library.Sticker> {
        if (sourcePack == null) return library.stickers
        val byId = library.stickers.associateBy { it.id }
        return library.memberships.filter { it.packId == sourcePack }.sortedBy { it.position }
            .mapNotNull { byId[it.stickerId] }.distinctBy { it.id }
    }
    fun kind(stickers: List<com.dmc.stickersfaciles.core.library.Sticker>): String? {
        val types=stickers.map { it.type.name }.distinct()
        return types.singleOrNull()?.takeIf { it in listOf("STATIC","ANIMATED") &&
            stickers.all { s -> s.asset.animated == (it == "ANIMATED") } }
    }
    fun selection(stickers: List<com.dmc.stickersfaciles.core.library.Sticker>): String {
        if(stickers.size<MIN_MEMBERS) throw ExportFailure(ExportIssue.COUNT)
        val ids=hashSetOf<String>()
        stickers.forEachIndexed { index,s ->
            if(!ids.add(s.id)) throw ExportFailure(ExportIssue.DUPLICATE,index+1)
        }
        val visual=stickers.first().type.name
        stickers.forEachIndexed { index,s -> if(!member(visual,s)) throw ExportFailure(ExportIssue.TYPE,index+1) }
        return visual
    }
    fun member(kind: String, sticker: com.dmc.stickersfaciles.core.library.Sticker) =
        kind in listOf("STATIC","ANIMATED") && sticker.type.name==kind && sticker.asset.animated==(kind=="ANIMATED")
    fun identifier(value: String) = value.length in 1..127 && value.matches(Regex("[A-Za-z0-9_-]+"))
    fun filename(value: String) = value.matches(Regex("s_[a-f0-9]{32}_(icon\\.png|[0-9]{3}\\.(webp|opus|m4a))"))
    fun text(value: String) = value.isNotBlank() && value.length <= 128 && value.none { Character.isISOControl(it) }
    // Conservative emoji-sequence syntax, not semantic image classification.
    fun emojis(values: List<String>) = values.size in 1..3 && values.all(::emojiSequence)
    private fun emojiSequence(value: String): Boolean {
        if (value.isEmpty() || value.length > 32) return false
        val p = value.codePoints().toArray()
        if (p[0] in 0x1F1E6..0x1F1FF) return p.size == 2 && p[1] in 0x1F1E6..0x1F1FF
        if (p[0] in 0x30..0x39 || p[0] in setOf(0x23, 0x2A))
            return p.toList().drop(1) in listOf(listOf(0x20E3), listOf(0xFE0F, 0x20E3))
        fun base(n: Int) = (n in 0x1F000..0x1FAFF && n !in 0x1F1E6..0x1F1FF && n !in 0x1F3FB..0x1F3FF) ||
            n in 0x2300..0x27FF || n in setOf(0x00A9, 0x00AE, 0x203C, 0x2049, 0x2122, 0x2139, 0x3030, 0x303D, 0x3297, 0x3299)
        var i = 0
        while (i < p.size) {
            if (!base(p[i++])) return false
            if (i < p.size && p[i] in setOf(0xFE0E, 0xFE0F)) i++
            if (i < p.size && p[i] in 0x1F3FB..0x1F3FF) i++
            if (i == p.size) return true
            if (p[i++] != 0x200D || i == p.size) return false
        }
        return false
    }
    fun configuration(id: String, name: String, publisher: String, count: Int, emojiLists: Collection<List<String>>): Assessment {
        val issues = metadata(id, name, publisher, count) + if (emojiLists.all(::emojis)) emptyList() else listOf(ExportIssue.EMOJI)
        return Assessment(if (issues.isEmpty()) Compatibility.VALID else Compatibility.INTERVENTION, issues)
    }
    fun parseEmojis(value: String) = value.split(',').map(String::trim)
    fun metadata(id: String, name: String, publisher: String, count: Int): List<ExportIssue> = buildList {
        if (!identifier(id)) add(ExportIssue.IDENTIFIER)
        if (!text(name) || !text(publisher)) add(ExportIssue.METADATA)
        if (count !in MIN_MEMBERS..30) add(ExportIssue.COUNT)
    }
    fun assess(f: ResourceFacts, icon: Boolean = false): Assessment {
        if (!f.intact || f.bytes <= 0) return Assessment(Compatibility.MISSING_OR_CORRUPT, listOf(ExportIssue.INTEGRITY))
        if (f.animated || f.mime !in setOf("image/png", "image/jpeg", "image/webp"))
            return Assessment(Compatibility.UNSUPPORTED, listOf(ExportIssue.TYPE))
        val issues = buildList {
            if (f.mime != if (icon) "image/png" else "image/webp") add(ExportIssue.FORMAT)
            val side = if (icon) 96 else 512
            if (f.width != side || f.height != side) add(ExportIssue.DIMENSIONS)
            if (f.bytes > if (icon) ICON_BYTES else MAX_BYTES) add(ExportIssue.SIZE)
            if (!icon && !f.transparent) add(ExportIssue.TRANSPARENCY)
        }
        return Assessment(if (issues.isEmpty()) Compatibility.VALID else Compatibility.CONVERSION, issues)
    }
    fun <T> split(ordered: List<T>): List<List<T>> {
        require(ordered.size >= MIN_MEMBERS)
        val result = ordered.chunked(30).map { it.toMutableList() }.toMutableList()
        if (result.size > 1 && result.last().size < 3) {
            val previous = result[result.lastIndex - 1]
            val moved = previous.takeLast(3 - result.last().size)
            repeat(moved.size) { previous.removeAt(previous.lastIndex) }
            result.last().addAll(0, moved)
        }
        return result
    }
    fun route(path: String): List<String> {
        val parts = path.removePrefix("/").split('/')
        require(path.startsWith("/") && when {
            parts == listOf("metadata") -> true
            parts.size == 2 && parts[0] in setOf("metadata", "stickers") -> identifier(parts[1])
            parts.size == 3 && parts[0] == "stickers_asset" -> identifier(parts[1]) && filename(parts[2])
            else -> false
        })
        return parts
    }
    fun observed(available: Boolean, raw: Int?) = if (!available) OwnPackState.UNAVAILABLE else when (raw) {
        1 -> OwnPackState.ADDED
        0 -> OwnPackState.NOT_ADDED
        else -> OwnPackState.UNKNOWN
    }
}
