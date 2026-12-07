package com.dmc.stickersfaciles.feature.whatsapp.lab

enum class LabClient(val packageName: String) {
    CONSUMER("com.whatsapp"), BUSINESS("com.whatsapp.w4b");
    val whitelistAuthority get() = "$packageName.provider.sticker_whitelist_check"
}
enum class PackState { ADDED, NOT_ADDED, UNKNOWN, UNAVAILABLE }
enum class ExportResult { RETURNED_UNCONFIRMED, CANCELLED_OR_UNKNOWN, REJECTED, LAUNCH_FAILED, ALREADY_ADDED }

fun packState(installed: Boolean, result: Int?): PackState = when {
    !installed -> PackState.UNAVAILABLE
    result == 1 -> PackState.ADDED
    result == 0 -> PackState.NOT_ADDED
    else -> PackState.UNKNOWN
}
fun exportResult(resultCode: Int, validationError: Boolean): ExportResult = when {
    validationError -> ExportResult.REJECTED
    resultCode == -1 -> ExportResult.RETURNED_UNCONFIRMED
    else -> ExportResult.CANCELLED_OR_UNKNOWN
}

data class TestImage(val name: String, val mime: String, val width: Int, val height: Int, val bytes: Long, val transparent: Boolean, val animated: Boolean = false, val emojis: List<String> = listOf("🔷"))
object PocContract {
    const val ID = "sf_poc_static_01"
    fun names(version: Int): List<String> {
        require(version in 1..2)
        return (1..3).map { "poc_v${version}_${it}.webp" }
    }
    fun icon(version: Int): String { require(version in 1..2); return "poc_v${version}_tray.png" }
    val allFiles: Set<String> get() = (1..2).flatMap { names(it) + icon(it) }.toSet()
    fun route(path: String): String {
        require(path == "/metadata" || path == "/metadata/$ID" || path == "/stickers/$ID" ||
            allFiles.any { path == "/stickers_asset/$ID/$it" }) { "Unknown experimental route" }
        return path.substringBeforeLast('/', path)
    }
    fun validate(images: List<TestImage>, icon: TestImage, version: Int) {
        require(images.size in 3..30)
        require(images.map { it.name }.distinct().size == images.size)
        require(images.all {
            it.name.matches(Regex("poc_v${version}_[a-zA-Z0-9_-]+\\.webp")) &&
                it.mime == "image/webp" && it.width == 512 && it.height == 512 &&
                it.bytes in 1..102400 && it.transparent && !it.animated &&
                it.emojis.size in 1..3 && it.emojis.none(String::isBlank)
        })
        require(icon.name == icon(version) && icon.mime == "image/png" && icon.width == 96 && icon.height == 96 && icon.bytes in 1..51200 && !icon.animated)
    }
}
enum class ScanKind { COMPATIBLE, DUPLICATE, UNSUPPORTED, INACCESSIBLE, CHANGING, TOO_LARGE }
enum class ScanChange { NEW, CHANGED, UNCHANGED, METADATA_ONLY, RETRY }
data class ScannedFile(val uri: String, val name: String, val bytes: Long?, val modified: Long?, val kind: ScanKind, val hash: String? = null, val change: ScanChange = ScanChange.NEW)
fun compareScan(previous: ScannedFile?, current: ScannedFile): ScanChange = when {
    current.hash == null -> ScanChange.RETRY
    previous == null || previous.hash == null -> ScanChange.NEW
    previous.hash != current.hash -> ScanChange.CHANGED
    previous.bytes != current.bytes || previous.modified != current.modified -> ScanChange.METADATA_ONLY
    else -> ScanChange.UNCHANGED
}
fun duplicate(hash: String, library: Set<String>, seen: Set<String>): Boolean = hash in library || hash in seen
data class ScanReport(val files: List<ScannedFile> = emptyList(), val truncated: Boolean = false) {
    fun count(kind: ScanKind) = files.count { it.kind == kind }
}
