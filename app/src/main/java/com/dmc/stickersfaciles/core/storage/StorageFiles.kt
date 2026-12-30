package com.dmc.stickersfaciles.core.storage

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.attribute.BasicFileAttributes
import java.util.UUID
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Only two producers use this namespace. Prior process sessions are never reopened. */
class CacheSessions(cache: File, val id: String = UUID.randomUUID().toString()) {
    val root = File(cache,"storage-sessions")
    fun directory(kind: String): File {
        require(kind in setOf("editor","shared"))
        return File(root,"$id/$kind")
    }
    fun retired(file: File): Boolean {
        if(Files.isSymbolicLink(root.toPath())) return false
        val base = root.canonicalFile.toPath()
        val path = file.toPath().toAbsolutePath().normalize()
        if(!path.startsWith(base)) return false
        val parts = base.relativize(path).map { it.toString() }
        return parts.size >= 3 && parts[0] != id &&
            parts[0].matches(Regex("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}")) && parts[1] in setOf("editor","shared")
    }
}

object StorageFiles {
    const val MAX_FILES = 50_000
    suspend fun visit(roots: List<File>, maximum: Int = MAX_FILES, file: suspend (File,BasicFileAttributes) -> Unit): Boolean {
        var count = 0;var complete = true
        val seen = HashSet<String>()
        for(root in roots) {
            currentCoroutineContext().ensureActive()
            if(Files.isSymbolicLink(root.toPath())) { complete = false;continue }
            if(!root.exists()) continue
            try {
                Files.walk(root.canonicalFile.toPath(),40).use { stream ->
                    val iterator = stream.iterator()
                    while(iterator.hasNext()) {
                        currentCoroutineContext().ensureActive()
                        val path = iterator.next()
                        if(++count > maximum) return false
                        if(Files.isSymbolicLink(path)) { complete = false;continue }
                        val attributes = Files.readAttributes(path,BasicFileAttributes::class.java,NOFOLLOW_LINKS)
                        if(attributes.isRegularFile) {
                            val key = attributes.fileKey()?.toString() ?: path.toString()
                            if(seen.add(key)) file(path.toFile(),attributes)
                        } else if(!attributes.isDirectory || root.canonicalFile.toPath().relativize(path).nameCount >= 40) complete = false
                    }
                }
            } catch(e: kotlinx.coroutines.CancellationException) { throw e }
            catch(_: Exception) { complete = false }
        }
        return complete
    }
    suspend fun usage(roots: List<File>, maximum: Int = MAX_FILES, category: (File) -> StorageCategory): StorageUsage {
        val bytes = mutableMapOf<StorageCategory,Long>();var count = 0
        val complete = visit(roots,maximum) { file, attributes ->
            val kind = category(file);bytes[kind] = (bytes[kind] ?: 0) + attributes.size();count++
        }
        return StorageUsage(bytes,count,complete)
    }
    private fun sharedLink(file: File): Boolean = try {
        (Files.getAttribute(file.toPath(),"unix:nlink",NOFOLLOW_LINKS) as Number).toLong() > 1
    } catch(_: UnsupportedOperationException) { false } catch(_: IllegalArgumentException) { false }
    suspend fun plan(roots: List<File>, allowed: (File) -> Boolean): CachePlan {
        val entries = mutableListOf<CacheEntry>()
        val complete = visit(roots) { file, attr ->
            if(allowed(file) && !sharedLink(file))
                entries += CacheEntry(file.absolutePath,attr.size(),attr.lastModifiedTime().toMillis(),attr.fileKey()?.toString())
        }
        return CachePlan(entries,complete)
    }
    /** No recursive delete. Revalidate every captured entry; never expand a confirmed plan. */
    suspend fun clean(plan: CachePlan, allowed: (File) -> Boolean, update: (CacheResult) -> Unit = {}): CacheResult {
        var result = CacheResult(complete = plan.complete)
        for(entry in plan.entries) {
            currentCoroutineContext().ensureActive()
            val file = File(entry.path)
            val deleted = try {
                if(!allowed(file) || Files.isSymbolicLink(file.toPath()) || file.canonicalFile != file.absoluteFile || sharedLink(file)) false
                else {
                    val attr = Files.readAttributes(file.toPath(),BasicFileAttributes::class.java,NOFOLLOW_LINKS)
                    attr.isRegularFile && attr.size() == entry.bytes && attr.lastModifiedTime().toMillis() == entry.modified &&
                        attr.fileKey()?.toString() == entry.key && file.delete()
                }
            } catch(_: Exception) { false }
            result = if(deleted) result.copy(deletedBytes = result.deletedBytes + entry.bytes,deleted = result.deleted + 1)
                else result.copy(skipped = result.skipped + 1,complete = false)
            update(result)
        }
        return result
    }
}
