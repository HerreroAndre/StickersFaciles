package com.dmc.stickersfaciles.feature.packs

import com.dmc.stickersfaciles.core.library.*

/** Joins activos, en el mismo orden persistido; nunca incorpora medios de Papelera. */
fun packMembers(library: Library, packId: String): List<Sticker> {
    val active = library.stickers.filter { it.deletedAt == null }.associateBy { it.id }
    return library.memberships.filter { it.packId == packId }.sortedBy { it.position }
        .mapNotNull { active[it.stickerId] }.distinctBy { it.id }
}

fun packCover(library: Library, packId: String): List<Sticker> = packMembers(library, packId).take(4)

data class PackMembershipChange(val remove: Set<String>, val add: Set<String>)
fun packMembershipChange(current: Set<String>, selected: Set<String>, eligible: Set<String>, adding: Boolean): PackMembershipChange {
    val valid = selected.intersect(eligible)
    return PackMembershipChange(if (adding) emptySet() else current.intersect(eligible) - valid, valid - current)
}

/** Una sola identidad se desplaza. Gesto cancelado: descartar esta lista, sin persistir. */
fun movePackPreview(order: List<String>, id: String, target: Int): List<String> {
    val from = order.indexOf(id)
    if (from < 0 || target !in order.indices || from == target) return order
    return order.toMutableList().apply { add(target, removeAt(from)) }
}
