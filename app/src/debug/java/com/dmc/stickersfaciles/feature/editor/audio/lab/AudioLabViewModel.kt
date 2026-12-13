package com.dmc.stickersfaciles.feature.editor.audio.lab

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dmc.stickersfaciles.R
import com.dmc.stickersfaciles.feature.editor.audio.*
import com.dmc.stickersfaciles.feature.whatsapp.lab.LabClient
import com.dmc.stickersfaciles.feature.whatsapp.lab.PackState
import com.dmc.stickersfaciles.feature.whatsapp.lab.packState
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class SoundObservation(val state: PackState, val clientVersion: String?, val at: Long)
data class SoundLabState(val busy: Boolean = false, val recording: Boolean = false, val recordedUs: Long = 0,
    val source: File? = null, val sourceHash: String? = null, val info: AudioInfo? = null, val track: Int = 0,
    val selection: AudioSelection? = null, val result: AudioResult? = null, val progress: AudioProgress? = null,
    val error: AudioIssue? = null, val cancelled: Boolean = false, val prepared: Boolean = false, val aac: Boolean = false,
    val observations: Map<String,SoundObservation> = emptyMap(), val pending: String? = null,
    val outcomes: Map<String,Int> = emptyMap())

class AudioLabViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(SoundLabState())
    val state = _state.asStateFlow()
    private val workspace = AudioWorkspace(File(app.cacheDir,"audio-poc/"+UUID.randomUUID()))
    private val recorder = AudioRecorder(app)
    private val engine = AudioEngine()
    private val inspector = AudioInspector()
    val packages = SoundPocStore(app)
    private var operation: Job? = null
    private val preferences = app.getSharedPreferences("audio-poc-observations",0)
    init {
        val pending = preferences.getString("pending",null)
        val keys = SoundPocStore.ids.flatMap { id -> LabClient.entries.map { key(it,id) } }
        val outcomes = keys.filter { preferences.contains("result.$it") }.associateWith { preferences.getInt("result.$it",1) }
        val observations = keys.mapNotNull { key ->
            val observed = runCatching { PackState.valueOf(preferences.getString("state.$key","")!!) }.getOrNull()
            observed?.let { key to SoundObservation(it,preferences.getString("client.$key",null),preferences.getLong("observed.$key",0)) }
        }.toMap()
        _state.update { it.copy(pending=pending,outcomes=outcomes,observations=observations) } // A lost activity result remains unknown.
    }
    private fun operate(block: suspend () -> Unit) {
        if(operation?.isActive == true) return
        operation = viewModelScope.launch {
            _state.update { it.copy(busy=true,error=null,cancelled=false,progress=null) }
            try { block() }
            catch(e:CancellationException) { _state.update { it.copy(cancelled=true) }; throw e }
            catch(e:AudioFailure) { _state.update { it.copy(error=e.issue) } }
            catch(_:OutOfMemoryError) { _state.update { it.copy(error=AudioIssue.RESOURCES) } }
            catch(_:Exception) { _state.update { it.copy(error=AudioIssue.PROCESSING) } }
            finally { _state.update { it.copy(busy=false,recording=false,progress=null) } }
        }
    }
    fun load(uri: Uri) = operate {
        val (file,hash) = workspace.import { getApplication<Application>().contentResolver.openInputStream(uri) }
        try { accept(file,hash) } catch(e:Exception) { file.delete(); throw e }
    }
    private suspend fun accept(file: File,hash: String) {
        val info = withContext(Dispatchers.IO) { inspector.inspect(file) }
        currentCoroutineContext().ensureActive()
        val track = info.tracks.first()
        _state.update { it.copy(source=file,sourceHash=hash,info=info,track=track.index,
            selection=AudioSelection(0,minOf(track.durationUs,AudioCapabilities.WHATSAPP_MAX_US)),result=null) }
        preview()
    }
    fun chooseTrack(index: Int) {
        val track = _state.value.info?.tracks?.singleOrNull { it.index == index } ?: return
        _state.update { it.copy(track=index,selection=AudioSelection(0,minOf(track.durationUs,AudioCapabilities.WHATSAPP_MAX_US)),result=null) }
    }
    fun select(selection: AudioSelection) {
        if(_state.value.busy) return
        _state.update { it.copy(selection=selection,result=null,error=null) }
    }
    private suspend fun preview(encoding: SoundEncoding? = null) {
        val state = _state.value
        val result = engine.process(requireNotNull(state.source),state.track,requireNotNull(state.selection),
            if(encoding == null) AudioTarget.LOCAL else AudioTarget.WHATSAPP,workspace,encoding) { progress -> _state.update { it.copy(progress=progress) } }
        currentCoroutineContext().ensureActive()
        _state.update { it.copy(result=result) }
    }
    fun process(encoding: SoundEncoding? = null) = operate { preview(encoding) }
    fun record() = operate {
        _state.update { it.copy(recording=true,recordedUs=0) }
        val file = recorder.record(workspace) { us -> _state.update { it.copy(recordedUs=us) } }
        _state.update { it.copy(recording=false) }
        accept(file,withContext(Dispatchers.IO) { AudioEngine.hash(file) })
    }
    fun stopRecording() = recorder.stop()
    fun permissionDenied() { _state.update { it.copy(error=AudioIssue.PERMISSION) } }
    fun cancel() { recorder.stop(); operation?.cancel() }
    fun prepare() = operate {
        val meta = packages.prepare()
        _state.update { it.copy(prepared=true,aac=meta.getProperty("aac").isNotEmpty()) }
    }
    fun refresh() = operate {
        val meta = withContext(Dispatchers.IO) { packages.current() }
        val observations = withContext(Dispatchers.IO) {
            buildMap { for(id in SoundPocStore.ids) for(client in LabClient.entries) put(key(client,id),observe(client,id)) }
        }
        withContext(Dispatchers.IO) {
            val editor = preferences.edit()
            observations.forEach { (key,value) -> editor.putString("state.$key",value.state.name).putString("client.$key",value.clientVersion).putLong("observed.$key",value.at) }
            check(editor.commit())
        }
        _state.update { it.copy(prepared=meta!=null,aac=meta?.getProperty("aac")?.isNotEmpty()==true,observations=observations) }
    }
    private fun key(client:LabClient,id:String) = client.name+":"+id
    @Suppress("DEPRECATION")
    private fun observe(client:LabClient,id:String): SoundObservation {
        val app = getApplication<Application>()
        val version = try {
            val info=app.packageManager.getPackageInfo(client.packageName,0)
            if(info.applicationInfo?.enabled!=true) return SoundObservation(PackState.UNAVAILABLE,info.versionName,System.currentTimeMillis())
            info.versionName
        } catch(_:PackageManager.NameNotFoundException) { return SoundObservation(PackState.UNAVAILABLE,null,System.currentTimeMillis()) }
        catch(_:Exception) { return SoundObservation(PackState.UNKNOWN,null,System.currentTimeMillis()) }
        val result = try {
            val uri = Uri.Builder().scheme("content").authority(client.whitelistAuthority).appendPath("is_whitelisted")
                .appendQueryParameter("authority",app.packageName+".poc.sounds").appendQueryParameter("identifier",id).build()
            app.contentResolver.query(uri,null,null,null,null)?.use {
                val column = it.getColumnIndex("result"); if(column>=0 && it.moveToFirst()) it.getString(column)?.toIntOrNull() else null
            }
        } catch(_:Exception) { null }
        return SoundObservation(packState(true,result),version,System.currentTimeMillis())
    }
    fun launch(client:LabClient,id:String,launch:(Intent)->Unit) = operate {
        require(id in SoundPocStore.ids && _state.value.prepared)
        val app = getApplication<Application>()
        val key = key(client,id)
        val intent = Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").setPackage(client.packageName)
            .putExtra("sticker_pack_id",id).putExtra("sticker_pack_authority",app.packageName+".poc.sounds")
            .putExtra("sticker_pack_name",app.getString(if(id==SoundPocStore.ids[1]) R.string.audiopoc_pack_animated else R.string.audiopoc_pack_static))
        withContext(Dispatchers.IO) {
            check(preferences.edit().putString("pending",key).putLong("attempt.$key",System.currentTimeMillis())
                .putString("version.$key",packages.current()?.getProperty("version")).commit())
        }
        _state.update { it.copy(pending=key) }
        try { launch(intent) } catch(_:Exception) {
            preferences.edit().remove("pending").apply()
            _state.update { it.copy(pending=null,outcomes=it.outcomes+(key to 3)) }
        }
    }
    fun returned(code:Int,rejected:Boolean) {
        val key = _state.value.pending ?: preferences.getString("pending",null) ?: return
        val outcome = if(rejected) 2 else if(code == -1) 0 else 1
        preferences.edit().remove("pending").putInt("result.$key",outcome).apply()
        _state.update { it.copy(pending=null,outcomes=it.outcomes+(key to outcome)) }
        refresh()
    }
    fun forgetPending() { preferences.edit().remove("pending").apply(); _state.update { it.copy(pending=null) }; refresh() }
    override fun onCleared() { recorder.stop() } // Native calls finish/release via their finally blocks.
}
