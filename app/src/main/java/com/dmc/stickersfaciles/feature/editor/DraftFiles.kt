package com.dmc.stickersfaciles.feature.editor

import java.io.*
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** One truth for drafts. Recipes are checksummed, bounded and atomically replaced; original is immutable. */
class DraftFiles(private val root: File) {
    fun directory(id: String): File {
        require(id.matches(Regex("[a-f0-9-]{36}")))
        return File(root, id)
    }
    fun original(id: String) = File(directory(id), "original")
    fun create(id: String, input: InputStream, maximumBytes: Long = 64L * 1024 * 1024, checkCancelled: () -> Unit = {}): String {
        val dir = directory(id); check(dir.mkdirs())
        val temp = File(dir, "original.part")
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            FileOutputStream(temp).use { out ->
                val buffer = ByteArray(65536); var total = 0L
                while (true) {
                    checkCancelled()
                    val n = input.read(buffer); if (n < 0) break; if (n == 0) continue
                    total += n; require(total <= maximumBytes)
                    out.write(buffer, 0, n); digest.update(buffer, 0, n)
                }
                out.fd.sync()
            }
            move(temp, original(id))
            return digest.digest().joinToString("") { "%02x".format(it) }
        } catch (e: Exception) { throw e } // Keep interrupted bytes for conservative recovery, never expose as a draft.
    }
    @Synchronized fun saveMask(id: String, mask: SoftMask): EditMaskRef {
        check(original(id).isFile)
        val bytes = mask.encode()
        val ref = EditMaskRef(SoftMask.hash(bytes), mask.width, mask.height)
        val dir = File(directory(id), "masks").apply { check(isDirectory || mkdirs()) }
        val target = File(dir, ref.hash + ".bin")
        if (!target.exists()) {
            val temp = File.createTempFile("mask-", ".part", dir)
            FileOutputStream(temp).use { it.write(bytes); it.fd.sync() }
            move(temp, target)
        }
        readMask(id, ref)
        return ref
    }
    fun readMask(id: String, ref: EditMaskRef): SoftMask {
        ref.validate()
        val file = File(File(directory(id), "masks"), ref.hash + ".bin")
        require(file.length() in 17..1_048_592)
        val bytes = file.readBytes(); require(SoftMask.hash(bytes) == ref.hash)
        return SoftMask.decode(bytes).also { require(it.width == ref.width && it.height == ref.height) }
    }
    fun temporalFile(id:String,hash:String):File {
        require(hash.matches(Regex("[a-f0-9]{64}")))
        return File(File(directory(id),"temporal-masks"),hash+".bin")
    }
    @Synchronized fun saveTemporal(id:String,masks:TemporalMasks):TemporalMaskRef {
        masks.validate()
        val bytes=masks.encode()
        val hash=SoftMask.hash(bytes)
        val ref=TemporalMaskRef(hash,masks.frames.first().startUs,masks.frames.last().endUs,masks.frames.size)
        masks.frames.forEach { readMask(id,it.mask) }
        val target=temporalFile(id,hash)
        check(target.parentFile!!.isDirectory || target.parentFile!!.mkdirs())
        if(!target.exists()) {
            val temp=File.createTempFile("temporal-",".part",target.parentFile)
            try { FileOutputStream(temp).use { it.write(bytes);it.fd.sync() };move(temp,target) }
            finally { temp.delete() }
        }
        readTemporal(id,ref)
        return ref
    }
    fun readTemporal(id:String,ref:TemporalMaskRef):TemporalMasks {
        ref.validate()
        val file=temporalFile(id,ref.hash);require(file.length() in 1..32768)
        val bytes=file.readBytes();require(SoftMask.hash(bytes)==ref.hash)
        return TemporalMasks.decode(bytes).also {
            require(it.frames.size==ref.frames && it.frames.first().startUs==ref.startUs && it.frames.last().endUs==ref.endUs)
        }
    }
    fun verifyMasks(project:EditorProject) {
        project.recipe.mask?.let { readMask(project.id,it) }
        project.recipe.temporalMask?.let {
            val masks=readTemporal(project.id,it);require(masks.sourceHash==project.originalHash)
            masks.frames.forEach { frame -> readMask(project.id,frame.mask) }
        }
    }
    fun audioFile(id: String, hash: String): File {
        require(hash.matches(Regex("[a-f0-9]{64}")))
        return File(File(directory(id), "audio"), hash + ".source")
    }
    fun soundFile(project: EditorProject, sound: SoundEdit): File =
        if(sound.fromVideo && sound.hash==project.originalHash) original(project.id) else audioFile(project.id,sound.hash)
    @Synchronized fun saveAudio(id: String, source: File, hash: String, checkCancelled: () -> Unit = {}): File {
        require(source.length() in 1..com.dmc.stickersfaciles.feature.editor.audio.AudioCapabilities.MAX_INPUT_BYTES)
        require(com.dmc.stickersfaciles.feature.editor.audio.AudioEngine.hash(source) == hash)
        val target = audioFile(id, hash)
        check(target.parentFile!!.isDirectory || target.parentFile!!.mkdirs())
        if (!target.exists()) {
            val temp = File.createTempFile("audio-", ".part", target.parentFile)
            try {
                FileOutputStream(temp).use { out ->
                    source.inputStream().use { input ->
                        val block=ByteArray(65536)
                        while(true) { checkCancelled();val n=input.read(block);if(n<0) break;out.write(block,0,n) }
                    }
                    out.fd.sync()
                }
                move(temp, target)
            } finally { temp.delete() }
        }
        require(com.dmc.stickersfaciles.feature.editor.audio.AudioEngine.hash(target) == hash)
        return target
    }
    fun verifySound(project: EditorProject) {
        project.sound?.let {
            val f = soundFile(project,it)
            require(f.isFile && f.length() == it.bytes && com.dmc.stickersfaciles.feature.editor.audio.AudioEngine.hash(f) == it.hash)
        }
    }
    fun verify(project: EditorProject) {
        val file = original(project.id); require(file.isFile)
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
        }
        require(digest.digest().joinToString("") { "%02x".format(it) } == project.originalHash)
    }
    @Synchronized fun save(project: EditorProject) {
        project.validate()
        val dir = directory(project.id); check(original(project.id).isFile)
        verifyMasks(project)
        verifySound(project)
        val bytes = DraftCodec.encode(project)
        val current = File(dir, "state.bin")
        val previous = File(dir, "previous.bin")
        // Only a verified previous recipe may become the fallback.
        if (current.isFile && current.length() in 1..8_388_608 && runCatching { val old = DraftCodec.decode(current.readBytes()); verifyMasks(old); verifySound(old); old.id == project.id }.getOrDefault(false)) {
            val backup = File(dir, "previous.part")
            FileOutputStream(backup).use { out -> current.inputStream().use { it.copyTo(out) }; out.fd.sync() }
            move(backup, previous)
        }
        val temp = File(dir, "state.part")
        FileOutputStream(temp).use { it.write(bytes); it.fd.sync() }
        move(temp, current)
    }
    @Synchronized fun load(id: String): Pair<EditorProject, Boolean> {
        val dir = directory(id)
        for ((index, name) in listOf("state.bin", "previous.bin").withIndex()) {
            val file = File(dir, name)
            try {
                require(file.length() in 1..8_388_608)
                val p = DraftCodec.decode(file.readBytes()); require(p.id == id); verify(p)
                verifyMasks(p)
                verifySound(p)
                return p to (index != 0)
            } catch (_: Exception) { /* Try only the known fallback, never guess a project from loose bytes. */ }
        }
        throw IOException("Draft unavailable")
    }
    fun list(): List<DraftEntry> = root.listFiles().orEmpty().filter {
        it.isDirectory && it.name.matches(Regex("[a-f0-9-]{36}")) && (File(it, "state.bin").exists() || File(it, "previous.bin").exists())
    }.map { dir ->
        try { val (p, backup) = load(dir.name); DraftEntry(p.id, p.name, p.modified, backup, animated = p.animation != null) }
        catch (_: Exception) { DraftEntry(dir.name, null, dir.lastModified(), damaged = true) }
    }.sortedByDescending { it.modified }
    @Synchronized fun discard(id: String) {
        val dir = directory(id)
        val discarded = File(root, "discarded").apply { check(isDirectory || mkdirs()) }
        Files.move(dir.toPath(), File(discarded, id + "-" + java.util.UUID.randomUUID()).toPath())
    }
    private fun move(from: File, to: File) {
        try { Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING) }
        catch (_: java.nio.file.AtomicMoveNotSupportedException) { Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING) }
    }
}
object DraftCodec {
    private const val VERSION = 5
    fun encode(project: EditorProject): ByteArray {
        project.validate()
        if (project.recipe.temporalMask != null) return encodeTemporal(project)
        if (project.sound != null) return encodeSound(project)
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { o ->
            o.writeUTF(project.id); o.writeUTF(project.name); o.writeUTF(project.originalHash)
            o.writeInt(project.sourceWidth); o.writeInt(project.sourceHeight); o.writeUTF(project.mime)
            o.writeLong(project.created); o.writeLong(project.modified); o.writeLong(project.revision)
            val r = project.recipe
            listOf(r.crop.left, r.crop.top, r.crop.right, r.crop.bottom, r.angle).forEach(o::writeFloat)
            o.writeBoolean(r.flipX); o.writeBoolean(r.flipY); o.writeInt(r.width); o.writeInt(r.height)
            o.writeFloat(r.border); o.writeInt(r.borderColor)
            o.writeInt(r.strokes.size)
            r.strokes.forEach { s ->
                o.writeBoolean(s.restore); o.writeFloat(s.radius); o.writeFloat(s.softness); o.writeInt(s.points.size)
                s.points.forEach { o.writeFloat(it.x); o.writeFloat(it.y) }
            }
            o.writeInt(r.layers.size)
            r.layers.forEach { l ->
                o.writeUTF(l.id); o.writeInt(l.kind.ordinal); o.writeUTF(l.text)
                listOf(l.x, l.y, l.size, l.angle).forEach(o::writeFloat)
                o.writeInt(l.color); o.writeBoolean(l.bold); o.writeInt(l.font); o.writeInt(l.alignment)
                o.writeFloat(l.outline); o.writeInt(l.outlineColor)
            }
        }
        if (project.recipe.mask != null || project.animation != null) DataOutputStream(bytes).use { o ->
            val ref = project.recipe.mask
            o.writeBoolean(ref != null)
            if (ref != null) { o.writeUTF(ref.hash); o.writeInt(ref.width); o.writeInt(ref.height) }
            project.animation?.let { a ->
                o.writeLong(a.durationUs); o.writeLong(a.selection.startUs); o.writeLong(a.selection.endUs)
                o.writeInt(a.selection.speedPermille); o.writeInt(a.selection.loops); o.writeBoolean(a.audioOmitted)
            }
        }
        val payload = bytes.toByteArray(); require(payload.size <= 8_000_000)
        return ByteArrayOutputStream().also { result -> DataOutputStream(result).use { out ->
            out.writeInt(0x53464544); out.writeInt(if (project.animation != null) 3 else if (project.recipe.mask == null) 1 else 2); out.writeInt(payload.size); out.write(payload)
            out.write(MessageDigest.getInstance("SHA-256").digest(payload))
        } }.toByteArray()
    }
    private fun encodeTemporal(project:EditorProject):ByteArray {
        val payload=ByteArrayOutputStream().also { b -> DataOutputStream(b).use { o ->
            val base=encode(project.copy(recipe=project.recipe.copy(temporalMask=null)))
            o.writeInt(base.size);o.write(base)
            val ref=requireNotNull(project.recipe.temporalMask)
            o.writeUTF(ref.hash);o.writeLong(ref.startUs);o.writeLong(ref.endUs);o.writeInt(ref.frames)
        } }.toByteArray()
        require(payload.size<=8_000_000)
        return ByteArrayOutputStream().also { b -> DataOutputStream(b).use { o ->
            o.writeInt(0x53464544);o.writeInt(5);o.writeInt(payload.size);o.write(payload)
            o.write(MessageDigest.getInstance("SHA-256").digest(payload))
        } }.toByteArray()
    }
    private fun decodeTemporal(payload:ByteArray):EditorProject {
        return DataInputStream(ByteArrayInputStream(payload)).use { i ->
            val size=i.readInt();require(size in 44..8_000_000 && size<=i.available())
            val base=ByteArray(size).also(i::readFully)
            require(java.nio.ByteBuffer.wrap(base).getInt(4) in 1..4)
            val project=decode(base)
            val ref=TemporalMaskRef(i.readUTF(),i.readLong(),i.readLong(),i.readInt())
            require(i.available()==0)
            project.copy(recipe=project.recipe.copy(temporalMask=ref)).also { it.validate() }
        }
    }
    private fun encodeSound(project: EditorProject): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { o ->
            val base = encode(project.copy(sound = null))
            o.writeInt(base.size); o.write(base)
            val s = requireNotNull(project.sound); val t = s.track; val v = s.selection
            o.writeUTF(s.hash); o.writeLong(s.bytes); o.writeInt(t.index); o.writeUTF(t.mime)
            o.writeInt(t.rate); o.writeInt(t.channels); o.writeLong(t.durationUs); o.writeLong(t.startUs)
            o.writeUTF(t.language.orEmpty()); o.writeBoolean(s.fromVideo)
            o.writeLong(v.startUs); o.writeLong(v.endUs); o.writeLong(v.offsetUs); o.writeLong(v.tailUs)
            o.writeFloat(v.gain); o.writeBoolean(v.normalize)
        }
        val payload = bytes.toByteArray(); require(payload.size <= 8_000_000)
        return ByteArrayOutputStream().also { result -> DataOutputStream(result).use { o ->
            o.writeInt(0x53464544); o.writeInt(4); o.writeInt(payload.size); o.write(payload)
            o.write(MessageDigest.getInstance("SHA-256").digest(payload))
        } }.toByteArray()
    }
    private fun decodeSoundPayload(payload: ByteArray): EditorProject {
        val i = DataInputStream(ByteArrayInputStream(payload))
        val size = i.readInt(); require(size in 44..8_000_000 && size <= i.available())
        val base = ByteArray(size).also(i::readFully)
        require(java.nio.ByteBuffer.wrap(base).getInt(4) in 1..3) // No nested v4 envelopes.
        val project = decode(base)
        val hash = i.readUTF(); val bytes = i.readLong()
        val index = i.readInt(); val mime = i.readUTF(); val rate = i.readInt(); val channels = i.readInt()
        val duration = i.readLong(); val pts = i.readLong(); val language = i.readUTF(); val video = i.readBoolean()
        val selection = com.dmc.stickersfaciles.feature.editor.audio.AudioSelection(i.readLong(), i.readLong(), i.readLong(), i.readLong(), i.readFloat(), i.readBoolean())
        require(i.available() == 0)
        val track = com.dmc.stickersfaciles.feature.editor.audio.AudioTrackInfo(index, mime, rate, channels, duration, pts, language.takeIf { it.isNotEmpty() })
        return project.copy(sound = SoundEdit(hash, bytes, track, selection, video)).also { it.validate() }
    }
    fun decode(bytes: ByteArray): EditorProject {
        require(bytes.size <= 8_388_608)
        val input = DataInputStream(ByteArrayInputStream(bytes))
        require(input.readInt() == 0x53464544)
        val version = input.readInt(); require(version in 1..VERSION)
        val size = input.readInt(); require(size in 1..8_000_000 && input.available() == size + 32)
        val payload = ByteArray(size).also(input::readFully)
        val digest = ByteArray(32).also(input::readFully)
        require(MessageDigest.isEqual(digest, MessageDigest.getInstance("SHA-256").digest(payload)))
        val i = DataInputStream(ByteArrayInputStream(payload))
        if (version == 5) return decodeTemporal(payload)
        if (version == 4) {
            // Skip the legacy-compatible prefix by decoding v4's explicit base envelope below.
            return decodeSoundPayload(payload)
        }
        val id = i.readUTF(); val name = i.readUTF(); val hash = i.readUTF()
        val sw = i.readInt(); val sh = i.readInt(); val mime = i.readUTF()
        val created = i.readLong(); val modified = i.readLong(); val revision = i.readLong()
        val crop = EditCrop(i.readFloat(), i.readFloat(), i.readFloat(), i.readFloat())
        val angle = i.readFloat(); val fx = i.readBoolean(); val fy = i.readBoolean()
        val w = i.readInt(); val h = i.readInt(); val border = i.readFloat(); val color = i.readInt()
        val count = i.readInt(); require(count in 0..512)
        var total = 0
        val strokes = List(count) {
            val restore = i.readBoolean(); val radius = i.readFloat(); val soft = i.readFloat(); val n = i.readInt()
            require(n in 1..50_000); total += n; require(total <= 50_000)
            MaskStroke(restore, radius, soft, List(n) { EditPoint(i.readFloat(), i.readFloat()) })
        }
        val layerCount = i.readInt(); require(layerCount in 0..32)
        val layers = List(layerCount) {
            val lid = i.readUTF(); val kind = i.readInt(); require(kind in LayerKind.entries.indices)
            EditLayer(lid, LayerKind.entries[kind], i.readUTF(), i.readFloat(), i.readFloat(), i.readFloat(), i.readFloat(),
                i.readInt(), i.readBoolean(), i.readInt(), i.readInt(), i.readFloat(), i.readInt())
        }
        val mask = if (version >= 2) {
            require(i.available() > 0)
            if (i.readBoolean()) EditMaskRef(i.readUTF(), i.readInt(), i.readInt()) else null
        } else null
        val animation = if (version == 3) AnimatedEdit(i.readLong(), com.dmc.stickersfaciles.feature.editor.animation.AnimationSelection(i.readLong(), i.readLong(), i.readInt(), i.readInt()), i.readBoolean()) else null
        require(i.available() == 0)
        return EditorProject(id, name, hash, sw, sh, mime, created, modified, revision,
            EditRecipe(crop, angle, fx, fy, w, h, strokes, layers, border, color, mask), animation).also { it.validate() }
    }
}
