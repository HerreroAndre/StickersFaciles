package com.dmc.stickersfaciles.feature.storage

import android.content.Context
import android.os.StatFs
import com.dmc.stickersfaciles.core.library.data.*
import com.dmc.stickersfaciles.core.storage.*
import com.dmc.stickersfaciles.feature.whatsapp.export.data.ExportFiles
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class StorageRepository(context: Context, private val database: LibraryDatabase,
    private val library: RoomLibraryRepository, private val sessions: CacheSessions) {
    private val privateRoot = context.noBackupFilesDir
    private val media = File(privateRoot,"media")
    private val thumbnails = File(media,"thumbnails")
    private val cache = context.cacheDir
    private val roots = listOf(privateRoot,context.filesDir,cache,context.codeCacheDir,
        File(context.dataDir,"databases"),File(context.dataDir,"shared_prefs"))
    private val exports = ExportFiles(File(privateRoot,"exports"))
    private val gate = Mutex()
    private fun inside(file: File, directory: File) = file.toPath().startsWith(directory.canonicalFile.toPath())
    private fun category(file: File): StorageCategory = when {
        inside(file,File(media,"originals")) -> StorageCategory.LIBRARY
        inside(file,File(privateRoot,"editor")) -> StorageCategory.DRAFTS
        inside(file,File(privateRoot,"exports")) -> StorageCategory.EXPORTS
        inside(file,thumbnails) || inside(file,cache) || inside(file,roots[3]) || inside(file,File(media,"temporary")) -> StorageCategory.CACHE
        inside(file,File(media,"recovery")) -> StorageCategory.RECOVERY
        else -> StorageCategory.OTHER
    }
    private fun cleanable(file: File): Boolean = sessions.retired(file) ||
        file.parentFile == thumbnails.canonicalFile &&
            file.name.matches(Regex("[a-f0-9]{64}\\.png|thumbnail-[A-Za-z0-9-]+\\.part"))

    suspend fun read(deep: Boolean, progress: (Int,Int) -> Unit): StorageReport = withContext(Dispatchers.IO) {
        gate.withLock {
            val audit = library.storageAudit(deep,progress)
            progress(0,0)
            var unknown = 0
            val usage = StorageFiles.usage(roots,category = ::category)
            val originalDirectory = File(media,"originals")
            val originals = originalDirectory.canonicalFile.toPath()
            val inspected = StorageFiles.visit(listOf(originalDirectory)) { file,_ ->
                val relative = originals.relativize(file.toPath()).toString().replace(File.separatorChar,'/')
                if("originals/$relative" !in audit.paths) unknown++
            }
            var problems = 0;var offset = 0;var checked = 0;var complete = inspected
            outer@ while(checked < StorageFiles.MAX_FILES) {
                val snapshots = database.libraryDao().storageSnapshots(offset)
                if(snapshots.isEmpty()) break
                for(snapshot in snapshots) {
                    currentCoroutineContext().ensureActive()
                    suspend fun checkFile(name: String, bytes: Long, hash: String) {
                        checked++
                        try {
                            val file = exports.resource(snapshot,name)
                            if(!file.isFile || file.length() != bytes || deep && !exports.intact(snapshot,name,bytes,hash)) problems++
                        } catch(e: CancellationException) { throw e } catch(_: Exception) { problems++ }
                    }
                    checkFile(snapshot.icon,snapshot.iconBytes,snapshot.iconHash)
                    var memberOffset = 0
                    while(true) {
                        val members = database.libraryDao().storageExportMembers(snapshot.id,memberOffset)
                        if(members.isEmpty()) break
                        for(row in members) {
                            currentCoroutineContext().ensureActive()
                            checkFile(row.filename,row.bytes,row.hash)
                            row.sound?.let { checkFile(it.name,it.bytes,it.hash) }
                            if(checked >= StorageFiles.MAX_FILES) { complete = false;break@outer }
                        }
                        memberOffset += members.size
                    }
                }
                offset += snapshots.size
            }
            if(checked >= StorageFiles.MAX_FILES) complete = false
            val available = try { StatFs(privateRoot.absolutePath).availableBytes } catch(_: Exception) { null }
            StorageReport(usage.copy(complete = usage.complete && complete),audit,available,problems,unknown,deep)
        }
    }
    suspend fun cachePlan(): CachePlan = withContext(Dispatchers.IO) { gate.withLock {
        LocalImageLoader.withCacheAccess {
            StorageFiles.plan(listOf(thumbnails,sessions.root),::cleanable)
        }
    } }
    suspend fun clean(plan: CachePlan, progress: (CacheResult) -> Unit): CacheResult = withContext(Dispatchers.IO) { gate.withLock {
        LocalImageLoader.withCacheAccess {
            LocalImageLoader.forgetMemory()
            StorageFiles.clean(plan,::cleanable,progress)
        }
    } }
    suspend fun repair(uri: String): Boolean = library.repairStorageMedia(uri)
}
