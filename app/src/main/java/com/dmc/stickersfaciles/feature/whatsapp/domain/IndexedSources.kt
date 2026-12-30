package com.dmc.stickersfaciles.feature.whatsapp.domain

/** Internal descriptors, not grants or filesystem paths. Only these exact values are accepted. */
object IndexedSources {
    fun uri(client: SourceClient) = "content://media/external/images/media?sticker_source=" + client.name
    fun client(value: String): SourceClient? = SourceClient.entries.firstOrNull { uri(it) == value }
    fun paths(client: SourceClient) = ClientSourceLocations.paths(client).map { "$it/" }
    fun acceptsPath(client: SourceClient, path: String?) = path in paths(client)
}
enum class ImageAccess { NONE, PARTIAL, FULL }
fun indexedImageAccess(api: Int, legacy: Boolean, images: Boolean, selected: Boolean): ImageAccess = when {
    api >= 33 && images || api < 33 && legacy -> ImageAccess.FULL
    api >= 34 && selected -> ImageAccess.PARTIAL
    else -> ImageAccess.NONE
}
fun indexedImagePermissions(api: Int): List<String> = when {
    api >= 34 -> listOf("android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
    api >= 33 -> listOf("android.permission.READ_MEDIA_IMAGES")
    else -> listOf("android.permission.READ_EXTERNAL_STORAGE")
}
enum class IndexedResult { NOT_CHECKED, PERMISSION_REQUIRED, PARTIAL, EMPTY_OR_UNINDEXED, UNAVAILABLE }
enum class AccessStrategy { EXISTING, GRANT, MEDIASTORE, PICKER, SHARED }
