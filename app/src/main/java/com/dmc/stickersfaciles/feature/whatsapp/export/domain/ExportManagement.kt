package com.dmc.stickersfaciles.feature.whatsapp.export.domain

data class OriginItem(val id: String, val hash: String?, val name: String?, val compatible: Boolean = true, val available: Boolean = true, val sourceOrder: Int? = null, val trackedMember: Boolean = true)
data class OriginDifference(
    val added: List<String> = emptyList(), val removed: List<String> = emptyList(),
    val content: List<String> = emptyList(), val renamed: List<String> = emptyList(),
    val reordered: Boolean = false, val incompatible: List<String> = emptyList(),
    val missing: List<String> = emptyList(), val originMissing: Boolean = false,
    val baselineUnknown: Boolean = false, val outsideSelection: Int = 0, val originRenamed: Boolean = false
) {
    val pending get() = added.isNotEmpty() || removed.isNotEmpty() || content.isNotEmpty() || renamed.isNotEmpty() ||
        reordered || incompatible.isNotEmpty() || missing.isNotEmpty() || originRenamed
}
object ExportManagement {
    fun nextVersion(versions: List<Int>): Int {
        val maximum = versions.maxOrNull() ?: 0
        require(maximum < Int.MAX_VALUE)
        return maximum + 1
    }
    fun canPublish(active: Int, alreadyActive: Boolean) = alreadyActive || active < ExportProfile.MAX_PUBLISHED
    fun stale(observed: Long?, now: Long) = observed == null || now - observed >= 24 * 60 * 60 * 1000L
    fun differences(baseline: List<OriginItem>, currentMembers: List<OriginItem>?, mode: String,
        originName: String?, currentName: String?, library: List<OriginItem>): OriginDifference {
        if (currentMembers == null) return OriginDifference(originMissing = true,
            missing = baseline.filter { b -> library.none { it.id == b.id && it.available } }.map { it.id })
        val ids = baseline.map { it.id }.toSet()
        val currentIds = currentMembers.map { it.id }.toSet()
        val relevant = if (mode == "FULL") currentMembers else currentMembers.filter { it.id in ids }
        val byId = library.associateBy { it.id }
        val retained = baseline.filter { it.id in currentIds || !it.trackedMember }
        val orderedBaseline = baseline.filter { it.trackedMember && it.sourceOrder != null && it.id in currentIds }.sortedBy { it.sourceOrder }
        return OriginDifference(
            added = if (mode == "FULL") currentMembers.filter { it.id !in ids }.map { it.id } else emptyList(),
            removed = baseline.filter { it.trackedMember && it.id !in currentIds }.map { it.id },
            content = retained.filter { it.hash != null && byId[it.id]?.hash != null && it.hash != byId[it.id]?.hash }.map { it.id },
            renamed = retained.filter { it.name != null && byId[it.id]?.name != null && it.name != byId[it.id]?.name }.map { it.id },
            reordered = orderedBaseline.map { it.id } != relevant.filter { item -> orderedBaseline.any { it.id == item.id } }.map { it.id },
            incompatible = relevant.filter { !it.compatible }.map { it.id },
            missing = baseline.filter { byId[it.id]?.available != true }.map { it.id },
            baselineUnknown = baseline.any { it.hash == null || it.name == null },
            outsideSelection = if (mode == "FULL") 0 else currentMembers.count { it.id !in ids },
            originRenamed = mode == "FULL" && originName != null && originName != currentName
        )
    }
}
